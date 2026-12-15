package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * v2.2.0 performance round: mesh partition reads
 * each face's corner pair once, deep ore loop
 * loads layer flags/cutoffs per segment, height
 * and biome constants read fields directly, and
 * far terrain resolves the pattern centre once
 * per chunk. Terrain, ecosystem, mesh faces, far
 * vertices and render-distance semantics are
 * untouched; chunk hashes are the exact
 * pre-change values carried from v1.97.0's
 * goldens.
 */
class V220Test {

    private fun source(name: String): String {
        val candidates = listOf(
            File("src/main/java/com/tuxunworld/android/$name"),
            File("app/src/main/java/com/tuxunworld/android/$name"),
            File(
                "repo/app/src/main/java/com/tuxunworld/" +
                    "android/$name"
            )
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun slotIndexMatchesOldFormula() {
        val rnd = Random(220)
        val maxBands = World.HEIGHT / 128 + 1
        var checked = 0
        var deepCount = 0
        for (trial in 0 until 60000) {
            val data = FloatArray(42)
            // Face shapes the mesher emits: corners
            // 0/1 lowest, tops up to a band above;
            // plus flat and tall variants.
            val baseY = rnd.nextInt(0, 700).toFloat() +
                rnd.nextFloat()
            val topY = baseY + when (trial % 3) {
                0 -> 0f
                1 -> 1f
                else -> rnd.nextFloat() * 130f
            }
            for (v in 0..5) {
                data[v * 7 + 1] = if (v <= 1) {
                    baseY + if (v == 1 && trial % 5 == 0) {
                        rnd.nextFloat()
                    } else {
                        0f
                    }
                } else {
                    topY
                }
            }
            for (surfaceMinY in intArrayOf(
                Int.MIN_VALUE, 0, 64, 128, 300, 1024
            )) {
                // Old formula: bandIndex plus the
                // minY gate plus the six-vertex scan.
                val band = ChunkMesher.bandIndex(data, 0)
                    .coerceAtMost(maxBands - 1)
                val deep = if (
                    surfaceMinY == Int.MIN_VALUE
                ) {
                    false
                } else {
                    val limit = surfaceMinY - 2f
                    val y0 = data[1]
                    val y1 = data[7 + 1]
                    val minY = if (y0 < y1) y0 else y1
                    minY <= limit &&
                        !ChunkMesher.faceTopAboveLimit(
                            data, 0, limit
                        )
                }
                val want = band * 2 + if (deep) 0 else 1
                val got = ChunkMesher.slotIndex(
                    data, 0, maxBands, surfaceMinY
                )
                assertEquals(
                    "trial=$trial min=$surfaceMinY",
                    want, got
                )
                if (deep) deepCount++
                checked++
            }
        }
        println(
            "v220 slot checked=$checked deep=$deepCount"
        )
        assertTrue(checked > 300000)
        assertTrue(deepCount > 1000)
    }

    @Test
    fun deepSegmentsKeepOneLayerEach() {
        var checked = 0
        for (depth in intArrayOf(128, 160, 208, 256, 312)) {
            val top = depth - 16
            val segEnds = intArrayOf(
                minOf(top, Underground.lavaTop(depth)),
                minOf(top, Underground.deepTop(depth)),
                minOf(top, Underground.cavernTop(depth)),
                top
            )
            var segStart = 2
            var covered = 0
            for (segEnd in segEnds) {
                if (segStart > segEnd) {
                    segStart = maxOf(segStart, segEnd + 1)
                    continue
                }
                val layer = Underground.layerIndex(
                    depth, segStart
                )
                for (y in segStart..segEnd) {
                    assertEquals(
                        "depth=$depth y=$y",
                        layer,
                        Underground.layerIndex(depth, y)
                    )
                    covered++
                    checked++
                }
                segStart = segEnd + 1
            }
            // Every ore-loop row covered exactly once.
            assertEquals(top - 1, covered)
            // Counting model: two table reads saved
            // per cell (flags + coal bound).
            val cells = 256 * covered
            println(
                "v220 deep depth=$depth cells=$cells " +
                    "savedReads=${cells * 2}"
            )
            assertTrue(cells > 20000)
        }
        assertTrue(checked > 500)
    }

    @Test
    fun farOverloadsMatchOldPaths() {
        val worlds = listOf(
            World(20261215L, 14, true, 0.3f, 0, 128),
            World(424242L, 11, true, 0.3f),
            World(20261215L, 14, true, 0.3f, 1, 128)
        )
        var checked = 0
        for (w in worlds) {
            // Interior, region-boundary (x=16384)
            // and negative-boundary columns.
            for (x in intArrayOf(
                -16390, -16384, -16380, -100, 0, 100,
                16368, 16383, 16384, 16390, 32768
            )) {
                for (z in intArrayOf(
                    -16384, -16, 0, 16384, 20000
                )) {
                    val rx = GiantPattern.regionOf(x - 8)
                    val rz = GiantPattern.regionOf(z - 8)
                    val center = if (
                        w.generatorVersion >= 14 &&
                        !w.isDimension
                    ) {
                        w.patternCenterRaw(rx, rz)
                    } else {
                        null
                    }
                    assertEquals(
                        "h $x,$z",
                        w.terrainHeight(x, z),
                        w.terrainHeightFar(
                            x, z, center, rx, rz
                        )
                    )
                    assertEquals(
                        "b $x,$z",
                        w.farSurfaceBlock(x, z),
                        w.farSurfaceBlock(
                            x, z, center, rx, rz
                        )
                    )
                    // Null centre is the old path.
                    assertEquals(
                        w.terrainHeight(x, z),
                        w.terrainHeightFar(x, z, null, rx, rz)
                    )
                    checked++
                }
            }
        }
        println("v220 farOverload checked=$checked")
        assertTrue(checked > 100)
    }

    @Test
    fun farPatternCentreResolvedOnce() {
        val w = World(20261215L, 14, true, 0.3f, 0, 128)
        // Warm the memo for this region first.
        FarTerrain.build(w, 0, 0, 2)
        val before = w.patternMemoStats()
        FarTerrain.build(w, 1, 0, 2)
        val after = w.patternMemoStats()
        val lookups = (after[0] - before[0]) +
            (after[1] - before[1])
        println("v220 far pattern lookups=$lookups")
        // One resolve for the whole chunk; the old
        // form paid 81 corner + 64 cell lookups.
        assertTrue(lookups <= 4)
    }

    @Test
    fun farVerticesMatchOldFormula() {
        val worlds = listOf(
            World(20261215L, 14, true, 0.3f, 0, 128),
            World(424242L, 11, true, 0.3f),
            World(-98765L, 5, false, 0.3f),
            World(20261215L, 14, true, 0.3f, 1, 128)
        )
        for (w in worlds) {
            for (step in intArrayOf(1, 2, 4, 8, 16)) {
                for ((cx, cz) in listOf(
                    0 to 0, 3 to -2, -40 to 25,
                    // Right/bottom corners cross the
                    // 16384 region boundary.
                    1023 to 0, 0 to 1023,
                    -1024 to -1024
                )) {
                    val got = FarTerrain.build(w, cx, cz, step)
                    val want = oldFar(w, cx, cz, step)
                    assertArrayEquals(
                        "step=$step $cx,$cz",
                        want, got.vertices, 0f
                    )
                }
            }
        }
    }

    private fun oldFar(
        world: World, cx: Int, cz: Int, step: Int
    ): FloatArray {
        val quadStep = step.coerceIn(1, World.CHUNK)
        val x0 = cx * World.CHUNK
        val z0 = cz * World.CHUNK
        val cells = World.CHUNK / quadStep
        val heights = FloatArray((cells + 1) * (cells + 1))
        for (gz in 0..cells) {
            for (gx in 0..cells) {
                val h = world.terrainHeight(
                    x0 + gx * quadStep, z0 + gz * quadStep
                )
                heights[gz * (cells + 1) + gx] =
                    if (h < world.seaLevel) {
                        world.seaLevel + 0.88f
                    } else {
                        h + 1f
                    }
            }
        }
        val out = FloatArray(cells * cells * 4 * 6)
        var at = 0
        val uv = FloatArray(4)
        var lastBlock = Int.MIN_VALUE
        for (gz in 0 until cells) {
            for (gx in 0 until cells) {
                val ccx = x0 + gx * quadStep + quadStep / 2
                val ccz = z0 + gz * quadStep + quadStep / 2
                val block = world.farSurfaceBlock(ccx, ccz)
                if (block != lastBlock) {
                    lastBlock = block
                    Textures.uvInto(Textures.tileFor(block, 2), uv)
                }
                val y00 = heights[gz * (cells + 1) + gx]
                val y10 = heights[gz * (cells + 1) + gx + 1]
                val y01 = heights[(gz + 1) * (cells + 1) + gx]
                val y11 = heights[(gz + 1) * (cells + 1) + gx + 1]
                val slope = max(
                    abs(y10 - y00), abs(y01 - y00)
                ) + max(abs(y11 - y10), abs(y11 - y01))
                val shade = (1f - min(0.38f, slope * 0.035f))
                    .coerceIn(0.55f, 1f)
                val px = (gx * quadStep).toFloat()
                val pz = (gz * quadStep).toFloat()
                val s = quadStep.toFloat()
                out[at++] = px; out[at++] = y00; out[at++] = pz
                out[at++] = uv[0]; out[at++] = uv[3]
                out[at++] = shade
                out[at++] = px; out[at++] = y01; out[at++] = pz + s
                out[at++] = uv[0]; out[at++] = uv[1]
                out[at++] = shade
                out[at++] = px + s; out[at++] = y11
                out[at++] = pz + s
                out[at++] = uv[2]; out[at++] = uv[1]
                out[at++] = shade
                out[at++] = px + s; out[at++] = y10; out[at++] = pz
                out[at++] = uv[2]; out[at++] = uv[3]
                out[at++] = shade
            }
        }
        return out
    }

    @Test
    fun chunksMatchPreChangeGoldens() {
        val cases = listOf(
            ChunkCase(20261215L, 14, true, 128, 0, 0,
                -6084632194954749973L),
            ChunkCase(20261215L, 14, true, 128, 3, -2,
                -2212445433273919057L),
            ChunkCase(20261215L, 14, true, 128, -40, 25,
                -1636343793088492697L),
            ChunkCase(20261215L, 14, true, 312, 0, 0,
                -4675578313714568790L),
            ChunkCase(20261215L, 14, true, 312, 3, -2,
                6337891285908866739L),
            ChunkCase(424242L, 11, true, 0, 0, 0,
                -4966355258677971032L),
            ChunkCase(424242L, 5, false, 0, -40, 25,
                -3189626112210016168L),
            ChunkCase(-98765L, 14, false, 208, 500, -500,
                120740072740047987L)
        )
        for (c in cases) {
            val w = World(
                c.seed, c.version, c.exaggerated, 0.3f,
                0, c.depth
            )
            val snap = w.generateChunkData(c.cx, c.cz)
                .snapshot()
            var h = 0L
            for (v in snap) h = h * 31 + v
            assertEquals(
                "chunk v${c.version} depth${c.depth} " +
                    "${c.cx},${c.cz}",
                c.hash, h
            )
        }
    }

    private class ChunkCase(
        val seed: Long,
        val version: Int,
        val exaggerated: Boolean,
        val depth: Int,
        val cx: Int,
        val cz: Int,
        val hash: Long
    )

    @Test
    fun wiringGuards() {
        val mesher = source("ChunkMesher.kt")
        assertTrue(mesher.contains("Corners 0/1 read once"))
        assertTrue(mesher.contains("val maxCorner"))
        val world = source("World.kt")
        assertTrue(world.contains("Layer segments (v2.2.0)"))
        assertTrue(world.contains("val segEnds = intArrayOf("))
        assertTrue(world.contains("r > cut82"))
        assertTrue(world.contains("r > cut86"))
        assertTrue(
            !world.contains("r > rawCut[cutAt + 5]")
        )
        assertTrue(world.contains("private val v3LevelSpan"))
        assertTrue(world.contains("val wxRidge = wx * ridgeFreq"))
        assertTrue(world.contains("val valleyBlend"))
        assertTrue(world.contains("snowLineCached, eco, eco2"))
        assertTrue(world.contains("fun terrainHeightFar("))
        val far = source("FarTerrain.kt")
        assertTrue(far.contains("val patternCenter = if ("))
        assertTrue(far.contains("world.terrainHeightFar("))
    }
}
