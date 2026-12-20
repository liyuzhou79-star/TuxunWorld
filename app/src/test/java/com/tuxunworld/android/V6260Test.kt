package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.26.0 Lujiazui night skyline. */
class V6260Test {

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
    fun lampsAndSignsGlow() {
        assertEquals(13, Lighting.emission(Blocks.LAMP_POST))
        assertEquals(9, Lighting.emission(Blocks.SIGN_BLOCK))
        // Existing emitters unchanged.
        assertEquals(14, Lighting.emission(Blocks.TORCH))
        assertEquals(15, Lighting.emission(Blocks.CAMPFIRE))
        assertEquals(0, Lighting.emission(Blocks.STONE))
        assertEquals(0, Lighting.emission(Blocks.GLASS_WALL))
        // Model blocks stay out of the bag (isolation C):
        // their glow can only appear in template cities.
        assertTrue(Blocks.LAMP_POST !in Blocks.PLACEABLE)
        assertTrue(Blocks.SIGN_BLOCK !in Blocks.PLACEABLE)
    }

    @Test
    fun nightAccentWiring() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        // Pearl equator, tower rings, Bund cornice and
        // lit glass-tower windows all place sign blocks.
        assertTrue(world.contains("Night equator"))
        assertTrue(world.contains("Lit partition"))
        assertTrue(world.contains("Floodlit cornice"))
        assertTrue(world.contains("Lit windows"))
        val lighting = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Lighting.kt"
        ).readText()
        assertTrue(lighting.contains("Blocks.LAMP_POST -> 13"))
        assertTrue(lighting.contains("Blocks.SIGN_BLOCK -> 9"))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 625"))
        assertTrue(gradle.contains("versionName = \"6.474.0\""))
    }
}
