package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64860Test {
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
    fun crashTailBuild() {
        val cra = repoFile(
            "app/src/main/java/com/tuxunworld/android/CrashLog.kt"
        ).readText()
        assertTrue(cra.contains("Tail build (v6.486.0)"))
        assertTrue(!cra.contains("val combined"))
        assertTrue(CrashLog.appendCapped("ab", "cd") == "abcd")
        val big = CrashLog.appendCapped(
            "x".repeat(CrashLog.MAX_BYTES),
            "\n=== new\nbody")
        assertTrue(big.length == CrashLog.MAX_BYTES)
        assertTrue(big.endsWith("body"))
        val view = CrashLog.viewText(
            "y".repeat(CrashLog.MAX_VIEW_CHARS + 10))
        assertTrue(view.endsWith("yyy"))
        assertTrue(view.length <= CrashLog.MAX_VIEW_CHARS + 32)

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 642"))
        assertTrue(gradle.contains(
            "versionName = \"6.491.0\""))
    }
}
