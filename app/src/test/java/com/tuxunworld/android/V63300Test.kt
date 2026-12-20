package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63300Test {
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
    fun worldCoreBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("block < 0 || block > Blocks.MAX_ID"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("y < 0 || y >= HEIGHT"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("block !in 0..Blocks.MAX_ID"))
        assertTrue(ren.contains("edit.y < 0 || edit.y >= World.HEIGHT"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 651"))
        assertTrue(gradle.contains(
            "versionName = \"6.500.0\""))
    }
}
