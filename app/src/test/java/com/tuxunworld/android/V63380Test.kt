package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63380Test {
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
    fun buildingKindBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Building.kt").readText().contains("199, 200, 201, 202 -> ROOF_STAIRS"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Building.kt").readText().contains("in 199..202"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Building.kt").readText().contains("item >= Items.WOOL_RED"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 592"))
        assertTrue(gradle.contains(
            "versionName = \"6.441.0\""))
    }
}
