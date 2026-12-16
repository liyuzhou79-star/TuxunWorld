package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.134.0 villagers field cap guards. */
class V61340Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun farFullBookRoundTrips() {
        val book = VillagerBook()
        for (i in 0 until VillagerBook.MAX_STATES) {
            book.stateFor(-10000000 + i, -10000000, 99)
                .affection = 10
        }
        val encoded = book.encode()
        assertTrue(encoded.length > 65536)
        val meta = SaveMeta(
            name = "far", villagers = encoded)
        val back = SaveStore.decodeMeta(
            SaveStore.encodeMeta(meta))
        assertEquals(encoded, back.villagers)
        val restored = VillagerBook()
        restored.decode(back.villagers)
        assertEquals(
            VillagerBook.MAX_STATES, restored.size)
        assertEquals(10, restored.stateFor(
            -10000000 + VillagerBook.MAX_STATES - 1,
            -10000000, 99).affection)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 288"))
        assertTrue(gradle.contains(
            "versionName = \"6.137.0\""))
    }
}
