package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64900Test {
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
    fun lanSanitizeScan() {
        val lan = repoFile(
            "app/src/main/java/com/tuxunworld/android/Lan.kt"
        ).readText()
        assertTrue(lan.contains("Manual scan (v6.490.0)"))
        assertTrue(!lan.contains("Regex("))
        assertTrue(LanProtocol.sanitizeName(" a b\nc ") == "abc")
        assertTrue(LanProtocol.sanitizeName(" \n") == "玩家")
        assertTrue(LanProtocol.sanitizeName("a".repeat(20)).length == 12)
        assertTrue(LanProtocol.sanitizeChat("  hi\nthere  ") == "hi there")
        assertTrue(LanProtocol.sanitizeChat("x".repeat(80)).length == 60)

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 663"))
        assertTrue(gradle.contains(
            "versionName = \"6.512.0\""))
    }
}
