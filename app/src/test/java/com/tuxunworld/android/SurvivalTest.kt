package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurvivalTest {
    @Test
    fun gentleLandingsAreFree() {
        assertEquals(0, Survival.fallDamage(0f))
        assertEquals(0, Survival.fallDamage(-8.9f)) // normal jump landing
        assertEquals(0, Survival.fallDamage(-13f))
    }

    @Test
    fun hardFallsHurtMore() {
        val small = Survival.fallDamage(-16f)
        val big = Survival.fallDamage(-30f)
        assertTrue(small >= 1)
        assertTrue(big > small)
        assertTrue(Survival.fallDamage(-44f) >= Survival.MAX_HEALTH / 2)
    }

    @Test
    fun toolsHitHarderThanHands() {
        assertTrue(
            Survival.attackDamage(Items.STONE_AXE) >
                Survival.attackDamage(Items.WOOD_AXE)
        )
        assertTrue(
            Survival.attackDamage(Items.WOOD_PICK) >
                Survival.attackDamage(Blocks.GRASS.toInt())
        )
    }

    @Test
    fun nightWindow() {
        assertFalse(Survival.isNight(0.25f)) // noon
        assertTrue(Survival.isNight(0.75f)) // midnight
        assertFalse(Survival.isNight(0.0f)) // sunrise
        assertTrue(Survival.isDaytime(0.25f))
        assertFalse(Survival.isDaytime(0.75f))
    }

    @Test
    fun biomesByTemperatureAndHeight() {
        assertEquals(
            Survival.Biome.DESERT, Survival.biomeFor(0.9f, 20, 15)
        )
        assertEquals(
            Survival.Biome.SNOW, Survival.biomeFor(0.1f, 20, 15)
        )
        assertEquals(
            Survival.Biome.PLAINS, Survival.biomeFor(0.5f, 20, 15)
        )
        // Mountains are snowy even in hot country.
        assertEquals(
            Survival.Biome.SNOW, Survival.biomeFor(0.95f, 34, 15)
        )
        // Shores stay plains (sandy) everywhere.
        assertEquals(
            Survival.Biome.PLAINS, Survival.biomeFor(0.95f, 16, 15)
        )
    }
}
