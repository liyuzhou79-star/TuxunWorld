package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelLogicTest {
    @Test
    fun smallListsNeedNoWindow() {
        assertEquals(0, PanelLogic.windowStart(10, 5))
        assertFalse(PanelLogic.needsRefill(10, 0, 5, 6))
    }

    @Test
    fun windowFollowsScrollWithMargin() {
        val total = 10000
        assertEquals(0, PanelLogic.windowStart(total, 0))
        val start = PanelLogic.windowStart(total, 500)
        assertTrue(start in 480..500)
        assertEquals(
            total - PanelLogic.WINDOW_ROWS,
            PanelLogic.windowStart(total, total - 1)
        )
    }

    @Test
    fun refillNearWindowEdgesOnly() {
        val total = 10000
        val start = PanelLogic.windowStart(total, 500)
        assertFalse(PanelLogic.needsRefill(total, start, 500, 6))
        assertTrue(
            PanelLogic.needsRefill(
                total, start, start + PanelLogic.WINDOW_ROWS - 4, 6
            )
        )
        assertTrue(PanelLogic.needsRefill(total, start, start + 2, 6))
    }

    @Test
    fun sliderConversionsRoundTrip() {
        val fraction = PanelLogic.valueToSlider(4f, 3f, 6f)
        assertEquals(4f, PanelLogic.sliderToValue(fraction, 3f, 6f), 0.001f)
        assertEquals(0f, PanelLogic.valueToSlider(3f, 3f, 6f), 0.001f)
        assertEquals(1f, PanelLogic.valueToSlider(9f, 3f, 6f), 0.001f)
        assertEquals(
            1.0f,
            PanelLogic.snapStepped(1.04f, 0.4f, 2.2f, 18),
            0.001f
        )
    }

    @Test
    fun scrollClamps() {
        assertEquals(0f, PanelLogic.clampScroll(-5f, 100f, 50f), 0.001f)
        assertEquals(50f, PanelLogic.clampScroll(80f, 100f, 50f), 0.001f)
        assertEquals(0f, PanelLogic.clampScroll(10f, 40f, 50f), 0.001f)
    }
}
