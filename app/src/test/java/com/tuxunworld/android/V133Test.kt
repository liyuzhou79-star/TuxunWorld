package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.33.0 performance round: fog precipitation fix, static trig
 * tables, generator sampling margin. Chunk hashes below were
 * recorded from the v1.32.0 code before the margin change, so
 * they prove terrain is bit-identical for old and new saves.
 */
class V133Test {

    @Test
    fun fogAndClearDrawNoPrecipitation() {
        assertFalse(
            WeatherSystem.drawsPrecipitation(
                WeatherSystem.Kind.FOG
            )
        )
        assertFalse(
            WeatherSystem.drawsPrecipitation(
                WeatherSystem.Kind.CLEAR
            )
        )
        assertTrue(
            WeatherSystem.drawsPrecipitation(
                WeatherSystem.Kind.RAIN
            )
        )
        assertTrue(
            WeatherSystem.drawsPrecipitation(
                WeatherSystem.Kind.SNOW
            )
        )
        assertTrue(
            WeatherSystem.drawsPrecipitation(
                WeatherSystem.Kind.THUNDER
            )
        )
    }

    @Test
    fun trigTablesMatchDirectComputation() {
        for (seg in 0..28) {
            val t = seg.toFloat() / 28f
            val a = (0.08f + t * 0.84f) * Math.PI.toFloat()
            assertEquals(
                kotlin.math.cos(a), Perf.RAINBOW_COS[seg], 0f
            )
            assertEquals(
                kotlin.math.sin(a), Perf.RAINBOW_SIN[seg], 0f
            )
        }
        for (seg in 0..40) {
            val a = seg * Math.PI.toFloat() * 2f / 40f
            assertEquals(
                kotlin.math.cos(a), Perf.HORIZON_COS[seg], 0f
            )
            assertEquals(
                kotlin.math.sin(a), Perf.HORIZON_SIN[seg], 0f
            )
        }
    }

    @Test
    fun samplingGridIsSmaller() {
        assertEquals(4, World.GEN_MARGIN)
        val cells = (World.CHUNK + World.GEN_MARGIN * 2) *
            (World.CHUNK + World.GEN_MARGIN * 2)
        assertEquals(576, cells)
        assertTrue(cells < 28 * 28)
    }

    private fun chunkHash(w: World, cx: Int, cz: Int): Long {
        val d = w.generateChunkData(cx, cz)
        var h = 1469598103934665603L
        for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
            for (lz in 0 until World.CHUNK) {
                for (lx in 0 until World.CHUNK) {
                    val b = d[(y * World.CHUNK + lz) *
                        World.CHUNK + lx].toLong() and 0xFF
                    h = (h xor b) * 1099511628211L
                }
            }
        }
        return h
    }

    @Test
    fun chunkTerrainBitIdenticalToV132() {
        // (seed, generator, exaggerated, cx, cz, v1.32.0 hash)
        val gold = listOf(
            Gold(12345L, 10, true, 0, 0, -4260105755584580075L),
            Gold(12345L, 10, true, 3, -2, 1618150181438637459L),
            Gold(12345L, 10, true, -5, 4, -5716837681636954594L),
            Gold(12345L, 10, true, 12, 9, 1159197820094992395L),
            Gold(999L, 10, true, 0, 0, -7799533577435493253L),
            Gold(999L, 10, true, 3, -2, -52694689100715530L),
            Gold(999L, 10, true, -5, 4, -533491857778700753L),
            Gold(999L, 10, true, 12, 9, -6828419324046044977L),
            Gold(777L, 9, true, 0, 0, -6783223925238550732L),
            Gold(777L, 9, true, 3, -2, -3561106107949619692L),
            Gold(777L, 9, true, -5, 4, -365864003633944295L),
            Gold(777L, 9, true, 12, 9, 7175852428675163821L),
            Gold(42L, 7, false, 0, 0, 1497240471024225427L),
            Gold(42L, 7, false, 3, -2, 8106785412479377513L),
            Gold(42L, 7, false, -5, 4, 8019146742719928186L),
            Gold(42L, 7, false, 12, 9, -8360387587218797046L),
            Gold(42L, 4, false, 0, 0, 1497240471024225427L),
            Gold(42L, 4, false, -5, 4, -7346010730458898776L),
            Gold(42L, 1, false, 0, 0, 2091421538862123017L),
            Gold(42L, 1, false, 3, -2, -6334900918642598270L),
            Gold(42L, 1, false, -5, 4, -312624203000147670L),
            Gold(42L, 1, false, 12, 9, 4783473577431765102L)
        )
        for (g in gold) {
            val w = World(g.seed, g.ver, g.ex, 0.3f)
            assertEquals(
                "seed=${g.seed} ver=${g.ver} chunk=${g.cx},${g.cz}",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }

    private class Gold(
        val seed: Long, val ver: Int, val ex: Boolean,
        val cx: Int, val cz: Int, val hash: Long
    )
}
