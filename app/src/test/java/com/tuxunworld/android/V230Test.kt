package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * v2.3.0 performance round: noise prologue
 * helpers inlined, packed-vertex packing
 * inlined with a walking index cursor,
 * ecosystem decision thresholds precomputed
 * as World fields, and far cells resolve
 * their surface block without the per-cell
 * region check. Terrain, ecosystem, mesh
 * faces, far vertices and render-distance
 * semantics are untouched; chunk hashes are
 * the exact pre-change values carried from
 * v1.97.0's goldens.
 */
class V230Test {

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
    fun floorToIntMatchesOldFormula() {
        val w = World(1L, 14, true, 0.3f, 0, 128)
        val rnd = Random(230)
        var checked = 0
        val specials = floatArrayOf(
            0f, -0f, 1f, -1f, 0.5f, -0.5f,
            2147483647f, -2147483648f, 2147483648f,
            -2147483649f, Float.NaN,
            Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY, 1e30f, -1e30f
        )
        for (v in specials) {
            assertEquals(
                "special $v",
                floor(v).toInt(), w.floorToInt(v)
            )
            checked++
        }
        for (i in 0 until 200000) {
            val v = (rnd.nextFloat() - 0.5f) *
                (1 shl rnd.nextInt(0, 24)).toFloat() +
                rnd.nextInt(-100000, 100000)
            assertEquals(
                "v=$v", floor(v).toInt(), w.floorToInt(v)
            )
            checked++
        }
        println("v230 floor checked=$checked")
        assertTrue(checked > 200000)
    }

    @Test
    fun noiseFormsAgreeAndCountCalls() {
        val worlds = listOf(
            World(20261215L, 14, true, 0.3f, 0, 128),
            World(424242L, 11, true, 0.3f),
            World(-98765L, 5, false, 0.3f)
        )
        var checked = 0
        for (w in worlds) {
            val before = w.noiseCacheStats()
            val aboveBefore = w.valueNoiseAboveStats()
            val rnd = Random(231)
            for (i in 0 until 20000) {
                val x = (rnd.nextFloat() - 0.5f) * 4000f
                val z = (rnd.nextFloat() - 0.5f) * 4000f
                val v = w.valueNoise(x, z)
                for (t in floatArrayOf(0.3f, 0.5f, 0.86f)) {
                    assertEquals(
                        "above $x,$z,$t",
                        v > t, w.valueNoiseAbove(x, z, t)
                    )
                }
                // Same input, same bits, every time.
                assertEquals(
                    v.toRawBits(),
                    w.valueNoise(x, z).toRawBits()
                )
                checked++
            }
            val after = w.noiseCacheStats()
            val aboveAfter = w.valueNoiseAboveStats()
            val calls = (after[0] - before[0]) +
                (after[1] - before[1]) +
                (aboveAfter[1] - aboveBefore[1])
            // Five prologue calls inlined per noise
            // call: the counting model of the round.
            println(
                "v230 noise calls=$calls " +
                    "inlinedCalls=${calls * 5}"
            )
            assertTrue(calls >= 100000)
        }
        assertTrue(checked > 50000)
    }

    @Test
    fun packVertexRoundTripAndIndexCursor() {
        val rnd = Random(232)
        val out = IntArray(2)
        val back = FloatArray(7)
        var checked = 0
        for (i in 0 until 50000) {
            val px = rnd.nextFloat() * 16f
            val py = rnd.nextFloat() * 128f
            val pz = rnd.nextFloat() * 16f
            val u = rnd.nextInt(0, 17).toFloat()
            val v = rnd.nextInt(0, 129).toFloat()
            val shade = rnd.nextFloat()
            val tile = rnd.nextInt(0, 256).toFloat()
            ChunkMesher.packVertex(
                out, 0, 0f, px, py, pz, u, v, shade, tile
            )
            // Old quantise formula, recomputed here.
            val qx = (px * 64f + 0.5f).toInt()
                .coerceIn(0, 1024)
            val qy = (py * 32f + 0.5f).toInt()
                .coerceIn(0, 4096)
            val qz = (pz * 64f + 0.5f).toInt()
                .coerceIn(0, 1024)
            val qu = (u + 0.5f).toInt().coerceIn(0, 16)
            val qv = (v + 0.5f).toInt().coerceIn(0, 128)
            val qs = (shade * 64f + 0.5f).toInt()
                .coerceIn(0, 255)
            val qt = tile.toInt().coerceIn(0, 255)
            assertEquals(
                qx or (qy shl 11) or (qs shl 24), out[0]
            )
            assertEquals(
                qz or (qu shl 11) or (qv shl 16) or
                    (qt shl 24),
                out[1]
            )
            ChunkMesher.unpackVertex(
                out[0], out[1], 0f, back, 0
            )
            assertEquals(qx / 64f, back[0], 0f)
            assertEquals(qy / 32f, back[1], 0f)
            checked++
        }
        // Index pattern: walking cursor in
        // production, old multiply form here.
        for (faces in intArrayOf(1, 2, 64, 6669)) {
            val got = ChunkMesher.indexPattern(faces)
            val want = IntArray(faces * 6)
            var at = 0
            for (f in 0 until faces) {
                val b = f * 4
                want[at++] = b
                want[at++] = b + 1
                want[at++] = b + 2
                want[at++] = b
                want[at++] = b + 2
                want[at++] = b + 3
            }
            assertArrayEquals(want, got)
        }
        println("v230 pack checked=$checked")
        assertTrue(checked > 40000)
    }

