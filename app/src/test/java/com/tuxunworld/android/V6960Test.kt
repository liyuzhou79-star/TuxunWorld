package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.96.0 long-play meta cap. */
class V6960Test {
    @Test
    fun bigMetaRoundTripsAndFitsCap() {
        assertEquals(2 * 1024 * 1024L, SaveStore.MAX_META_BYTES)
        val meta = SaveMeta(
            name = "长玩世界",
            explored = "1,2;".repeat(40000),
            chests = "x".repeat(300000),
            villagers = "y".repeat(120000),
            inventory = "z".repeat(20000)
        )
        val encoded = SaveStore.encodeMeta(meta)
        assertTrue(
            encoded.toByteArray(Charsets.UTF_8).size <=
                SaveStore.MAX_META_BYTES
        )
        val back = SaveStore.decodeMeta(encoded)
        assertEquals("长玩世界", back.name)
        assertEquals(120000, back.explored.length)
        assertEquals(262144, back.chests.length)
        assertEquals(98304, back.villagers.length)
        assertEquals(8192, back.inventory.length)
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
        assertTrue(gradle.contains("versionCode = 518"))
        assertTrue(gradle.contains("versionName = \"6.367.0\""))
    }
}
