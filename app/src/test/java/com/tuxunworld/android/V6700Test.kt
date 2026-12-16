package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.70.0 Glass recipe. */
class V6700Test {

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
    fun glassRecipe() {
        val recipe = Crafting.RECIPES.first {
            it.result == Blocks.GLASS.toInt()
        }
        assertEquals(2, recipe.resultCount)
        assertEquals(2, recipe.cost[Blocks.SAND.toInt()])
        assertEquals(1, recipe.cost[Blocks.COAL.toInt()])
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 330"))
        assertTrue(gradle.contains("versionName = \"6.179.0\""))
    }
}
