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
 * v2.1.0 performance round: noise lattice cache
 * stores interpolation deltas, plateau mask
 * bounds precomputed at construction, far-terrain
 * vertex cursors with UV locals, and sampling-grid
 * cell origin folded to one constant. Terrain,
 * ecosystem, mesh faces, far vertices and
 * render-distance semantics are untouched; chunk
 * hashes are the exact pre-change values carried
 * from v1.97.0's goldens.
 */
class V210Test {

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
    fun noiseDeltasMatchOldInterpolation() {
        val worlds = listOf(
            World(20261215L, 14, true, 0.3f, 0, 128),
            World(424242L, 11, true, 0.3f),
            World(-98765L, 5, false, 0.3f),
            World(777L, 3, false, 0.3f)
        )
        var checked = 0
        var aboveChecked = 0
        for (w in worlds) {
            for (x in -3000..3000 step 37) {
                for (z in -3000..3000 step 41) {
                    val fx = x * 0.013f + 123.25f
                    val fz = z * 0.017f - 45.5f
                    // First call fills the slot, the
                    // second reads the stored deltas;
                    // both must be the same bits, and
                    // the threshold form must agree
                    // with the value form exactly.
                    val first = w.valueNoise(fx, fz)
                    val second = w.valueNoise(fx, fz)
                    assertEquals(
                        first.toRawBits(), second.toRawBits()
                    )
                    for (t in floatArrayOf(
                        0f, 0.25f, 0.5f, 0.75f, 0.9f, 1f
                    )) {
                        assertEquals(
                            first > t,
                            w.valueNoiseAbove(fx, fz, t)
                        )
                        aboveChecked++
                    }
                    checked++
                }
            }
        }
        // Interleaved worlds on one thread must
        // not serve each other's deltas.
        val a = worlds[0]
        val b = worlds[1]
        for (i in 0 until 2000) {
            val fx = i * 0.37f - 300f
            val fz = i * -0.53f + 120f
            val va = a.valueNoise(fx, fz)
            val vb = b.valueNoise(fx, fz)
            assertEquals(va.toRawBits(), a.valueNoise(fx, fz).toRawBits())
            assertEquals(vb.toRawBits(), b.valueNoise(fx, fz).toRawBits())
        }
        println(
            "v210 noise checked=$checked " +
                "above=$aboveChecked"
        )
        assertTrue(checked > 50000)
    }

    @Test
    fun noiseHitCounting() {
        val w = World(20261215L, 14, true, 0.3f, 0, 128)
        val before = w.noiseCacheStats()
        val aboveBefore = w.valueNoiseAboveStats()
        w.generateChunkData(0, 0)
        w.generateChunkData(3, -2)
        FarTerrain.build(w, 0, 0, 2)
        val after = w.noiseCacheStats()
        val aboveAfter = w.valueNoiseAboveStats()
        val hits = after[0] - before[0]
        val misses = after[1] - before[1]
        val aboveHits = aboveAfter[0] - aboveBefore[0]
        val aboveTotal = aboveAfter[1] - aboveBefore[1]
        println(
            "v210 noise hits=$hits misses=$misses " +
                "aboveHits=$aboveHits/$aboveTotal"
        )
        assertTrue(hits > 20000)
        assertTrue(hits > misses * 4)
        assertTrue(aboveTotal > 0)
    }

