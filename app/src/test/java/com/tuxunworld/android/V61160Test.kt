package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.116.0 chest decode keeps newest. */
class V61160Test {
    @Test
    fun decodeKeepsNewest() {
        val text = (0..512).joinToString(";") { i ->
            "0,$i,64,0:1.1"
        }
        val store = ChestStore()
        store.decode(text)
        assertEquals(ChestStore.MAX_CHESTS, store.size)
        assertFalse(store.has(ChestKey(0, 0, 64, 0)))
        assertTrue(store.has(ChestKey(0, 512, 64, 0)))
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
        assertTrue(gradle.contains("versionCode = 544"))
        assertTrue(gradle.contains("versionName = \"6.393.0\""))
    }
}
