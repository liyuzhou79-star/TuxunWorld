package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Test

/** v1.1.0 minimal HUD sizing and idle fade. */
class V11Test {
    @Test
    fun buttonScaleClampsAndScales() {
        assertEquals(68f, HudLayout.buttonSize(68f, 1f), 0.001f)
        assertEquals(47.6f, HudLayout.buttonSize(68f, 0.7f), 0.01f)
        assertEquals(88.4f, HudLayout.buttonSize(68f, 1.3f), 0.01f)
        assertEquals(0.7f, HudLayout.clampButtonScale(0.1f), 0.001f)
        assertEquals(1.3f, HudLayout.clampButtonScale(9f), 0.001f)
    }

    @Test
    fun hotbarIdleFadeCurve() {
        assertEquals(1f, HudLayout.idleAlpha(0f), 0.001f)
        assertEquals(1f, HudLayout.idleAlpha(4f), 0.001f)
        assertEquals(0.725f, HudLayout.idleAlpha(4.5f), 0.001f)
        assertEquals(HudLayout.IDLE_ALPHA, HudLayout.idleAlpha(5f), 0.001f)
        assertEquals(HudLayout.IDLE_ALPHA, HudLayout.idleAlpha(60f), 0.001f)
    }
}
