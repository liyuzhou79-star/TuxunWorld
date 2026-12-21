package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.71.0 Chest and campfire recipes. */
class V6710Test {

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
    fun chestAndCampfireRecipes() {
        val chest = Crafting.RECIPES.first {
            it.result == Blocks.CHEST.toInt()
        }
        assertEquals(8, chest.cost[Blocks.PLANKS.toInt()])
        val fire = Crafting.RECIPES.first {
            it.result == Blocks.CAMPFIRE.toInt()
        }
        assertEquals(3, fire.cost[Blocks.LOG.toInt()])
        assertEquals(1, fire.cost[Blocks.COAL.toInt()])
        assertEquals(2, fire.cost[Items.STICK])
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 663"))
        assertTrue(gradle.contains("versionName = \"6.512.0\""))
    }
}
