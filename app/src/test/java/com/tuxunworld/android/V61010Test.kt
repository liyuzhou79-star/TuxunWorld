package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.101.0 chests save most recently used. */
class V61010Test {
    @Test
    fun newestChestsKeptAndTouchedSurvives() {
        val store = ChestStore()
        for (i in 0..512) {
            store.slots(ChestKey(0, i, 64, 0))[0] =
                SlotStack(1, 1)
        }
        // Reopen the oldest: it becomes most recent.
        store.slots(ChestKey(0, 0, 64, 0))
        val back = ChestStore()
        back.decode(store.encode())
        assertEquals(ChestStore.MAX_CHESTS, back.size)
        assertNotNull(back.peek(ChestKey(0, 512, 64, 0)))
        assertNotNull(back.peek(ChestKey(0, 0, 64, 0)))
        assertNull(back.peek(ChestKey(0, 1, 64, 0)))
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
        assertTrue(gradle.contains("versionCode = 618"))
        assertTrue(gradle.contains("versionName = \"6.467.0\""))
    }
}