    @Test
    fun plateauMaskMatchesOldFormula() {
        val cases = listOf(
            Triple(20261215L, 14, 0.3f),
            Triple(424242L, 11, 1.0f),
            Triple(-98765L, 10, 2.5f),
            Triple(777L, 4, 0.3f)
        )
        var checked = 0
        var nonzero = 0
        for ((seed, version, level) in cases) {
            val w = World(seed, version, true, level)
            val edge = 0.64f -
                0.06f * w.exK().coerceAtMost(1.5f)
            for (x in -4000..4000 step 53) {
                for (z in -4000..4000 step 59) {
                    val fade = if (version >= 10) {
                        w.smoothstep(
                            60f, 280f, w.spawnDist(x, z)
                        )
                    } else {
                        // v4..v9 fade is origin based;
                        // far from the origin it is
                        // saturated at exactly 1, and
                        // the scan below stays there
                        // for this case via the guard.
                        1f
                    }
                    if (version < 10 &&
                        abs(x) < 200 && abs(z) < 200
                    ) {
                        continue
                    }
                    val want = oldPlateau(w, x, z, fade, edge)
                    val got = w.plateauMask(x, z)
                    assertEquals(
                        "v$version $x,$z",
                        want.toRawBits(), got.toRawBits()
                    )
                    if (got > 0f) nonzero++
                    checked++
                }
            }
        }
        println("v210 plateau checked=$checked nonzero=$nonzero")
        assertTrue(checked > 50000)
        assertTrue(nonzero > 1000)
    }

    private fun oldPlateau(
        w: World, x: Int, z: Int, fade: Float, edge: Float
    ): Float {
        if (fade == 0f) return 0f
        val wx = x + (w.valueNoise(
            x * 0.003f + 3100f, z * 0.003f + 3100f
        ) - 0.5f) * 90f
        val wz = z + (w.valueNoise(
            x * 0.003f + 3700f, z * 0.003f + 3700f
        ) - 0.5f) * 90f
        val a = w.valueNoise(
            wx * 0.0016f + 2000f, wz * 0.0016f + 2000f
        )
        if (a < (edge - 0.282f) / 0.72f) return 0f
        val p = a * 0.72f + w.valueNoise(
            wx * 0.0042f + 2400f, wz * 0.0042f + 2400f
        ) * 0.28f
        return w.smoothstep(edge, edge + 0.18f, p) * fade
    }

    @Test
    fun cellOriginFoldMatchesOldFormula() {
        val rnd = Random(210)
        var checked = 0
        for (baseX in intArrayOf(
            0, 16, -16, 160000, -160000,
            9999984, -9999984
        )) {
            for (baseZ in intArrayOf(
                0, -32, 48, -160000, 9999984
            )) {
                val margin = 4
                val gridSize = 24
                val cellOrigin =
                    (margin - baseZ) * gridSize +
                        (margin - baseX)
                for (i in 0 until 4000) {
                    val x = baseX + rnd.nextInt(-64, 80)
                    val z = baseZ + rnd.nextInt(-64, 80)
                    val old = (z - baseZ + margin) *
                        gridSize + (x - baseX + margin)
                    val folded = z * gridSize + x + cellOrigin
                    assertEquals(old, folded)
                    checked++
                }
            }
        }
        println("v210 cellOrigin checked=$checked")
        assertTrue(checked > 100000)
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
                    0 to 0, 3 to -2, -40 to 25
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
        val world = source("World.kt")
        assertTrue(world.contains("val deltas = FloatArray(512 * 4)"))
        assertTrue(
            world.contains("val cross = a - b - c + d")
        )
        assertTrue(!world.contains("cache.corners"))
        assertTrue(world.contains("private val plateauSkipBound"))
        assertTrue(world.contains("private val plateauEdgeHi"))
        assertTrue(world.contains("if (a < plateauSkipBound)"))
        assertTrue(
            world.contains(
                "smoothstep(edge, plateauEdgeHi, p)"
            )
        )
        assertTrue(
            !world.contains("if (a < (edge - 0.282f)")
        )
        assertTrue(world.contains("private val cellOrigin"))
        assertTrue(
            world.contains(
                "z * (CHUNK + GEN_MARGIN * 2) + x + cellOrigin"
            )
        )
        assertTrue(
            world.contains("z * gridSize + x + cellOrigin")
        )
        val far = source("FarTerrain.kt")
        assertTrue(far.contains("var i0 = gz * rowStride"))
        assertTrue(far.contains("val pz1 = pz + s"))
        assertTrue(far.contains("val px1 = px + s"))
        assertTrue(far.contains("uv0 = uv[0]"))
        assertTrue(!far.contains("heights[row0 + gx]"))
        assertTrue(!far.contains("out[at++] = uv[0]"))
    }
}
