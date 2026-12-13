package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V14Test {
    @Test
    fun precipitationFormFollowsBiome() {
        val w = WeatherSystem(1)
        assertEquals(
            WeatherSystem.Kind.SNOW, w.formFor(Survival.Biome.SNOW)
        )
        assertEquals(
            WeatherSystem.Kind.CLEAR, w.formFor(Survival.Biome.DESERT)
        )
        assertEquals(
            WeatherSystem.Kind.RAIN, w.formFor(Survival.Biome.PLAINS)
        )
        assertEquals(
            WeatherSystem.Kind.RAIN, w.formFor(Survival.Biome.JUNGLE)
        )
    }

    @Test
    fun disabledWeatherStaysClear() {
        val w = WeatherSystem(2)
        repeat(2000) {
            assertEquals(
                WeatherSystem.Kind.CLEAR,
                w.tick(1f, Survival.Biome.PLAINS, enabled = false)
            )
        }
        assertEquals(0f, w.intensity, 0.001f)
        assertEquals(0f, w.fogBonus(), 0.001f)
    }

    @Test
    fun weatherCyclesToRainAndBack() {
        val w = WeatherSystem(3)
        var sawRain = false
        var sawClearAfterRain = false
        repeat(3000) {
            val k = w.tick(1f, Survival.Biome.PLAINS, enabled = true)
            if (k == WeatherSystem.Kind.RAIN && w.intensity > 0.9f) {
                sawRain = true
                assertTrue(w.fogBonus() > 0.005f)
                assertTrue(w.skyDim() < 0.75f)
            }
            if (sawRain && k == WeatherSystem.Kind.CLEAR) {
                sawClearAfterRain = true
            }
        }
        assertTrue(sawRain)
        assertTrue(sawClearAfterRain)
    }

    @Test
    fun desertNeverRains() {
        val w = WeatherSystem(4)
        repeat(3000) {
            assertEquals(
                WeatherSystem.Kind.CLEAR,
                w.tick(1f, Survival.Biome.DESERT, enabled = true)
            )
        }
    }

    @Test
    fun animalSpawnRules() {
        assertTrue(Animals.canSpawnIn(Survival.Biome.PLAINS))
        assertTrue(Animals.canSpawnIn(Survival.Biome.JUNGLE))
        // v1.25.0 density: desert/snow have rabbits now; only
        // volcano/cave/reef stay empty.
        assertTrue(Animals.canSpawnIn(Survival.Biome.DESERT))
        assertTrue(Animals.canSpawnIn(Survival.Biome.SNOW))
        assertTrue(Animals.canSpawnIn(Survival.Biome.VOLCANO)) // v1.38.0 lava beast
        assertTrue(Animals.spawnWindow(0.2f))
        assertFalse(Animals.spawnWindow(0.7f)) // monster night
    }

    @Test
    fun fleeDirectionPointsAway() {
        val d = Animals.fleeDirection(10f, 0f, 0f, 0f)
        assertEquals(1f, d[0], 0.001f)
        assertEquals(0f, d[1], 0.001f)
        val d2 = Animals.fleeDirection(0f, -5f, 0f, 0f)
        assertEquals(-1f, d2[1], 0.001f)
        val d3 = Animals.fleeDirection(3f, 3f, 3f, 3f)
        assertEquals(1f, d3[0], 0.001f)
    }

    @Test
    fun animalLoot() {
        assertEquals(Blocks.WOOL.toInt(), Animals.lootFor(Animals.SHEEP))
        assertEquals(Items.BERRY, Animals.lootFor(Animals.CHICKEN))
        assertEquals("羊毛", Blocks.NAMES[Blocks.WOOL])
    }
}
