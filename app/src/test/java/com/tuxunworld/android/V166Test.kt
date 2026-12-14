package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.floor

/**
 * v1.66.0 performance round: valueNoise shares the four
 * lattice-corner coordinate terms (four Long multiplies
 * instead of eight), the underground ore loop compares
 * the raw integer hash against exact integer cutoffs
 * instead of dividing per row, frustum band tests reuse
 * the per-mesh x/z plane terms, and precipitation /
 * wind-leaf corner offsets are frame constants. All
 * exact equivalents; chunk goldens prove terrain froze.
 */
class V166Test {

    // Reference form of the pre-v1.66.0 hash2/valueNoise,
    // copied from the old formulas (seed mixing, domain
    // offset and interpolation included) so the shared-
    // term form is checked against an independent copy.
    private fun strongMix(v: Long): Long {
        var h = v + -7046029254386353131L
        h = (h xor (h ushr 30)) * -4658895280553007687L
        h = (h xor (h ushr 27)) * -7723592293110705685L
        return h xor (h ushr 31)
    }

    private fun refHash2(seed: Long, ver: Int, x: Int, z: Int): Float {
        if (ver >= 10) {
            var h = strongMix(seed) xor
                (x.toLong() * -7046029254386353131L) xor
                (z.toLong() * -4658895280553007687L)
            h = (h xor (h ushr 29)) * -7723592293110705685L
            h = h xor (h ushr 32)
            return (h and 0xFFFFFFL).toFloat() / 0xFFFFFFL.toFloat()
        }
        var h = seed + x.toLong() * 374761393L +
            z.toLong() * 668265263L
        h = (h xor (h shr 13)) * 1274126177L
        h = h xor (h shr 16)
        return (h and 0xFFFFFFL).toFloat() / 0xFFFFFFL.toFloat()
    }

    private fun refValueNoise(
        seed: Long, ver: Int, xIn: Float, zIn: Float
    ): Float {
        val offX = if (ver >= 10) {
            ((strongMix(seed xor 0x4E4F49534558L) ushr 20) %
                20000L).toFloat() - 10000f
        } else {
            0f
        }
        val offZ = if (ver >= 10) {
            ((strongMix(seed xor 0x4E4F4953455AL) ushr 20) %
                20000L).toFloat() - 10000f
        } else {
            0f
        }
        val x = xIn + offX
        val z = zIn + offZ
        val xi = floor(x).toInt()
        val zi = floor(z).toInt()
        fun smooth(t: Float): Float = t * t * (3f - 2f * t)
        val xf = smooth(x - xi)
        val zf = smooth(z - zi)
        val a = refHash2(seed, ver, xi, zi)
        val b = refHash2(seed, ver, xi + 1, zi)
        val c = refHash2(seed, ver, xi, zi + 1)
        val d = refHash2(seed, ver, xi + 1, zi + 1)
        return a + (b - a) * xf + (c - a) * zf +
            (a - b - c + d) * xf * zf
    }

    @Test
    fun valueNoiseSharedTermsBitIdentical() {
        val coords = listOf(
            0f to 0f, 1.5f to -2.25f, -37.75f to 91.125f,
            1234.5f to -987.25f, -10000f to 10000f,
            0.001f to -0.001f, 555.5f to 444.5f
        )
        for (ver in intArrayOf(1, 4, 9, 10, 11)) {
            for (seed in longArrayOf(42L, 12345L, -777L)) {
                val w = World(seed, ver, false, 0.3f)
                for ((x, z) in coords) {
                    assertEquals(
                        "v$ver seed=$seed ($x,$z)",
                        refValueNoise(seed, ver, x, z).toBits(),
                        w.valueNoise(x, z).toBits()
                    )
                }
                // Corner terms recombine to the old hash.
                for ((x, z) in coords) {
                    val xi = floor(x).toInt()
                    val zi = floor(z).toInt()
                    assertEquals(
                        "terms v$ver seed=$seed ($xi,$zi)",
                        refHash2(seed, ver, xi, zi).toBits(),
                        w.hash2FromTerms(
                            w.hash2XTerm(xi), w.hash2ZTerm(zi)
                        ).toBits()
                    )
                }
            }
        }
    }

