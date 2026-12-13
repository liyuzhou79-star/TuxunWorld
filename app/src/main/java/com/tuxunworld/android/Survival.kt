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

    /** Sleeping is allowed in the monster night window. */
    fun canSleep(timeOfDay: Float): Boolean = isNight(timeOfDay)

    /** Morning time the player wakes up at after sleeping. */
    const val WAKE_TIME = 0.03f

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

/**
 * Minimap coordinate maths (pure, unit tested). The map samples a square
 * of [SIZE] x [SIZE] block columns centred on the player; north (-Z) is
 * up, east (+X) is right.
 */
object Minimap {
    const val RADIUS = 32
    const val SIZE = RADIUS * 2 + 1

    /** Map cell column for a world x relative to the player block. */
    fun cellX(worldX: Int, playerBlockX: Int): Int = worldX - playerBlockX + RADIUS

    /** Map cell row for a world z relative to the player block. */
    fun cellZ(worldZ: Int, playerBlockZ: Int): Int = worldZ - playerBlockZ + RADIUS

    fun inside(cell: Int): Boolean = cell in 0 until SIZE

    /**
     * Marker cell for a target (spawn / bed), clamped to the map edge so
     * a far-away home still shows as a flag on the border.
     */
    fun markerCell(target: Int, playerBlock: Int): Int =
        (target - playerBlock + RADIUS).coerceIn(0, SIZE - 1)

    /** True when the target is actually inside the sampled square. */
    fun markerInside(targetX: Int, targetZ: Int, px: Int, pz: Int): Boolean =
        inside(cellX(targetX, px)) && inside(cellZ(targetZ, pz))

    /**
     * Player arrow angle on the map (radians, 0 = pointing up/north,
     * clockwise). Game yaw 0 faces -Z (north), yaw grows toward +X.
     */
    fun arrowAngle(yaw: Float): Float = yaw

    /** Next minimap size mode on tap: 1 small <-> 2 large (0 = off). */
    fun nextMode(mode: Int): Int = if (mode == 2) 1 else 2
}
