package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.79.0 Obsidian recipe. */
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
        assertEquals(104, Crafting.RECIPES.size)
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 230"))
        assertTrue(gradle.contains("versionName = \"6.79.0\""))
    }
}
