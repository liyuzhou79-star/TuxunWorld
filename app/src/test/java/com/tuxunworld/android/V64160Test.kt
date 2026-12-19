package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64160Test {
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
    fun searchTermsOnce() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/UiLogic.kt"
        ).readText()
        assertTrue(src.contains("Terms once (v6.416.0)"))
        assertTrue(!src.contains("fields." + "joinToString"))
        assertEquals(listOf("ab", "cd"), UiLogic.terms(" AB  cd "))
        assertEquals(
            listOf(2),
            UiLogic.filterItems(
                listOf(1, 2), "wood tool",
                { if (it == 2) "Wood Pick" else "Stone" },
                { "a tool" }, { "gear" }))
        assertTrue(UiLogic.matches("", "x"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 600"))
        assertTrue(gradle.contains(
            "versionName = \"6.449.0\""))
    }
}
