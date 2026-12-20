package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64100Test {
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
    fun diagSnapshotManual() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/DiagLog.kt"
        ).readText()
        assertTrue(src.contains("Presized manual build (v6.410.0)"))
        assertTrue(src.contains("StringBuilder(lines.size * 160)"))
        assertTrue(!src.contains("lines." + "joinToString"))
        DiagLog.clear()
        assertTrue(DiagLog.snapshot().contains("暂无渲染诊断日志"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 640"))
        assertTrue(gradle.contains(
            "versionName = \"6.489.0\""))
    }
}
