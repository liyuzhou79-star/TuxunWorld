package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * v2.4.0 performance round: hot small
 * functions inlined (noise-cache fetch,
 * hash terms/raw conversions, smoothstep,
 * spawnDist, mesher aoFactor/faceShade/
 * faceGlow). Same expressions expanded at
 * the call site; terrain, ecosystem, mesh
 * faces, far vertices and render-distance
 * semantics are untouched; chunk hashes are
 * the exact pre-change values carried from
 * v1.97.0's goldens.
 */
class V240Test {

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
    fun hashTermsAndRawMatchOldFormulas() {
        val rnd = Random(240)
        var checked = 0
        // Strong (v14) and legacy (v5) multipliers.
        for ((version, xm, zm, ym) in listOf(
            listOf(14L, -7046029254386353131L,
                -4658895280553007687L,
                -7723592293110705685L),
            listOf(5L, 374761393L, 668265263L,
                2246822519L)
        )) {
            val w = World(
                424242L, version.toInt(), true, 0.3f
            )
            for (i in 0 until 20000) {
                val x = rnd.nextInt(-1000000, 1000000)
                val z = rnd.nextInt(-1000000, 1000000)
                val y = rnd.nextInt(0, 512)
                assertEquals(x.toLong() * xm, w.hash2XTerm(x))
                assertEquals(z.toLong() * zm, w.hash2ZTerm(z))
                // Raw-to-float is the exact quotient.
                val raw = rnd.nextInt(0, 0x1000000)
                assertEquals(
                    (raw.toFloat() / 0xFFFFFFL.toFloat())
                        .toRawBits(),
                    w.hashRawToFloat(raw).toRawBits()
                )
                // hash3 raw from an arbitrary base,
                // old formula recomputed here.
                val base = rnd.nextLong()
                val want3 = if (version >= 10) {
                    var h = base xor (y.toLong() * ym)
                    h = (h xor (h ushr 29)) *
                        -4265267296055464877L
                    h = h xor (h ushr 32)
                    (h and 0xFFFFFFL).toInt()
                } else {
                    var h = base + y.toLong() * ym
                    h = (h xor (h shr 13)) * 1274126177L
                    h = h xor (h shr 16)
                    (h and 0xFFFFFFL).toInt()
                }
                assertEquals(want3, w.hash3RawFromBase(base, y))
                checked++
            }
        }
        // Legacy column base and hash2 raw, fully
        // independent old formulas.
        val legacy = World(424242L, 5, false, 0.3f)
        for (i in 0 until 20000) {
            val x = rnd.nextInt(-100000, 100000)
            val z = rnd.nextInt(-100000, 100000)
            assertEquals(
                424242L * 31L + x.toLong() * 374761393L +
                    z.toLong() * 668265263L,
                legacy.hash3ColumnBase(x, z)
            )
            var h = 424242L + legacy.hash2XTerm(x) +
                legacy.hash2ZTerm(z)
            h = (h xor (h shr 13)) * 1274126177L
            h = h xor (h shr 16)
            val raw = (h and 0xFFFFFFL).toInt()
            assertEquals(
                raw,
                legacy.hash2RawFromTerms(
                    legacy.hash2XTerm(x),
                    legacy.hash2ZTerm(z)
                )
            )
            assertEquals(
                legacy.hashRawToFloat(raw).toRawBits(),
                legacy.hash2FromTerms(
                    legacy.hash2XTerm(x),
                    legacy.hash2ZTerm(z)
                ).toRawBits()
            )
            checked++
        }
        println("v240 hash checked=$checked")
        assertTrue(checked > 50000)
    }

