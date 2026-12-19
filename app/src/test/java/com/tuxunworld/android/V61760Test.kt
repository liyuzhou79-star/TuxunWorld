package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61760Test {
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
    fun mapDrawReusesScratch() {
        val map = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MapView.kt"
        ).readText()
        assertTrue(map.contains("dstScratch"))
        assertTrue(map.contains("srcScratch"))
        assertTrue(map.contains("legendButtonScratch"))
        assertTrue(map.contains("legendPanelScratch"))
        assertTrue(map.contains("arrowPath.rewind") ||
            map.contains("val path = arrowPath"))
        assertTrue(map.contains("val path = pinPath"))
        assertFalse(map.contains("val dst = RectF("))
        assertFalse(map.contains("val path = Path()"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 572"))
        assertTrue(gradle.contains(
            "versionName = \"6.421.0\""))
    }
}
