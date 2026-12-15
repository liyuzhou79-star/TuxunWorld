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
 * v1.99.0 performance round: widest-gate-first ore
 * checks (shallow and deep), noise/hash version
 * shape precomputed at construction, underground
 * index cursors and far-terrain row bases. Terrain,
 * ores, caves, far vertices and render-distance
 * semantics are untouched; chunk hashes are the
 * exact pre-change values carried from v1.97.0's
 * goldens.
 */
class V199Test {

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
    fun shallowOreGateMatchesOldOrder() {
        val cut = World.ORE_CUTOFFS
        assertTrue(cut[0] < cut[1])
        assertTrue(cut[1] < cut[2])
        assertTrue(cut[2] < cut[3])
        fun old(y: Int, r: Int): Int = when {
            y < 9 && r <= cut[0] -> Blocks.CRYSTAL
            y < 16 && r <= cut[1] -> Blocks.GOLD
            y < 30 && r <= cut[2] -> Blocks.IRON_ORE
            r <= cut[3] -> Blocks.COAL
            else -> -1
        }
        fun new(y: Int, r: Int): Int =
            if (r <= cut[3]) when {
                y < 9 && r <= cut[0] -> Blocks.CRYSTAL
                y < 16 && r <= cut[1] -> Blocks.GOLD
                y < 30 && r <= cut[2] -> Blocks.IRON_ORE
                else -> Blocks.COAL
            } else -1
        val rnd = Random(199)
        var pastGate = 0
        var total = 0
        for (y in intArrayOf(2, 8, 9, 15, 16, 29, 30, 80)) {
            val probes = ArrayList<Int>()
            for (c in cut) {
                probes.add(c - 1); probes.add(c); probes.add(c + 1)
            }
            repeat(4000) { probes.add(rnd.nextInt(0x1000000)) }
            for (r in probes) {
                assertEquals("y=$y r=$r", old(y, r), new(y, r))
                total++
                if (r > cut[3]) pastGate++
            }
        }
        println(
            "v199 shallow pastGate=$pastGate/$total=" +
                "${pastGate * 100.0 / total}%"
        )
        // Uniform raw: past the 0.036 coal bound is
        // about 96.4% of rows.
        assertTrue(pastGate * 100 > total * 94)
    }

    @Test
    fun deepOreGateMatchesOldOrder() {
        val w = World(20261215L, 14, true, 0.3f, 0, 128)
        val cut82 = w.hashRawCutoffAbove(0.82f)
        val cut86 = w.hashRawCutoffAbove(0.86f)
        val rnd = Random(1990)
        var pastGate = 0
        var total = 0
        for (depth in intArrayOf(128, 208, 312)) {
            for (layer in Underground.layers(depth)) {
                val cum = floatArrayOf(
                    layer.crystal,
                    layer.crystal + layer.ember,
                    layer.crystal + layer.ember + layer.gold,
                    layer.crystal + layer.ember +
                        layer.gold + layer.iron,
                    layer.crystal + layer.ember +
                        layer.gold + layer.iron + layer.coal
                )
                val rawCut = IntArray(7)
                for (i in 0..4) {
                    rawCut[i] = w.hashRawCutoffBelow(cum[i])
                }
                rawCut[5] = cut82
                rawCut[6] = cut86
                // Monotone ore cutoffs: the gate proof.
                for (i in 1..4) {
                    assertTrue(rawCut[i] >= rawCut[i - 1])
                }
                val flags = (if (layer.lava) 1 else 0) or
                    (if (layer.name == "深层矿层") 2 else 0) or
                    (if (layer.stalactite) 4 else 0)
                fun old(r: Int): Int = when {
                    r <= rawCut[0] -> Blocks.CRYSTAL
                    r <= rawCut[1] -> Blocks.EMBER_ORE
                    r <= rawCut[2] -> Blocks.GOLD
                    r <= rawCut[3] -> Blocks.IRON_ORE
                    r <= rawCut[4] -> Blocks.COAL
                    flags and 1 != 0 && r > rawCut[5] ->
                        Blocks.EMBER_ROCK
                    flags and 2 != 0 && r > rawCut[6] ->
                        Blocks.STONE
                    else -> -1
                }
                fun new(r: Int): Int =
                    if (r <= rawCut[4]) when {
                        r <= rawCut[0] -> Blocks.CRYSTAL
                        r <= rawCut[1] -> Blocks.EMBER_ORE
                        r <= rawCut[2] -> Blocks.GOLD
                        r <= rawCut[3] -> Blocks.IRON_ORE
                        else -> Blocks.COAL
                    } else when {
                        flags and 1 != 0 && r > rawCut[5] ->
                            Blocks.EMBER_ROCK
                        flags and 2 != 0 && r > rawCut[6] ->
                            Blocks.STONE
                        else -> -1
                    }
                val probes = ArrayList<Int>()
                for (c in rawCut) {
                    probes.add(c - 1); probes.add(c)
                    probes.add(c + 1)
                }
                repeat(6000) {
                    probes.add(rnd.nextInt(0x1000000))
                }
                for (r in probes) {
                    assertEquals(
                        "depth=$depth layer=${layer.name} r=$r",
                        old(r), new(r)
                    )
                    total++
                    if (r > rawCut[4]) pastGate++
                }
            }
        }
        println(
            "v199 deep pastGate=$pastGate/$total=" +
                "${pastGate * 100.0 / total}%"
        )
        assertTrue(pastGate * 100 > total * 94)
    }

