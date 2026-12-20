package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.79.0 fall/hunger numbers + obsidian recipe. */
class V6790Test {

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
    fun obsidianRecipe() {
        val recipe = Crafting.RECIPES.first {
            it.result == Blocks.OBSIDIAN
        }
        assertEquals(2, recipe.resultCount)
        assertEquals(2, recipe.cost[Blocks.STONE.toInt()])
        assertEquals(1, recipe.cost[Blocks.CRYSTAL.toInt()])
        assertEquals(107, Crafting.RECIPES.size)
    }

    @Test
    fun fallDistanceTable() {
        assertEquals(0, Survival.fallDamageForDistance(0f))
        assertEquals(0, Survival.fallDamageForDistance(3f))
        assertEquals(0, Survival.fallDamageForDistance(3.99f))
        assertEquals(1, Survival.fallDamageForDistance(4f))
        assertEquals(2, Survival.fallDamageForDistance(5f))
        assertEquals(7, Survival.fallDamageForDistance(10f))
        assertEquals(19, Survival.fallDamageForDistance(22f))
        assertEquals(20, Survival.fallDamageForDistance(23f))
        // Bed halves counted distance: 10 -> 5 -> 2 points.
        assertEquals(2, Survival.fallDamageForDistance(10f, true))
        assertEquals(0, Survival.fallDamageForDistance(6f, true))
    }

    @Test
    fun hungerUserRules() {
        assertTrue(Hunger.canRegen(20f, false))
        assertFalse(Hunger.canRegen(19.9f, false))
        assertEquals(4f, Survival.REGEN_INTERVAL_SECONDS, 0.001f)
        assertTrue(Hunger.isStarving(6f))
        assertTrue(Hunger.isStarving(0f))
        assertFalse(Hunger.isStarving(6.1f))
        assertEquals(8f, Hunger.STARVE_TICK_SECONDS, 0.001f)
        assertEquals(2, Hunger.starveHealth(3))
        assertEquals(2, Hunger.starveHealth(2))
        // Other damage sources on the classic scale.
        assertEquals(4, Survival.LAVA_DAMAGE)
        assertEquals(0.5f, Survival.LAVA_TICK_SECONDS, 0.001f)
        assertEquals(2, Survival.DROWN_DAMAGE)
    }

    @Test
    fun fallTrackingWired() {
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(renderer.contains("fallDistance += dropped"))
        assertTrue(renderer.contains("fallDamageForDistance("))
        assertTrue(renderer.contains("Hunger.isStarving(state.hunger)"))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 612"))
        assertTrue(gradle.contains("versionName = \"6.461.0\""))
    }
}
