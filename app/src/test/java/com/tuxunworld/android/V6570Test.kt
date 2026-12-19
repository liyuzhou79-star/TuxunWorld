package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.57.0 Underground weather. */
class V6570Test {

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
    fun undergroundNoPrecipitation() {
        val w = WeatherSystem()
        for (b in listOf(
            Survival.Biome.CAVE,
            Survival.Biome.STALACTITE,
            Survival.Biome.CRYSTAL_CAVE
        )) {
            assertEquals(WeatherSystem.Kind.CLEAR, w.formFor(b))
            assertEquals(0f, w.thunderChance(b), 0.001f)
            assertEquals(0.35f, w.fogChance(b), 0.001f)
        }
        assertEquals(
            WeatherSystem.Kind.RAIN,
            w.formFor(Survival.Biome.RAINFOREST)
        )
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 605"))
        assertTrue(gradle.contains("versionName = \"6.454.0\""))
    }
}
