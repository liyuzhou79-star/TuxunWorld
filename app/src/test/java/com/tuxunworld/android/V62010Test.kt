package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62010Test {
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
    fun crashLogTailRead() {
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt"
        ).readText()
        assertTrue(main.contains("readCrashLogTail"))
        // Only the tail reader itself may readText.
        assertTrue(
            main.split("log.readText()").size == 2
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 404"))
        assertTrue(gradle.contains(
            "versionName = \"6.253.0\""))
    }
}
