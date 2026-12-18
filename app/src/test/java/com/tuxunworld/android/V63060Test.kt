package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63060Test {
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
    fun cropBoundsHoist() {
        val farm = repoFile(
            "app/src/main/java/com/tuxunworld/android/Farming.kt"
        ).readText()
        assertTrue(farm.contains("Crop bounds hoist (v6.306.0)"))
        assertTrue(farm.contains("block >= Blocks.BERRY_CROP_1"))
        assertTrue(farm.contains("block <= Blocks.WHEAT_CROP_3"))
        assertTrue(!farm.contains("block in Blocks.BERRY_CROP_1.."))
        assertTrue(!farm.contains("block in Blocks.WHEAT_CROP_1.."))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 457"))
        assertTrue(gradle.contains(
            "versionName = \\"6.306.0\\""))
    }
}
