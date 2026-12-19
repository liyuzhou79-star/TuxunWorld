package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.98.0 explored map saves newest. */
class V6980Test {
    @Test
    fun newestExploredKept() {
        val keys = LinkedHashSet<Long>()
        for (i in 0 until 7000) keys.add(ExploredMap.key(i, -i))
        val snap = ExploredMap.snapshotForSave(keys)
        assertEquals(ExploredMap.MAX_ENTRIES, snap.size)
        assertEquals(ExploredMap.key(1000, -1000), snap.first())
        assertEquals(ExploredMap.key(6999, -6999), snap.last())
        val back = ExploredMap.decode(ExploredMap.encode(keys))
        assertTrue(ExploredMap.key(6999, -6999) in back)
        assertFalse(ExploredMap.key(0, 0) in back)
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
        assertTrue(gradle.contains("versionCode = 550"))
        assertTrue(gradle.contains("versionName = \"6.399.0\""))
    }
}
