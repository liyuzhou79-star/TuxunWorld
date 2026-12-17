package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.105.0 tolerant inventory decode. */
class V61050Test {
    @Test
    fun badEntriesSkippedGoodKept() {
        val inv = Inventory()
        inv.add(5, 3)
        assertTrue(inv.decode("garbage,7:12,0:9,8:notanumber,7:3,-1:5"))
        assertEquals(15, inv.count(7))
        assertEquals(0, inv.count(5))
        assertFalse(inv.decode("garbage"))
        assertEquals(15, inv.count(7))
        inv.add(0, 10)
        inv.add(-3, 10)
        assertEquals(0, inv.count(0))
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
        assertTrue(gradle.contains("versionCode = 439"))
        assertTrue(gradle.contains("versionName = \"6.288.0\""))
    }
}
