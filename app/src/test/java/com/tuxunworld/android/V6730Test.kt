package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.73.0 Brick recipe. */
class V6730Test {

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
    fun brickRecipe() {
        val recipe = Crafting.RECIPES.first {
            it.result == Blocks.BRICK.toInt()
        }
        assertEquals(2, recipe.resultCount)
        assertEquals(2, recipe.cost[Blocks.STONE.toInt()])
        assertEquals(2, recipe.cost[Blocks.GRAVEL.toInt()])
        assertEquals(107, Crafting.RECIPES.size)
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 348"))
        assertTrue(gradle.contains("versionName = \"6.197.0\""))
    }
}
