package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.39.0 Park paths and riverfront lamps. */
class V6390Test {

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
    fun pathAndLampRules() {
        assertTrue(BeijingTemplate.parkPathAt(0, 10))
        assertTrue(BeijingTemplate.parkPathAt(10, 33))
        assertFalse(BeijingTemplate.parkPathAt(10, 10))
        var lamps = 0
        for (x in 0 until 200) for (z in 0 until 200) {
            if (BeijingTemplate.embankLampAt(x, z)) lamps++
        }
        assertTrue(lamps > 0 && lamps < 200 * 200 / 20)
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("parkPathAt"))
        assertTrue(world.contains("embankLampAt"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 492"))
        assertTrue(gradle.contains("versionName = \"6.341.0\""))
    }
}
