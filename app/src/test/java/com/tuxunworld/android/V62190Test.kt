package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62190Test {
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
    fun atlasRows25InShaders() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.contains("Atlas rows (v6.219.0)"))
        assertTrue(ren.contains("floor(uv.y * 25.0)"))
        assertTrue(ren.contains("0.24 + fract((uv.y - 0.24) * 25.0"))
        assertTrue(!ren.contains("0.3158"))
        assertTrue(!ren.contains("* 19.0"))
        assertTrue(Textures.ROWS == 25)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 511"))
        assertTrue(gradle.contains(
            "versionName = \"6.360.0\""))
    }
}
