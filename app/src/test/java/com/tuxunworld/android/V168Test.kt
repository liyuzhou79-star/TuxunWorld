package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.68.0 performance round: smoothstep saturated
 * early-out, valueNoiseAbove shared corner terms,
 * native mesher bulk direct writes (host golden guards
 * that side), and the animal hop table. All exact
 * equivalents; chunk goldens prove terrain froze.
 */
class V168Test {

    // Pre-v1.68.0 smoothstep, copied from the old formula.
    private fun oldSmoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    @Test
    fun smoothstepEarlyOutBitIdentical() {
        val w = World(42L, 11, false, 0.3f)
        val edges = listOf(
            60f to 280f, 36f to 86f, 0.55f to 0.75f,
            0.75f to 0.97f, 0.885f to 0.985f, 0.90f to 1f,
            0.26f to 0.44f, 24f to 180f, 0.30f to 0.80f,
            -5f to 5f, 0f to 1f, 1.12f to 3.2f,
            // Degenerate / reversed edges take the old path.
            1f to 1f, 2f to 1f, 0f to -1f
        )
        for ((e0, e1) in edges) {
            var i = -40
            while (i <= 40) {
                val v = e0 + (e1 - e0) * (i / 20f)
                assertEquals(
                    "edges $e0..$e1 v=$v",
                    oldSmoothstep(e0, e1, v).toBits(),
                    w.smoothstep(e0, e1, v).toBits()
                )
                i++
            }
            // Exact boundaries and far saturation.
            for (v in floatArrayOf(
                e0, e1, e0 - 1f, e1 + 1f, -1e9f, 1e9f,
                Float.NEGATIVE_INFINITY,
                Float.POSITIVE_INFINITY
            )) {
                assertEquals(
                    "edges $e0..$e1 v=$v",
                    oldSmoothstep(e0, e1, v).toBits(),
                    w.smoothstep(e0, e1, v).toBits()
                )
            }
        }
        // NaN falls through to the old formula.
        assertTrue(w.smoothstep(0f, 1f, Float.NaN).isNaN())
        assertEquals(
            oldSmoothstep(0f, 1f, Float.NaN).toBits(),
            w.smoothstep(0f, 1f, Float.NaN).toBits()
        )
        assertEquals(
            oldSmoothstep(Float.NaN, 1f, 0.5f).toBits(),
            w.smoothstep(Float.NaN, 1f, 0.5f).toBits()
        )
    }

    @Test
    fun valueNoiseAboveSharedTermsMatchesValueNoise() {
        val thresholds = floatArrayOf(0.5f, 0.82f, 0.9f, 0.98f)
        for (ver in intArrayOf(1, 4, 9, 10, 11)) {
            for (seed in longArrayOf(42L, 12345L, -777L)) {
                val w = World(seed, ver, false, 0.3f)
                var ix = -30
                while (ix <= 30) {
                    var iz = -30
                    while (iz <= 30) {
                        val x = ix * 3.7f + 0.31f
                        val z = iz * 2.9f - 0.17f
                        val value = w.valueNoise(x, z)
                        for (t in thresholds) {
                            assertEquals(
                                "v$ver seed=$seed ($x,$z) t=$t",
                                value > t,
                                w.valueNoiseAbove(x, z, t)
                            )
                        }
                        // Threshold exactly at the value.
                        assertEquals(
                            "exact v$ver seed=$seed ($x,$z)",
                            false,
                            w.valueNoiseAbove(x, z, value)
                        )
                        iz += 3
                    }
                    ix += 3
                }
            }
        }
    }

    @Test
    fun hopVyTableMatchesOldChainAndWhen() {
        // Pre-v1.68.0 decision, copied from tickAnimals:
        // sixteen-way or-chain plus the launch-speed when
        // (FROG reached the else arm).
        fun oldHopVy(kind: Int): Float {
            val hops = kind == Animals.FROG ||
                kind == Animals.PARROT ||
                kind == Animals.RABBIT ||
                kind == Animals.BIRD ||
                kind == Animals.REED_HERON ||
                kind == Animals.OASIS_JERBOA ||
                kind == Animals.GLACIER_PENGUIN ||
                kind == Animals.DUNE_FENNEC ||
                kind == Animals.PLAINS_GAZELLE ||
                kind == Animals.MAPLE_SQUIRREL ||
                kind == Animals.MANGROVE_MUDSKIPPER ||
                kind == Animals.MEADOW_PIKA ||
                kind == Animals.GLACIER_SEAL ||
                kind == Animals.OASIS_GERBIL ||
                kind == Animals.RAINFOREST_TOUCAN ||
                kind == Animals.CHERRY_PHEASANT || // v1.69.0
                kind == Animals.PLAINS_MEERKAT || // v1.71.0
                kind == Animals.CANYON_SWIFT
            if (!hops) return 0f
            return when (kind) {
                Animals.CANYON_SWIFT -> 7.6f
                Animals.BIRD -> 7.2f
                Animals.REED_HERON -> 6.8f
                Animals.PARROT -> 6.4f
                Animals.OASIS_JERBOA -> 6.0f
                Animals.GLACIER_PENGUIN -> 4.6f
                Animals.DUNE_FENNEC -> 5.0f
                Animals.PLAINS_GAZELLE -> 6.4f
                Animals.MAPLE_SQUIRREL -> 5.6f
                Animals.MANGROVE_MUDSKIPPER -> 4.8f
                Animals.MEADOW_PIKA -> 5.4f
                Animals.GLACIER_SEAL -> 4.2f
                Animals.OASIS_GERBIL -> 5.8f
                Animals.RAINFOREST_TOUCAN -> 6.6f
                Animals.CHERRY_PHEASANT -> 6.2f // v1.69.0
                Animals.PLAINS_MEERKAT -> 5.2f // v1.71.0
                Animals.RABBIT -> 5.8f
                else -> 5.2f
            }
        }
        var hoppers = 0
        for (kind in -2..45) {
            assertEquals(
                "kind $kind",
                oldHopVy(kind).toBits(),
                Animals.hopVy(kind).toBits()
            )
            if (Animals.hopVy(kind) != 0f) hoppers++
        }
        assertEquals(18, hoppers) // +meerkat v1.71.0
        // Cap / culling constants untouched by the table.
        assertEquals(28, Animals.MAX_ANIMALS)
        assertEquals(72f, Animals.DRAW_RADIUS, 0f)
        assertEquals(48f, Animals.FAR_TICK_RADIUS, 0f)
        assertEquals(80f, Animals.DESPAWN_RADIUS, 0f)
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
