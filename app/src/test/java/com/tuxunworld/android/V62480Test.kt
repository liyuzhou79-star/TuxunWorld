package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62480Test {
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
    fun pendingScanHoist() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.contains("Pending scan hoist (v6.248.0)"))
        assertTrue(ren.contains("while (pi < pendingCount)"))
        assertTrue(!ren.contains("pendingMeshUploads.indices"))
        assertTrue(!ren.contains("for (i in drops.indices)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 416"))
        assertTrue(gradle.contains(
            "versionName = \"6.265.0\""))
    }
}