    @Test
    fun oreCutoffsMatchFloatThresholdsExactly() {
        val thresholds = floatArrayOf(0.006f, 0.011f, 0.020f, 0.036f)
        assertEquals(thresholds.size, World.ORE_CUTOFFS.size)
        for (i in thresholds.indices) {
            val cutoff = World.ORE_CUTOFFS[i]
            val t = thresholds[i]
            // Boundary neighbours decide the cutoff.
            assertEquals(
                "cutoff $i inside",
                true, cutoff.toFloat() / 0xFFFFFFL.toFloat() < t
            )
            assertEquals(
                "cutoff $i outside",
                true, (cutoff + 1).toFloat() / 0xFFFFFFL.toFloat() >= t
            )
            // And the integer compare agrees with the
            // float compare across the whole raw range
            // (dense near the boundary, strided elsewhere;
            // float division is monotone in raw, so the
            // boundary check plus agreement samples pin it).
            var raw = 0
            while (raw <= 0xFFFFFF) {
                assertEquals(
                    "raw $raw threshold $i",
                    raw.toFloat() / 0xFFFFFFL.toFloat() < t,
                    raw <= cutoff
                )
                raw += 9973
            }
            for (raw2 in cutoff - 3..cutoff + 3) {
                assertEquals(
                    "near raw $raw2 threshold $i",
                    raw2.toFloat() / 0xFFFFFFL.toFloat() < t,
                    raw2 <= cutoff
                )
            }
        }
        // Raw hash and float hash are the same value.
        for (ver in intArrayOf(1, 9, 10, 11)) {
            val w = World(12345L, ver, true, 0.3f)
            for (x in intArrayOf(-40, 0, 17, 300)) {
                val base = w.hash3ColumnBase(x, x * 3 - 7)
                for (y in intArrayOf(2, 8, 15, 29, 120, 400)) {
                    val raw = w.hash3RawFromBase(base, y)
                    assertEquals(
                        "raw range v$ver",
                        true, raw in 0..0xFFFFFF
                    )
                    assertEquals(
                        "raw/float v$ver x=$x y=$y",
                        w.hash3FromBase(base, y).toBits(),
                        (raw.toFloat() / 0xFFFFFFL.toFloat()).toBits()
                    )
                }
            }
        }
    }

    @Test
    fun frustumColumnTermsMatchAabbVisible() {
        // Deterministic pseudo-random planes and boxes,
        // including zero and axis-aligned normals.
        var state = 0x2545F4914F6CDD1DL
        fun next(): Float {
            state = state * 6364136223846793005L +
                1442695040888963407L
            return ((state ushr 40) and 0xFFFFFFL).toFloat() /
                0xFFFFFFL.toFloat()
        }
        val terms = FloatArray(12)
        repeat(4000) { iter ->
            val planes = FloatArray(24) { idx ->
                when {
                    iter % 7 == 0 && idx % 4 == 0 -> 0f
                    iter % 11 == 0 && idx % 4 == 1 -> 0f
                    idx % 4 == 3 -> (next() - 0.5f) * 400f
                    else -> next() * 2f - 1f
                }
            }
            val minX = (next() - 0.5f) * 600f
            val minZ = (next() - 0.5f) * 600f
            Perf.frustumColumnTerms(
                planes, minX, minZ,
                minX + World.CHUNK, minZ + World.CHUNK, terms
            )
            for (band in 0 until 5) {
                val minY = band * 32f - 16f
                val maxY = minY + 32f
                assertEquals(
                    "iter $iter band $band",
                    Perf.aabbVisible(
                        planes, minX, minY, minZ,
                        minX + World.CHUNK, maxY,
                        minZ + World.CHUNK
                    ),
                    Perf.aabbColumnVisible(
                        planes, terms, minY, maxY
                    )
                )
            }
            // Whole-mesh slice too.
            assertEquals(
                "iter $iter whole",
                Perf.aabbVisible(
                    planes, minX, 0f, minZ,
                    minX + World.CHUNK, 425f,
                    minZ + World.CHUNK
                ),
                Perf.aabbColumnVisible(planes, terms, 0f, 425f)
            )
        }
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        fun chunkHash(w: World, cx: Int, cz: Int): Long {
            val d = w.generateChunkData(cx, cz)
            var h = 1469598103934665603L
            for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val b = d[(y * World.CHUNK + lz) *
                            World.CHUNK + lx].toLong()
                        h = (h xor b) * 1099511628211L
                    }
                }
            }
            return h
        }
        data class Gold(
            val seed: Long, val ver: Int, val ex: Boolean,
            val cx: Int, val cz: Int, val hash: Long
        )
        val gold = listOf(
            Gold(12345L, 10, true, 0, 0, -4260105755584580075L),
            Gold(12345L, 10, true, 3, -2, 1618150181438637459L),
            Gold(999L, 10, true, 12, 9, -6828419324046044977L),
            Gold(777L, 9, true, 0, 0, -6783223925238550732L),
            Gold(42L, 7, false, 0, 0, 1497240471024225427L),
            Gold(42L, 4, false, -5, 4, -7346010730458898776L),
            Gold(42L, 1, false, 0, 0, 2091421538862123017L)
        )
        for (g in gold) {
            val w = World(g.seed, g.ver, g.ex, 0.3f)
            assertEquals(
                "golden seed=${g.seed} v${g.ver} (${g.cx},${g.cz})",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }
}
