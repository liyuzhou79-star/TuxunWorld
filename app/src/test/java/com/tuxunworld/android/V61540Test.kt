package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61540Test {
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
    fun rainforestAndOasisFloorGen46() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "World.kt"
        ).readText()
        assertTrue(world.contains(
            "Survival.Biome.RAINFOREST -> if ("))
        assertTrue(world.contains("Rainforest understory"))
        assertTrue(world.contains("Oasis shore"))
        assertTrue(world.contains(
            "generatorVersion >= 46"))
        // Ruin threshold unchanged.
        assertTrue(world.contains("roll > 0.9985f"))
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt"
        ).readText()
        assertTrue(main.contains(
            "generatorVersion = 65"))
        val save = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "SaveStore.kt"
        ).readText()
        assertTrue(save.contains("coerceIn(1, 65)"))
        val lan = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Lan.kt"
        ).readText()
        assertTrue(lan.contains("coerceIn(1, 65)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 654"))
        assertTrue(gradle.contains(
            "versionName = \"6.503.0\""))
    }
}
