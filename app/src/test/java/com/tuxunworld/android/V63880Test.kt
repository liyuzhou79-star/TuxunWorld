package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63880Test {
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
    fun biomeEntriesNoClone() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/MapEngine.kt").readText().contains("Entries, no array clone (v6.388.0)"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/MapView.kt").readText().split("Entries, no array clone (v6.388.0)").size == 3)
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/MapView.kt").readText().contains("Biome.values()"))
        assertTrue(Survival.Biome.entries[0] == Survival.Biome.values()[0])
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 582"))
        assertTrue(gradle.contains(
            "versionName = \"6.431.0\""))
    }
}
