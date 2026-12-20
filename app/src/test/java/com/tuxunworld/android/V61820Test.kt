package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61820Test {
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
    fun dropsRecycleThroughPool() {
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        assertTrue(renderer.contains("dropPool"))
        assertTrue(renderer.contains("obtainDrop"))
        assertTrue(renderer.contains("recycleDrop(d)"))
        assertTrue(renderer.contains(
            "d.shadowGroundY = -1f"))
        assertTrue(renderer.contains(
            "d.restCheckedAge = -1f"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 624"))
        assertTrue(gradle.contains(
            "versionName = \"6.473.0\""))
    }
}
