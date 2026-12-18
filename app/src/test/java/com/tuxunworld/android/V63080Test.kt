package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63080Test {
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
    fun descBoundsHoist() {
        val items = repoFile(
            "app/src/main/java/com/tuxunworld/android/Items.kt"
        ).readText()
        assertTrue(items.contains("Desc bounds hoist (v6.308.0)"))
        assertTrue(items.contains("base >= 1 && base <= 127"))
        assertTrue(!items.contains("base in 1..127"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 476"))
        assertTrue(gradle.contains(
            "versionName = \"6.325.0\""))
    }
}