    private fun strongMixOld(v: Long): Long {
        var h = v + -7046029254386353131L
        h = (h xor (h ushr 30)) * -4658895280553007687L
        h = (h xor (h ushr 27)) * -7723592293110705685L
        return h xor (h ushr 31)
    }

    @Test
    fun hashAndNoiseMatchOldFormulas() {
        // Old per-call version branches, written out:
        // hash2 raw and hash3 raw must be unchanged
        // for strong (v10+) and legacy worlds.
        val cases = listOf(
            Triple(20261215L, 14, 128),
            Triple(424242L, 11, 0),
            Triple(424242L, 9, 0),
            Triple(-98765L, 5, 0),
            Triple(777L, 3, 0)
        )
        for ((seed, version, depth) in cases) {
            val w = World(seed, version, true, 0.3f, 0, depth)
            assertEquals(version >= 10, w.strongNoise)
            val seedMix = strongMixOld(seed)
            for (x in -500..500 step 37) {
                for (z in -500..500 step 41) {
                    val oldRaw = if (version >= 10) {
                        var h = seedMix xor
                            (x.toLong() * -7046029254386353131L) xor
                            (z.toLong() * -4658895280553007687L)
                        h = (h xor (h ushr 29)) *
                            -7723592293110705685L
                        h = h xor (h ushr 32)
                        (h and 0xFFFFFFL).toInt()
                    } else {
                        var h = seed +
                            x.toLong() * 374761393L +
                            z.toLong() * 668265263L
                        h = (h xor (h shr 13)) * 1274126177L
                        h = h xor (h shr 16)
                        (h and 0xFFFFFFL).toInt()
                    }
                    assertEquals(oldRaw, w.hash2Raw(x, z))
                    val base = w.hash3ColumnBase(x, z)
                    for (y in intArrayOf(0, 2, 63, 200)) {
                        val old3 = if (version >= 10) {
                            var h = base xor
                                (y.toLong() *
                                    -7723592293110705685L)
                            h = (h xor (h ushr 29)) *
                                -4265267296055464877L
                            h = h xor (h ushr 32)
                            (h and 0xFFFFFFL).toInt()
                        } else {
                            var h = base +
                                y.toLong() * 2246822519L
                            h = (h xor (h shr 13)) *
                                1274126177L
                            h = h xor (h shr 16)
                            (h and 0xFFFFFFL).toInt()
                        }
                        assertEquals(
                            old3, w.hash3RawFromBase(base, y)
                        )
                    }
                }
            }
            // Shift identity edges: -0.0 and NaN inputs
            // behave as the unshifted old call did for
            // legacy worlds, and stay finite/NaN for
            // strong worlds.
            val negZero = w.valueNoise(-0.0f, -0.0f)
            val posZero = w.valueNoise(0.0f, 0.0f)
            assertEquals(
                posZero.toRawBits(), negZero.toRawBits()
            )
            assertTrue(w.valueNoise(Float.NaN, 1f).isNaN())
            assertTrue(
                !w.valueNoiseAbove(Float.NaN, 1f, 0.5f)
            )
        }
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
            for (step in intArrayOf(1, 2, 4)) {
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
        assertTrue(world.contains("internal val strongNoise"))
        assertTrue(world.contains("private val noiseShiftX"))
        assertTrue(world.contains("internal val hashXMult"))
        assertTrue(world.contains("val x = xIn + noiseShiftX"))
        assertTrue(
            !world.contains(
                "if (generatorVersion >= 10) xIn + noiseOffsetX"
            )
        )
        assertTrue(world.contains("if (r <= oreCut3) when {"))
        // v2.2.0: coal bound is the segment local.
        assertTrue(
            world.contains("if (r <= cut9) {")
        )
        assertTrue(world.contains("var termAt = 8"))
        assertTrue(world.contains("termAt += 4"))
        assertTrue(world.contains("val cutAt = segStart * 12"))
        assertTrue(world.contains("segStart = segEnd + 1"))
        assertTrue(
            !world.contains("caveTerms[y * 4]")
        )
        assertTrue(
            !world.contains("districts[(bz / 2) * 8 + bx / 2]")
        )
        val far = source("FarTerrain.kt")
        assertTrue(far.contains("val rowStride = cells + 1"))
        assertTrue(far.contains("heights[i0]"))
        assertTrue(!far.contains(".coerceIn(0.55f, 1f)"))
    }
}
