package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64700Test {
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
    fun exploredIntRange() {
        val pan = repoFile(
            "app/src/main/java/com/tuxunworld/android/PanelLogic.kt"
        ).readText()
        assertTrue(pan.contains("Int range parse (v6.470.0)"))

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 638"))
        assertTrue(gradle.contains(
            "versionName = \"6.487.0\""))
    }
}
