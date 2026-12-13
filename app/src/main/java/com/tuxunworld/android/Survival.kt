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

    /** Attack telegraph: arms raise + warning sound before damage. */
    const val MONSTER_WINDUP_SECONDS = 0.45f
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
    fun attackDamage(item: Int): Int {
        val base = when (Enchants.baseItem(item)) {
            Items.IRON_PICK, Items.IRON_AXE -> 8
            Items.STONE_PICK, Items.STONE_AXE -> 6
            Items.IRON_HOE -> 5
            Items.WOOD_PICK, Items.WOOD_AXE, Items.STONE_HOE -> 4
            Items.WOOD_HOE -> 3
            else -> 2
        }
        // 锋芒 (v1.19.0) adds on top of the tool's own damage.
        return base + Enchants.damageBonus(item)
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

    enum class Biome { PLAINS, DESERT, SNOW, JUNGLE, RAINFOREST }

    /**
     * Biome from a temperature value in 0..1 (low-frequency noise) and
     * terrain height. High ground is always snowy; hot lowlands become
     * desert; cold lowlands become snow fields.
     */
    fun biomeFor(temperature: Float, height: Int, seaLevel: Int): Biome =
        biomeFor(temperature, 0.5f, height, seaLevel)

    /**
     * Biome from temperature + humidity (both 0..1) and height.
     * Hot + wet = jungle, hot + dry = desert, cold = snow.
     */
    fun biomeFor(
        temperature: Float, humidity: Float, height: Int, seaLevel: Int,
        snowHeight: Int = 30
    ): Biome {
        if (height >= snowHeight) return Biome.SNOW
        if (height <= seaLevel + 1) return Biome.PLAINS // shores stay sandy
        return when {
            temperature > 0.56f && humidity > 0.56f -> Biome.JUNGLE
            temperature > 0.68f -> Biome.DESERT
            temperature < 0.32f -> Biome.SNOW
            else -> Biome.PLAINS
        }
    }

    /**
     * Generator v8 biome (v1.24.0): the hottest, wettest lowlands are
     * rainforest, distinct from the merely hot-wet jungle. Older
     * generators keep [biomeFor] so their worlds never change.
     */
    fun biomeForV8(
        temperature: Float, humidity: Float, height: Int, seaLevel: Int,
        snowHeight: Int = 30
    ): Biome {
        if (height >= snowHeight) return Biome.SNOW
        if (height <= seaLevel + 1) return Biome.PLAINS
        return when {
            temperature > 0.64f && humidity > 0.66f -> Biome.RAINFOREST
            temperature > 0.54f && humidity > 0.54f -> Biome.JUNGLE
            temperature > 0.68f -> Biome.DESERT
            temperature < 0.32f -> Biome.SNOW
            else -> Biome.PLAINS
        }
    }

    // ---- ember beast (v1.20.0, star-sand dimension) ----
    const val EMBER_BEAST_MAX_HEALTH = 18
    const val EMBER_BEAST_DAMAGE = 4
    const val EMBER_BEAST_SPEED = 2.2f
    /** No ember beasts spawn within this radius of the platform. */
    const val EMBER_BEAST_SAFE_RADIUS = 20f
    /** Lava burn: damage per tick while standing in lava. */
    const val LAVA_DAMAGE = 3
    const val LAVA_TICK_SECONDS = 0.7f

    // ---- jumper monster (v1.0.0) ----
    const val JUMPER_MAX_HEALTH = 8
    const val JUMPER_DAMAGE = 2
    const val JUMPER_HOP_VY = 8.4f
    const val JUMPER_HOP_SPEED = 5.2f
    const val JUMPER_HOP_PAUSE = 0.55f

    /** Horizontal hop velocity toward a target offset (pure, tested). */
    fun hopVelocity(dx: Float, dz: Float): FloatArray {
        val len = kotlin.math.sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
        val speed = JUMPER_HOP_SPEED.coerceAtMost(len * 1.4f)
        return floatArrayOf(dx / len * speed, dz / len * speed)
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
    /** Blocks per map cell (v1.24.0): the minimap now spans
     *  193x193 blocks instead of 65x65, same 65x65 cells. */
    const val STEP = 3
    const val WORLD_RADIUS = RADIUS * STEP

    fun cellForOffset(offsetBlocks: Int): Int =
        RADIUS + offsetBlocks / STEP

    /** Map cell column for a world x relative to the player block. */
    fun cellX(worldX: Int, playerBlockX: Int): Int =
        cellForOffset(worldX - playerBlockX)

    /** Map cell row for a world z relative to the player block. */
    fun cellZ(worldZ: Int, playerBlockZ: Int): Int =
        cellForOffset(worldZ - playerBlockZ)

    fun inside(cell: Int): Boolean = cell in 0 until SIZE

    /**
     * Marker cell for a target (spawn / bed), clamped to the map edge so
     * a far-away home still shows as a flag on the border.
     */
    fun markerCell(target: Int, playerBlock: Int): Int =
        cellForOffset(target - playerBlock).coerceIn(0, SIZE - 1)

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

/**
 * Hunger rules (v1.0.0, pure logic): 20 points, sprinting / digging /
 * regenerating cost hunger, low hunger blocks sprint and regeneration,
 * empty hunger slowly drains health but never kills (floor 2).
 */
object Hunger {
    const val MAX = 20f
    const val SPRINT_MIN = 6f
    const val REGEN_MIN = 18f
    const val STARVE_FLOOR_HEALTH = 2
    const val SPRINT_COST_PER_SECOND = 1f / 12f
    const val DIG_COST = 0.08f
    const val REGEN_COST = 0.7f
    const val PASSIVE_COST_PER_SECOND = 1f / 240f
    const val STARVE_TICK_SECONDS = 4f

    fun canSprint(hunger: Float, creative: Boolean): Boolean =
        creative || hunger > SPRINT_MIN

    fun canRegen(hunger: Float, creative: Boolean): Boolean =
        creative || hunger >= REGEN_MIN

    /** Health after one starvation tick (never below the floor). */
    fun starveHealth(health: Int): Int =
        maxOf(STARVE_FLOOR_HEALTH, health - 1)

    fun displayPoints(hunger: Float): Int =
        kotlin.math.ceil(hunger.coerceIn(0f, MAX)).toInt()

    /** Eating result: new hunger, or null when already full. */
    fun eat(hunger: Float, restore: Float): Float? {
        if (hunger >= MAX - 0.01f) return null
        return (hunger + restore).coerceAtMost(MAX)
    }
}

/**
 * Swimming vertical control (v1.24.0): hold down to dive, hold jump
 * to rise, hold neither to drift up and float at the surface. The
 * old code always buoyed the player up, so the down button did
 * nothing underwater and diving was impossible.
 */
object Swim {
    const val DIVE_SPEED = -3.2f
    const val RISE_SPEED = 4.4f
    const val DRIFT_UP_SPEED = 2.2f
    const val FLOAT_SPEED = 0.35f

    fun targetVy(downHeld: Boolean, jumpHeld: Boolean, headInWater: Boolean): Float =
        when {
            downHeld && !jumpHeld -> DIVE_SPEED
            jumpHeld && !downHeld -> RISE_SPEED
            headInWater -> DRIFT_UP_SPEED
            else -> FLOAT_SPEED
        }
}
