package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.133.0 allocation-free pickup guards. */
class V61330Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun arrayVerdictsMatchList() {
        val cases = listOf(
            Triple(listOf(5, 0, 7), 5, 10),
            Triple(listOf(5, 0, 7), 9, 0),
            Triple(listOf(5, 6, 7), 9, 0),
            Triple(listOf(5, 5, 0), 5, 100),
            Triple(listOf(0, 0, 0), 3, 0),
            Triple(listOf(5, 6, 7), 0, 0)
        )
        for ((hotbar, item, total) in cases) {
            val counts = hotbar.indices.map { s ->
                BagSlots.slotCount(hotbar, s, total)
            }
            assertEquals(
                BagSlots.pickupSlot(
                    hotbar, item, total, counts),
                BagSlots.pickupSlotArray(
                    hotbar, item, total,
                    counts.toIntArray())
            )
        }
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt").readText()
        assertTrue(renderer.contains("pickupSlotArray"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 616"))
        assertTrue(gradle.contains(
            "versionName = \"6.465.0\""))
    }
}
