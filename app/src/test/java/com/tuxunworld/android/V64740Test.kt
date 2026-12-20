package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64740Test {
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
    fun summaryRangeScan() {
        val sav = repoFile(
            "app/src/main/java/com/tuxunworld/android/SaveStore.kt"
        ).readText()
        assertTrue(sav.contains("Range scan (v6.474.0)"))
        assertTrue(sav.contains("SUMMARY_WANTED"))
        val meta = SaveStore.decodeMetaSummary(
            "name=测试\nseed=42\nchests=big\n updatedAt = 7 \r\ngeneratorVersion=65\n")
        assertTrue(meta.seed == 42L)
        assertTrue(meta.updatedAt == 7L)
        assertTrue(meta.generatorVersion == 65)
        assertTrue(meta.name == "测试")

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 635"))
        assertTrue(gradle.contains(
            "versionName = \"6.484.0\""))
    }
}
