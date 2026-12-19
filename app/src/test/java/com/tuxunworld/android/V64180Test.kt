package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64180Test {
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
    fun crashBreadcrumbBuild() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/CrashLog.kt").readText().contains("Manual build (v6.418.0)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/CrashLog.kt").readText().contains("breadcrumbs." + "joinToString"))
        assertTrue(CrashLog.formatEntry("d", "v", "dev", "sys", "main", listOf("a", "b"), "stack").contains("最近操作：a > b"))
        assertTrue(CrashLog.formatEntry("d", "v", "dev", "sys", "main", emptyList(), "stack").contains("最近操作：（无）"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 603"))
        assertTrue(gradle.contains(
            "versionName = \"6.452.0\""))
    }
}
