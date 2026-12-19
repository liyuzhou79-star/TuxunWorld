package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63920Test {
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
    fun ownedVariantsNoSnapshot() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Inventory.kt").readText().contains("ownedVariants"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/MainActivity.kt").readText().split("ownedVariants()").size == 3)
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/MainActivity.kt").readText().contains("snapshot()\n            .filter"))
        assertTrue(Inventory().ownedVariants().isEmpty())
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 590"))
        assertTrue(gradle.contains(
            "versionName = \"6.439.0\""))
    }
}
