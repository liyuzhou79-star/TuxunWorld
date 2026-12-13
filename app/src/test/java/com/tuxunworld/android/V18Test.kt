package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V18Test {
    @Test
    fun hoeAndSeedRecipesWork() {
        val inv = Inventory()
        inv.add(Blocks.PLANKS.toInt(), 2)
        inv.add(Items.STICK, 2)
        val hoe = Crafting.RECIPES.first { it.result == Items.WOOD_HOE }
        assertTrue(Crafting.craft(inv, hoe))
        assertEquals(1, inv.count(Items.WOOD_HOE))
        assertEquals(0, inv.count(Blocks.PLANKS.toInt()))

        inv.add(Items.BERRY, 1)
        val seeds = Crafting.RECIPES.first { it.result == Items.BERRY_SEEDS }
        assertTrue(Crafting.craft(inv, seeds))
        assertEquals(2, inv.count(Items.BERRY_SEEDS))

        inv.add(Items.WHEAT, 3)
        val bread = Crafting.RECIPES.first { it.result == Items.BREAD }
        assertTrue(Crafting.craft(inv, bread))
        assertEquals(1, inv.count(Items.BREAD))
        assertTrue(Items.foodValue(Items.BREAD) > Items.foodValue(Items.BERRY_BREAD))
    }

    @Test
    fun tillingAndPlantingRules() {
        assertTrue(Farming.canTill(Blocks.GRASS))
        assertTrue(Farming.canTill(Blocks.JUNGLE_GRASS))
        assertTrue(Farming.canTill(Blocks.DIRT))
        assertFalse(Farming.canTill(Blocks.SAND))
        assertFalse(Farming.canTill(Blocks.STONE))
        assertEquals(Blocks.BERRY_CROP_1, Farming.cropForSeed(Items.BERRY_SEEDS))
        assertEquals(Blocks.WHEAT_CROP_1, Farming.cropForSeed(Items.WHEAT_SEEDS))
        assertNull(Farming.cropForSeed(Items.BERRY))
        assertTrue(Items.isHoe(Items.WOOD_HOE))
        assertTrue(Items.isTool(Items.STONE_HOE))
        assertEquals(60, Items.maxDurability(Items.WOOD_HOE))
        assertEquals(140, Items.maxDurability(Items.STONE_HOE))
        assertTrue(
            Items.digMultiplier(Items.STONE_HOE, Blocks.DIRT) >
                Items.digMultiplier(Items.WOOD_HOE, Blocks.DIRT)
        )
    }

    @Test
    fun moistureAndGrowthRules() {
        assertTrue(Farming.isMoist(true, raining = false, exposed = false))
        assertTrue(Farming.isMoist(false, raining = true, exposed = true))
        assertFalse(Farming.isMoist(false, raining = true, exposed = false))
        assertFalse(Farming.isMoist(false, raining = false, exposed = true))
        // Wet soil grows about twice as fast as dry soil.
        assertTrue(
            Farming.growthChance(moist = true, raining = false) >=
                Farming.growthChance(moist = false, raining = false) * 1.9f
        )
        assertTrue(Farming.shouldGrow(0.1f, moist = false, raining = false))
        assertFalse(Farming.shouldGrow(0.9f, moist = true, raining = true))
        assertEquals(Blocks.WHEAT_CROP_2, Farming.nextStage(Blocks.WHEAT_CROP_1))
        assertEquals(Blocks.WHEAT_CROP_3, Farming.nextStage(Blocks.WHEAT_CROP_2))
        assertEquals(Blocks.WHEAT_CROP_3, Farming.nextStage(Blocks.WHEAT_CROP_3))
        assertEquals(3, Farming.stageOf(Blocks.BERRY_CROP_3))
        assertEquals(0, Farming.stageOf(Blocks.DIRT))
    }

    @Test
    fun seedDropsAndHarvestYields() {
        assertEquals(Items.WHEAT_SEEDS, Farming.seedDropFor(Blocks.GRASS, 0.1f))
        assertNull(Farming.seedDropFor(Blocks.GRASS, 0.9f))
        assertEquals(
            Items.BERRY_SEEDS, Farming.seedDropFor(Blocks.BERRY_BUSH, 0.1f)
        )
        assertNull(Farming.seedDropFor(Blocks.STONE, 0.0f))

        assertEquals(
            mapOf(Items.BERRY to 2, Items.BERRY_SEEDS to 1),
            Farming.digYield(Blocks.BERRY_CROP_3)
        )
        assertEquals(
            mapOf(Items.WHEAT to 1, Items.WHEAT_SEEDS to 1),
            Farming.digYield(Blocks.WHEAT_CROP_3)
        )
        assertEquals(
            mapOf(Items.WHEAT_SEEDS to 1),
            Farming.digYield(Blocks.WHEAT_CROP_1)
        )
        assertEquals(
            mapOf(Items.BERRY to 2), Farming.harvestYield(Blocks.BERRY_CROP_3)
        )
        assertEquals(Blocks.BERRY_CROP_2, Farming.afterHarvest(Blocks.BERRY_CROP_3))
        assertEquals(Blocks.WHEAT_CROP_1, Farming.afterHarvest(Blocks.WHEAT_CROP_3))
    }

    @Test
    fun farmingBlocksAreStatesNotBagItems() {
        assertTrue(Blocks.FARMLAND_DRY.toInt() !in Blocks.PLACEABLE)
        assertTrue(Blocks.BERRY_CROP_3.toInt() !in Blocks.PLACEABLE)
        assertEquals(Blocks.DIRT.toInt(), Drops.yieldFor(Blocks.FARMLAND_WET))
        assertEquals(Items.BERRY, Drops.yieldFor(Blocks.BERRY_CROP_3))
        assertEquals(Items.WHEAT_SEEDS, Drops.yieldFor(Blocks.WHEAT_CROP_2))
        assertFalse(Blocks.isSolid(Blocks.WHEAT_CROP_3))
        assertTrue(Blocks.isSolid(Blocks.FARMLAND_DRY))
        assertTrue(Blocks.isShape(Blocks.BERRY_CROP_2))
        // Starter kit carries seeds; old inventory strings still decode.
        val inv = Inventory().apply { resetStarter() }
        assertEquals(4, inv.count(Items.BERRY_SEEDS))
        assertEquals(8, inv.count(Items.WHEAT_SEEDS))
        val old = Inventory()
        assertTrue(old.decode("1:16,101:4"))
        assertEquals(16, old.count(Blocks.GRASS.toInt()))
        assertEquals(0, old.count(Items.WHEAT_SEEDS))
    }

    @Test
    fun cropsSurviveChunkUnloadThroughEdits() {
        val world = World(777L, generatorVersion = 2)
        world.ensureChunk(0, 0)
        world.set(3, 30, 3, Blocks.FARMLAND_WET)
        world.set(3, 31, 3, Blocks.WHEAT_CROP_2)
        world.unloadChunk(0, 0)
        world.ensureChunk(0, 0)
        assertEquals(Blocks.FARMLAND_WET, world.get(3, 30, 3))
        assertEquals(Blocks.WHEAT_CROP_2, world.get(3, 31, 3))
        // Encoded edits round-trip into a fresh world (save compatibility).
        val bytes = world.encodeEdits()
        val restored = World(777L, generatorVersion = 2)
        assertTrue(restored.applyEncoded(bytes))
        restored.ensureChunk(0, 0)
        assertEquals(Blocks.WHEAT_CROP_2, restored.get(3, 31, 3))
    }
}
