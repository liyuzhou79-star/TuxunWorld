package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.132.0 jungle grass recipe guards. */
class V61320Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun jungleGrassRecipeCrafts() {
        assertEquals(107, Crafting.RECIPES.size)
        val recipe = Crafting.RECIPES.first {
            it.result == Blocks.JUNGLE_GRASS.toInt()
        }
        assertEquals(1, recipe.resultCount)
        assertEquals(1, recipe.cost[Blocks.DIRT.toInt()])
        assertEquals(1, recipe.cost[Items.BERRY_SEEDS])
        val inv = Inventory()
        inv.add(Blocks.DIRT.toInt(), 1)
        inv.add(Items.BERRY_SEEDS, 1)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(0, inv.count(Blocks.DIRT.toInt()))
        assertEquals(
            1, inv.count(Blocks.JUNGLE_GRASS.toInt()))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 537"))
        assertTrue(gradle.contains(
            "versionName = \"6.386.0\""))
    }
}
