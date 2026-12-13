package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.0: hunger, food, jumper monster, jungle biome. */
class V10Test {

    @Test
    fun hungerGatesSprintAndRegen() {
        assertTrue(Hunger.canSprint(20f, creative = false))
        assertTrue(Hunger.canSprint(6.5f, creative = false))
        assertFalse(Hunger.canSprint(6f, creative = false))
        assertFalse(Hunger.canSprint(0f, creative = false))
        assertTrue(Hunger.canSprint(0f, creative = true))
        assertTrue(Hunger.canRegen(18f, creative = false))
        assertFalse(Hunger.canRegen(17.9f, creative = false))
        assertTrue(Hunger.canRegen(0f, creative = true))
    }

    @Test
    fun starvingNeverKills() {
        assertEquals(19, Hunger.starveHealth(20))
        assertEquals(2, Hunger.starveHealth(3))
        assertEquals(2, Hunger.starveHealth(2))
        assertEquals(2, Hunger.starveHealth(1))
    }

    @Test
    fun eatingRestoresAndFullRefuses() {
        assertEquals(14f, Hunger.eat(10f, Items.foodValue(Items.BERRY))!!, 0.001f)
        assertEquals(20f, Hunger.eat(15f, Items.foodValue(Items.BERRY_BREAD))!!, 0.001f)
        assertNull(Hunger.eat(20f, 4f))
        assertEquals(4f, Items.foodValue(Items.BERRY), 0.001f)
        assertEquals(10f, Items.foodValue(Items.BERRY_BREAD), 0.001f)
        assertTrue(Items.isFood(Items.BERRY))
        assertFalse(Items.isFood(Items.STICK))
        assertEquals(20, Hunger.displayPoints(19.2f))
        assertEquals(0, Hunger.displayPoints(0f))
    }

    @Test
    fun berryBreadRecipeAndBushDrop() {
        val recipe = Crafting.RECIPES.first { it.result == Items.BERRY_BREAD }
        assertEquals(3, recipe.cost[Items.BERRY])
        val inv = Inventory()
        inv.add(Items.BERRY, 3)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(1, inv.count(Items.BERRY_BREAD))
        assertEquals(Items.BERRY, Drops.yieldFor(Blocks.BERRY_BUSH))
        assertEquals(Blocks.DIRT.toInt(), Drops.yieldFor(Blocks.JUNGLE_GRASS))
    }

    @Test
    fun jumperHopVelocityPointsAtPlayer() {
        val v = Survival.hopVelocity(10f, 0f)
        assertTrue(v[0] > 0f)
        assertEquals(0f, v[1], 0.001f)
        assertTrue(v[0] <= Survival.JUMPER_HOP_SPEED + 0.001f)
        val close = Survival.hopVelocity(0.5f, 0f)
        assertTrue(close[0] < v[0]) // short hop when close
        assertTrue(Survival.JUMPER_MAX_HEALTH < Survival.MONSTER_MAX_HEALTH)
        assertTrue(Survival.JUMPER_DAMAGE < Survival.MONSTER_DAMAGE)
    }

    @Test
    fun jungleNeedsHeatAndHumidity() {
        val sea = World.SEA
        assertEquals(
            Survival.Biome.JUNGLE,
            Survival.biomeFor(0.8f, 0.8f, sea + 5, sea)
        )
        assertEquals(
            Survival.Biome.DESERT,
            Survival.biomeFor(0.8f, 0.2f, sea + 5, sea)
        )
        assertEquals(
            Survival.Biome.SNOW,
            Survival.biomeFor(0.2f, 0.8f, sea + 5, sea)
        )
        assertEquals(
            Survival.Biome.PLAINS,
            Survival.biomeFor(0.5f, 0.5f, sea + 5, sea)
        )
        // Shores and high mountains keep their old rules.
        assertEquals(
            Survival.Biome.PLAINS,
            Survival.biomeFor(0.9f, 0.9f, sea + 1, sea)
        )
        assertEquals(
            Survival.Biome.SNOW,
            Survival.biomeFor(0.9f, 0.9f, 35, sea)
        )
    }

    @Test
    fun hungerSaveRoundTripAndOldDefault() {
        val meta = SaveMeta(hunger = 7.5f)
        val loaded = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals(7.5f, loaded.hunger, 0.001f)
        val old = SaveStore.decodeMeta("name=世界\nseed=1\n")
        assertEquals(20f, old.hunger, 0.001f)
    }

    @Test
    fun jungleExistsInWorld() {
        val world = World(20261213L)
        var jungle = 0
        var desert = 0
        var snow = 0
        for (z in -600..600 step 8) {
            for (x in -600..600 step 8) {
                when (world.biomeAt(x, z)) {
                    Survival.Biome.JUNGLE -> jungle++
                    Survival.Biome.DESERT -> desert++
                    Survival.Biome.SNOW -> snow++
                    else -> Unit
                }
            }
        }
        assertTrue("jungle=$jungle", jungle > 20)
        assertTrue("desert=$desert", desert > 20)
        assertTrue("snow=$snow", snow > 20)
    }
}
