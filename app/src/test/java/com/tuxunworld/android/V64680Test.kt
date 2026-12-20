package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64680Test {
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
    fun guardXpIntRange() {
        val str = repoFile(
            "app/src/main/java/com/tuxunworld/android/Structures.kt"
        ).readText()
        assertTrue(str.contains("Int range parse (v6.468.0)"))
        assertTrue(!str.contains("substring("))
        val enc = repoFile(
            "app/src/main/java/com/tuxunworld/android/Enchant.kt"
        ).readText()
        assertTrue(enc.contains("Int range parse (v6.468.0)"))
        assertTrue(!enc.contains("substring("))

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 645"))
        assertTrue(gradle.contains(
            "versionName = \"6.494.0\""))
    }
}
