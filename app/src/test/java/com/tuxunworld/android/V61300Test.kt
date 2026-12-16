package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.130.0 basalt recipe guards. */
class V61300Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun basaltRecipeCrafts() {
        assertEquals(106, Crafting.RECIPES.size)
        val recipe = Crafting.RECIPES.first {
            it.result == Blocks.BASALT.toInt()
        }
        assertEquals(2, recipe.resultCount)
        assertEquals(2, recipe.cost[Blocks.STONE.toInt()])
        assertEquals(1, recipe.cost[Blocks.COAL.toInt()])
        val inv = Inventory()
        inv.add(Blocks.STONE.toInt(), 2)
        inv.add(Blocks.COAL.toInt(), 1)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(0, inv.count(Blocks.STONE.toInt()))
        assertEquals(2, inv.count(Blocks.BASALT.toInt()))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 281"))
        assertTrue(gradle.contains(
            "versionName = \"6.130.0\""))
    }
}
