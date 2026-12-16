package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.81.0 survival bag grid + pickup scan. */
class V6810Test {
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
    fun pickupScanOrder() {
        val hotbar = listOf(5, 0, 7, 0)
        // Same-item stack first.
        assertEquals(0, BagSlots.pickupSlot(hotbar, 5, 10))
        assertEquals(2, BagSlots.pickupSlot(hotbar, 7, 63))
        // Full stack -> first empty hotbar slot.
        assertEquals(1, BagSlots.pickupSlot(hotbar, 7, 64))
        // New item -> first empty hotbar slot.
        assertEquals(1, BagSlots.pickupSlot(hotbar, 9, 0))
        // No empty slot -> storage only.
        assertEquals(
            -1, BagSlots.pickupSlot(listOf(5, 6, 7, 8), 9, 0)
        )
    }

    @Test
    fun countsSplitWithoutDoubleCount() {
        val hotbar = listOf(5, 0, 5, 7)
        assertEquals(64, BagSlots.slotCount(hotbar, 0, 100))
        assertEquals(36, BagSlots.slotCount(hotbar, 2, 100))
        assertEquals(0, BagSlots.storageCount(hotbar, 5, 100))
        assertEquals(22, BagSlots.storageCount(hotbar, 5, 150))
        assertEquals(10, BagSlots.slotCount(hotbar, 3, 10))
        assertEquals(0, BagSlots.storageCount(hotbar, 7, 10))
        assertEquals(3, BagSlots.storageCount(hotbar, 9, 3))
    }

    @Test
    fun gridPadding() {
        assertEquals(27, BagSlots.padToGrid(emptyList()).size)
        assertEquals(27, BagSlots.padToGrid(listOf(1, 2)).size)
        assertEquals(36, BagSlots.padToGrid(List(30) { 1 }).size)
        assertEquals(9, BagLayout.cols(800f))
    }

    @Test
    fun survivalOnlyOwnedWired() {
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/MainActivity.kt"
        ).readText()
        assertTrue(main.contains("BagSlots.padToGrid(owned)"))
        assertTrue(main.contains("if (state.inventory.creative) return filtered"))
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(renderer.contains("addPickedUp(d.item, d.count)"))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 254"))
        assertTrue(gradle.contains("versionName = \"6.103.0\""))
    }
}
