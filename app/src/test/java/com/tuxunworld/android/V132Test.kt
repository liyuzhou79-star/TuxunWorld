package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.32.0: weather deepening + three ecosystem animals. */
class V132Test {

    @Test
    fun thunderAndFogChancesFollowBiome() {
        val w = WeatherSystem(11)
        assertTrue(
            w.thunderChance(Survival.Biome.RAINFOREST) >
                w.thunderChance(Survival.Biome.PLAINS)
        )
        assertTrue(w.thunderChance(Survival.Biome.PLAINS) > 0f)
        assertEquals(0f, w.thunderChance(Survival.Biome.SNOW), 0f)
        assertEquals(0f, w.thunderChance(Survival.Biome.DESERT), 0f)
        assertTrue(
            w.fogChance(Survival.Biome.WETLAND) >
                w.fogChance(Survival.Biome.PLAINS)
        )
        assertEquals(0f, w.fogChance(Survival.Biome.DESERT), 0f)
        assertEquals(0f, w.fogChance(Survival.Biome.VOLCANO), 0f)
        assertEquals(0f, w.fogChance(Survival.Biome.CANYON), 0f)
    }

    @Test
    fun desertAndSnowNeverThunderOrFogInDesert() {
        val desert = WeatherSystem(12)
        repeat(20000) {
            assertEquals(
                WeatherSystem.Kind.CLEAR,
                desert.tick(1f, Survival.Biome.DESERT, true)
            )
        }
        val snow = WeatherSystem(13)
        var sawSnow = false
        repeat(20000) {
            val k = snow.tick(1f, Survival.Biome.SNOW, true)
            assertTrue(k != WeatherSystem.Kind.THUNDER)
            assertTrue(k != WeatherSystem.Kind.RAIN)
            if (k == WeatherSystem.Kind.SNOW) sawSnow = true
        }
        assertTrue(sawSnow)
    }

    @Test
    fun rainforestGetsThunderLightningAndDelayedThunder() {
        val w = WeatherSystem(14)
        var sawThunder = false
        var sawFlash = false
        var thunderSounds = 0
        var rainEpisodes = 0
        var wasPrecip = false
        var sinceThunder = 999
        repeat(60000) {
            val k = w.tick(0.5f, Survival.Biome.RAINFOREST, true)
            val precip = k == WeatherSystem.Kind.RAIN ||
                k == WeatherSystem.Kind.THUNDER
            if (precip && !wasPrecip) rainEpisodes++
            wasPrecip = precip
            if (k == WeatherSystem.Kind.THUNDER) {
                sawThunder = true
                assertTrue(w.rainLevel() > 0f)
                if (w.intensity > 0.6f) {
                    assertTrue(w.skyDim() < 0.75f)
                }
            }
            if (w.flash > 0.5f) sawFlash = true
            if (w.consumeThunder()) thunderSounds++
            // Flash starts only in thunder; it may linger a
            // fraction of a second past the episode end.
            if (k == WeatherSystem.Kind.THUNDER) sinceThunder = 0
            else sinceThunder++
            if (w.flash > 0.03f) {
                assertTrue(sinceThunder <= 2)
            }
        }
        assertTrue("thunder episode", sawThunder)
        assertTrue("lightning flash", sawFlash)
        assertTrue("delayed thunder sound", thunderSounds > 0)
        assertTrue(rainEpisodes > 10)
    }

    @Test
    fun wetlandGetsFogThickerThanRain() {
        val w = WeatherSystem(15)
        var sawFog = false
        var fogBonusMax = 0f
        var fogShrinkMin = 1f
        repeat(60000) {
            val k = w.tick(0.5f, Survival.Biome.WETLAND, true)
            if (k == WeatherSystem.Kind.FOG && w.intensity > 0.9f) {
                sawFog = true
                fogBonusMax = maxOf(fogBonusMax, w.fogBonus())
                fogShrinkMin = minOf(fogShrinkMin, w.fogShrink())
                assertEquals(0f, w.rainLevel(), 0.001f)
            }
        }
        assertTrue(sawFog)
        // Fog is thicker than full rain (0.010) and shrinks the
        // fog window far more than rain (0.75).
        assertTrue(fogBonusMax > 0.015f)
        assertTrue(fogShrinkMin < 0.55f)
    }

    @Test
    fun rainbowOnlyAfterDaytimeRain() {
        val day = WeatherSystem(16)
        var sawRainbow = false
        repeat(60000) {
            day.tick(0.5f, Survival.Biome.PLAINS, true, daylight = 1f)
            if (day.rainbow > 0.5f) sawRainbow = true
            assertTrue(day.rainbow in 0f..1f)
        }
        assertTrue(sawRainbow)
        val night = WeatherSystem(16)
        repeat(60000) {
            night.tick(0.5f, Survival.Biome.PLAINS, true, daylight = 0f)
            assertEquals(0f, night.rainbow, 0.001f)
        }
    }

    @Test
    fun disablingWeatherClearsEverything() {
        val w = WeatherSystem(17)
        repeat(4000) { w.tick(0.5f, Survival.Biome.RAINFOREST, true) }
        repeat(40) { w.tick(0.5f, Survival.Biome.RAINFOREST, false) }
        assertEquals(WeatherSystem.Kind.CLEAR, w.kind)
        assertEquals(0f, w.rainbow, 0.001f)
        assertEquals(0f, w.flash, 0.001f)
        assertFalse(w.consumeThunder())
        assertEquals(0f, w.rainLevel(), 0.001f)
    }

