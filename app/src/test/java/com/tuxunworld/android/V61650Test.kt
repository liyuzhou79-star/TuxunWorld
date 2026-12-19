package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61650Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    @Test
    fun villagerBookDecodeBounds() {
        val book = VillagerBook()
        val last = Villagers.PER_VILLAGE - 1
        book.decode(
            "100:200:0:5:4-4-4-4;" +
                "2000000000:0:0:9:4-4-4-4;" +
                "0:-20000001:0:9:4-4-4-4;" +
                "300:400:-1:9:4-4-4-4;" +
                "300:400:99999:9:4-4-4-4;" +
                "-20000000:20000000:" + last + ":7:1-2-3-4"
        )
        assertEquals(2, book.size)
        assertEquals(
            5, book.stateFor(100, 200, 0).affection)
        assertEquals(
            7,
            book.stateFor(-20000000, 20000000, last)
                .affection
        )
        // Legitimate round-trip unchanged.
        val again = VillagerBook()
        again.decode(book.encode())
        assertEquals(book.size, again.size)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 606"))
        assertTrue(gradle.contains(
            "versionName = \"6.455.0\""))
    }
}
