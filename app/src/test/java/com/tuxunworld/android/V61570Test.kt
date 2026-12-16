package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61570Test {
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
    fun gobiAndBadlandsFloorGen47() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "World.kt"
        ).readText()
        assertTrue(world.contains("Gobi floor"))
        assertTrue(world.contains("Badlands floor"))
        assertTrue(world.contains(
            "generatorVersion >= 47"))
        // Shared old branch gone, old threshold kept
        // as the pre-47 fallback in both branches.
        assertTrue(!world.contains(
            "Survival.Biome.GOBI,\n" +
                "                    " +
                "Survival.Biome.BADLANDS"))
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt"
        ).readText()
        assertTrue(main.contains(
            "generatorVersion = 47"))
        val save = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "SaveStore.kt"
        ).readText()
        assertTrue(save.contains("coerceIn(1, 47)"))
        val lan = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Lan.kt"
        ).readText()
        assertTrue(lan.contains("coerceIn(1, 47)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 308"))
        assertTrue(gradle.contains(
            "versionName = \"6.157.0\""))
    }
}
