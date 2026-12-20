package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64260Test {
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
    fun regexHoist() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/SaveStore.kt").readText().contains("Manual scan (v6.488.0)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/SaveStore.kt").readText().contains("replace(Regex("))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Lan.kt").readText().contains("replace(Regex("))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 644"))
        assertTrue(gradle.contains(
            "versionName = \"6.493.0\""))
    }
}
