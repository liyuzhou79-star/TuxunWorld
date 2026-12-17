package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.75.0 Dirt recipe. */
class V6750Test {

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
    fun dirtRecipe() {
        val recipe = Crafting.RECIPES.first {
            it.result == Blocks.DIRT.toInt()
        }
        assertEquals(2, recipe.resultCount)
        assertEquals(1, recipe.cost[Blocks.GRAVEL.toInt()])
        assertEquals(1, recipe.cost[Blocks.SAND.toInt()])
        assertEquals(107, Crafting.RECIPES.size)
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 429"))
        assertTrue(gradle.contains("versionName = \"6.278.0\""))
    }
}
