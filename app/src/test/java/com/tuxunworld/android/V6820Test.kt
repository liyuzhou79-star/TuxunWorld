package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.82.0 eleven-cell hotbar with backpack key. */
class V6820Test {
    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path), File("../$path"), File("repo/$path"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" + path
            )
        )
        return candidates.first { it.exists() }
    }

    @Test
    fun elevenCellsTenUsable() {
        assertEquals(10, Blocks.HOTBAR.size)
        assertEquals(11, Blocks.HOTBAR_DISPLAY_SLOTS)
        assertEquals(10, Blocks.BACKPACK_SLOT)
        assertEquals(10, BagLayout.HOTBAR_SLOTS)
    }

    @Test
    fun oldSaveMigrationKeepsHotbar() {
        val fallback = Blocks.HOTBAR.map { it.toInt() }
        val old12 = "1,2,3,4,5,6,7,8,9,10,11,12"
        assertEquals(
            listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10),
            Inventory.decodeHotbar(old12, fallback)
        )
        assertEquals(
            listOf(5, 0, 7) + List(7) { 0 },
            Inventory.decodeHotbar("5,0,7", fallback)
        )
        assertEquals(
            listOf(5, 0, 7) + List(7) { 0 },
            Inventory.decodeHotbar("5,-2,7", fallback)
        )
    }

    @Test
    fun backpackKeyWiredBothPaths() {
        val cpp = repoFile("app/src/main/cpp/tuxunui.cpp").readText()
        assertTrue(cpp.contains("item == -2"))
        assertTrue(cpp.contains("gHotbarCount == 11"))
        val hud = repoFile(
            "app/src/main/java/com/tuxunworld/android/HudView.kt"
        ).readText()
        assertTrue(hud.contains("state.hotbar + listOf(-2)"))
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/MainActivity.kt"
        ).readText()
        assertTrue(main.contains("index >= state.hotbar.size"))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 302"))
        assertTrue(gradle.contains("versionName = \"6.151.0\""))
    }
}
