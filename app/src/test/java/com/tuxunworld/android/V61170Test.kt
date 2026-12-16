package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.117.0 bag: no figure, Kenney CC0 slots everywhere. */
class V61170Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun survivalCellFillsAndFits() {
        // Landscape phone panel: cell big, one screen.
        val cell = BagLayout.survivalCellDp(899f, 400f)
        assertTrue(cell >= 52f)
        // Height: title + 4 main rows + hotbar + padding.
        assertTrue(48f + 5f * (cell + 6f) + 24f <= 400f + 12f)
        // Width used by armor+craft+storage near full.
        val used = 13.7f * cell + 78f
        assertTrue(used >= 0.88f * (899f - 36f))
        val small = BagLayout.survivalCellDp(784f, 348f)
        assertTrue(small >= 44f)
        assertTrue(48f + 5f * (small + 6f) + 24f <= 348f + 12f)
    }

    @Test
    fun slotsAndNoFigure() {
        assertTrue(repoFile(
            "app/src/main/assets/ui/slot_grey.png").length() > 100)
        assertTrue(repoFile(
            "app/src/main/assets/ui/slot_green.png").length() > 100)
        val ma = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt").readText()
        assertTrue(ma.contains("slotDrawable"))
        assertTrue(ma.contains("0xFF8B8B8B"))
        assertFalse(ma.contains("Player preview"))
        assertFalse(ma.contains("0xB04A6E58"))
        assertFalse(ma.contains("背包里有"))
        assertFalse(ma.contains("Items.describe(detail)"))
        assertFalse(ma.contains("Items.describe(item)"))
        val cpp = repoFile(
            "app/src/main/cpp/tuxunui.cpp").readText()
        assertTrue(cpp.contains("void slot("))
        assertFalse(cpp.contains("ROW_PREVIEW: {\n            // Original pixel character"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 269"))
        assertTrue(gradle.contains("versionName = \"6.118.0\""))
    }
}
