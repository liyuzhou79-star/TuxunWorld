package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64500Test {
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
    fun guardXpDecodeScalar() {
        val st = repoFile(
            "app/src/main/java/com/tuxunworld/android/Structures.kt"
        ).readText()
        assertTrue(st.contains("Scalar segments (v6.450.0)"))
        assertTrue(!st.contains(".split("))
        val en = repoFile(
            "app/src/main/java/com/tuxunworld/android/Enchant.kt"
        ).readText()
        assertTrue(en.contains("Scalar colon (v6.450.0)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 605"))
        assertTrue(gradle.contains(
            "versionName = \"6.454.0\""))
    }
}
