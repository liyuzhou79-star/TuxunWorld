package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64560Test {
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
    fun villagerScalarDecode() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/Villager.kt"
        ).readText()
        assertTrue(src.split(
            "Scalar villager decode (v6.456.0)").size == 2)
        assertTrue(!src.contains(".split("))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 629"))
        assertTrue(gradle.contains(
            "versionName = \"6.478.0\""))
    }
}
