package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63260Test {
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
    fun fluidRangeDirectCompare() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Water.kt").readText().contains("b >= Blocks.FLOW_WATER_1 && b <= Blocks.FLOW_WATER_7"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Water.kt").readText().contains("in Blocks.FLOW"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 630"))
        assertTrue(gradle.contains(
            "versionName = \"6.479.0\""))
    }
}
