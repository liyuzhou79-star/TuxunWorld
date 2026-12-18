package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63440Test {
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
    fun structureWallRoofPorchBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Structures.kt").readText().contains("(rel >= 3 && rel <= 5)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Structures.kt").readText().contains("rel in 3..5"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Structures.kt").readText().contains("(dy >= 30 && dy <= 36)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 514"))
        assertTrue(gradle.contains(
            "versionName = \"6.363.0\""))
    }
}
