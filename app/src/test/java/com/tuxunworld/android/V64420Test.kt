package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64420Test {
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
    fun durabilityScalarSegments() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/Items.kt"
        ).readText()
        assertTrue(src.contains("Scalar segments (v6.442.0)"))
        val d = ToolDurability()
        assertTrue(d.decode(
            "${Items.IRON_PICK}:100,bad,1:2:3,${Items.STONE_PICK}:99999"
        ))
        assertTrue(d.remaining(Items.IRON_PICK) == 100)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 639"))
        assertTrue(gradle.contains(
            "versionName = \"6.488.0\""))
    }
}
