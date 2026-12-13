package com.tuxunworld.android

import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Weather as pure logic (unit tested, v1.4.0): clear / rain / snow cycle.
 * Precipitation form follows the biome the player stands in — snow country
 * snows, desert stays dry, everywhere else rains. The renderer draws the
 * particles and fog; this class only decides what falls and how strongly.
 */
class WeatherSystem(seed: Long = 20261213L) {
    enum class Kind { CLEAR, RAIN, SNOW }

    var kind: Kind = Kind.CLEAR
        private set

    /** 0..1 fade-in/out of precipitation so changes are gradual. */
    var intensity: Float = 0f
        private set

    private val rnd = Random(seed)
    private var timer = 90f + rnd.nextFloat() * 120f // first rain comes soon-ish
    private var precipitating = false

    fun reset() {
        kind = Kind.CLEAR
        intensity = 0f
        precipitating = false
        timer = 90f + rnd.nextFloat() * 120f
    }

    /** Precipitation form for a biome; desert never precipitates. */
    fun formFor(biome: Survival.Biome): Kind = when (biome) {
        Survival.Biome.DESERT -> Kind.CLEAR
        Survival.Biome.SNOW -> Kind.SNOW
        else -> Kind.RAIN
    }

    /**
     * Advance the cycle. [enabled] false forces clear skies immediately.
     * Returns the kind to render this frame.
     */
    fun tick(dt: Float, biome: Survival.Biome, enabled: Boolean): Kind {
        if (!enabled) {
            precipitating = false
            timer = 90f + rnd.nextFloat() * 120f
            intensity = (intensity - dt * 0.5f).coerceAtLeast(0f)
            kind = if (intensity > 0.02f) kind else Kind.CLEAR
            return kind
        }
        timer -= dt
        if (timer <= 0f) {
            precipitating = !precipitating
            // Rainforest (v1.24.0): rain comes far more often and
            // lasts longer; desert still never precipitates.
            val rainforest = biome == Survival.Biome.RAINFOREST
            timer = if (precipitating) {
                if (rainforest) 90f + rnd.nextFloat() * 90f
                else 45f + rnd.nextFloat() * 55f
            } else {
                if (rainforest) 45f + rnd.nextFloat() * 60f
                else 150f + rnd.nextFloat() * 150f
            }
        }
        val form = if (precipitating) formFor(biome) else Kind.CLEAR
        if (form == Kind.CLEAR) {
            intensity = (intensity - dt * 0.25f).coerceAtLeast(0f)
            if (intensity <= 0.02f) kind = Kind.CLEAR
        } else {
            kind = form
            intensity = (intensity + dt * 0.25f).coerceAtMost(1f)
        }
        return kind
    }

    /** Extra fog density from precipitation (rain thicker than snow). */
    fun fogBonus(): Float = when (kind) {
        Kind.RAIN -> 0.010f * intensity
        Kind.SNOW -> 0.006f * intensity
        Kind.CLEAR -> 0f
    }

    /** Sky darkening factor 0..1 multiplied into daylight colour. */
    fun skyDim(): Float = when (kind) {
        Kind.RAIN -> 1f - 0.38f * intensity
        Kind.SNOW -> 1f - 0.18f * intensity
        Kind.CLEAR -> 1f
    }

    fun label(): String = when (kind) {
        Kind.RAIN -> "雨天"
        Kind.SNOW -> "雪天"
        Kind.CLEAR -> "晴天"
    }
}

/**
 * Passive animals (v1.4.0): original blocky sheep and chickens that wander
 * grassland by day and flee when hit. Pure decision helpers, unit tested.
 */
object Animals {
    const val SHEEP = 0
    const val CHICKEN = 1
    const val PARROT = 2
    const val FROG = 3
    const val MAX_ANIMALS = 6
    const val SHEEP_HEALTH = 8
    const val CHICKEN_HEALTH = 4
    const val WANDER_SPEED = 1.1f
    const val FLEE_SPEED = 3.6f
    const val FLEE_SECONDS = 2.5f

    /** Animals only spawn on friendly biomes (not desert, not snow). */
    fun canSpawnIn(biome: Survival.Biome): Boolean =
        biome == Survival.Biome.PLAINS || biome == Survival.Biome.JUNGLE ||
            biome == Survival.Biome.RAINFOREST

    /** Daytime window for animal spawning (not the monster night). */
    fun spawnWindow(timeOfDay: Float): Boolean = !Survival.isNight(timeOfDay)

    /**
     * Unit flee direction away from the attacker at ([fromX], [fromZ]).
     * Falls back to +X when standing exactly on the attacker.
     */
    fun fleeDirection(
        x: Float, z: Float, fromX: Float, fromZ: Float
    ): FloatArray {
        val dx = x - fromX
        val dz = z - fromZ
        val len = sqrt(dx * dx + dz * dz)
        if (len < 0.01f) return floatArrayOf(1f, 0f)
        return floatArrayOf(dx / len, dz / len)
    }

    /** Loot item id dropped by an animal kind. */
    fun lootFor(kind: Int): Int = when (kind) {
        SHEEP -> Blocks.WOOL.toInt()
        PARROT -> Blocks.RAIN_FLOWER.toInt()
        FROG -> Items.BERRY
        else -> Items.BERRY
    }
}
