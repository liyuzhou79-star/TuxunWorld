package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.110.0 chest resident cap. */
class V61100Test {
    @Test
    fun emptyChestsEvictedItemsKept() {
        val store = ChestStore()
        val rich = ChestKey(0, -1, 64, -1)
        store.slots(rich)[0] = SlotStack(7, 3)
        for (i in 0 until 1100) {
            store.slots(ChestKey(0, i, 64, 0))
        }
        assertTrue(store.size <= ChestStore.MAX_RESIDENT)
        assertTrue(store.has(rich))
        assertFalse(store.has(ChestKey(0, 0, 64, 0)))
        assertTrue(store.has(ChestKey(0, 1099, 64, 0)))
        assertEquals(3, store.peek(rich)!![0].count)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = listOf(
            File("app/build.gradle.kts"),
            File("../app/build.gradle.kts"),
            File(System.getProperty("user.home") +
                "/workspace/tuxunworld-project/repo/" +
                "app/build.gradle.kts")
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 585"))
        assertTrue(gradle.contains("versionName = \"6.434.0\""))
    }
}
