package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62200Test {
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
    fun precipStepHoist() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.contains("Frame-constant step (v6.220.0)"))
        assertTrue(ren.contains("val fallDt = fall * dt"))
        assertTrue(ren.contains("base += 4"))
        assertTrue(!ren.contains("fall * precip[i * 4 + 3] * dt"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 573"))
        assertTrue(gradle.contains(
            "versionName = \"6.422.0\""))
    }
}
