package com.tuxunworld.android

import kotlin.math.max

/**
 * Survival rules as pure logic (unit tested): health, fall damage,
 * drowning, regeneration, monster combat and biome classification.
 * The renderer applies these numbers; creative mode skips them all.
 */
object Survival {
    const val MAX_HEALTH = 20

    /** Seconds of air underwater before drowning starts. */
    const val AIR_SECONDS = 12f

    /** Seconds between drowning damage ticks. */
    const val DROWN_TICK_SECONDS = 1f
    const val DROWN_DAMAGE = 2

    /** Quiet seconds after the last hurt before health regenerates. */
    const val REGEN_DELAY_SECONDS = 6f

    /** Seconds per regenerated health point. */
    const val REGEN_INTERVAL_SECONDS = 2.5f

    const val MONSTER_MAX_HEALTH = 12
    const val MONSTER_DAMAGE = 3
    const val MONSTER_ATTACK_COOLDOWN = 1.1f
    const val MONSTER_SPEED = 2.6f
    const val MAX_MONSTERS = 6

    /**
     * Fall damage from landing speed (blocks/second downward).
     * Gentle landings (jumping, small hops) are free; damage grows
     * roughly one point per extra block of fall height.
     */
    fun fallDamage(landSpeed: Float): Int {
        val speed = -landSpeed // vy is negative while falling
        if (speed <= 13f) return 0
        return max(1, ((speed - 13f) * 0.55f).toInt())
    }

    /** Player attack damage by held item (tools hit harder). */
    fun attackDamage(item: Int): Int = when (item) {
        Items.STONE_PICK, Items.STONE_AXE -> 6
        Items.WOOD_PICK, Items.WOOD_AXE -> 4
        Items.STICK -> 2
        else -> 2
    }

    /** True during the night window when monsters may spawn. */
    fun isNight(timeOfDay: Float): Boolean =
        timeOfDay >= 0.55f && timeOfDay < 0.95f

    /** True when daylight is strong enough for monsters to burn away. */
    fun isDaytime(timeOfDay: Float): Boolean =
        timeOfDay in 0.02f..0.48f

    enum class Biome { PLAINS, DESERT, SNOW }

    /**
     * Biome from a temperature value in 0..1 (low-frequency noise) and
     * terrain height. High ground is always snowy; hot lowlands become
     * desert; cold lowlands become snow fields.
     */
    fun biomeFor(temperature: Float, height: Int, seaLevel: Int): Biome {
        if (height >= 30) return Biome.SNOW
        if (height <= seaLevel + 1) return Biome.PLAINS // shores stay sandy
        return when {
            temperature > 0.68f -> Biome.DESERT
            temperature < 0.32f -> Biome.SNOW
            else -> Biome.PLAINS
        }
    }
}
