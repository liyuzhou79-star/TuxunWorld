package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.84.0 empty hotbar + one-screen classic bag. */
class V6840Test {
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
    fun emptyIsEmpty() {
        assertEquals(0, BagSlots.displayItem(5, 0, false))
        assertEquals(5, BagSlots.displayItem(5, 3, false))
        assertEquals(5, BagSlots.displayItem(5, 0, true))
        // Count-0 prefill slot is the first free slot.
        val hotbar = listOf(1, 2, 3, 0)
        val counts = listOf(0, 5, 0, 0)
        assertEquals(
            0, BagSlots.pickupSlot(hotbar, 9, 0, counts)
        )
        assertEquals(
            1, BagSlots.pickupSlot(hotbar, 2, 5, counts)
        )
    }

    @Test
    fun oneScreenBagWired() {
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/MainActivity.kt"
        ).readText()
        assertTrue(main.contains("refreshSurvivalBag"))
        assertTrue(main.contains("List(Blocks.HOTBAR.size) { 0 }"))
        assertTrue(main.contains("盔甲系统还没做"))
        val hud = repoFile(
            "app/src/main/java/com/tuxunworld/android/HudView.kt"
        ).readText()
        assertTrue(hud.contains("98f"))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 488"))
        assertTrue(gradle.contains("versionName = \"6.337.0\""))
    }
}
