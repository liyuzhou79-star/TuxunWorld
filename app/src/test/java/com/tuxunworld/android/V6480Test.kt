package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.48.0 Iceland coastal sea stacks. */
class V6480Test {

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
    fun seaStackSparse() {
        var stacks = 0
        for (x in 0 until 400) for (z in 0 until 400) {
            val s = EarthTemplate.seaStackAt(x, z)
            assertTrue(s in 0..4)
            if (s > 0) stacks++
        }
        assertTrue(stacks > 0 && stacks < 400 * 400 / 50)
        assertEquals(
            EarthTemplate.seaStackAt(53, 91),
            EarthTemplate.seaStackAt(53, 91)
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("seaStackAt"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 445"))
        assertTrue(gradle.contains("versionName = \"6.294.0\""))
    }
}
