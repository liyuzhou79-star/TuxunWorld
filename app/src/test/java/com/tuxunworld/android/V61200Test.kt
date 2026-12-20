package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.120.0 pressed-ice recipe. */
class V61200Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun iceRecipeCrafts() {
        assertEquals(107, Crafting.RECIPES.size)
        val recipe = Crafting.RECIPES.first {
            it.result == Blocks.ICE.toInt()
        }
        assertEquals(2, recipe.resultCount)
        assertEquals(
            mapOf(Blocks.SNOW.toInt() to 2), recipe.cost
        )
        val inv = Inventory()
        inv.add(Blocks.SNOW.toInt(), 3)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(1, inv.count(Blocks.SNOW.toInt()))
        assertEquals(2, inv.count(Blocks.ICE.toInt()))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 657"))
        assertTrue(gradle.contains("versionName = \"6.506.0\""))
    }
}
