package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V15Test {
    @Test
    fun shapeBlocksHaveBoxes() {
        assertEquals(2, Blocks.shapeBoxes(Blocks.STAIRS).size)
        assertEquals(1, Blocks.shapeBoxes(Blocks.SLAB).size)
        assertTrue(Blocks.shapeBoxes(Blocks.FENCE).size >= 3)
        assertEquals(1, Blocks.shapeBoxes(Blocks.DOOR_CLOSED).size)
        assertEquals(2, Blocks.shapeBoxes(Blocks.TORCH).size)
        // Slab top is half height; stairs reach full height at the back.
        assertEquals(0.5f, Blocks.shapeBoxes(Blocks.SLAB)[0][4], 0.001f)
        assertEquals(
            1f, Blocks.shapeBoxes(Blocks.STAIRS).maxOf { it[4] }, 0.001f
        )
    }

    @Test
    fun collisionHeights() {
        assertEquals(0.5f, Blocks.collisionHeight(Blocks.SLAB), 0.001f)
        assertEquals(1.5f, Blocks.collisionHeight(Blocks.FENCE), 0.001f)
        assertEquals(0f, Blocks.collisionHeight(Blocks.TORCH), 0.001f)
        assertEquals(0f, Blocks.collisionHeight(Blocks.DOOR_OPEN), 0.001f)
        assertEquals(1f, Blocks.collisionHeight(Blocks.DOOR_CLOSED), 0.001f)
        assertFalse(Blocks.isSolid(Blocks.TORCH))
        assertFalse(Blocks.isSolid(Blocks.DOOR_OPEN))
        assertTrue(Blocks.isSolid(Blocks.DOOR_CLOSED))
        assertTrue(Blocks.isSolid(Blocks.FENCE))
    }

    @Test
    fun torchLightFallsOff() {
        assertTrue(Blocks.torchBoost(0f) > 0.9f)
        assertTrue(Blocks.torchBoost(3f) > Blocks.torchBoost(6f))
        assertEquals(0f, Blocks.torchBoost(7f), 0.001f)
        assertEquals(0f, Blocks.torchBoost(20f), 0.001f)
    }

    @Test
    fun buildingRecipes() {
        val inv = Inventory()
        inv.resetStarter()
        inv.creative = false
        // Starter pack has planks; craft each new building block.
        val results = Crafting.RECIPES.map { it.result }
        assertTrue(Blocks.STAIRS.toInt() in results)
        assertTrue(Blocks.SLAB.toInt() in results)
        assertTrue(Blocks.FENCE.toInt() in results)
        assertTrue(Blocks.DOOR_CLOSED.toInt() in results)
        assertTrue(Blocks.TORCH.toInt() in results)
        val torch = Crafting.RECIPES.first { it.result == Blocks.TORCH.toInt() }
        inv.add(Items.STICK, 4)
        inv.add(Blocks.LEAVES.toInt(), 2)
        val before = inv.count(Blocks.TORCH.toInt())
        assertTrue(Crafting.craft(inv, torch))
        assertEquals(before + 4, inv.count(Blocks.TORCH.toInt()))
    }

    @Test
    fun openDoorNotInBagAndDropsClosedDoor() {
        assertFalse(Blocks.DOOR_OPEN.toInt() in Blocks.PLACEABLE)
        assertTrue(Blocks.DOOR_CLOSED.toInt() in Blocks.PLACEABLE)
        assertTrue(Blocks.TORCH.toInt() in Blocks.PLACEABLE)
        assertEquals(
            Blocks.DOOR_CLOSED.toInt(), Drops.yieldFor(Blocks.DOOR_OPEN)
        )
        assertEquals(Blocks.TORCH.toInt(), Drops.yieldFor(Blocks.TORCH))
    }

    @Test
    fun axeWorksOnBuildingWood() {
        assertTrue(
            Items.digMultiplier(Items.WOOD_AXE, Blocks.STAIRS) > 1f
        )
        assertTrue(
            Items.digMultiplier(Items.STONE_AXE, Blocks.DOOR_CLOSED) > 1f
        )
    }
}
