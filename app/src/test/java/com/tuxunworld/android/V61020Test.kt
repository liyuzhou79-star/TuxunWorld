package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.102.0 villager book cap. */
class V61020Test {
    @Test
    fun bookCappedRecentKept() {
        val book = VillagerBook()
        for (i in 0..2048) {
            book.stateFor(i, 0, 0).affection = 7
        }
        assertEquals(VillagerBook.MAX_STATES, book.size)
        // Touch an old survivor; add one more.
        book.stateFor(1, 0, 0)
        book.stateFor(9999, 0, 0).affection = 9
        val back = VillagerBook()
        back.decode(book.encode())
        assertEquals(VillagerBook.MAX_STATES, back.size)
        assertEquals(7, back.stateFor(1, 0, 0).affection)
        assertEquals(9, back.stateFor(9999, 0, 0).affection)
        assertTrue(book.encode().length < 65536)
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
        assertTrue(gradle.contains("versionCode = 423"))
        assertTrue(gradle.contains("versionName = \"6.272.0\""))
    }
}
