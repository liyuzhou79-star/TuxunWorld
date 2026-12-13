package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CraftingTest {
    private fun recipeFor(result: Int): Recipe =
        Crafting.RECIPES.first { it.result == result }

    @Test
    fun logToPlanksToSticksChain() {
        val inv = Inventory()
        inv.add(Blocks.LOG.toInt(), 1)
        assertTrue(Crafting.craft(inv, recipeFor(Blocks.PLANKS.toInt())))
        assertEquals(0, inv.count(Blocks.LOG.toInt()))
        assertEquals(4, inv.count(Blocks.PLANKS.toInt()))
        assertTrue(Crafting.craft(inv, recipeFor(Items.STICK)))
        assertEquals(2, inv.count(Blocks.PLANKS.toInt()))
        assertEquals(4, inv.count(Items.STICK))
    }

    @Test
    fun workbenchRecipeAndDrop() {
        val inv = Inventory()
        inv.add(Blocks.PLANKS.toInt(), 4)
        assertTrue(Crafting.craft(inv, recipeFor(Blocks.WORKBENCH.toInt())))
        assertEquals(0, inv.count(Blocks.PLANKS.toInt()))
        assertEquals(1, inv.count(Blocks.WORKBENCH.toInt()))
        // Placed then dug workbench drops itself.
        assertEquals(Blocks.WORKBENCH.toInt(), Drops.yieldFor(Blocks.WORKBENCH))
        assertTrue(Blocks.hardness(Blocks.WORKBENCH) < Float.MAX_VALUE)
        assertTrue(Blocks.isSolid(Blocks.WORKBENCH))
    }

    @Test
    fun toolRecipesDeductMaterials() {
        val inv = Inventory()
        inv.add(Blocks.PLANKS.toInt(), 3)
        inv.add(Items.STICK, 2)
        assertTrue(Crafting.craft(inv, recipeFor(Items.WOOD_PICK)))
        assertEquals(1, inv.count(Items.WOOD_PICK))
        assertEquals(0, inv.count(Blocks.PLANKS.toInt()))
        assertEquals(0, inv.count(Items.STICK))

        inv.add(Blocks.STONE.toInt(), 3)
        inv.add(Items.STICK, 2)
        assertTrue(Crafting.craft(inv, recipeFor(Items.STONE_AXE)))
        assertEquals(1, inv.count(Items.STONE_AXE))
    }

    @Test
    fun missingMaterialsCraftNothing() {
        val inv = Inventory()
        inv.add(Blocks.PLANKS.toInt(), 2)
        val recipe = recipeFor(Items.WOOD_PICK)
        assertFalse(Crafting.canCraft(inv, recipe))
        assertFalse(Crafting.craft(inv, recipe))
        assertEquals(2, inv.count(Blocks.PLANKS.toInt()))
        assertEquals(0, inv.count(Items.WOOD_PICK))
        val missing = Crafting.missingText(inv, recipe)
        assertTrue(missing != null && missing.contains("木板"))
    }

    @Test
    fun creativeCraftingIsFree() {
        val inv = Inventory()
        inv.creative = true
        val recipe = recipeFor(Items.STONE_PICK)
        assertTrue(Crafting.canCraft(inv, recipe))
        assertNull(Crafting.missingText(inv, recipe))
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(1, inv.count(Items.STONE_PICK))
        assertEquals(0, inv.count(Blocks.STONE.toInt()))
    }

    @Test
    fun toolSpeedMultipliers() {
        assertEquals(2.2f, Items.digMultiplier(Items.WOOD_PICK, Blocks.STONE))
        assertEquals(3.5f, Items.digMultiplier(Items.STONE_PICK, Blocks.CRYSTAL))
        assertEquals(2.2f, Items.digMultiplier(Items.WOOD_AXE, Blocks.LOG))
        assertEquals(3.5f, Items.digMultiplier(Items.STONE_AXE, Blocks.PLANKS))
        // Wrong tool / bare hands: no bonus.
        assertEquals(1f, Items.digMultiplier(Items.WOOD_PICK, Blocks.LOG))
        assertEquals(1f, Items.digMultiplier(Items.WOOD_AXE, Blocks.STONE))
        assertEquals(1f, Items.digMultiplier(Blocks.DIRT.toInt(), Blocks.STONE))
        assertTrue(Items.isTool(Items.STONE_PICK))
        assertFalse(Items.isTool(Items.STICK))
    }

    @Test
    fun toolsSurviveInventorySaveEncoding() {
        val inv = Inventory()
        inv.add(Items.STICK, 7)
        inv.add(Items.STONE_PICK, 1)
        inv.add(Blocks.WORKBENCH.toInt(), 2)
        val restored = Inventory()
        assertTrue(restored.decode(inv.encode()))
        assertEquals(7, restored.count(Items.STICK))
        assertEquals(1, restored.count(Items.STONE_PICK))
        assertEquals(2, restored.count(Blocks.WORKBENCH.toInt()))
    }
}
