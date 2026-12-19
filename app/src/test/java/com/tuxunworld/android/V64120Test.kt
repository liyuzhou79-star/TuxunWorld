package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64120Test {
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
    fun costTextManual() {
        val vil = repoFile(
            "app/src/main/java/com/tuxunworld/android/Villager.kt"
        ).readText()
        val items = repoFile(
            "app/src/main/java/com/tuxunworld/android/Items.kt"
        ).readText()
        assertTrue(vil.contains("Manual build (v6.412.0)"))
        assertTrue(items.contains("Manual build (v6.412.0)"))
        assertTrue(!vil.contains("entries." + "joinToString"))
        assertTrue(Recipe(1, 1, emptyMap()).costText().isEmpty())
        assertTrue(
            Recipe(1, 1, mapOf(1 to 2)).costText()
                .endsWith("×2"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 576"))
        assertTrue(gradle.contains(
            "versionName = \"6.425.0\""))
    }
}
