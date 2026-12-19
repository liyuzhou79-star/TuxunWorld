package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.72.0 Sandstone recipe. */
class V6720Test {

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
    fun sandstoneRecipe() {
        val recipe = Crafting.RECIPES.first {
            it.result == Blocks.SANDSTONE.toInt()
        }
        assertEquals(1, recipe.resultCount)
        assertEquals(4, recipe.cost[Blocks.SAND.toInt()])
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 607"))
        assertTrue(gradle.contains("versionName = \"6.456.0\""))
    }
}
