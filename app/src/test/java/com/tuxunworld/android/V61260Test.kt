package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.126.0 bag polish + click-take/place. */
class V61260Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun clickTakePlaceSwapReturn() {
        val sel = BagSelection()
        sel.open(-1)
        var hot = listOf(10, 0, 30, 0, 0, 0, 0, 0, 0, 0)
        // Storage pick -> hotbar empty place.
        assertNull(sel.clickStorage(20, hot))
        assertEquals(20, sel.selected)
        hot = sel.clickHotbarCell(1, hot)!!
        assertEquals(listOf(10, 20, 30), hot.take(3))
        assertEquals(-1, sel.selected)
        // Storage pick -> replace occupied slot.
        sel.clickStorage(40, hot)
        hot = sel.clickHotbarCell(0, hot)!!
        assertEquals(40, hot[0])
        // Hotbar pick -> swap with another slot.
        assertNull(sel.clickHotbarCell(0, hot))
        assertEquals(40, sel.selected)
        hot = sel.clickHotbarCell(2, hot)!!
        assertEquals(30, hot[0]); assertEquals(40, hot[2])
        // Hotbar pick -> place back into storage.
        sel.clickHotbarCell(2, hot)
        hot = sel.clickStorage(0, hot)!!
        assertEquals(0, hot[2])
        // Same storage item cancels.
        sel.clickStorage(20, hot)
        sel.clickStorage(20, hot)
        assertEquals(-1, sel.selected)
    }

    @Test
    fun pickupStackingOrder() {
        val hot = listOf(10, 0, 30)
        // Same item with room stacks there.
        assertEquals(0, BagSlots.pickupSlot(
            hot, 10, 20, listOf(20, 0, 5)))
        // Same item full -> first empty slot.
        assertEquals(1, BagSlots.pickupSlot(
            hot, 10, 64, listOf(64, 0, 5)))
        // No room anywhere -> storage (-1).
        assertEquals(-1, BagSlots.pickupSlot(
            listOf(10, 20, 30), 10, 64,
            listOf(64, 64, 64)))
        // 27 storage cells exactly.
        assertEquals(27, BagSlots.padToGrid(
            (1..40).toList()).take(27).size)
    }

    @Test
    fun polishWiring() {
        assertEquals("生存", ModeSwitch.label(false, false))
        assertEquals("创造", ModeSwitch.label(true, true))
        val ma = repoFile(
            "app/src/main/java/com/tuxunworld/" +
                "android/MainActivity.kt").readText()
        assertTrue(ma.contains("val edge = dp(2)"))
        assertTrue(ma.contains("padToGrid(owned).take(27)"))
        assertTrue(ma.contains("val hotWDp = cellDp"))
        assertTrue(ma.contains("clickHotbarCell"))
        assertFalse(ma.contains("dp(170), dp(44)"))
        val cpp = repoFile(
            "app/src/main/cpp/tuxunui.cpp").readText()
        assertTrue(cpp.contains("float e = dp(2);"))
        assertTrue(cpp.contains("size, size};"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 280"))
        assertTrue(gradle.contains("versionName = \"6.129.0\""))
    }
}
