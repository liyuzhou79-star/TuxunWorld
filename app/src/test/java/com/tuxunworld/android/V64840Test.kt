package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64840Test {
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
    fun searchCaseScan() {
        val uil = repoFile(
            "app/src/main/java/com/tuxunworld/android/UiLogic.kt"
        ).readText()
        assertTrue(uil.contains("Case scan (v6.484.0)"))
        assertTrue(uil.split("lowercase()").size == 2)
        assertTrue(UiLogic.matches("AB cd", "xxabyy", "CD"))
        assertTrue(!UiLogic.matches("ab zz", "ab"))
        assertTrue(UiLogic.matches("", "x"))
        val found = UiLogic.filterItems(
            listOf(1, 2, 3), "STONE",
            { if (it == 2) "Stone" else "wood" },
            { "" }, { "" })
        assertTrue(found == listOf(2))

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 645"))
        assertTrue(gradle.contains(
            "versionName = \"6.494.0\""))
    }
}
