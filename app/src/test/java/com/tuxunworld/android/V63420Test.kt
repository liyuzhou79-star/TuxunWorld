package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63420Test {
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
    fun stairsDoorBedCropBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("(b >= STAIRS_E && b <= STAIRS_W)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("b in STAIRS_E..STAIRS_W"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("(b >= BERRY_CROP_1 && b <= BERRY_CROP_3)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 605"))
        assertTrue(gradle.contains(
            "versionName = \"6.454.0\""))
    }
}
