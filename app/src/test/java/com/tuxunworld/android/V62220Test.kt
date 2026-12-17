package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62220Test {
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
    fun leafStepHoist() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.contains("Leaf step hoist (v6.222.0)"))
        assertTrue(ren.contains("val vxDt = vx * dt"))
        assertTrue(ren.contains("val bobAmp = if (fog) 0.15f else 0.45f"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 386"))
        assertTrue(gradle.contains(
            "versionName = \"6.235.0\""))
    }
}