    @Test
    fun biomeThresholdsMatchOldDecision() {
        // Field values are the old expressions.
        for ((version, level) in listOf(
            9 to 0.3f, 10 to 0.3f, 14 to 2.0f,
            14 to 10f, 11 to 0.1f
        )) {
            val w = World(7L, version, true, level)
            val ex = w.exK().coerceIn(0f, 3.5f)
            if (version >= 10) {
                assertEquals(
                    (0.898f - 0.018f * ex).toRawBits(),
                    w.biomeVolcanoEdge.toRawBits()
                )
                assertEquals(
                    (0.042f + 0.018f * ex).toRawBits(),
                    w.biomeCanyonBand.toRawBits()
                )
                assertEquals(
                    (0.815f - 0.028f * ex).toRawBits(),
                    w.biomeStoneEdge.toRawBits()
                )
            } else {
                assertEquals(
                    (0.905f - 0.018f * ex).toRawBits(),
                    w.biomeVolcanoEdge.toRawBits()
                )
                assertEquals(
                    (0.030f + 0.016f * ex).toRawBits(),
                    w.biomeCanyonBand.toRawBits()
                )
                assertEquals(
                    (0.865f - 0.028f * ex).toRawBits(),
                    w.biomeStoneEdge.toRawBits()
                )
            }
            assertEquals(
                (29f + 23f * w.exK()).toInt(),
                w.plateauMinHeight
            )
        }
        // New overload vs old exK form, dense sweep.
        val rnd = Random(233)
        var checked = 0
        val seen = HashSet<Survival.Biome>()
        for (exK in floatArrayOf(0f, 0.3f, 1f, 3.5f, 9f)) {
            val ex = exK.coerceIn(0f, 3.5f)
            for (i in 0 until 30000) {
                val t = rnd.nextFloat()
                val h = rnd.nextFloat()
                val height = rnd.nextInt(0, 160)
                val eco = rnd.nextFloat()
                val eco2 = rnd.nextFloat()
                val rare = rnd.nextFloat()
                val want10 = Survival.biomeForV10(
                    t, h, height, 15, 88, eco, eco2, rare, exK
                )
                val got10 = Survival.biomeForV10(
                    t, h, height, 15, 88, eco, eco2, rare,
                    0.898f - 0.018f * ex,
                    0.042f + 0.018f * ex,
                    0.815f - 0.028f * ex
                )
                assertEquals(want10, got10)
                val want9 = Survival.biomeForV9(
                    t, h, height, 15, 88, eco, eco2, rare, exK
                )
                val got9 = Survival.biomeForV9(
                    t, h, height, 15, 88, eco, eco2, rare,
                    0.905f - 0.018f * ex,
                    0.030f + 0.016f * ex,
                    0.865f - 0.028f * ex
                )
                assertEquals(want9, got9)
                seen.add(got10)
                checked++
            }
        }
        println(
            "v230 biome checked=$checked kinds=${seen.size}"
        )
        assertTrue(checked > 100000)
        assertTrue(seen.size >= 10)
    }

    @Test
    fun farCellMatchesOldPaths() {
        val worlds = listOf(
            World(20261215L, 14, true, 0.3f, 0, 128),
            World(424242L, 11, true, 0.3f),
            World(20261215L, 14, true, 0.3f, 1, 128)
        )
        var checked = 0
        for (w in worlds) {
            for (x in intArrayOf(
                -16384, -100, 0, 100, 16368, 32768
            )) {
                for (z in intArrayOf(-16384, 0, 16384)) {
                    val rx = GiantPattern.regionOf(x)
                    val rz = GiantPattern.regionOf(z)
                    val center = if (
                        w.generatorVersion >= 14 &&
                        !w.isDimension
                    ) {
                        w.patternCenterRaw(rx, rz)
                    } else {
                        null
                    }
                    assertEquals(
                        "cell $x,$z",
                        w.farSurfaceBlock(x, z),
                        w.farSurfaceBlockCell(x, z, center)
                    )
                    assertEquals(
                        w.farSurfaceBlock(x, z),
                        w.farSurfaceBlockCell(x, z, null)
                    )
                    checked++
                }
            }
        }
        println("v230 farCell checked=$checked")
        assertTrue(checked > 50)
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
        val world = source("World.kt")
        assertTrue(world.contains("private inline fun smooth"))
        assertTrue(
            world.contains("internal inline fun floorToInt")
        )
        assertTrue(world.contains("private inline fun noiseSlot"))
        assertTrue(world.contains("val biomeVolcanoEdge"))
        assertTrue(world.contains("val biomeCanyonBand"))
        assertTrue(world.contains("val biomeStoneEdge"))
        assertTrue(world.contains("val plateauMinHeight"))
        assertTrue(world.contains("fun farSurfaceBlockCell("))
        assertTrue(!world.contains("exK().coerceIn"))
        val survival = source("Survival.kt")
        assertTrue(survival.contains("volcanoEdge: Float"))
        assertTrue(survival.contains("nRare > volcanoEdge"))
        val mesher = source("ChunkMesher.kt")
        assertTrue(mesher.contains("inline fun packVertex("))
        assertTrue(mesher.contains("var b = base"))
        val far = source("FarTerrain.kt")
        assertTrue(far.contains("world.farSurfaceBlockCell("))
        assertTrue(!far.contains("block.toInt()"))
    }
}
