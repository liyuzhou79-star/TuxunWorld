package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.76.0 Grass-block recipe. */
class V6760Test {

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
    fun grassRecipe() {
        val recipe = Crafting.RECIPES.first {
            it.result == Blocks.GRASS.toInt()
        }
        assertEquals(1, recipe.resultCount)
        assertEquals(1, recipe.cost[Blocks.DIRT.toInt()])
        assertEquals(1, recipe.cost[Items.WHEAT_SEEDS])
        assertEquals(107, Crafting.RECIPES.size)
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 409"))
        assertTrue(gradle.contains("versionName = \"6.258.0\""))
    }
}
