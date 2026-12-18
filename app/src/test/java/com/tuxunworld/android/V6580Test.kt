package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.58.0 Fishing treasure. */
class V6580Test {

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
    fun lootTiers() {
        assertEquals(Items.RAW_FISH, Fishing.lootFor(0f))
        assertEquals(Items.RAW_FISH, Fishing.lootFor(0.91f))
        assertEquals(
            Blocks.GOLD.toInt(), Fishing.lootFor(0.92f)
        )
        assertEquals(
            Blocks.GOLD.toInt(), Fishing.lootFor(0.96f)
        )
        assertEquals(
            Blocks.CRYSTAL.toInt(), Fishing.lootFor(0.97f)
        )
        assertEquals(
            Blocks.CRYSTAL.toInt(), Fishing.lootFor(1f)
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(renderer.contains("Fishing.lootFor"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 474"))
        assertTrue(gradle.contains("versionName = \"6.323.0\""))
    }
}
