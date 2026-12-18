package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.45.0 Elevated deck lamps. */
class V6450Test {

    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path), File("../$path"), File("repo/$path"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" + path
            )
        )
        return candidates.first { it.exists() }
    }

    @Test
    fun deckLampSparse() {
        var lamps = 0
        for (x in 0 until 200) for (z in 0 until 200) {
            if (BeijingTemplate.deckLampAt(x, z)) lamps++
        }
        assertTrue(lamps > 0 && lamps < 200 * 200 / 15)
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("deckLampAt"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 506"))
        assertTrue(gradle.contains("versionName = \"6.355.0\""))
    }
}
