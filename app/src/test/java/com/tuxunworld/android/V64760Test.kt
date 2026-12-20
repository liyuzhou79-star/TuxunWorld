package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64760Test {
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
    fun cartDoubleRange() {
        val rai = repoFile(
            "app/src/main/java/com/tuxunworld/android/Rail.kt"
        ).readText()
        assertTrue(rai.contains("Double range parse (v6.476.0)"))
        assertTrue(!rai.contains("toDoubleOrNull"))
        assertTrue(Inventory.parseDoubleRange("12.5,-3.25", 0, 4) == 12.5)
        assertTrue(Inventory.parseDoubleRange("12.5,-3.25", 5, 10) == -3.25)
        assertTrue(Inventory.parseDoubleRange("1.5e3", 0, 5) == 1500.0)
        assertTrue(Inventory.parseDoubleRange(".5", 0, 2) == 0.5)
        assertTrue(Inventory.parseDoubleRange("abc", 0, 3) == null)
        assertTrue(Inventory.parseDoubleRange("123456789012345678", 0, 18) == 123456789012345678.0)

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 631"))
        assertTrue(gradle.contains(
            "versionName = \"6.480.0\""))
    }
}
