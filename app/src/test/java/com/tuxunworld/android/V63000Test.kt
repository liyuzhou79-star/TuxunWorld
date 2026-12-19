package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63000Test {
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
    fun mainBoundsHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/MainActivity.kt"
        ).readText()
        assertTrue(src.contains("Main bounds hoist (v6.300.0)"))
        assertTrue(src.contains("slot >= state.hotbar.size"))
        assertTrue(src.contains("fromCell < layout.size"))
        assertTrue(!src.contains(".indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 554"))
        assertTrue(gradle.contains(
            "versionName = \"6.403.0\""))
    }
}