    @Test
    fun windStrengthFollowsWeather() {
        // Settle each system in a long episode and compare the
        // typical strength: thunder > rain > fog.
        fun typical(biome: Survival.Biome, want: WeatherSystem.Kind): Float {
            val w = WeatherSystem(18)
            var sum = 0f
            var n = 0
            repeat(120000) {
                val k = w.tick(0.5f, biome, true)
                if (k == want && w.intensity > 0.95f) {
                    sum += w.windStrength
                    n++
                }
                assertTrue(w.windStrength in 0f..1.05f)
                val len = kotlin.math.sqrt(
                    w.windX * w.windX + w.windZ * w.windZ
                )
                assertEquals(1f, len, 0.01f)
            }
            assertTrue("samples for $want", n > 50)
            return sum / n
        }
        val thunder = typical(
            Survival.Biome.RAINFOREST, WeatherSystem.Kind.THUNDER
        )
        val rain = typical(
            Survival.Biome.PLAINS, WeatherSystem.Kind.RAIN
        )
        val fog = typical(
            Survival.Biome.WETLAND, WeatherSystem.Kind.FOG
        )
        assertTrue("thunder $thunder > rain $rain", thunder > rain)
        assertTrue("rain $rain > fog $fog", rain > fog)
    }

    @Test
    fun newAnimalsLiveInTheirEcosystems() {
        assertEquals(
            Animals.CHERRY_PHEASANT, // v1.69.0 pheasant took <0.35
            Animals.kindFor(Survival.Biome.CHERRY, 0.2f)
        )
        // Maple woods gained the maple deer in v1.40.0; birds
        // still share the woods at higher rolls.
        assertEquals(
            Animals.MAPLE_SQUIRREL, // v1.59.0 squirrel took <0.35
            Animals.kindFor(Survival.Biome.MAPLE, 0.2f)
        )
        assertEquals(
            Animals.MAPLE_DEER, Animals.kindFor(Survival.Biome.MAPLE, 0.6f) // v1.59.0
        )
        assertEquals(
            Animals.RABBIT, Animals.kindFor(Survival.Biome.DESERT, 0.8f) // v1.67.0
        )
        assertEquals(
            Animals.OASIS_GERBIL, // gerbil took <0.35 in v1.65.0
            Animals.kindFor(Survival.Biome.OASIS, 0.2f)
        )
        assertEquals(
            Animals.GOAT, Animals.kindFor(Survival.Biome.CANYON, 0.8f) // goat, hyrax took <0.35 in v1.63.0
        )
        assertEquals(
            Animals.SNOW_YAK, Animals.kindFor(Survival.Biome.SNOW, 0.6f) // v1.69.0 reindeer share
        )
        assertEquals(
            Animals.GLACIER_SEAL, // seal took <0.35 in v1.65.0
            Animals.kindFor(Survival.Biome.GLACIER, 0.2f)
        )
        // Old residents keep their places.
        assertEquals(
            Animals.DUNE_FENNEC, Animals.kindFor(Survival.Biome.DESERT, 0.55f) // v1.67.0 camel took <0.35
        )
        assertEquals(
            Animals.MARMOT, Animals.kindFor(Survival.Biome.MEADOW, 0.5f) // marmot, pika took <0.35 in v1.63.0
        )
        assertEquals(
            Animals.MOSS_SLOTH, // v1.67.0 toucan took <0.35
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.6f)
        )
        // Every biome roll lands on a real kind.
        for (biome in Survival.Biome.values()) {
            var roll = 0f
            while (roll < 1f) {
                val kind = Animals.kindFor(biome, roll)
                assertTrue(kind in Animals.SHEEP..Animals.LAVA_SALAMANDER)
                roll += 0.01f
            }
        }
    }

    @Test
    fun newAnimalStatsAndLoot() {
        assertEquals(28, Animals.MAX_ANIMALS)
        assertTrue(Animals.herdSize(Animals.BIRD, 0.1f) >= 4)
        assertEquals(1, Animals.herdSize(Animals.LIZARD, 0.9f))
        assertEquals(1, Animals.herdSize(Animals.FOX, 0.9f))
        assertEquals(3, Animals.healthFor(Animals.BIRD))
        assertEquals(6, Animals.healthFor(Animals.FOX))
        assertEquals(
            Animals.SHEEP_HEALTH, Animals.healthFor(Animals.SHEEP)
        )
        assertEquals(
            Animals.CHICKEN_HEALTH, Animals.healthFor(Animals.CHICKEN)
        )
        assertTrue(
            Animals.wanderSpeed(Animals.LIZARD) >
                Animals.wanderSpeed(Animals.SHEEP)
        )
        assertTrue(
            Animals.fleeSpeed(Animals.BIRD) >
                Animals.fleeSpeed(Animals.SHEEP)
        )
        assertEquals(Items.BERRY_SEEDS, Animals.lootFor(Animals.BIRD))
        assertEquals(Items.BERRY, Animals.lootFor(Animals.LIZARD))
        assertEquals(
            Blocks.WOOL.toInt(), Animals.lootFor(Animals.FOX)
        )
    }
}
