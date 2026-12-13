package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.12.0 fishing state machine + iron tools. */
class V112Test {

    @Test
    fun fishingWaitAndRain() {
        assertEquals(Fishing.MIN_WAIT, Fishing.waitSeconds(0f, false), 0.001f)
        assertEquals(Fishing.MAX_WAIT, Fishing.waitSeconds(1f, false), 0.001f)
        assertTrue(
            Fishing.waitSeconds(0.5f, true) < Fishing.waitSeconds(0.5f, false)
        )
    }

    @Test
    fun biteWindowCatchEarlyAndLate() {
        val s = Fishing.Session()
        s.cast(0f, 15f, 0f, 0f, false) // 3s wait
        assertEquals(Fishing.Phase.WAITING, s.phase)
        // Too early.
        assertEquals(Fishing.Reel.TOO_EARLY, s.reel())
        assertEquals(Fishing.Phase.IDLE, s.phase)
        // Catch inside the window.
        s.cast(0f, 15f, 0f, 0f, false)
        var bite = false
        repeat(40) { if (s.tick(0.1f)) bite = true }
        assertTrue(bite)
        assertEquals(Fishing.Phase.BITING, s.phase)
        assertEquals(Fishing.Reel.CAUGHT, s.reel())
        // Too late: window expires.
        s.cast(0f, 15f, 0f, 0f, false)
        repeat(60) { s.tick(0.1f) }
        assertEquals(Fishing.Phase.IDLE, s.phase)
        assertEquals(Fishing.Reel.NONE, s.reel())
    }

    @Test
    fun ironToolsAndRecipes() {
        assertTrue(Items.isTool(Items.FISHING_ROD))
        assertTrue(Items.isHoe(Items.IRON_HOE))
        assertEquals(320, Items.maxDurability(Items.IRON_PICK))
        assertEquals(80, Items.maxDurability(Items.FISHING_ROD))
        assertTrue(
            Items.digMultiplier(Items.IRON_PICK, Blocks.IRON_ORE) >
                Items.digMultiplier(Items.STONE_PICK, Blocks.IRON_ORE)
        )
        assertTrue(Items.foodValue(Items.COOKED_FISH) >
            Items.foodValue(Items.RAW_FISH))
        val results = Crafting.RECIPES.map { it.result }
        for (item in listOf(
            Items.FISHING_ROD, Items.IRON_INGOT, Items.IRON_PICK,
            Items.IRON_AXE, Items.IRON_HOE, Items.COOKED_FISH
        )) {
            assertTrue("recipe for $item", item in results)
        }
        assertEquals("铁矿石", Blocks.NAMES[Blocks.IRON_ORE])
        assertEquals(39, Textures.tileFor(Blocks.IRON_ORE, 4))
    }
}
