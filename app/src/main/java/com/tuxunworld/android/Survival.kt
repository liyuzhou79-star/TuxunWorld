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
    const val MAX_MONSTERS = 14
    const val MONSTER_SPAWN_INTERVAL = 2.2f
    const val MONSTER_SPAWN_CANDIDATES = 4

    /**
     * Fall damage from landing speed (blocks/second downward).
     * Gentle landings (jumping, small hops) are free; damage grows
     * roughly one point per extra block of fall height.
     */
    inline fun fallDamage(landSpeed: Float): Int {
        val speed = -landSpeed // vy is negative while falling
        if (speed <= 13f) return 0
        return max(1, ((speed - 13f) * 0.55f).toInt())
    }

    /** Player attack damage by held item (tools hit harder). */
    inline fun attackDamage(item: Int): Int {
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
    inline fun isNight(timeOfDay: Float): Boolean =
        timeOfDay >= 0.55f && timeOfDay < 0.95f

    /** True when daylight is strong enough for monsters to burn away. */
    inline fun isDaytime(timeOfDay: Float): Boolean =
        timeOfDay in 0.02f..0.48f

    /** Sleeping is allowed in the monster night window. */
    inline fun canSleep(timeOfDay: Float): Boolean = isNight(timeOfDay)

    /** Morning time the player wakes up at after sleeping. */
    const val WAKE_TIME = 0.03f

    enum class Biome {
        PLAINS, DESERT, SNOW, JUNGLE, RAINFOREST,
        // Fifteen-ecosystem batch (v1.25.0, generator v9).
        MANGROVE, CHERRY, BAMBOO, MUSHROOM_ISLE, GLACIER, VOLCANO,
        CANYON, CAVE, REEF, OASIS, MAPLE, MEADOW, WETLAND,
        STONE_FOREST, STALACTITE
    }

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

    /**
     * Generator v9 ecosystem field (v1.25.0): fifteen new biomes
     * layered over temperature/humidity/height by three patch
     * noises (large ~220-block districts, medium ~90, rare ~420).
     * Climate gates keep incompatible biomes apart (glacier never
     * touches rainforest, volcano never in snow country); the
     * per-column jitter in chunk generation dithers borders into
     * transition bands. [exK] is the exaggeration factor: higher
     * levels widen canyons and raise volcano/stone-forest share.
     * CAVE and STALACTITE are underground overlays (see World
     * cave carving), never surface results here.
     */
    fun biomeForV9(
        temperature: Float, humidity: Float, height: Int,
        seaLevel: Int, snowHeight: Int,
        nEco: Float, nEco2: Float, nRare: Float, exK: Float
    ): Biome {
        val ex = exK.coerceIn(0f, 3.5f)
        return biomeForV9(
            temperature, humidity, height, seaLevel,
            snowHeight, nEco, nEco2, nRare,
            0.905f - 0.018f * ex, 0.030f + 0.016f * ex,
            0.865f - 0.028f * ex
        )
    }

    /** [biomeForV9] with thresholds precomputed
     *  (v2.3.0): World holds the three edges as
     *  fields; the decision is value for value. */
    fun biomeForV9(
        temperature: Float, humidity: Float, height: Int,
        seaLevel: Int, snowHeight: Int,
        nEco: Float, nEco2: Float, nRare: Float,
        volcanoEdge: Float, canyonBand: Float,
        stoneEdge: Float
    ): Biome {
        // Volcano cones first: warm rare districts, any height.
        if (nRare > volcanoEdge && temperature > 0.44f &&
            humidity < 0.72f
        ) {
            return Biome.VOLCANO
        }
        if (height >= snowHeight) {
            return when {
                temperature < 0.34f && nEco > 0.55f -> Biome.GLACIER
                temperature >= 0.46f && nEco > 0.45f -> Biome.MEADOW
                else -> Biome.SNOW
            }
        }
        if (height <= seaLevel + 1) {
            return when {
                nRare > 0.90f && humidity > 0.50f &&
                    temperature > 0.42f -> Biome.MUSHROOM_ISLE
                temperature > 0.56f && humidity > 0.52f &&
                    nEco > 0.52f -> Biome.REEF
                temperature > 0.58f && humidity > 0.62f &&
                    nEco2 > 0.42f -> Biome.MANGROVE
                humidity > 0.72f && temperature in 0.36f..0.68f ->
                    Biome.WETLAND
                temperature < 0.30f && nEco > 0.62f -> Biome.GLACIER
                else -> Biome.PLAINS
            }
        }
        // Canyon rift: a winding noise band, wider when exaggerated.
        if (kotlin.math.abs(nEco2 - 0.5f) < canyonBand &&
            temperature > 0.40f && height > seaLevel + 5
        ) {
            return Biome.CANYON
        }
        if (nEco > stoneEdge &&
            temperature in 0.38f..0.74f && height > seaLevel + 3
        ) {
            return Biome.STONE_FOREST
        }
        if (temperature > 0.64f && humidity > 0.66f) {
            return Biome.RAINFOREST
        }
        if (temperature > 0.68f) {
            return if (nEco2 > 0.80f && humidity > 0.30f) {
                Biome.OASIS
            } else {
                Biome.DESERT
            }
        }
        if (temperature > 0.54f && humidity > 0.54f) {
            return when {
                humidity > 0.60f && nEco > 0.46f -> Biome.BAMBOO
                humidity > 0.70f && height < seaLevel + 6 &&
                    nEco2 > 0.52f -> Biome.MANGROVE
                else -> Biome.JUNGLE
            }
        }
        if (temperature < 0.29f) {
            return if (nEco > 0.60f && height > seaLevel + 6) {
                Biome.GLACIER
            } else {
                Biome.SNOW
            }
        }
        if (nRare > 0.92f && humidity > 0.55f) {
            return Biome.MUSHROOM_ISLE
        }
        if (height > seaLevel + 16 && temperature in 0.32f..0.62f &&
            nEco > 0.48f
        ) {
            return Biome.MEADOW
        }
        if (humidity > 0.72f && height < seaLevel + 9) {
            return Biome.WETLAND
        }
        if (humidity > 0.58f && temperature in 0.48f..0.72f &&
            nEco > 0.52f
        ) {
            return Biome.BAMBOO
        }
        if (temperature in 0.40f..0.62f && humidity in 0.42f..0.78f &&
            nEco < 0.40f
        ) {
            return Biome.CHERRY
        }
        if (temperature in 0.34f..0.58f && humidity in 0.38f..0.72f &&
            nEco2 > 0.57f
        ) {
            return Biome.MAPLE
        }
        return Biome.PLAINS
    }


    /**
     * Generator v10 ecosystem field (v1.27.0): same fifteen
     * biomes and climate gates as v9, but every patch threshold
     * is relaxed so each ecosystem covers more land, and World
     * feeds it lower-frequency patch noises so districts are
     * roughly twice as wide. Cherry/maple/bamboo/mushroom were
     * slivers in v9 (a cherry patch held under ten trees);
     * v10 patches are forests. v9 saves keep [biomeForV9]
     * exactly — this function is only for new worlds.
     */
    fun biomeForV10(
        temperature: Float, humidity: Float, height: Int,
        seaLevel: Int, snowHeight: Int,
        nEco: Float, nEco2: Float, nRare: Float, exK: Float
    ): Biome {
        val ex = exK.coerceIn(0f, 3.5f)
        return biomeForV10(
            temperature, humidity, height, seaLevel,
            snowHeight, nEco, nEco2, nRare,
            0.898f - 0.018f * ex, 0.042f + 0.018f * ex,
            0.815f - 0.028f * ex
        )
    }

    /** [biomeForV10] with thresholds precomputed
     *  (v2.3.0), see [biomeForV9] overload. */
    fun biomeForV10(
        temperature: Float, humidity: Float, height: Int,
        seaLevel: Int, snowHeight: Int,
        nEco: Float, nEco2: Float, nRare: Float,
        volcanoEdge: Float, canyonBand: Float,
        stoneEdge: Float
    ): Biome {
        if (nRare > volcanoEdge && temperature > 0.42f &&
            humidity < 0.74f
        ) {
            return Biome.VOLCANO
        }
        if (height >= snowHeight) {
            return when {
                temperature < 0.36f && nEco > 0.46f -> Biome.GLACIER
                temperature >= 0.44f && nEco > 0.44f -> Biome.MEADOW
                else -> Biome.SNOW
            }
        }
        if (height <= seaLevel + 1) {
            return when {
                nRare > 0.86f && humidity > 0.46f &&
                    temperature > 0.40f -> Biome.MUSHROOM_ISLE
                temperature > 0.54f && humidity > 0.50f &&
                    nEco > 0.44f -> Biome.REEF
                temperature > 0.55f && humidity > 0.58f &&
                    nEco2 > 0.34f -> Biome.MANGROVE
                humidity > 0.66f && temperature in 0.34f..0.70f ->
                    Biome.WETLAND
                temperature < 0.32f && nEco > 0.54f -> Biome.GLACIER
                else -> Biome.PLAINS
            }
        }
        if (kotlin.math.abs(nEco2 - 0.5f) < canyonBand &&
            temperature > 0.38f && height > seaLevel + 5
        ) {
            return Biome.CANYON
        }
        if (nEco > stoneEdge &&
            temperature in 0.36f..0.76f && height > seaLevel + 3
        ) {
            return Biome.STONE_FOREST
        }
        if (temperature > 0.64f && humidity > 0.66f) {
            return Biome.RAINFOREST
        }
        if (temperature > 0.68f) {
            return if (nEco2 > 0.70f && humidity > 0.28f) {
                Biome.OASIS
            } else {
                Biome.DESERT
            }
        }
        if (temperature > 0.54f && humidity > 0.54f) {
            return when {
                humidity > 0.58f && nEco > 0.36f -> Biome.BAMBOO
                humidity > 0.66f && height < seaLevel + 7 &&
                    nEco2 > 0.42f -> Biome.MANGROVE
                else -> Biome.JUNGLE
            }
        }
        if (temperature < 0.29f) {
            return if (nEco > 0.50f && height > seaLevel + 6) {
                Biome.GLACIER
            } else {
                Biome.SNOW
            }
        }
        if (nRare > 0.875f && humidity > 0.50f) {
            return Biome.MUSHROOM_ISLE
        }
        if (height > seaLevel + 16 && temperature in 0.30f..0.64f &&
            nEco > 0.46f
        ) {
            return Biome.MEADOW
        }
        if (humidity > 0.66f && height < seaLevel + 10) {
            return Biome.WETLAND
        }
        if (humidity > 0.52f && temperature in 0.45f..0.74f &&
            nEco > 0.42f
        ) {
            return Biome.BAMBOO
        }
        if (temperature in 0.37f..0.66f && humidity in 0.36f..0.84f &&
            nEco < 0.48f
        ) {
            return Biome.CHERRY
        }
        if (temperature in 0.31f..0.62f && humidity in 0.32f..0.78f &&
            nEco2 > 0.48f
        ) {
            return Biome.MAPLE
        }
        return Biome.PLAINS
    }

    /**
     * Climate compatibility: pairs that may share a border often.
     * Incompatible pairs (glacier/rainforest, desert/wetland...)
     * are kept apart by the climate gates above; the matrix is
     * asserted by sampling tests.
     */
    fun biomesCompatible(a: Biome, b: Biome): Boolean {
        if (a == b) return true
        val cold = setOf(Biome.SNOW, Biome.GLACIER)
        val hotWet = setOf(
            Biome.RAINFOREST, Biome.JUNGLE, Biome.MANGROVE, Biome.REEF
        )
        if ((a in cold && b in hotWet) || (b in cold && a in hotWet)) {
            return false
        }
        if ((a == Biome.DESERT && b == Biome.WETLAND) ||
            (b == Biome.DESERT && a == Biome.WETLAND)
        ) {
            return false
        }
        if ((a == Biome.GLACIER && b == Biome.VOLCANO) ||
            (b == Biome.GLACIER && a == Biome.VOLCANO)
        ) {
            return false
        }
        return true
    }

    /** Planned land share percent per biome (sampling target). */
    val BIOME_PLAN_SHARE: Map<Biome, Float> = mapOf(
        Biome.PLAINS to 22f, Biome.DESERT to 8f, Biome.SNOW to 7f,
        Biome.JUNGLE to 4f, Biome.RAINFOREST to 5f,
        Biome.MANGROVE to 2.5f, Biome.CHERRY to 2f,
        Biome.BAMBOO to 2.5f, Biome.MUSHROOM_ISLE to 0.8f,
        Biome.GLACIER to 3f, Biome.VOLCANO to 1.2f,
        Biome.CANYON to 2f, Biome.OASIS to 1f, Biome.MAPLE to 3.5f,
        Biome.MEADOW to 3f, Biome.WETLAND to 2.5f,
        Biome.STONE_FOREST to 1.5f
    )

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

    inline fun cellForOffset(offsetBlocks: Int): Int =
        RADIUS + offsetBlocks / STEP

    /** Map cell column for a world x relative to the player block. */
    inline fun cellX(worldX: Int, playerBlockX: Int): Int =
        cellForOffset(worldX - playerBlockX)

    /** Map cell row for a world z relative to the player block. */
    inline fun cellZ(worldZ: Int, playerBlockZ: Int): Int =
        cellForOffset(worldZ - playerBlockZ)

    inline fun inside(cell: Int): Boolean = cell in 0 until SIZE

    /**
     * Marker cell for a target (spawn / bed), clamped to the map edge so
     * a far-away home still shows as a flag on the border.
     */
    inline fun markerCell(target: Int, playerBlock: Int): Int =
        cellForOffset(target - playerBlock).coerceIn(0, SIZE - 1)

    /** True when the target is actually inside the sampled square. */
    inline fun markerInside(targetX: Int, targetZ: Int, px: Int, pz: Int): Boolean =
        inside(cellX(targetX, px)) && inside(cellZ(targetZ, pz))

    /**
     * Player arrow angle on the map (radians, 0 = pointing up/north,
     * clockwise). Game yaw 0 faces -Z (north), yaw grows toward +X.
     */
    inline fun arrowAngle(yaw: Float): Float = yaw

    /** Next minimap size mode on tap: 1 small <-> 2 large (0 = off). */
    inline fun nextMode(mode: Int): Int = if (mode == 2) 1 else 2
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

    inline fun canSprint(hunger: Float, creative: Boolean): Boolean =
        creative || hunger > SPRINT_MIN

    inline fun canRegen(hunger: Float, creative: Boolean): Boolean =
        creative || hunger >= REGEN_MIN

    /** Health after one starvation tick (never below the floor). */
    inline fun starveHealth(health: Int): Int =
        maxOf(STARVE_FLOOR_HEALTH, health - 1)

    inline fun displayPoints(hunger: Float): Int =
        kotlin.math.ceil(hunger.coerceIn(0f, MAX)).toInt()

    /** Eating result: new hunger, or null when already full. */
    inline fun eat(hunger: Float, restore: Float): Float? {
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

    inline fun targetVy(downHeld: Boolean, jumpHeld: Boolean, headInWater: Boolean): Float =
        when {
            downHeld && !jumpHeld -> DIVE_SPEED
            jumpHeld && !downHeld -> RISE_SPEED
            headInWater -> DRIFT_UP_SPEED
            else -> FLOAT_SPEED
        }
}

/**
 * Region / biome display names (v1.27.0): HUD top-left label,
 * region-change toast and map marker info share one naming
 * table. Height refines the name (deep sea, snow peak...).
 * Pure logic, unit tested; names stay short so HUD text at
 * any font scale never overflows.
 */
object RegionLabel {
    fun name(
        biome: Survival.Biome, height: Int, seaLevel: Int,
        inDimension: Boolean = false, underground: Boolean = false
    ): String {
        if (inDimension) return "星砂原野"
        if (underground) {
            return if (biome == Survival.Biome.STALACTITE) {
                "钟乳石洞"
            } else {
                "地下溶洞"
            }
        }
        if (height < seaLevel - 4) return "深海"
        if (height < seaLevel) return "浅海"
        if (height >= seaLevel + 90 &&
            (biome == Survival.Biome.SNOW ||
                biome == Survival.Biome.GLACIER ||
                biome == Survival.Biome.MEADOW)
        ) {
            return "雪峰"
        }
        if (height >= seaLevel + 55 &&
            biome == Survival.Biome.PLAINS
        ) {
            return "高原"
        }
        return when (biome) {
            Survival.Biome.PLAINS -> "平原"
            Survival.Biome.DESERT -> "沙漠"
            Survival.Biome.SNOW -> "雪原"
            Survival.Biome.JUNGLE -> "丛林"
            Survival.Biome.RAINFOREST -> "热带雨林"
            Survival.Biome.MANGROVE -> "红树林沼泽"
            Survival.Biome.CHERRY -> "樱花林"
            Survival.Biome.BAMBOO -> "竹林"
            Survival.Biome.MUSHROOM_ISLE -> "蘑菇岛"
            Survival.Biome.GLACIER -> "冰川冰原"
            Survival.Biome.VOLCANO -> "火山"
            Survival.Biome.CANYON -> "峡谷裂谷"
            Survival.Biome.CAVE -> "地下溶洞"
            Survival.Biome.REEF -> "珊瑚礁海底"
            Survival.Biome.OASIS -> "沙漠绿洲"
            Survival.Biome.MAPLE -> "枫叶秋林"
            Survival.Biome.MEADOW -> "高山草甸"
            Survival.Biome.WETLAND -> "湿地芦苇荡"
            Survival.Biome.STONE_FOREST -> "石林"
            Survival.Biome.STALACTITE -> "钟乳石洞"
        }
    }

    /** Map marker info line: name · terrain · distance. */
    fun markerInfo(
        markerName: String, terrainName: String, distance: Int
    ): String = markerName + " · " + terrainName +
        " · " + distance.coerceAtLeast(0) + "格"

    // Top-left layout (v1.71.0): the status capsule sits at
    // the top margin; the resident region label goes on its
    // own row below it. Both used to draw at the same
    // top-left corner and overlapped. Sizes in dp, scaled
    // by the font scale where text height matters.
    const val CAPSULE_TOP_DP = 10f
    const val CAPSULE_HEIGHT_DP = 34f
    const val LABEL_GAP_DP = 6f
    const val LABEL_LEFT_DP = 12f

    /** Region-label top edge (dp) below the capsule. */
    inline fun labelTopDp(fontScale: Float): Float =
        CAPSULE_TOP_DP +
            CAPSULE_HEIGHT_DP * fontScale.coerceAtLeast(0.5f) +
            LABEL_GAP_DP

    /**
     * Precise current-terrain name (v1.71.0): where the
     * player actually is, not just the surface biome.
     * Water and underground states win over the surface
     * name; cold spots (cave, stalactite cave, deep
     * underground, lava cave, underwater, beach, ice)
     * each get their own short label. Surface naming
     * otherwise matches [name] exactly.
     */
    fun nameAt(
        biome: Survival.Biome, height: Int, seaLevel: Int,
        playerY: Float, inWater: Boolean = false,
        nearStalactite: Boolean = false,
        nearLava: Boolean = false,
        surfaceBlock: Int = Blocks.AIR,
        inDimension: Boolean = false
    ): String {
        if (inDimension) return "星砂原野"
        if (inWater) {
            return when {
                biome == Survival.Biome.REEF -> "珊瑚礁水下"
                height < seaLevel - 4 -> "深海水下"
                height < seaLevel -> "浅海水下"
                else -> "水下"
            }
        }
        val depth = height - playerY
        if (height > seaLevel && depth > 6f) {
            return when {
                nearLava -> "熔岩洞"
                biome == Survival.Biome.STALACTITE ||
                    nearStalactite -> "钟乳石洞"
                biome == Survival.Biome.CAVE -> "地下溶洞"
                depth > 55f -> "深层地下"
                depth > 20f -> "地下溶洞"
                else -> "山洞"
            }
        }
        if (surfaceBlock == Blocks.ICE) return "冰面"
        if (surfaceBlock == Blocks.SAND &&
            height <= seaLevel + 1 &&
            biome != Survival.Biome.DESERT &&
            biome != Survival.Biome.OASIS
        ) {
            return "沙滩"
        }
        return name(biome, height, seaLevel)
    }
}

/**
 * Top-left status capsule text (v1.71.0): coordinates,
 * frame rate and a short time/weather note only. The
 * save name, LAN headcount and flying note were dropped
 * so the capsule stays short and never crowds the
 * region label below it. Clear weather is the default
 * and is not spelled out.
 */
object InfoCapsule {
    fun text(
        px: Float, py: Float, pz: Float,
        fps: Float, showFps: Boolean,
        phase: String, weatherKind: Int,
        weatherEnabled: Boolean, inDimension: Boolean
    ): String {
        val sb = StringBuilder()
        sb.append(px.toInt()).append(", ")
            .append(py.toInt()).append(", ")
            .append(pz.toInt())
        if (showFps) {
            sb.append(" · ").append(fps.toInt()).append("帧")
        }
        sb.append(" · ").append(phase)
        if (weatherEnabled && !inDimension) {
            val weather = when (weatherKind) {
                1 -> "雨天"
                2 -> "雪天"
                3 -> "雷雨"
                4 -> "雾天"
                else -> ""
            }
            if (weather.isNotEmpty()) {
                sb.append(" · ").append(weather)
            }
        }
        return sb.toString()
    }
}
