package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64720Test {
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
    fun lanIntRange() {
        val lan = repoFile(
            "app/src/main/java/com/tuxunworld/android/Lan.kt"
        ).readText()
        assertTrue(lan.contains("Int range parse (v6.472.0)"))
        assertTrue(!lan.contains(".toInt()"))
        assertTrue(!lan.contains("toIntOrNull"))
        assertTrue(Inventory.parseLongRange("9223372036854775807", 0, 19) == Long.MAX_VALUE)
        assertTrue(Inventory.parseLongRange("-9223372036854775808", 0, 20) == Long.MIN_VALUE)
        assertTrue(Inventory.parseLongRange("9223372036854775808", 0, 19) == null)
        assertTrue(Inventory.parseLongRange("12:34", 3, 5) == 34L)
        assertTrue(Inventory.parseLongRange("-", 0, 1) == null)

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 623"))
        assertTrue(gradle.contains(
            "versionName = \"6.472.0\""))
    }
}
