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

class V11LayoutTest {
    @org.junit.Test
    fun holdSlideLookWhileDigging() {
        val slide = HoldSlideLook()
        // Not holding: no look delta.
        org.junit.Assert.assertNull(slide.move(10f, 0f))
        slide.begin(4) // dig held
        val delta = slide.move(24f, -6f)
        org.junit.Assert.assertNotNull(delta)
        assertEquals(24f, delta!![0], 0.001f)
        assertEquals(-6f, delta[1], 0.001f)
        // Still held after sliding (digging not interrupted).
        assertEquals(4, slide.heldRole)
        slide.end() // released: stops
        org.junit.Assert.assertNull(slide.move(10f, 0f))
        // Jump/place/down also slide; joystick/bag do not.
        for (role in listOf(3, 5, 6)) {
            slide.begin(role)
            org.junit.Assert.assertNotNull(slide.move(1f, 1f))
            slide.end()
        }
        slide.begin(2)
        org.junit.Assert.assertNull(slide.move(1f, 1f))
    }

    @org.junit.Test
    fun layoutEncodeDecodeAndClamp() {
        val layout = HudLayout.defaultLayout()
        layout[0] = -40f
        layout[1] = 25f
        val loaded = HudLayout.decodeLayout(HudLayout.encodeLayout(layout))
        assertEquals(-40f, loaded[0], 0.001f)
        assertEquals(25f, loaded[1], 0.001f)
        // Old settings without layout: defaults.
        val fresh = HudLayout.decodeLayout(null)
        org.junit.Assert.assertTrue(fresh.all { it == 0f })
        // Dragging far off-screen clamps inside the safe area.
        val rect = HudLayout.defaultRect(0, 800f, 400f, 1f, 1f)
        val clamped = HudLayout.clampOffset(rect, 10000f, -10000f, 800f, 400f)
        org.junit.Assert.assertTrue(rect[0] + clamped[0] + rect[2] <= 796f)
        org.junit.Assert.assertTrue(rect[1] + clamped[1] >= 4f)
        val clamped2 = HudLayout.clampOffset(rect, -10000f, 10000f, 800f, 400f)
        org.junit.Assert.assertTrue(rect[0] + clamped2[0] >= 4f)
        org.junit.Assert.assertTrue(rect[1] + clamped2[1] + rect[3] <= 396f)
    }

    @org.junit.Test
    fun defaultRectsInsideScreen() {
        for (i in 0 until HudLayout.LAYOUT_COUNT) {
            val r = HudLayout.defaultRect(i, 800f, 400f, 1f, 1f)
            org.junit.Assert.assertTrue("item $i x", r[0] >= 0f && r[0] + r[2] <= 800f)
            org.junit.Assert.assertTrue("item $i y", r[1] >= 0f && r[1] + r[3] <= 400f)
        }
    }
}