    @Test
    fun smoothstepAndSpawnDistMatchOldFormulas() {
        val w = World(20261215L, 14, true, 0.3f, 0, 128)
        val rnd = Random(241)
        var checked = 0
        val edges = listOf(
            60f to 280f, 0.55f to 0.75f, 0f to 1f,
            0.75f to 0.97f, 1f to 1f, 2f to 1f
        )
        for ((e0, e1) in edges) {
            val vs = FloatArray(20002)
            for (i in 0 until 20000) {
                vs[i] = (rnd.nextFloat() - 0.25f) * 400f
            }
            vs[20000] = Float.NaN
            vs[20001] = e0
            for (v in vs) {
                val t = ((v - e0) / (e1 - e0))
                    .coerceIn(0f, 1f)
                val want = t * t * (3f - 2f * t)
                val got = w.smoothstep(e0, e1, v)
                if (want.isNaN()) {
                    assertTrue(got.isNaN())
                } else {
                    assertEquals(
                        want.toRawBits(), got.toRawBits()
                    )
                }
                checked++
            }
        }
        // Legacy spawn centre is the origin.
        val legacy = World(7L, 5, false, 0.3f)
        for (i in 0 until 20000) {
            val x = rnd.nextInt(-2000, 2000)
            val z = rnd.nextInt(-2000, 2000)
            val dx = x.toFloat()
            val dz = z.toFloat()
            val d2 = dx * dx + dz * dz
            val want = if (d2 >= 78400f) 280f else sqrt(d2)
            assertEquals(
                want.toRawBits(),
                legacy.spawnDist(x, z).toRawBits()
            )
            checked++
        }
        // v14: capped at 280 far away, never above.
        assertEquals(280f, w.spawnDist(100000, 100000), 0f)
        for (i in 0 until 1000) {
            val d = w.spawnDist(
                rnd.nextInt(-8000, 8000),
                rnd.nextInt(-8000, 8000)
            )
            assertTrue(d in 0f..280f)
        }
        println("v240 smooth checked=$checked")
        assertTrue(checked > 100000)
    }

    @Test
    fun aoFactorMatchesOldFormula() {
        val saved = ChunkMesher.aoStrength
        try {
            var checked = 0
            for (strength in floatArrayOf(
                0f, -1f, 0.55f, 0.8f, 1f
            )) {
                ChunkMesher.aoStrength = strength
                for (s1 in booleanArrayOf(false, true)) {
                    for (s2 in booleanArrayOf(false, true)) {
                        for (c in booleanArrayOf(false, true)) {
                            val want = if (strength <= 0f) {
                                1f
                            } else {
                                val level = if (s1 && s2) {
                                    0
                                } else {
                                    3 - ((if (s1) 1 else 0) +
                                        (if (s2) 1 else 0) +
                                        (if (c) 1 else 0))
                                }
                                1f - strength * 0.16f *
                                    (3 - level)
                            }
                            assertEquals(
                                want.toRawBits(),
                                ChunkMesher.aoFactor(s1, s2, c)
                                    .toRawBits()
                            )
                            checked++
                        }
                    }
                }
            }
            println("v240 ao checked=$checked")
            assertEquals(40, checked)
        } finally {
            ChunkMesher.aoStrength = saved
        }
    }

    @Test
    fun noiseCallsCountInlinedFetch() {
        val w = World(20261215L, 14, true, 0.3f, 0, 128)
        val before = w.noiseCacheStats()
        val aboveBefore = w.valueNoiseAboveStats()
        // One generated chunk: the counting model
        // of the round (one inlined cache fetch
        // per noise call).
        w.generateChunkData(0, 0)
        val after = w.noiseCacheStats()
        val aboveAfter = w.valueNoiseAboveStats()
        val calls = (after[0] - before[0]) +
            (after[1] - before[1]) +
            (aboveAfter[1] - aboveBefore[1])
        val misses = after[1] - before[1]
        println(
            "v240 chunk noise calls=$calls " +
                "misses=$misses"
        )
        assertTrue(calls > 20000)
        assertTrue(misses > 0)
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
        assertTrue(
            world.contains("private inline fun noiseCacheFor")
        )
        assertTrue(
            world.contains("internal inline fun hash2XTerm")
        )
        assertTrue(
            world.contains("internal inline fun hash2ZTerm")
        )
        assertTrue(
            world.contains("internal inline fun hash2FromTerms")
        )
        assertTrue(
            world.contains("internal inline fun hashRawToFloat")
        )
        assertTrue(
            world.contains(
                "internal inline fun hash3ColumnBase"
            )
        )
        assertTrue(
            world.contains(
                "internal inline fun hash3RawFromBase"
            )
        )
        assertTrue(
            world.contains("internal inline fun smoothstep")
        )
        assertTrue(
            world.contains("internal inline fun spawnDist")
        )
        val mesher = source("ChunkMesher.kt")
        assertTrue(mesher.contains("inline fun aoFactor("))
        assertTrue(
            mesher.contains("private inline fun faceShade(")
        )
        assertTrue(
            mesher.contains("private inline fun faceGlow(")
        )
    }
}
