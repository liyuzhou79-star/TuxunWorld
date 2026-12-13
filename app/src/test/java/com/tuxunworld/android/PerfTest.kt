package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerfTest {
    @Test
    fun fpsCapCyclesThroughChoices() {
        assertEquals(90, Perf.nextFpsCap(60))
        assertEquals(120, Perf.nextFpsCap(90))
        assertEquals(144, Perf.nextFpsCap(120))
        assertEquals(0, Perf.nextFpsCap(144))
        assertEquals(60, Perf.nextFpsCap(0))
        assertEquals("不限", Perf.fpsCapLabel(0))
        assertEquals("144", Perf.fpsCapLabel(144))
    }

    @Test
    fun renderScaleCyclesAndSizes() {
        assertEquals(1, Perf.nextRenderScaleIndex(0))
        assertEquals(0, Perf.nextRenderScaleIndex(2))
        val size = Perf.scaledSize(2400, 1080, 0.85f)
        assertEquals(2040, size[0])
        assertEquals(918, size[1])
        val tiny = Perf.scaledSize(10, 10, 0.5f)
        assertTrue(tiny[0] >= 1 && tiny[1] >= 1)
    }

    @Test
    fun picksHighestRefreshAtSameSize() {
        val modes = listOf(
            intArrayOf(1, 2400, 1080),
            intArrayOf(2, 2400, 1080),
            intArrayOf(3, 2400, 1080),
            intArrayOf(4, 1600, 720)
        )
        val rates = listOf(60f, 90f, 144f, 240f)
        // Same physical size wins over a faster smaller mode.
        assertEquals(3, Perf.pickHighRefreshMode(modes, rates, 2400, 1080))
        assertEquals(144f, Perf.maxRefreshRate(listOf(60f, 144f)), 0.01f)
        assertEquals(60f, Perf.maxRefreshRate(emptyList()), 0.01f)
        assertEquals(-1, Perf.pickHighRefreshMode(emptyList(), emptyList(), 1, 1))
    }

    @Test
    fun pacingSleepsOnlyWhenAheadOfCap() {
        assertEquals(0L, Perf.paceSleepMs(0, 1f)) // unlimited
        assertEquals(0L, Perf.paceSleepMs(144, 20f)) // slow frame
        val sleep = Perf.paceSleepMs(60, 4f)
        assertTrue(sleep in 10..13)
        assertEquals(0L, Perf.paceSleepMs(144, 6.5f))
    }

    @Test
    fun chunkCullingKeepsFrontAndNearChunks() {
        // Camera at origin looking down -Z.
        assertTrue(
            Perf.chunkVisible(0f, 24f, 0f, 0f, 0f, -1f, 8f, 24f, -40f, 26f)
        )
        // Far behind: culled.
        assertFalse(
            Perf.chunkVisible(0f, 24f, 0f, 0f, 0f, -1f, 8f, 24f, 80f, 26f)
        )
        // Near chunk behind but inside radius: kept.
        assertTrue(
            Perf.chunkVisible(0f, 24f, 0f, 0f, 0f, -1f, 0f, 24f, 10f, 26f)
        )
    }
}
