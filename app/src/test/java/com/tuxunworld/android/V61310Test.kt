package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.131.0 per-slot hotbar decode guards. */
class V61310Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun badSlotKeepsGoodSlots() {
        val fallback = Blocks.HOTBAR.map { it.toInt() }
        assertEquals(
            listOf(5, 0, 7) + List(7) { 0 },
            Inventory.decodeHotbar("5,abc,7", fallback)
        )
        assertEquals(
            List(10) { 0 },
            Inventory.decodeHotbar("a,b,c", fallback)
        )
        assertEquals(
            fallback,
            Inventory.decodeHotbar(null, fallback)
        )
        assertEquals(
            fallback,
            Inventory.decodeHotbar("  ", fallback)
        )
        // Old 12-slot saves still keep the first 10.
        assertEquals(
            (1..10).toList(),
            Inventory.decodeHotbar(
                "1,2,3,4,5,6,7,8,9,10,11,12", fallback
            )
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 465"))
        assertTrue(gradle.contains(
            "versionName = \"6.314.0\""))
    }
}
