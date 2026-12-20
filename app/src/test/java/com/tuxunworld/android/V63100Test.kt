package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63100Test {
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
    fun dayPebbleBoundsHoist() {
        val s = repoFile(
            "app/src/main/java/com/tuxunworld/android/Survival.kt"
        ).readText()
        assertTrue(s.contains("Day pebble bounds hoist (v6.310.0)"))
        assertTrue(s.contains("timeOfDay >= 0.02f"))
        assertTrue(s.contains("above < 1 || above > 2"))
        assertTrue(!s.contains("timeOfDay in 0.02f..0.48f"))
        assertTrue(!s.contains("above !in 1..2"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 648"))
        assertTrue(gradle.contains(
            "versionName = \"6.497.0\""))
    }
}
