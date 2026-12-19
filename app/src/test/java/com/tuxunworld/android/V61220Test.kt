package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.122.0 villager book decode recency. */
class V61220Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun decodeDuplicateSurvivesCap() {
        val entries = (0 until 2050).map {
            "$it:0:0:1:8-8-8-8"
        } + "0:0:0:9:1-2-3-4"
        val book = VillagerBook()
        book.decode(entries.joinToString(";"))
        assertEquals(VillagerBook.MAX_STATES, book.size)
        val encoded = book.encode().split(";")
        // The repeated villager is newest, kept last
        // with the later values; villager 1 evicted.
        assertEquals("0:0:0:9:1-2-3-4", encoded.last())
        assertTrue(encoded.none { it.startsWith("1:0:0:") })
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 581"))
        assertTrue(gradle.contains("versionName = \"6.430.0\""))
    }
}
