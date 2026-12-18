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
    const val REGEN_INTERVAL_SECONDS = 4f

    /** Hot-spring soak (v4.3.0): seconds per healed point. */
    const val SPRING_HEAL_INTERVAL_SECONDS = 2f

    /**
     * Health after one hot-spring heal tick: +1 up to
     * full, never revives the dead, no hunger cost.
     */
    inline fun springHealedHealth(health: Int): Int =
        if (health >= 1 && health < MAX_HEALTH) health + 1 else health

    const val MONSTER_MAX_HEALTH = 12
    const val MONSTER_DAMAGE = 3
    const val MONSTER_ATTACK_COOLDOWN = 1.1f

    /** Attack telegraph: arms raise + warning sound before damage. */
    const val MONSTER_WINDUP_SECONDS = 0.45f
    const val MONSTER_SPEED = 2.6f
    const val MAX_MONSTERS = 14
    const val MONSTER_SPAWN_INTERVAL = 2.2f
    const val MONSTER_SPAWN_CANDIDATES = 4

    /** Free fall distance before damage starts (v6.79.0). */
    const val FALL_SAFE_BLOCKS = 3f

    /**
     * Classic fall table by distance (v6.79.0):
     * floor(max(0, distance - 3)); 3 blocks free,
     * 4 blocks half a heart, 23 blocks lethal from
     * full health. Landing on a bed halves the
     * counted distance first.
     */
    inline fun fallDamageForDistance(
        distance: Float, onBed: Boolean = false
    ): Int {
        val counted = if (onBed) distance * 0.5f else distance
        val over = counted - FALL_SAFE_BLOCKS
        return if (over <= 0f) 0 else over.toInt()
    }

    /** Fall damage from landing speed, via fall height. */
    inline fun fallDamage(landSpeed: Float): Int {
        val speed = -landSpeed // vy is negative while falling
        if (speed <= 0f) return 0
        val height = speed * speed / (2f * Movement.GRAVITY)
        return fallDamageForDistance(height)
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

    // Bounds hoist IV (v6.318.0): direct
    // comparisons, no range contains.
    // Bounds hoist III (v6.316.0): direct
    // comparisons, no range contains.
    // Biome bounds hoist II (v6.314.0): direct
    // comparisons, no range contains.
    // Biome bounds hoist (v6.312.0): direct
    // comparisons, no range contains.
    /** True during the night window when monsters may spawn. */
    inline fun isNight(timeOfDay: Float): Boolean =
        timeOfDay >= 0.55f && timeOfDay < 0.95f

    /** True when daylight is strong enough for monsters to burn away. */
    inline fun isDaytime(timeOfDay: Float): Boolean =
        // Day pebble bounds hoist (v6.310.0): direct
        // comparisons, no range contains.
        timeOfDay >= 0.02f && timeOfDay <= 0.48f

    /** Sleeping is allowed in the monster night window. */
    inline fun canSleep(timeOfDay: Float): Boolean = isNight(timeOfDay)

    /** Morning time the player wakes up at after sleeping. */
    const val WAKE_TIME = 0.03f

    enum class Biome {
        PLAINS, DESERT, SNOW, JUNGLE, RAINFOREST,
        // Fifteen-ecosystem batch (v1.25.0, generator v9).
        MANGROVE, CHERRY, BAMBOO, MUSHROOM_ISLE, GLACIER, VOLCANO,
        CANYON, CAVE, REEF, OASIS, MAPLE, MEADOW, WETLAND,
        STONE_FOREST, STALACTITE,
        // 32-ecosystem batch (v3.4.0, generator v15): twelve
        // new biomes, crystal cave underground like cave.
        OAK_FOREST, CONIFER_FOREST, GRASSLAND, SAVANNA,
        BADLANDS, TUNDRA, SWAMP, GOBI, SALT_FLAT,
        FLOWER_PLAINS, CRYSTAL_CAVE, BLACK_SAND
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
                humidity > 0.72f && temperature >= 0.36f && temperature <= 0.68f ->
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
            temperature >= 0.38f && temperature <= 0.74f && height > seaLevel + 3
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
        if (height > seaLevel + 16 && temperature >= 0.32f && temperature <= 0.62f &&
            nEco > 0.48f
        ) {
            return Biome.MEADOW
        }
        if (humidity > 0.72f && height < seaLevel + 9) {
            return Biome.WETLAND
        }
        if (humidity > 0.58f && temperature >= 0.48f && temperature <= 0.72f &&
            nEco > 0.52f
        ) {
            return Biome.BAMBOO
        }
        if (temperature >= 0.40f && temperature <= 0.62f && humidity >= 0.42f && humidity <= 0.78f &&
            nEco < 0.40f
        ) {
            return Biome.CHERRY
        }
        if (temperature >= 0.34f && temperature <= 0.58f && humidity >= 0.38f && humidity <= 0.72f &&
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
                humidity > 0.66f && temperature >= 0.34f && temperature <= 0.70f ->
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
            temperature >= 0.36f && temperature <= 0.76f && height > seaLevel + 3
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
        if (height > seaLevel + 16 && temperature >= 0.30f && temperature <= 0.64f &&
            nEco > 0.46f
        ) {
            return Biome.MEADOW
        }
        if (humidity > 0.66f && height < seaLevel + 10) {
            return Biome.WETLAND
        }
        if (humidity > 0.52f && temperature >= 0.45f && temperature <= 0.74f &&
            nEco > 0.42f
        ) {
            return Biome.BAMBOO
        }
        if (temperature >= 0.37f && temperature <= 0.66f && humidity >= 0.36f && humidity <= 0.84f &&
            nEco < 0.48f
        ) {
            return Biome.CHERRY
        }
        if (temperature >= 0.31f && temperature <= 0.62f && humidity >= 0.32f && humidity <= 0.78f &&
            nEco2 > 0.48f
        ) {
            return Biome.MAPLE
        }
        return Biome.PLAINS
    }

    /**
     * Generator v15 ecosystem field (v3.4.0, 32 biomes):
     * climate-centre scoring exactly like the approved
     * distribution preview — every land biome has a
     * temperature/humidity/elevation centre and a target
     * land share; the score is weighted climate distance
     * minus a share bias minus a patch-noise term, so
     * patches are round blobs at climate scale and
     * climate-similar variants (oak/cherry/maple/flower,
     * desert/oasis/badlands/salt) split their shared zone
     * by patch field instead of one centre taking all.
     * Hard climate gates keep incompatible biomes apart
     * with a transition band between them (desert never
     * touches snow/glacier/tundra/conifer/rainforest/
     * swamp, volcano never touches snow/glacier), so
     * incompatible adjacency is zero by construction.
     * Snow share is capped by the cold gate (snow peaks
     * only where it is actually cold). Older generators
     * keep their exact decisions; v15 is new saves only.
     */
    fun biomeForV15(
        temperature: Float, humidity: Float, height: Int,
        seaLevel: Int, snowLine: Int,
        nEco: Float, nEco2: Float, nRare: Float, exK: Float,
        anchorEntry: Int = -1, v17ShareAdjust: Boolean = false,
        v28SnowAdjust: Boolean = false,
        v36ScaleAdjust: Boolean = false,
        v38BlackSand: Boolean = false
    ): Biome {
        val ex = exK.coerceIn(0f, 3.5f)
        // Sea floor / shallow coast.
        if (height < seaLevel) {
            return when {
                temperature > 0.54f && humidity > 0.50f &&
                    nEco > 0.44f -> Biome.REEF
                temperature > 0.55f && humidity > 0.58f &&
                    nEco2 > 0.34f -> Biome.MANGROVE
                else -> Biome.PLAINS
            }
        }
        // Volcano cone district first: warm rare-noise
        // peak, circular cone raised in ecoHeightAdjust.
        if (nRare > 0.91f - 0.018f * ex &&
            temperature >= 0.46f && humidity <= 0.70f &&
            height > seaLevel + 2
        ) {
            return Biome.VOLCANO
        }
        if (nRare > 0.81f && humidity > 0.50f &&
            temperature > 0.40f && height <= seaLevel + 3
        ) {
            return Biome.MUSHROOM_ISLE
        }
        // Black-sand basalt coast: shore strip only.
        // v38 (v6.138.0, new saves only): the old gate
        // (sea+2, noise tail 0.93) made it nearly
        // unfindable; widen the shore band and the
        // noise/climate window so coasts form real
        // stretches. Old generators keep the old gate.
        if (v38BlackSand) {
            if (height <= seaLevel + 9 && nEco2 > 0.52f &&
                temperature >= 0.20f && temperature <= 0.92f &&
                humidity > 0.20f
            ) {
                return Biome.BLACK_SAND
            }
        } else if (height <= seaLevel + 2 &&
            nEco2 > 0.93f &&
            temperature >= 0.30f && temperature <= 0.85f && humidity > 0.34f
        ) {
            return Biome.BLACK_SAND
        }
        val elev = (0.42f + (height - seaLevel) * 0.006f)
            .coerceIn(0f, 1f)
        // Temperature falls with elevation for scoring
        // (gates below use the raw field, so incompatible
        // borders stay impossible at any height).
        val tempEff = temperature -
            maxOf(0f, elev - 0.72f) * 0.55f
        var best = Biome.PLAINS
        var bestScore = Float.MAX_VALUE
        for ((entryIndex, e) in
            Ecology32.LAND.withIndex()) {
            if (!Ecology32.gateOpen(
                    e.biome, temperature, humidity, elev,
                    height, seaLevel, snowLine
                )
            ) {
                continue
            }
            val dt = (tempEff - e.tempC) * 2.2f
            val dh = (humidity - e.humC) * 1.7f
            val de = (elev - e.elevC) * e.elevW
            val patch = when (e.patchField) {
                0 -> nEco
                1 -> nEco2
                else -> nRare
            }
            // v17 patches (v4.3.0): elevation splits
            // patches along every slope; damping its
            // weight lets climate districts run 600+
            // wide as round blobs instead of strips.
            val elevTerm = if (v17ShareAdjust) {
                de * de * 0.15f
            } else {
                de * de
            }
            var score = dt * dt + dh * dh + elevTerm -
                e.bias - e.patchWeight * 0.75f * (patch - 0.5f)
            // Exaggerated worlds: canyon/volcano country,
            // stone forest and badlands take more land.
            if (ex > 0f && (e.biome == Biome.CANYON ||
                    e.biome == Biome.STONE_FOREST ||
                    e.biome == Biome.BADLANDS)
            ) {
                score -= 0.05f * ex
            }
            // District coherence (v3.6.0): the coarse
            // anchor district's winning entry gets a
            // bonus, so patches merge into round blobs
            // (sampling medDiam 286 -> 315) while hard
            // gates still keep incompatible borders at
            // zero.
            if (entryIndex == anchorEntry) {
                score -= when {
                    v36ScaleAdjust -> 0.55f
                    v17ShareAdjust -> 0.85f
                    else -> 0.2f
                }
            }
            if (v17ShareAdjust) {
                score += Ecology32.v17Adjust(e.biome)
            }
            if (v28SnowAdjust) {
                score += Ecology32.v28Adjust(e.biome) +
                    Ecology32.v28ElevAdjust(e, elev)
            }
            if (v36ScaleAdjust) {
                score += Ecology32.v36Adjust(e.biome)
            }
            if (score < bestScore) {
                bestScore = score
                best = e.biome
            }
        }
        return best
    }

    /**
     * Climate compatibility: pairs that may share a border often.
     * Incompatible pairs (glacier/rainforest, desert/wetland...)
     * are kept apart by the climate gates above; the matrix is
     * asserted by sampling tests.
     */
    fun biomesCompatible(a: Biome, b: Biome): Boolean {
        if (a == b) return true
        // Direct checks (v6.386.0): no setOf allocation
        // per compatibility call on generation paths.
        val aCold = a == Biome.SNOW || a == Biome.GLACIER
        val bCold = b == Biome.SNOW || b == Biome.GLACIER
        val aHotWet = a == Biome.RAINFOREST ||
            a == Biome.JUNGLE || a == Biome.MANGROVE ||
            a == Biome.REEF
        val bHotWet = b == Biome.RAINFOREST ||
            b == Biome.JUNGLE || b == Biome.MANGROVE ||
            b == Biome.REEF
        if ((aCold && bHotWet) || (bCold && aHotWet)) {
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
    const val LAVA_DAMAGE = 4
    const val LAVA_TICK_SECONDS = 0.5f

    // ---- jumper monster (v1.0.0) ----
    const val JUMPER_MAX_HEALTH = 8
    const val JUMPER_DAMAGE = 2
    const val JUMPER_HOP_VY = 8.4f
    const val JUMPER_HOP_SPEED = 5.2f
    const val JUMPER_HOP_PAUSE = 0.55f

    // Watcher (v4.2.0): watchtower guard and rare night
    // hunter. Tougher than a shade, circles and dashes.
    const val WATCHER_MAX_HEALTH = 20
    const val WATCHER_DAMAGE = 4
    const val WATCHER_SPEED = 3.0f
    const val WATCHER_DASH_SPEED = 7.5f
    const val WATCHER_DASH_COOLDOWN = 3.2f

    /** Horizontal hop velocity toward a target offset (pure, tested). */
    fun hopVelocity(dx: Float, dz: Float): FloatArray {
        val len = kotlin.math.sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
        val speed = JUMPER_HOP_SPEED.coerceAtMost(len * 1.4f)
        return floatArrayOf(dx / len * speed, dz / len * speed)
    }
}

/**
 * 32-ecosystem table (v3.4.0, generator v15): target
 * land shares, climate centres, map colours and legend
 * names from the approved distribution preview. The
 * map, the legend menu and the generator all read this
 * one table, so colours and names never drift apart.
 */
object Ecology32 {

    class Entry(
        val biome: Survival.Biome,
        val target: Float,
        val tempC: Float,
        val humC: Float,
        val elevC: Float,
        val patchField: Int,
        val patchWeight: Float,
        val biasExtra: Float = 0f
    ) {
        val elevW: Float =
            if (elevC >= 0.66f || elevC <= 0.52f) 1.7f
            else 0.8f
        val bias: Float =
            kotlin.math.ln(maxOf(target, 0.1f)) * 0.4f +
                biasExtra
    }

    private fun e(
        biome: Survival.Biome, target: Float,
        tempC: Float, humC: Float, elevC: Float,
        patchField: Int, patchWeight: Float,
        biasExtra: Float = 0f
    ) = Entry(
        biome, target, tempC, humC, elevC,
        patchField, patchWeight, biasExtra
    )

    /**
     * Land scoring entries: the preview's land
     * table. Mountain-transition share rides on MEADOW
     * as a second high-elevation entry; reef/mushroom/
     * volcano/black-sand districts are decided before
     * scoring but keep their target rows here for the
     * share audit (volcano/black-sand/mushroom rows are
     * audit-only and gated out of scoring by [gateOpen]
     * returning false through [scored] check below).
     */
    // biasExtra calibrated by sampling audit (v3.6.0):
    // 8192x8192 exaggerated world with district-anchor
    // coherence, shares track TARGETS, medDiam 315.
    val LAND: List<Entry> = listOf(
        e(Survival.Biome.PLAINS, 10f, 0.50f, 0.52f, 0.57f, 0, -0.20f, -0.019f),
        e(Survival.Biome.OAK_FOREST, 9f, 0.50f, 0.64f, 0.59f, 0, 0.38f, 0.093f),
        e(Survival.Biome.GRASSLAND, 7f, 0.55f, 0.34f, 0.57f, 1, 0.34f, 0.279f),
        e(Survival.Biome.CONIFER_FOREST, 6f, 0.28f, 0.62f, 0.60f, 0, 0.30f, -0.102f),
        e(Survival.Biome.DESERT, 6f, 0.84f, 0.17f, 0.57f, 1, -0.26f, 1.308f),
        e(Survival.Biome.SNOW, 4f, 0.10f, 0.55f, 0.61f, 2, 0.24f, -0.086f),
        e(Survival.Biome.RAINFOREST, 4.5f, 0.84f, 0.80f, 0.56f, 0, 0.30f, 0.63f),
        e(Survival.Biome.JUNGLE, 4f, 0.76f, 0.78f, 0.58f, 0, -0.30f, 0.546f),
        e(Survival.Biome.MAPLE, 3.5f, 0.42f, 0.62f, 0.59f, 1, 0.38f, 0.243f),
        e(Survival.Biome.MEADOW, 3f, 0.38f, 0.62f, 0.80f, 1, -0.28f, 0.225f),
        e(Survival.Biome.CHERRY, 3f, 0.49f, 0.68f, 0.59f, 0, -0.38f, 0.409f),
        e(Survival.Biome.BAMBOO, 3f, 0.68f, 0.74f, 0.59f, 1, 0.32f, 0.486f),
        e(Survival.Biome.SAVANNA, 3f, 0.78f, 0.40f, 0.57f, 2, 0.34f, 0.727f),
        e(Survival.Biome.TUNDRA, 3f, 0.20f, 0.52f, 0.58f, 1, -0.30f, 0.086f),
        e(Survival.Biome.MANGROVE, 2.5f, 0.80f, 0.76f, 0.47f, 2, -0.30f, 0.781f),
        e(Survival.Biome.WETLAND, 2.5f, 0.52f, 0.78f, 0.51f, 2, 0.28f, 0.462f),
        e(Survival.Biome.CANYON, 2.5f, 0.65f, 0.28f, 0.70f, 1, -0.34f, 1.018f),
        e(Survival.Biome.GLACIER, 2f, 0.08f, 0.68f, 0.79f, 0, -0.28f, 0.196f),
        e(Survival.Biome.BADLANDS, 2f, 0.80f, 0.17f, 0.66f, 0, 0.36f, 1.758f),
        e(Survival.Biome.GOBI, 2f, 0.60f, 0.15f, 0.58f, 2, -0.32f, 0.965f),
        e(Survival.Biome.SWAMP, 2f, 0.59f, 0.80f, 0.50f, 1, -0.36f, 0.739f),
        e(Survival.Biome.STONE_FOREST, 2f, 0.57f, 0.50f, 0.70f, 0, 0.34f, 0.771f),
        e(Survival.Biome.FLOWER_PLAINS, 2f, 0.51f, 0.62f, 0.55f, 1, -0.38f, 0.648f),
        e(Survival.Biome.OASIS, 1f, 0.80f, 0.24f, 0.53f, 2, 0.40f, 1.83f),
        e(Survival.Biome.SALT_FLAT, 0.8f, 0.76f, 0.21f, 0.51f, 1, 0.42f, 1.457f),
        // Mountain / plateau transition (preview 6.5%):
        // high open country, meadow material.
        e(Survival.Biome.MEADOW, 6.5f, 0.50f, 0.50f, 0.90f, 2, 0.22f, 0.225f)
    )

    /** Audit targets incl. pre-scoring districts. */
    val TARGETS: Map<Survival.Biome, Float> = mapOf(
        Survival.Biome.PLAINS to 10f,
        Survival.Biome.OAK_FOREST to 9f,
        Survival.Biome.GRASSLAND to 7f,
        Survival.Biome.CONIFER_FOREST to 6f,
        Survival.Biome.DESERT to 6f,
        Survival.Biome.SNOW to 4f,
        Survival.Biome.RAINFOREST to 4.5f,
        Survival.Biome.JUNGLE to 4f,
        Survival.Biome.MAPLE to 3.5f,
        Survival.Biome.MEADOW to 9.5f,
        Survival.Biome.CHERRY to 3f,
        Survival.Biome.BAMBOO to 3f,
        Survival.Biome.SAVANNA to 3f,
        Survival.Biome.TUNDRA to 3f,
        Survival.Biome.MANGROVE to 2.5f,
        Survival.Biome.WETLAND to 2.5f,
        Survival.Biome.CANYON to 2.5f,
        Survival.Biome.GLACIER to 2f,
        Survival.Biome.BADLANDS to 2f,
        Survival.Biome.GOBI to 2f,
        Survival.Biome.SWAMP to 2f,
        Survival.Biome.STONE_FOREST to 2f,
        Survival.Biome.FLOWER_PLAINS to 2f,
        Survival.Biome.VOLCANO to 1.5f,
        Survival.Biome.OASIS to 1f,
        Survival.Biome.MUSHROOM_ISLE to 1f,
        Survival.Biome.SALT_FLAT to 0.8f,
        Survival.Biome.BLACK_SAND to 0.7f
    )

    /**
     * Generator v17 share rebalance (v4.3.0): rainforest
     * was always the widest biome, well over its 4.5%
     * target; its score is penalised and the freed share
     * boosts below-target biomes. Shape/blob/canyon
     * mixing untouched; old saves frozen.
     */
    fun v17Adjust(biome: Survival.Biome): Float = when (biome) {
        Survival.Biome.RAINFOREST -> 0.38f
        Survival.Biome.JUNGLE -> 0.14f
        Survival.Biome.FLOWER_PLAINS -> -0.14f
        Survival.Biome.CHERRY -> -0.11f
        Survival.Biome.MAPLE -> -0.11f
        Survival.Biome.SALT_FLAT -> -0.16f
        Survival.Biome.OASIS -> -0.16f
        Survival.Biome.BAMBOO -> -0.09f
        Survival.Biome.WETLAND -> -0.09f
        Survival.Biome.SWAMP -> -0.09f
        Survival.Biome.MANGROVE -> -0.09f
        Survival.Biome.BADLANDS -> -0.07f
        Survival.Biome.GOBI -> -0.07f
        else -> 0f
    }

    /**
     * Generator v28 snow rebalance (v5.6.0): snow
     * country still read too wide on the map, so
     * SNOW entries take a score penalty and GLACIER
     * a smaller one; the freed share goes to the
     * compatible neighbours (conifer, tundra,
     * meadow) by score order. Gates untouched, so
     * incompatible adjacency stays zero. New saves
     * only; older generators never pass the flag.
     */
    fun v28Adjust(biome: Survival.Biome): Float = when (biome) {
        Survival.Biome.SNOW -> 0.20f
        Survival.Biome.GLACIER -> 0.10f
        else -> 0f
    }

    /**
     * Scale rebalance (v6.5.0, generator v36): extreme
     * and high country yields land, rare low-share
     * biomes gain. Positive = less land.
     */
    fun v36Adjust(biome: Survival.Biome): Float =
        when (biome) {
            Survival.Biome.SNOW,
            Survival.Biome.GLACIER,
            Survival.Biome.DESERT -> 0.10f
            Survival.Biome.MEADOW -> 0.06f
            Survival.Biome.CANYON,
            Survival.Biome.STONE_FOREST,
            Survival.Biome.BADLANDS -> 0.05f
            Survival.Biome.CHERRY,
            Survival.Biome.FLOWER_PLAINS,
            Survival.Biome.OASIS,
            Survival.Biome.SALT_FLAT -> -0.08f
            Survival.Biome.BAMBOO,
            Survival.Biome.MAPLE,
            Survival.Biome.SWAMP,
            Survival.Biome.WETLAND -> -0.05f
            else -> 0f
        }

    /** Lowland biomes that must yield on a plateau. */
    fun isLowland(biome: Survival.Biome): Boolean =
        biome == Survival.Biome.FLOWER_PLAINS ||
            biome == Survival.Biome.RAINFOREST ||
            biome == Survival.Biome.JUNGLE ||
            biome == Survival.Biome.CHERRY ||
            biome == Survival.Biome.BAMBOO ||
            biome == Survival.Biome.MANGROVE ||
            biome == Survival.Biome.WETLAND ||
            biome == Survival.Biome.SWAMP ||
            biome == Survival.Biome.OASIS ||
            biome == Survival.Biome.SALT_FLAT ||
            biome == Survival.Biome.PLAINS ||
            biome == Survival.Biome.OAK_FOREST ||
            biome == Survival.Biome.GRASSLAND ||
            biome == Survival.Biome.SAVANNA ||
            biome == Survival.Biome.MAPLE

    /** Highland biomes that own the plateau. */
    fun isHighland(biome: Survival.Biome): Boolean =
        biome == Survival.Biome.MEADOW ||
            biome == Survival.Biome.SNOW ||
            biome == Survival.Biome.CONIFER_FOREST ||
            biome == Survival.Biome.TUNDRA ||
            biome == Survival.Biome.GLACIER ||
            biome == Survival.Biome.CANYON ||
            biome == Survival.Biome.STONE_FOREST ||
            biome == Survival.Biome.BADLANDS

    /**
     * Elevation discipline (v5.6.0, generator v28):
     * the v17 elevation damping let lowland biomes
     * (flower plains, rainforest) win on high
     * plateaus, where the surface then snow-covered
     * over them -- pink on the minimap, snow on the
     * ground. Lowland entries now take a rising
     * penalty with elevation and highland entries
     * a falling one, so the plateau belongs to
     * meadow/conifer/tundra/snow country. Pure
     * score term; gates and patch shapes untouched.
     */
    fun v28ElevAdjust(entry: Entry, elev: Float): Float {
        val e = elev.coerceIn(0f, 1f)
        fun smooth(a: Float, b: Float, v: Float): Float {
            val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
        return when {
            // Strong enough to beat the district
            // anchor bonus plus patch weight: at
            // 1.15 a hot wet anchor district still
            // won rainforest on a snow plateau and
            // bordered snow country (sampling).
            isLowland(entry.biome) ->
                2.6f * smooth(0.60f, 0.82f, e)
            isHighland(entry.biome) ->
                0.55f * (1f - smooth(0.42f, 0.62f, e))
            else -> 0f
        }
    }

    /**
     * Hard climate gates. Incompatible pairs have
     * disjoint temperature/humidity gates with a wide
     * transition band, and climate fields are smooth,
     * so incompatible biomes can never be adjacent.
     */
    fun gateOpen(
        biome: Survival.Biome, temp: Float, hum: Float,
        elev: Float, height: Int, seaLevel: Int,
        snowLine: Int
    ): Boolean = when (biome) {
        Survival.Biome.DESERT ->
            temp >= 0.58f && hum <= 0.48f
        Survival.Biome.BADLANDS ->
            temp >= 0.55f && hum <= 0.46f && elev >= 0.54f
        Survival.Biome.SALT_FLAT ->
            temp >= 0.52f && hum <= 0.50f && elev <= 0.60f
        Survival.Biome.GOBI ->
            hum <= 0.36f && temp >= 0.38f && temp <= 0.86f
        Survival.Biome.SAVANNA ->
            temp >= 0.56f && hum <= 0.64f
        Survival.Biome.OASIS ->
            temp >= 0.60f && hum <= 0.48f && elev <= 0.64f
        Survival.Biome.SNOW ->
            temp <= 0.36f || height >= snowLine &&
                temp <= 0.42f
        Survival.Biome.GLACIER ->
            temp <= 0.32f && elev >= 0.58f
        Survival.Biome.TUNDRA -> temp <= 0.40f
        Survival.Biome.CONIFER_FOREST ->
            temp <= 0.46f && hum >= 0.32f
        Survival.Biome.RAINFOREST ->
            temp >= 0.62f && hum >= 0.58f
        Survival.Biome.JUNGLE ->
            temp >= 0.58f && hum >= 0.54f
        Survival.Biome.BAMBOO ->
            temp >= 0.50f && hum >= 0.52f
        Survival.Biome.MANGROVE ->
            temp >= 0.58f && hum >= 0.54f && elev <= 0.58f
        Survival.Biome.SWAMP ->
            temp >= 0.40f && hum >= 0.60f && elev <= 0.62f
        Survival.Biome.WETLAND -> hum >= 0.56f
        Survival.Biome.CANYON ->
            temp >= 0.42f && hum <= 0.58f && elev >= 0.56f
        Survival.Biome.STONE_FOREST -> elev >= 0.56f
        Survival.Biome.MEADOW -> elev >= 0.60f
        Survival.Biome.CHERRY ->
            temp >= 0.34f && temp <= 0.68f && hum >= 0.40f
        Survival.Biome.MAPLE ->
            temp >= 0.30f && temp <= 0.62f && hum >= 0.36f
        Survival.Biome.FLOWER_PLAINS ->
            temp >= 0.36f && temp <= 0.70f && hum >= 0.38f
        Survival.Biome.OAK_FOREST ->
            temp >= 0.30f && temp <= 0.72f && hum >= 0.34f
        Survival.Biome.GRASSLAND ->
            temp >= 0.36f && temp <= 0.76f && hum <= 0.58f
        else -> true
    }

    /**
     * Winning LAND entry index at a point, same scoring
     * as biomeForV15 without pre-scoring districts or
     * the coherence bonus (v3.6.0 district anchor).
     */
    fun bestEntryIndex(
        temperature: Float, humidity: Float, height: Int,
        seaLevel: Int, snowLine: Int,
        nEco: Float, nEco2: Float, nRare: Float, exK: Float,
        v17ShareAdjust: Boolean = false,
        v28SnowAdjust: Boolean = false,
        v36ScaleAdjust: Boolean = false
    ): Int {
        val ex = exK.coerceIn(0f, 3.5f)
        val elev = (0.42f + (height - seaLevel) * 0.006f)
            .coerceIn(0f, 1f)
        val tempEff = temperature -
            maxOf(0f, elev - 0.72f) * 0.55f
        var best = 0
        var bestScore = Float.MAX_VALUE
        for ((entryIndex, e) in LAND.withIndex()) {
            if (!gateOpen(
                    e.biome, temperature, humidity, elev,
                    height, seaLevel, snowLine
                )
            ) {
                continue
            }
            val dt = (tempEff - e.tempC) * 2.2f
            val dh = (humidity - e.humC) * 1.7f
            val de = (elev - e.elevC) * e.elevW
            val patch = when (e.patchField) {
                0 -> nEco
                1 -> nEco2
                else -> nRare
            }
            var score = dt * dt + dh * dh + de * de -
                e.bias - e.patchWeight * 0.75f * (patch - 0.5f)
            if (ex > 0f && (e.biome ==
                    Survival.Biome.CANYON ||
                    e.biome ==
                    Survival.Biome.STONE_FOREST ||
                    e.biome == Survival.Biome.BADLANDS)
            ) {
                score -= 0.05f * ex
            }
            if (v17ShareAdjust) {
                score += v17Adjust(e.biome)
            }
            if (v28SnowAdjust) {
                score += v28Adjust(e.biome) +
                    v28ElevAdjust(e, elev)
            }
            if (v36ScaleAdjust) {
                score += v36Adjust(e.biome)
            }
            if (score < bestScore) {
                bestScore = score
                best = entryIndex
            }
        }
        return best
    }

    /** Pairs that must never share a border (0%). */
    val INCOMPATIBLE: List<Pair<Survival.Biome, Survival.Biome>> =
        listOf(
            Survival.Biome.DESERT to Survival.Biome.SNOW,
            Survival.Biome.DESERT to Survival.Biome.GLACIER,
            Survival.Biome.DESERT to Survival.Biome.TUNDRA,
            Survival.Biome.DESERT to
                Survival.Biome.CONIFER_FOREST,
            Survival.Biome.GLACIER to Survival.Biome.VOLCANO,
            Survival.Biome.SNOW to Survival.Biome.VOLCANO,
            Survival.Biome.SNOW to Survival.Biome.RAINFOREST,
            Survival.Biome.SNOW to Survival.Biome.JUNGLE,
            Survival.Biome.GLACIER to
                Survival.Biome.RAINFOREST,
            Survival.Biome.TUNDRA to
                Survival.Biome.RAINFOREST,
            Survival.Biome.CONIFER_FOREST to
                Survival.Biome.RAINFOREST,
            Survival.Biome.DESERT to
                Survival.Biome.RAINFOREST,
            Survival.Biome.DESERT to Survival.Biome.SWAMP,
            Survival.Biome.GLACIER to Survival.Biome.SAVANNA
        )

    /**
     * First-order contrast (v5.6.0): push each
     * channel away from the colour's mean so
     * neighbouring biomes separate at a glance on
     * the big map, minimap and legend chips alike
     * (one colour source, three surfaces).
     */
    fun contrast(color: Int): Int {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        val mean = (r + g + b) / 3f
        fun push(v: Int): Int =
            (mean + (v - mean) * 1.32f).toInt()
                .coerceIn(0, 255)
        return (0xFF shl 24) or (push(r) shl 16) or
            (push(g) shl 8) or push(b)
    }

    /** Vivid map colour per biome (preview palette). */
    fun mapColor(biome: Survival.Biome): Int =
        contrast(mapColorRaw(biome))

    private fun mapColorRaw(biome: Survival.Biome): Int =
        when (biome) {
        Survival.Biome.PLAINS -> 0xFF7CBD56.toInt()
        Survival.Biome.OAK_FOREST -> 0xFF3E8C3E.toInt()
        Survival.Biome.GRASSLAND -> 0xFFB2CD5C.toInt()
        Survival.Biome.CONIFER_FOREST -> 0xFF26664E.toInt()
        Survival.Biome.DESERT -> 0xFFEDC978.toInt()
        Survival.Biome.SNOW -> 0xFFF0F4F8.toInt()
        Survival.Biome.RAINFOREST -> 0xFF166E34.toInt()
        Survival.Biome.JUNGLE -> 0xFF2C9646.toInt()
        Survival.Biome.MAPLE -> 0xFFD66E34.toInt()
        Survival.Biome.MEADOW -> 0xFF96C478.toInt()
        Survival.Biome.CHERRY -> 0xFFF4AAC4.toInt()
        Survival.Biome.BAMBOO -> 0xFF60B860.toInt()
        Survival.Biome.SAVANNA -> 0xFFD8B25C.toInt()
        Survival.Biome.TUNDRA -> 0xFF96A68C.toInt()
        Survival.Biome.MANGROVE -> 0xFF34805C.toInt()
        Survival.Biome.WETLAND -> 0xFF6EA06E.toInt()
        Survival.Biome.CANYON -> 0xFFC48254.toInt()
        Survival.Biome.GLACIER -> 0xFFBEE0F0.toInt()
        Survival.Biome.BADLANDS -> 0xFFCC603C.toInt()
        Survival.Biome.GOBI -> 0xFFBCA88A.toInt()
        Survival.Biome.SWAMP -> 0xFF54603E.toInt()
        Survival.Biome.STONE_FOREST -> 0xFFA0A0A8.toInt()
        Survival.Biome.FLOWER_PLAINS -> 0xFFF082B4.toInt()
        Survival.Biome.VOLCANO -> 0xFF5A4646.toInt()
        Survival.Biome.OASIS -> 0xFF50C8A0.toInt()
        Survival.Biome.MUSHROOM_ISLE -> 0xFFA878BE.toInt()
        Survival.Biome.SALT_FLAT -> 0xFFFAF8EE.toInt()
        Survival.Biome.BLACK_SAND -> 0xFF34343C.toInt()
        Survival.Biome.REEF -> 0xFFFF8C78.toInt()
        Survival.Biome.CAVE -> 0xFF5A5A6E.toInt()
        Survival.Biome.STALACTITE -> 0xFF968C78.toInt()
        Survival.Biome.CRYSTAL_CAVE -> 0xFF50DCF0.toInt()
    }


    /** Best and second LAND entries with their score
     *  margin (v4.5.0 ecotone mixing). Scoring mirrors
     *  biomeForV15 exactly (elevation damping, anchor
     *  bonus and share adjust when [v17ShareAdjust]),
     *  without the pre-scoring districts. */
    class TopTwo(
        val best: Survival.Biome,
        val second: Survival.Biome,
        val margin: Float
    )

    fun topTwo(
        temperature: Float, humidity: Float, height: Int,
        seaLevel: Int, snowLine: Int,
        nEco: Float, nEco2: Float, nRare: Float, exK: Float,
        anchorEntry: Int = -1, v17ShareAdjust: Boolean = false,
        v28SnowAdjust: Boolean = false,
        v36ScaleAdjust: Boolean = false
    ): TopTwo {
        val ex = exK.coerceIn(0f, 3.5f)
        val elev = (0.42f + (height - seaLevel) * 0.006f)
            .coerceIn(0f, 1f)
        val tempEff = temperature -
            maxOf(0f, elev - 0.72f) * 0.55f
        var best = Survival.Biome.PLAINS
        var second = Survival.Biome.PLAINS
        var bestScore = Float.MAX_VALUE
        var secondScore = Float.MAX_VALUE
        for ((entryIndex, e) in LAND.withIndex()) {
            if (!gateOpen(
                    e.biome, temperature, humidity, elev,
                    height, seaLevel, snowLine
                )
            ) {
                continue
            }
            val dt = (tempEff - e.tempC) * 2.2f
            val dh = (humidity - e.humC) * 1.7f
            val de = (elev - e.elevC) * e.elevW
            val patch = when (e.patchField) {
                0 -> nEco
                1 -> nEco2
                else -> nRare
            }
            val elevTerm = if (v17ShareAdjust) {
                de * de * 0.15f
            } else {
                de * de
            }
            var score = dt * dt + dh * dh + elevTerm -
                e.bias - e.patchWeight * 0.75f * (patch - 0.5f)
            if (ex > 0f && (e.biome ==
                    Survival.Biome.CANYON ||
                    e.biome ==
                    Survival.Biome.STONE_FOREST ||
                    e.biome == Survival.Biome.BADLANDS)
            ) {
                score -= 0.05f * ex
            }
            if (entryIndex == anchorEntry) {
                score -= when {
                    v36ScaleAdjust -> 0.55f
                    v17ShareAdjust -> 0.85f
                    else -> 0.2f
                }
            }
            if (v17ShareAdjust) {
                score += v17Adjust(e.biome)
            }
            if (v28SnowAdjust) {
                score += v28Adjust(e.biome) +
                    v28ElevAdjust(e, elev)
            }
            if (v36ScaleAdjust) {
                score += v36Adjust(e.biome)
            }
            if (score < bestScore) {
                secondScore = bestScore
                second = best
                bestScore = score
                best = e.biome
            } else if (score < secondScore) {
                secondScore = score
                second = e.biome
            }
        }
        val margin = if (secondScore == Float.MAX_VALUE) {
            1f
        } else {
            secondScore - bestScore
        }
        return TopTwo(best, second, margin)
    }

    /** Legend name per biome (short, map menu). */
    fun legendName(biome: Survival.Biome): String =
        when (biome) {
            Survival.Biome.PLAINS -> "平原"
            Survival.Biome.OAK_FOREST -> "温带橡树林"
            Survival.Biome.GRASSLAND -> "草原"
            Survival.Biome.CONIFER_FOREST -> "针叶林"
            Survival.Biome.DESERT -> "沙漠"
            Survival.Biome.SNOW -> "雪原"
            Survival.Biome.RAINFOREST -> "热带雨林"
            Survival.Biome.JUNGLE -> "丛林"
            Survival.Biome.MAPLE -> "枫叶林"
            Survival.Biome.MEADOW -> "高山草甸"
            Survival.Biome.CHERRY -> "樱花林"
            Survival.Biome.BAMBOO -> "竹林"
            Survival.Biome.SAVANNA -> "稀树草原"
            Survival.Biome.TUNDRA -> "冻土苔原"
            Survival.Biome.MANGROVE -> "红树林"
            Survival.Biome.WETLAND -> "湿地"
            Survival.Biome.CANYON -> "峡谷"
            Survival.Biome.GLACIER -> "冰川"
            Survival.Biome.BADLANDS -> "恶地彩陶台地"
            Survival.Biome.GOBI -> "戈壁砾漠"
            Survival.Biome.SWAMP -> "泥沼"
            Survival.Biome.STONE_FOREST -> "石林"
            Survival.Biome.FLOWER_PLAINS -> "花海平原"
            Survival.Biome.VOLCANO -> "火山"
            Survival.Biome.OASIS -> "绿洲"
            Survival.Biome.MUSHROOM_ISLE -> "蘑菇岛"
            Survival.Biome.SALT_FLAT -> "盐滩盐湖"
            Survival.Biome.BLACK_SAND -> "黑沙滩海岸"
            Survival.Biome.REEF -> "珊瑚礁"
            Survival.Biome.CAVE -> "地下溶洞"
            Survival.Biome.STALACTITE -> "钟乳石洞"
            Survival.Biome.CRYSTAL_CAVE -> "荧光水晶洞"
        }
}


/**
 * Natural-system deepening (v4.5.0, generator v18,
 * new saves only): climate, hydrology, vegetation and
 * transition bands as pure functions. Biome identity,
 * shares and patch shapes stay exactly the v17 field;
 * these functions only grade the surface and planting
 * inside and between biomes, so a wet riverbank, a
 * cold slope and a dry edge no longer look identical
 * to the biome interior.
 */
object Nature18 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Temperature after elevation lapse: cooling
     *  starts 18 blocks above the sea, capped. */
    fun lapseTemp(
        temperature: Float, height: Int, seaLevel: Int
    ): Float {
        val drop = maxOf(0, height - seaLevel - 18) *
            0.004f
        return (temperature - minOf(drop, 0.18f))
            .coerceIn(0f, 1f)
    }

    /** Effective moisture: humidity plus river
     *  proximity and low coastal ground. Monotone in
     *  river mask; capped at 1. */
    fun moisture(
        humidity: Float, riverMask: Float,
        height: Int, seaLevel: Int
    ): Float {
        val river = riverMask.coerceIn(0f, 1f) * 0.22f
        val coast = when {
            height <= seaLevel + 1 -> 0.08f
            height <= seaLevel + 3 -> 0.05f
            height <= seaLevel + 6 -> 0.02f
            else -> 0f
        }
        return (humidity + river + coast).coerceIn(0f, 1f)
    }

    /** Snow line moves with climate: cold country
     *  holds snow lower, warm country higher, damp
     *  air slightly lower. */
    fun effectiveSnowLine(
        temperature: Float, moisture: Float, snowLine: Int
    ): Float = snowLine + (temperature - 0.42f) * 36f -
        moisture * 4f

    /** Snow-cover probability 0..1: patchy near the
     *  effective snow line and on cold low slopes,
     *  retreating on warm high ground. Monotone up
     *  with height, down with temperature. */
    fun snowCover(
        temperature: Float, height: Int, seaLevel: Int,
        snowLine: Int, moisture: Float
    ): Float {
        val eff = effectiveSnowLine(
            temperature, moisture, snowLine
        )
        val byHeight = smoothstep(
            eff - 9f, eff + 3f, height.toFloat()
        )
        val byTemp = (1f - smoothstep(
            0.24f, 0.40f, temperature
        )) * smoothstep(
            (seaLevel + 3).toFloat(),
            (seaLevel + 14).toFloat(),
            height.toFloat()
        )
        return maxOf(byHeight, byTemp).coerceIn(0f, 1f)
    }

    /** Beach-sand probability by height above the sea
     *  and moisture: wet shores turn green quickly,
     *  dry shores drag sand further inland. */
    fun shoreSandChance(
        height: Int, seaLevel: Int, moisture: Float
    ): Float {
        val m = moisture.coerceIn(0f, 1f)
        return when (height - seaLevel) {
            1 -> 0.85f - 0.35f * m
            2 -> 0.55f - 0.35f * m
            3 -> 0.28f - 0.20f * m
            else -> 0f
        }.coerceIn(0f, 0.95f)
    }

    /** Bare sandstone/gravel exposure on hot, dry
     *  grassland edges; near water it vanishes. */
    fun aridExposure(
        temperature: Float, moisture: Float
    ): Float = smoothstep(0.58f, 0.78f, temperature) *
        (1f - smoothstep(0.25f, 0.50f, moisture)) * 0.55f

    /** Riparian green-belt strength beside a channel:
     *  strongest on the low bank, gone in the channel
     *  itself and away from the river. */
    fun riparian(
        riverMask: Float, height: Int, seaLevel: Int
    ): Float {
        if (height < seaLevel + 2 ||
            height > seaLevel + 5
        ) {
            return 0f
        }
        return smoothstep(0.08f, 0.30f, riverMask) *
            (1f - smoothstep(0.45f, 0.60f, riverMask))
    }

    /** Tree-density multiplier 0.35..1.65 from
     *  moisture, lapsed temperature, elevation, slope
     *  and river proximity. Cold-adapted biomes keep a
     *  floor; open-country biomes gain a riverbank
     *  forest bonus. */
    fun vegetationFactor(
        biome: Survival.Biome, temperature: Float,
        moisture: Float, height: Int, seaLevel: Int,
        slope: Int, riverMask: Float
    ): Float {
        val m = moisture.coerceIn(0f, 1f)
        var f = 0.55f + 0.9f * m
        val lt = lapseTemp(temperature, height, seaLevel)
        val coldAdapted =
            biome == Survival.Biome.CONIFER_FOREST ||
                biome == Survival.Biome.TUNDRA ||
                biome == Survival.Biome.SNOW
        var suit = smoothstep(0.08f, 0.30f, lt) *
            (1f - 0.45f * smoothstep(0.75f, 0.95f, lt))
        if (coldAdapted) suit = maxOf(suit, 0.8f)
        f *= 0.45f + 0.55f * suit
        val high = smoothstep(
            (seaLevel + 28).toFloat(),
            (seaLevel + 55).toFloat(),
            height.toFloat()
        )
        val highFloor = if (
            biome == Survival.Biome.MEADOW ||
            biome == Survival.Biome.CONIFER_FOREST
        ) {
            0.75f
        } else {
            0.5f
        }
        f *= 1f - (1f - highFloor) * high
        if (slope >= 3) {
            f *= maxOf(0.45f, 1f - 0.18f * slope)
        }
        val openCountry =
            biome == Survival.Biome.PLAINS ||
                biome == Survival.Biome.GRASSLAND ||
                biome == Survival.Biome.SAVANNA ||
                biome == Survival.Biome.OAK_FOREST ||
                biome == Survival.Biome.CHERRY ||
                biome == Survival.Biome.MAPLE ||
                biome == Survival.Biome.FLOWER_PLAINS
        if (openCountry) {
            f += 0.35f * riparian(
                riverMask, height, seaLevel
            )
        }
        return f.coerceIn(0.35f, 1.65f)
    }

    /** Ecotone weight from the biome score margin:
     *  near-ties are transition bands, clear winners
     *  are biome interior. */
    fun ecotoneWeight(margin: Float): Float =
        1f - smoothstep(0.01f, 0.08f, margin)

    /** Whether a tree in a transition band takes the
     *  neighbouring biome's species. [roll] is a
     *  deterministic per-column hash in 0..1. */
    fun shouldMix(margin: Float, roll: Float): Boolean {
        val w = ecotoneWeight(margin)
        return w > 0.5f && roll < w * 0.4f
    }
}

/**
 * Aspect and understory (v4.6.0, generator v19, new
 * saves only): which way a slope faces now matters.
 * South-facing ground (height falling toward +Z) is
 * sunlit, sheds snow early and dries out; north-facing
 * ground holds snow and moisture. Ground cover grades
 * with moisture, riverbank and aspect, and low river
 * banks grow a reed fringe outside the wetlands.
 * Biome identity, shares and patches stay the v17/v18
 * field; these are pure functions of sampled fields.
 */
object Nature19 {

    /**
     * Sun exposure 0..1 from one-sided height drops:
     * [dropSouth] = height here minus height one block
     * south (+Z), [dropEast] likewise east (+X). Flat
     * ground is exactly 0.5; a south-facing slope
     * (dropSouth > 0) rises toward 1, a north-facing
     * slope falls toward 0. East/west is a small term.
     */
    fun sunlit(dropEast: Int, dropSouth: Int): Float {
        val south = dropSouth.coerceIn(-6, 6) / 6f
        val east = dropEast.coerceIn(-6, 6) / 6f
        return (0.5f + 0.42f * south + 0.08f * east)
            .coerceIn(0f, 1f)
    }

    /** Snow-cover multiplier by aspect: shaded slopes
     *  keep up to 1.4x the patchy snow, sunlit slopes
     *  shed down to 0.6x. Flat ground is exactly 1. */
    fun snowFactor(sunlit: Float): Float =
        (1.4f - 0.8f * sunlit.coerceIn(0f, 1f))
            .coerceIn(0.6f, 1.4f)

    /** Moisture shift by aspect, -0.06..+0.06: shaded
     *  ground stays damp, sunlit ground dries. Flat
     *  ground is exactly 0. */
    fun moistureDelta(sunlit: Float): Float =
        (0.5f - sunlit.coerceIn(0f, 1f)) * 0.12f

    /** Aspect-adjusted moisture, capped like v18. */
    fun adjustedMoisture(
        moisture: Float, sunlit: Float
    ): Float = (moisture + moistureDelta(sunlit))
        .coerceIn(0f, 1f)

    /**
     * Ground-cover roll bonus: wet, shaded and
     * riverbank ground grows denser understory, dry
     * sunlit ground sparser. Bounded -0.05..+0.09 so
     * the stampEco early-reject can widen by a fixed
     * margin and still skip most origins.
     */
    fun groundBonus(
        moisture: Float, sunlit: Float, riparian: Float
    ): Float {
        val m = moisture.coerceIn(0f, 1f)
        val r = riparian.coerceIn(0f, 1f)
        return ((m - 0.5f) * 0.08f +
            moistureDelta(sunlit) * 0.5f +
            r * 0.05f).coerceIn(-0.05f, 0.09f)
    }

    /**
     * Reed-fringe strength on a low river bank outside
     * the wetland biomes: needs the channel nearby
     * (mask 0.18..0.55), low ground (SEA..SEA+2) and
     * some moisture. 0 elsewhere.
     */
    fun reedFringe(
        riverMask: Float, height: Int, seaLevel: Int,
        moisture: Float
    ): Float {
        if (height < seaLevel || height > seaLevel + 2) {
            return 0f
        }
        if (riverMask < 0.18f || riverMask > 0.55f) {
            return 0f
        }
        val m = moisture.coerceIn(0f, 1f)
        return (0.25f + 0.75f * m) *
            (1f - kotlin.math.abs(riverMask - 0.36f) / 0.37f)
                .coerceIn(0f, 1f)
    }
}

/**
 * Landform microclimate (v4.7.0, generator v20, new
 * saves only): scree aprons under mountain shoulders,
 * frost hollows where cold air pools in valley bottoms,
 * silt-rich floodplain flats beside rivers, and denser
 * alpine meadow bloom. Biome identity, shares and
 * patches stay the v17-v19 field; pure functions only.
 */
object Nature20 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Scree (talus) probability on a grassy mountain
     * shoulder: any slope below the steep-cliff rule
     * at 5, above SEA+6, more where steeper, higher
     * and drier. Flat or low ground is exactly 0.
     */
    fun screeChance(
        slope: Int, height: Int, seaLevel: Int,
        moisture: Float
    ): Float {
        if (slope < 1 || height <= seaLevel + 6) return 0f
        val bySlope = slope.coerceAtMost(4) * 0.10f
        val byHeight = 0.35f + 0.65f * smoothstep(
            (seaLevel + 6).toFloat(),
            (seaLevel + 30).toFloat(),
            height.toFloat()
        )
        val dry = 1f - 0.35f * moisture.coerceIn(0f, 1f)
        return (bySlope * byHeight * dry)
            .coerceIn(0f, 0.45f)
    }

    /**
     * Frost-hollow snow probability in a valley bottom:
     * cold air pools low, so cold low valleys hold
     * patchy snow even below the snow line. Warm or
     * high ground is exactly 0.
     */
    fun frostHollow(
        temperature: Float, height: Int, seaLevel: Int
    ): Float {
        if (temperature >= 0.42f ||
            height <= seaLevel + 1 ||
            height > seaLevel + 9
        ) {
            return 0f
        }
        val cold = (0.42f - temperature) * 1.7f
        val low = 1f - smoothstep(
            (seaLevel + 5).toFloat(),
            (seaLevel + 9).toFloat(),
            height.toFloat()
        ) * 0.6f
        return (cold * low).coerceIn(0f, 0.5f)
    }

    /**
     * Silt-dirt share inside the riverbank green belt:
     * flat floodplain (slope <= 1) is silt-rich, steep
     * banks keep the v18 0.45 mix.
     */
    fun siltChance(slope: Int, riparian: Float): Float =
        if (slope <= 1) {
            (0.45f + 0.35f * riparian.coerceIn(0f, 1f))
                .coerceIn(0f, 0.8f)
        } else {
            0.45f
        }

    /**
     * Alpine meadow bloom roll bonus: above SEA+14
     * the flower carpet thickens with moisture, up to
     * +0.05. Low meadows are exactly 0. The stampEco
     * early-reject (reedAt - 0.09) still covers
     * meadowAt - groundBonus - this bonus.
     */
    fun alpineBloom(
        height: Int, seaLevel: Int, moisture: Float
    ): Float {
        if (height <= seaLevel + 14) return 0f
        val high = smoothstep(
            (seaLevel + 14).toFloat(),
            (seaLevel + 30).toFloat(),
            height.toFloat()
        )
        return (0.05f * high *
            (0.4f + 0.6f * moisture.coerceIn(0f, 1f)))
            .coerceIn(0f, 0.05f)
    }
}

/**
 * Forest floor, pebble strand and heath (v4.9.0,
 * generator v21, new saves only): leaf-litter dirt
 * patches on flat moist shaded forest ground, a
 * gravel pebble strand on dry low shores, and cool
 * wet heath patches on high meadows. Biome identity,
 * shares and patches stay the v17-v20 field; pure
 * functions only.
 */
object Nature21 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Leaf-litter probability on forest floor: flat
     * ground only (slope <= 1), more where moist and
     * shaded. Steep or dry sunlit floor is near 0.
     */
    fun litterChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 1) return 0f
        val m = moisture.coerceIn(0f, 1f)
        val shade = 1f - sunlit.coerceIn(0f, 1f)
        return (0.04f + 0.16f * m + 0.08f * shade)
            .coerceIn(0f, 0.28f)
    }

    /**
     * Pebble-strand probability on a low shore:
     * SEA+1..SEA+2 only, dry shores keep gravel
     * strand, wet shores turn green (exactly the
     * shore-sand gradient's complement direction).
     */
    fun pebbleChance(
        height: Int, seaLevel: Int, moisture: Float
    ): Float {
        val above = height - seaLevel
        if (above < 1 || above > 2) return 0f
        val dry = 1f - moisture.coerceIn(0f, 1f)
        val base = if (above == 1) 0.22f else 0.14f
        return (base * (0.35f + 0.65f * dry))
            .coerceIn(0f, 0.22f)
    }

    /**
     * Heath-patch probability on high cool wet
     * meadow: above SEA+10, fading in with height,
     * stronger where cool and moist. Warm or low
     * ground is exactly 0.
     */
    fun heathChance(
        height: Int, seaLevel: Int,
        temperature: Float, moisture: Float
    ): Float {
        if (height <= seaLevel + 10 ||
            temperature >= 0.55f
        ) {
            return 0f
        }
        val high = smoothstep(
            (seaLevel + 10).toFloat(),
            (seaLevel + 26).toFloat(),
            height.toFloat()
        )
        val cool = (0.55f - temperature) * 1.4f
        return (0.20f * high * cool.coerceIn(0f, 1f) *
            (0.4f + 0.6f * moisture.coerceIn(0f, 1f)))
            .coerceIn(0f, 0.20f)
    }
}

/**
 * Conifer moss, savanna soil and tundra stone
 * polygons (v5.0.0, generator v22, new saves
 * only): mossy humus patches on flat moist shaded
 * conifer floor, dry-season soil patches on hot
 * flat savanna, and gravel stone-polygon patches
 * on cool dry tundra. Biome identity, shares and
 * patches stay the v17-v21 field; pure functions.
 */
object Nature22 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Moss-humus probability on conifer floor: flat
     * ground only (slope <= 1), more where moist and
     * shaded. Steep floor is exactly 0.
     */
    fun mossChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 1) return 0f
        val m = moisture.coerceIn(0f, 1f)
        val shade = 1f - sunlit.coerceIn(0f, 1f)
        return (0.03f + 0.18f * m + 0.09f * shade)
            .coerceIn(0f, 0.30f)
    }

    /**
     * Dry-season soil probability on savanna: flat
     * hot ground only, strongest at moderate
     * moisture (bone dry stays sandstone exposure,
     * wet turns green). Cool or steep is exactly 0.
     */
    fun steppeSoilChance(
        slope: Int, temperature: Float, moisture: Float
    ): Float {
        if (slope > 1 || temperature < 0.55f) return 0f
        val hot = smoothstep(0.55f, 0.80f, temperature)
        val m = moisture.coerceIn(0f, 1f)
        val mid = 1f - kotlin.math.abs(m - 0.35f) * 1.6f
        return (0.24f * hot * mid.coerceIn(0f, 1f))
            .coerceIn(0f, 0.24f)
    }

    /**
     * Stone-polygon gravel probability on tundra:
     * above SEA+4, cool and dry-leaning. Warm or
     * low ground is exactly 0.
     */
    fun tundraPolygonChance(
        height: Int, seaLevel: Int,
        temperature: Float, moisture: Float
    ): Float {
        if (height <= seaLevel + 4 ||
            temperature >= 0.45f
        ) {
            return 0f
        }
        val high = smoothstep(
            (seaLevel + 4).toFloat(),
            (seaLevel + 20).toFloat(),
            height.toFloat()
        )
        val cool = (0.45f - temperature) * 1.8f
        val dry = 1f - 0.4f * moisture.coerceIn(0f, 1f)
        return (0.26f * high * cool.coerceIn(0f, 1f) * dry)
            .coerceIn(0f, 0.26f)
    }
}

/**
 * Bamboo humus, flower-plain loam and stone-forest
 * crevice soil (v5.1.0, generator v23, new saves
 * only): humus patches on flat moist shaded bamboo
 * floor, loam under flat mild moist flower plains,
 * and soil settled in gentle moist stone-forest
 * crevices. Biome identity, shares and patches stay
 * the v17-v22 field; pure functions only.
 */
object Nature23 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Bamboo-humus probability: flat ground only
     * (slope <= 1), more where moist and shaded.
     * Steep floor is exactly 0.
     */
    fun bambooHumusChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 1) return 0f
        val m = moisture.coerceIn(0f, 1f)
        val shade = 1f - sunlit.coerceIn(0f, 1f)
        return (0.03f + 0.17f * m + 0.08f * shade)
            .coerceIn(0f, 0.28f)
    }

    /**
     * Flower-plain loam probability: flat, mild
     * (temperature 0.35..0.75) and moist ground.
     * Cold, hot or steep ground is exactly 0.
     */
    fun flowerLoamChance(
        slope: Int, temperature: Float, moisture: Float
    ): Float {
        if (slope > 1 || temperature < 0.35f ||
            temperature > 0.75f
        ) {
            return 0f
        }
        val mild = smoothstep(0.35f, 0.50f, temperature) *
            (1f - smoothstep(0.62f, 0.75f, temperature))
        return (0.24f * mild *
            (0.35f + 0.65f * moisture.coerceIn(0f, 1f)))
            .coerceIn(0f, 0.24f)
    }

    /**
     * Stone-crevice soil probability: gentle stone
     * forest (slope <= 2) where moisture lets soil
     * settle between pillars. Dry or steep is 0
     * at the dry end and exactly 0 when steep.
     */
    fun stoneCreviceChance(
        slope: Int, moisture: Float
    ): Float {
        if (slope > 2) return 0f
        val m = moisture.coerceIn(0f, 1f)
        val gentle = if (slope == 0) 1f else
            if (slope == 1) 0.8f else 0.55f
        return (0.22f * gentle * smoothstep(0.25f, 0.80f, m))
            .coerceIn(0f, 0.22f)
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

    inline fun inside(cell: Int): Boolean = cell >= 0 && cell < SIZE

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
    /** User rule (v6.79.0): only a full belly heals. */
    const val REGEN_MIN = MAX
    /** User rule: at/below 3 drumsticks health drains. */
    const val STARVE_MAX_HUNGER = 6f
    const val STARVE_FLOOR_HEALTH = 2
    const val SPRINT_COST_PER_SECOND = 1f / 12f
    const val DIG_COST = 0.08f
    const val REGEN_COST = 0f
    const val PASSIVE_COST_PER_SECOND = 1f / 240f
    const val STARVE_TICK_SECONDS = 8f

    inline fun canSprint(hunger: Float, creative: Boolean): Boolean =
        creative || hunger > SPRINT_MIN

    inline fun canRegen(hunger: Float, creative: Boolean): Boolean =
        creative || hunger >= REGEN_MIN - 0.01f

    /** True when starvation drain applies (user rule). */
    inline fun isStarving(hunger: Float): Boolean =
        hunger <= STARVE_MAX_HUNGER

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
    const val DIVE_SPEED = -3.8f
    const val RISE_SPEED = 4.4f
    const val DRIFT_UP_SPEED = 1.2f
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
            return when (biome) {
                Survival.Biome.STALACTITE -> "钟乳石洞"
                Survival.Biome.CRYSTAL_CAVE -> "荧光水晶洞"
                else -> "地下溶洞"
            }
        }
        if (height < seaLevel - 4) return "深海"
        if (height < seaLevel) return "浅海"
        // Snow peak only for true snow/glacier country
        // at real height (v3.4.0 tap-name fix: high
        // meadow/plateau was mislabelled snow peak).
        if (height >= seaLevel + 45 &&
            (biome == Survival.Biome.SNOW ||
                biome == Survival.Biome.GLACIER)
        ) {
            return "雪峰"
        }
        if (height >= seaLevel + 55 &&
            Ecology32.isLowland(biome)
        ) {
            // Same source as map/minimap (v5.6.0):
            // a lowland biome label on a high
            // snow-covered plateau read as flower
            // plains over snow; name the plateau.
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
            Survival.Biome.OAK_FOREST -> "温带橡树林"
            Survival.Biome.CONIFER_FOREST -> "针叶林"
            Survival.Biome.GRASSLAND -> "草原"
            Survival.Biome.SAVANNA -> "稀树草原"
            Survival.Biome.BADLANDS -> "恶地彩陶台地"
            Survival.Biome.TUNDRA -> "冻土苔原"
            Survival.Biome.SWAMP -> "泥沼"
            Survival.Biome.GOBI -> "戈壁砾漠"
            Survival.Biome.SALT_FLAT -> "盐滩盐湖"
            Survival.Biome.FLOWER_PLAINS -> "花海平原"
            Survival.Biome.CRYSTAL_CAVE -> "荧光水晶洞"
            Survival.Biome.BLACK_SAND -> "黑沙滩海岸"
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
        nearCrystal: Boolean = false,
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
                nearCrystal -> "荧光水晶洞"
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
        px: Double, py: Float, pz: Double,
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

/**
 * Monster combat decisions (v4.2.0) as pure logic: the
 * watcher circles at mid range, dashes from 6..10 blocks
 * when its cooldown is ready, and briefly retreats when
 * badly hurt. Separation steering keeps a pack from
 * stacking into one body. The renderer applies movement;
 * attack wind-up/damage rules stay in [Survival].
 */
object CombatAi {
    enum class Mode { CHASE, ORBIT, DASH, RETREAT }

    const val ORBIT_MIN = 2.6f
    const val ORBIT_MAX = 6.0f
    const val DASH_MIN = 6.0f
    const val DASH_MAX = 10.0f
    const val RETREAT_HEALTH_FRACTION = 0.25f
    const val SEPARATION_RADIUS = 0.9f

    fun watcherMode(
        dist: Float,
        healthFraction: Float,
        dashCooldown: Float,
        retreatTimer: Float
    ): Mode = when {
        retreatTimer > 0f -> Mode.RETREAT
        healthFraction <= RETREAT_HEALTH_FRACTION &&
            dist < ORBIT_MAX -> Mode.RETREAT
        dist >= DASH_MIN && dist <= DASH_MAX &&
            dashCooldown <= 0f -> Mode.DASH
        dist >= ORBIT_MIN && dist <= ORBIT_MAX -> Mode.ORBIT
        else -> Mode.CHASE
    }

    /** Orbit direction is stable per monster (+1 / -1). */
    inline fun orbitSign(seed: Int): Float =
        if (seed and 1 == 0) 1f else -1f

    /**
     * Separation push for one monster from a neighbour
     * offset (dx, dz) = self - neighbour: zero beyond
     * [SEPARATION_RADIUS], stronger the closer they are.
     * Returns (pushX, pushZ) as a velocity to add.
     */
    fun separation(
        dx: Float, dz: Float
    ): FloatArray {
        val out = FloatArray(2)
        separationInto(dx, dz, out)
        return out
    }

    /** Allocation-free [separation] into [out] (x, z). */
    fun separationInto(dx: Float, dz: Float, out: FloatArray) {
        val d2 = dx * dx + dz * dz
        if (d2 >= SEPARATION_RADIUS * SEPARATION_RADIUS ||
            d2 <= 0.0001f
        ) {
            out[0] = 0f
            out[1] = 0f
            return
        }
        val d = kotlin.math.sqrt(d2)
        val strength = (1f - d / SEPARATION_RADIUS) * 2.2f
        out[0] = dx / d * strength
        out[1] = dz / d * strength
    }
}

/**
 * Rainforest humus, oasis damp soil and wetland
 * mudflat (v5.2.0, generator v24, new saves only):
 * humus patches on flat moist shaded rainforest and
 * jungle floor, damp soil where oasis ground holds
 * water, and mud on low flat moist wetland. Biome
 * identity, shares and patches stay the v17-v23
 * field; pure functions only.
 */
object Nature24 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Rainforest-humus probability: flat ground only
     * (slope <= 1), more where moist and shaded.
     * Steep floor is exactly 0.
     */
    fun rainHumusChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 1) return 0f
        val m = moisture.coerceIn(0f, 1f)
        val shade = 1f - sunlit.coerceIn(0f, 1f)
        return (0.04f + 0.15f * m + 0.07f * shade)
            .coerceIn(0f, 0.26f)
    }

    /**
     * Oasis damp-soil probability: flat ground that
     * holds water. Dry (moisture <= 0.30) or steep
     * ground is exactly 0.
     */
    fun oasisDampChance(
        slope: Int, moisture: Float
    ): Float {
        if (slope > 1) return 0f
        return (0.30f * smoothstep(
            0.30f, 0.85f, moisture.coerceIn(0f, 1f)
        )).coerceIn(0f, 0.30f)
    }

    /**
     * Wetland-mud probability: low flat ground
     * (SEA..SEA+3), stronger lower and wetter.
     * High or steep ground is exactly 0.
     */
    fun wetlandMudChance(
        height: Int, seaLevel: Int,
        slope: Int, moisture: Float
    ): Float {
        if (slope > 1 || height < seaLevel ||
            height > seaLevel + 3
        ) {
            return 0f
        }
        val low = 1f - (height - seaLevel) * 0.18f
        return (0.34f * low *
            (0.4f + 0.6f * moisture.coerceIn(0f, 1f)))
            .coerceIn(0f, 0.34f)
    }
}

/**
 * Mangrove tidal mud, glacier moraine and badlands
 * talus (v5.3.0, generator v25, new saves only):
 * mud patches between mangrove roots on flat wet
 * ground, gravel moraine at the cool glacier edge,
 * and dry talus gravel at badlands feet. Biome
 * identity, shares and patches stay the v17-v24
 * field; pure functions only.
 */
object Nature25 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Mangrove tidal-mud probability: flat ground
     * only (slope <= 1) that holds water. Dry
     * (moisture <= 0.25) or steep ground is 0.
     */
    fun mangroveMudChance(
        slope: Int, moisture: Float
    ): Float {
        if (slope > 1) return 0f
        return (0.32f * smoothstep(
            0.25f, 0.85f, moisture.coerceIn(0f, 1f)
        )).coerceIn(0f, 0.32f)
    }

    /**
     * Glacier-moraine gravel probability: gentle
     * cool ground (slope <= 2, temperature < 0.40)
     * from SEA+2 up, stronger low at the ice edge
     * and fading with height. Warm, steep or
     * shore ground is exactly 0.
     */
    fun glacierMoraineChance(
        height: Int, seaLevel: Int,
        slope: Int, temperature: Float
    ): Float {
        if (slope > 2 || temperature >= 0.40f ||
            height < seaLevel + 2
        ) {
            return 0f
        }
        val low = 1f - smoothstep(
            (seaLevel + 8).toFloat(),
            (seaLevel + 30).toFloat(),
            height.toFloat()
        ) * 0.7f
        val cool = ((0.40f - temperature) * 2.2f)
            .coerceIn(0f, 1f)
        val gentle = if (slope == 0) 0.85f else
            if (slope == 1) 1f else 0.8f
        return (0.28f * low * cool * gentle)
            .coerceIn(0f, 0.28f)
    }

    /**
     * Badlands-talus gravel probability: gentle
     * dry ground (slope <= 3), strongest on a
     * one-block step where fallen rubble rests.
     * Steep ground is exactly 0.
     */
    fun badlandsTalusChance(
        slope: Int, moisture: Float
    ): Float {
        if (slope > 3) return 0f
        val gentle = when (slope) {
            0 -> 0.7f
            1 -> 1f
            2 -> 0.85f
            else -> 0.6f
        }
        val dry = 1f - 0.5f * moisture.coerceIn(0f, 1f)
        return (0.26f * gentle * dry)
            .coerceIn(0f, 0.26f)
    }
}

/**
 * Swamp moss, canyon foot sand and desert crust
 * (v5.4.0, generator v26, new saves only): mossy
 * grass patches on flat wet swamp mud, wind-blown
 * sand resting at dry canyon feet, and sandstone
 * crust on flat hot dry desert. Biome identity,
 * shares and patches stay the v17-v25 field;
 * pure functions only.
 */
object Nature26 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Swamp-moss probability: flat ground only
     * (slope <= 1) that holds water. Dry
     * (moisture <= 0.30) or steep ground is 0.
     */
    fun swampMossChance(
        slope: Int, moisture: Float
    ): Float {
        if (slope > 1) return 0f
        return (0.30f * smoothstep(
            0.30f, 0.90f, moisture.coerceIn(0f, 1f)
        )).coerceIn(0f, 0.30f)
    }

    /**
     * Canyon foot-sand probability: gentle dry
     * ground (slope <= 3), strongest on a
     * one-block step where blown sand rests.
     * Steep ground is exactly 0.
     */
    fun canyonSandChance(
        slope: Int, moisture: Float
    ): Float {
        if (slope > 3) return 0f
        val gentle = when (slope) {
            0 -> 0.75f
            1 -> 1f
            2 -> 0.85f
            else -> 0.6f
        }
        val dry = 1f - 0.5f * moisture.coerceIn(0f, 1f)
        return (0.26f * gentle * dry)
            .coerceIn(0f, 0.26f)
    }

    /**
     * Desert-crust probability: flat hot dry
     * ground (slope <= 1, temperature >= 0.60,
     * moisture < 0.45). Cool, wet or steep
     * ground is exactly 0.
     */
    fun desertCrustChance(
        slope: Int, temperature: Float,
        moisture: Float
    ): Float {
        if (slope > 1 || temperature < 0.60f ||
            moisture >= 0.45f
        ) {
            return 0f
        }
        val hot = smoothstep(
            0.60f, 0.85f, temperature.coerceIn(0f, 1f)
        )
        val dry = 1f - smoothstep(
            0.10f, 0.45f, moisture.coerceIn(0f, 1f)
        )
        return (0.24f * (0.35f + 0.65f * hot) *
            (0.4f + 0.6f * dry))
            .coerceIn(0f, 0.24f)
    }
}

/**
 * Gobi stone pavement, salt-flat damp mud and
 * mushroom-isle humus (v5.5.0, generator v27,
 * new saves only): wind-polished stone patches
 * on flat dry gobi gravel, damp mud at the low
 * wet salt-flat edge, and humus dirt on flat
 * moist shaded mycelium. Biome identity, shares
 * and patches stay the v17-v26 field; pure
 * functions only.
 */
object Nature27 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Gobi stone-pavement probability: flat dry
     * ground only (slope <= 1, moisture < 0.50).
     * Wet or steep ground is exactly 0.
     */
    fun gobiStoneChance(
        slope: Int, moisture: Float
    ): Float {
        if (slope > 1 || moisture >= 0.50f) return 0f
        val dry = 1f - smoothstep(
            0.10f, 0.50f, moisture.coerceIn(0f, 1f)
        )
        return (0.24f * (0.4f + 0.6f * dry))
            .coerceIn(0f, 0.24f)
    }

    /**
     * Salt-flat damp-mud probability: low flat
     * ground (SEA..SEA+3) that holds water. Dry
     * (moisture <= 0.30), high or steep ground
     * is exactly 0.
     */
    fun saltMudChance(
        height: Int, seaLevel: Int,
        slope: Int, moisture: Float
    ): Float {
        if (slope > 1 || height < seaLevel ||
            height > seaLevel + 3
        ) {
            return 0f
        }
        val low = 1f - (height - seaLevel) * 0.15f
        return (0.30f * low * smoothstep(
            0.30f, 0.90f, moisture.coerceIn(0f, 1f)
        )).coerceIn(0f, 0.30f)
    }

    /**
     * Mushroom humus probability: flat moist
     * shaded ground (slope <= 1). Dry
     * (moisture <= 0.25) or steep ground is 0.
     */
    fun mushroomHumusChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 1) return 0f
        val shade = 1f - sunlit.coerceIn(0f, 1f)
        return (0.28f * smoothstep(
            0.25f, 0.90f, moisture.coerceIn(0f, 1f)
        ) * (0.6f + 0.4f * shade))
            .coerceIn(0f, 0.28f)
    }
}

/**
 * Natural harmony sixteen (v6.2.0, generator
 * v34, new saves only): plains dry soil,
 * grassland dry soil and meadow dry soil,
 * the dry sunlit complement to the moist
 * loam patches. Pure probabilities; column
 * and far forms share them.
 */
object Nature34 {
    private fun smoothstep(e0:Float,e1:Float,v:Float):Float{
        val t=((v-e0)/(e1-e0)).coerceIn(0f,1f)
        return t*t*(3f-2f*t)
    }
    /** Plains dry soil: gentle dry sunlit (slope<=2, moisture<0.55). */
    fun plainsDrySoilChance(slope:Int,moisture:Float,sunlit:Float):Float{
        if(moisture>=0.55f)return 0f
        val dry=1f-smoothstep(0.05f,0.55f,moisture.coerceIn(0f,1f))
        return (0.26f*dry*(0.55f+0.45f*sunlit.coerceIn(0f,1f))).coerceIn(0f,0.26f)
    }
    /** Grassland dry soil: gentle dry sunlit (slope<=3, moisture<0.60). */
    fun grasslandDrySoilChance(slope:Int,moisture:Float,sunlit:Float):Float{
        if(moisture>=0.60f)return 0f
        val dry=1f-smoothstep(0.10f,0.60f,moisture.coerceIn(0f,1f))
        val drift=0.7f+0.1f*slope.coerceIn(0,3)
        return (0.26f*dry*drift*(0.55f+0.45f*sunlit.coerceIn(0f,1f))).coerceIn(0f,0.26f)
    }
    /** Meadow dry soil: gentle dry sunlit (slope<=2, moisture<0.50). */
    fun meadowDrySoilChance(slope:Int,moisture:Float,sunlit:Float):Float{
        if(moisture>=0.50f)return 0f
        val dry=1f-smoothstep(0.05f,0.50f,moisture.coerceIn(0f,1f))
        return (0.24f*dry*(0.55f+0.45f*sunlit.coerceIn(0f,1f))).coerceIn(0f,0.24f)
    }
}

/**
 * Natural harmony fifteen (v6.1.0, generator
 * v33, new saves only): meadow flower soil,
 * tundra moss soil and flower-plains petal
 * drift. Pure probabilities; column and far
 * forms share them.
 */
object Nature33 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Meadow flower soil probability: flat
     * moist sunlit ground (slope <= 1,
     * moisture > 0.35) shows rich soil at
     * flower roots. Dry, shaded or steep
     * ground is exactly 0.
     */
    fun meadowFlowerSoilChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 1 || moisture <= 0.35f) {
            return 0f
        }
        val wet = smoothstep(
            0.35f, 0.80f, moisture.coerceIn(0f, 1f)
        )
        return (0.24f * wet * (0.45f + 0.55f *
            sunlit.coerceIn(0f, 1f)))
            .coerceIn(0f, 0.24f)
    }

    /**
     * Tundra moss soil probability: flat
     * moist shaded ground (slope <= 1,
     * moisture > 0.40) holds dark humus
     * under the moss, complementing the
     * dry stone rings. Dry, sunlit or steep
     * ground is exactly 0.
     */
    fun tundraMossSoilChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 1 || moisture <= 0.40f) {
            return 0f
        }
        val wet = smoothstep(
            0.40f, 0.85f, moisture.coerceIn(0f, 1f)
        )
        return (0.26f * wet * (1f - 0.55f *
            sunlit.coerceIn(0f, 1f)))
            .coerceIn(0f, 0.26f)
    }

    /**
     * Flower petal drift probability: gentle
     * dry sunlit slopes (slope <= 3,
     * moisture < 0.60) collect wind-blown
     * petals, complementing the moist loam.
     * Wet or steep ground is exactly 0.
     */
    fun flowerPetalDriftChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 3 || moisture >= 0.60f) {
            return 0f
        }
        val dry = 1f - smoothstep(
            0.15f, 0.60f, moisture.coerceIn(0f, 1f)
        )
        val drift = 0.7f + 0.1f *
            slope.coerceIn(0, 3)
        return (0.24f * dry * drift *
            (0.55f + 0.45f * sunlit.coerceIn(0f, 1f)))
            .coerceIn(0f, 0.24f)
    }
}

/**
 * Natural harmony fourteen (v6.0.0, generator
 * v32, new saves only): conifer needle duff,
 * bamboo dry leaf drift and savanna termite
 * soil, the dry complement to the v22/v23
 * shaded humus. Pure probabilities; column
 * and far forms share them.
 */
object Nature32 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Conifer needle duff probability: gentle
     * dry sunlit ground (slope <= 2, moisture
     * < 0.65) holds crisp fallen needles. Wet
     * or steep ground is exactly 0.
     */
    fun coniferNeedleChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 2 || moisture >= 0.65f) {
            return 0f
        }
        val dry = 1f - smoothstep(
            0.20f, 0.65f, moisture.coerceIn(0f, 1f)
        )
        return (0.24f * dry * (0.60f + 0.40f *
            sunlit.coerceIn(0f, 1f)))
            .coerceIn(0f, 0.24f)
    }

    /**
     * Bamboo dry leaf probability: gentle dry
     * slopes (slope <= 3, moisture < 0.70)
     * collect pale fallen bamboo leaves. Wet
     * or steep ground is exactly 0.
     */
    fun bambooDryLeafChance(
        slope: Int, moisture: Float
    ): Float {
        if (slope > 3 || moisture >= 0.70f) {
            return 0f
        }
        val dry = 1f - smoothstep(
            0.25f, 0.70f, moisture.coerceIn(0f, 1f)
        )
        val drift = 0.7f + 0.1f *
            slope.coerceIn(0, 3)
        return (0.24f * dry * drift)
            .coerceIn(0f, 0.24f)
    }

    /**
     * Savanna termite soil probability: flat
     * hot dry ground (slope <= 1, temperature
     * >= 0.60, moisture < 0.45) shows soil
     * turned up by termite mounds. Cool, wet
     * or steep ground is exactly 0.
     */
    fun savannaTermiteChance(
        slope: Int, temperature: Float,
        moisture: Float
    ): Float {
        if (slope > 1 || temperature < 0.60f ||
            moisture >= 0.45f
        ) {
            return 0f
        }
        val hot = smoothstep(
            0.60f, 0.85f, temperature.coerceIn(0f, 1f)
        )
        val dry = 1f - smoothstep(
            0.10f, 0.45f, moisture.coerceIn(0f, 1f)
        )
        return (0.22f * (0.35f + 0.65f * hot) *
            (0.45f + 0.55f * dry))
            .coerceIn(0f, 0.22f)
    }
}

/**
 * Natural harmony thirteen (v5.9.0, generator
 * v31, new saves only): cherry petal soil,
 * maple leaf drift and oak root soil, the
 * sunny/dry complement to the v21 shaded
 * litter. Pure probabilities; column and far
 * forms share them.
 */
object Nature31 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Cherry petal soil probability: flat moist
     * sunlit ground (slope <= 1) where petals
     * settle and rot into the turf. Dry
     * (moisture <= 0.30) or steep is exactly 0.
     */
    fun cherryPetalChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 1 || moisture <= 0.30f) {
            return 0f
        }
        return (0.26f * smoothstep(
            0.30f, 0.90f, moisture.coerceIn(0f, 1f)
        ) * (0.55f + 0.45f *
            sunlit.coerceIn(0f, 1f)))
            .coerceIn(0f, 0.26f)
    }

    /**
     * Maple leaf drift probability: gentle dry
     * slopes (slope <= 3, moisture < 0.75) hold
     * crisp fallen leaves. Wet or steep ground
     * is exactly 0.
     */
    fun mapleLeafChance(
        slope: Int, moisture: Float
    ): Float {
        if (slope > 3 || moisture >= 0.75f) {
            return 0f
        }
        val dry = 1f - smoothstep(
            0.25f, 0.75f, moisture.coerceIn(0f, 1f)
        )
        val drift = 0.7f + 0.1f *
            slope.coerceIn(0, 3)
        return (0.24f * dry * drift)
            .coerceIn(0f, 0.24f)
    }

    /**
     * Oak root soil probability: flat moist
     * shaded ground (slope <= 2) shows rich
     * root-plate soil. Dry (moisture <= 0.35)
     * or steep ground is exactly 0.
     */
    fun oakRootSoilChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 2 || moisture <= 0.35f) {
            return 0f
        }
        val shade = 1f - sunlit.coerceIn(0f, 1f)
        return (0.22f * smoothstep(
            0.35f, 0.95f, moisture.coerceIn(0f, 1f)
        ) * (0.65f + 0.35f * shade))
            .coerceIn(0f, 0.22f)
    }
}

/**
 * Natural harmony twelve (v5.8.0, generator v30,
 * new saves only): snowfield wind-scour, alpine
 * meadow stone and grassland soil, so the last
 * flat single-colour surfaces breathe too. Pure
 * probabilities; column and far forms share them.
 */
object Nature30 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Snowfield wind-scour probability: cold dry
     * snow (temperature < 0.35, moisture < 0.65)
     * where wind strips thin snow off gravel.
     * Warm or wet snowpack is exactly 0.
     */
    fun snowWindScourChance(
        temperature: Float, moisture: Float
    ): Float {
        if (temperature >= 0.35f ||
            moisture >= 0.65f
        ) {
            return 0f
        }
        val cold = 1f - smoothstep(
            0.05f, 0.35f, temperature.coerceIn(0f, 1f)
        )
        val dry = 1f - smoothstep(
            0.20f, 0.65f, moisture.coerceIn(0f, 1f)
        )
        return (0.24f * (0.35f + 0.65f * cold) *
            (0.5f + 0.5f * dry)).coerceIn(0f, 0.24f)
    }

    /**
     * Alpine meadow stone probability: high cool
     * meadow (above SEA+14, temperature < 0.55)
     * where turf thins over mountain stone. Low
     * or warm meadow is exactly 0.
     */
    fun meadowStoneChance(
        height: Int, seaLevel: Int,
        temperature: Float
    ): Float {
        if (height <= seaLevel + 14 ||
            temperature >= 0.55f
        ) {
            return 0f
        }
        val high = smoothstep(
            (seaLevel + 14).toFloat(),
            (seaLevel + 30).toFloat(),
            height.toFloat()
        )
        val cool = (0.55f - temperature) * 1.4f
        return (0.22f * high * cool.coerceIn(0f, 1f))
            .coerceIn(0f, 0.22f)
    }

    /**
     * Grassland soil probability: flat moist
     * shaded ground (slope <= 1) shows soil
     * through the turf. Dry (moisture <= 0.25)
     * or steep ground is exactly 0.
     */
    fun grasslandSoilChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 1) return 0f
        val shade = 1f - sunlit.coerceIn(0f, 1f)
        return (0.24f * smoothstep(
            0.25f, 0.90f, moisture.coerceIn(0f, 1f)
        ) * (0.6f + 0.4f * shade))
            .coerceIn(0f, 0.24f)
    }
}

/**
 * Natural harmony eleven (v5.7.0, generator v29,
 * new saves only): volcano ash, black-sand basalt
 * pebbles and plains loam, so the last flat
 * single-colour surfaces breathe too. Pure
 * probabilities; column and far forms share them.
 */
object Nature29 {

    private fun smoothstep(
        edge0: Float, edge1: Float, v: Float
    ): Float {
        val t = ((v - edge0) / (edge1 - edge0))
            .coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Volcano ash probability: gentle dry slopes
     * (slope <= 2, moisture < 0.55) hold pale ash
     * over basalt. Wet or steep ground is 0.
     */
    fun volcanoAshChance(
        slope: Int, moisture: Float
    ): Float {
        if (slope > 2 || moisture >= 0.55f) return 0f
        val dry = 1f - smoothstep(
            0.15f, 0.55f, moisture.coerceIn(0f, 1f)
        )
        return (0.26f * (0.4f + 0.6f * dry))
            .coerceIn(0f, 0.26f)
    }

    /**
     * Black-sand basalt pebble probability: low
     * gentle shore (SEA..SEA+3, slope <= 2) where
     * waves round the basalt. High or steep is 0.
     */
    fun blackSandPebbleChance(
        height: Int, seaLevel: Int, slope: Int
    ): Float {
        if (slope > 2 || height < seaLevel ||
            height > seaLevel + 3
        ) {
            return 0f
        }
        val low = 1f - (height - seaLevel) * 0.12f
        return (0.24f * low).coerceIn(0f, 0.24f)
    }

    /**
     * Plains loam probability: flat moist shaded
     * ground (slope <= 1) shows soil through the
     * grass. Dry (moisture <= 0.25) or steep is 0.
     */
    fun plainsLoamChance(
        slope: Int, moisture: Float, sunlit: Float
    ): Float {
        if (slope > 1) return 0f
        val shade = 1f - sunlit.coerceIn(0f, 1f)
        return (0.22f * smoothstep(
            0.25f, 0.90f, moisture.coerceIn(0f, 1f)
        ) * (0.6f + 0.4f * shade))
            .coerceIn(0f, 0.22f)
    }
}

/**
 * Ecology big version (v5.6.0, generator v28, new
 * saves only): 28 surface biomes each own a tree
 * family -- shape, trunk, canopy, accent and
 * understory plant -- so a forest reads by its
 * trees, not only by ground colour. Underground
 * cave/stalactite/crystal and the reef keep their
 * own flora. Morphology is caused, not just
 * hashed: age class, moisture, slope aspect and
 * slope grade trunk height and canopy radius, and
 * ecotone mixing (v18) now plants the neighbour
 * family's full shape instead of only its leaf
 * colour. Pure table + pure functions; planting
 * lives in World.plantFamilyTree.
 */
object Nature28 {

    // Canopy/trunk shapes.
    const val ROUND = 0
    const val CONE = 1
    const val UMBRELLA = 2
    const val COLUMN = 3
    const val WEEPING = 4
    const val FLAT_TOP = 5
    const val MULTI = 6
    const val SNAG = 7
    const val PALM = 8
    const val MUSHROOM = 9
    const val BAMBOO_CLUSTER = 10
    const val CRYSTAL_CLUSTER = 11

    class Family(
        val biome: Survival.Biome,
        val shape: Int,
        val trunkMin: Int,
        val trunkSpan: Int,
        val radius: Int,
        val leaf: Int,
        val accent: Int,
        val understory: Int,
        val glow: Float,
        val vine: Boolean = false,
        val snowCap: Boolean = false
    )

    private fun f(
        biome: Survival.Biome, shape: Int,
        trunkMin: Int, trunkSpan: Int, radius: Int,
        leaf: Int, accent: Int, understory: Int,
        glow: Float, vine: Boolean = false,
        snowCap: Boolean = false
    ) = Family(
        biome, shape, trunkMin, trunkSpan, radius,
        leaf, accent, understory, glow, vine, snowCap
    )

    /** The 28 surface tree families, one per biome. */
    val FAMILIES: List<Family> = listOf(
        f(Survival.Biome.PLAINS, ROUND, 4, 2, 2,
            Blocks.LEAVES, Blocks.LEAVES_LIGHT,
            Blocks.FLOWER, 0f),
        f(Survival.Biome.DESERT, SNAG, 2, 2, 1,
            Blocks.AIR, Blocks.DEAD_BUSH,
            Blocks.DEAD_BUSH, 0f),
        f(Survival.Biome.SNOW, CONE, 5, 3, 2,
            Blocks.LEAVES_DARK, Blocks.SNOW,
            Blocks.SNOW_LAYER, 0f, snowCap = true),
        f(Survival.Biome.JUNGLE, COLUMN, 7, 3, 2,
            Blocks.LEAVES, Blocks.LEAVES_DARK,
            Blocks.BIG_LEAF, 0.01f, vine = true),
        f(Survival.Biome.RAINFOREST, UMBRELLA, 10, 4, 3,
            Blocks.LEAVES_DARK, Blocks.LEAVES,
            Blocks.RAIN_FLOWER, 0.02f, vine = true),
        f(Survival.Biome.MANGROVE, MULTI, 4, 2, 2,
            Blocks.LEAVES_DARK, Blocks.MANGROVE_ROOT,
            Blocks.REED, 0.01f),
        f(Survival.Biome.CHERRY, WEEPING, 4, 2, 3,
            Blocks.CHERRY_LEAVES, Blocks.FLOWER,
            Blocks.FLOWER, 0.02f),
        f(Survival.Biome.BAMBOO, BAMBOO_CLUSTER, 5, 4, 1,
            Blocks.BAMBOO, Blocks.LEAVES_LIGHT,
            Blocks.GRASS_TUFT, 0f),
        f(Survival.Biome.MUSHROOM_ISLE, MUSHROOM, 3, 2, 2,
            Blocks.MUSHROOM_CAP, Blocks.MUSHROOM_RED,
            Blocks.GLOW_MUSHROOM, 0.10f),
        f(Survival.Biome.GLACIER, CONE, 3, 2, 1,
            Blocks.ICE, Blocks.SNOW,
            Blocks.SNOW_LAYER, 0.01f, snowCap = true),
        f(Survival.Biome.VOLCANO, SNAG, 3, 2, 1,
            Blocks.BASALT, Blocks.EMBER_ORE,
            Blocks.DEAD_BUSH, 0.06f),
        f(Survival.Biome.CANYON, UMBRELLA, 3, 2, 2,
            Blocks.LEAVES_LIGHT, Blocks.DEAD_BUSH,
            Blocks.DEAD_BUSH, 0f),
        f(Survival.Biome.OASIS, PALM, 5, 2, 2,
            Blocks.LEAVES_LIGHT, Blocks.LEAVES,
            Blocks.REED, 0f),
        f(Survival.Biome.MAPLE, ROUND, 5, 2, 2,
            Blocks.MAPLE_LEAVES, Blocks.LEAVES,
            Blocks.MUSHROOM_BROWN, 0.01f),
        f(Survival.Biome.MEADOW, FLAT_TOP, 3, 2, 2,
            Blocks.LEAVES_LIGHT, Blocks.FLOWER_YELLOW,
            Blocks.FLOWER_YELLOW, 0.01f),
        f(Survival.Biome.WETLAND, WEEPING, 4, 2, 2,
            Blocks.LEAVES_DARK, Blocks.VINE,
            Blocks.REED, 0.03f, vine = true),
        f(Survival.Biome.STONE_FOREST, COLUMN, 4, 3, 1,
            Blocks.LEAVES_DARK, Blocks.GRAVEL,
            Blocks.DEAD_BUSH, 0f),
        f(Survival.Biome.OAK_FOREST, ROUND, 5, 3, 3,
            Blocks.LEAVES_DARK, Blocks.LEAVES,
            Blocks.BERRY_BUSH, 0.01f),
        f(Survival.Biome.CONIFER_FOREST, CONE, 6, 3, 2,
            Blocks.LEAVES_DARK, Blocks.LEAVES,
            Blocks.SNOW_LAYER, 0f, snowCap = true),
        f(Survival.Biome.GRASSLAND, FLAT_TOP, 3, 2, 2,
            Blocks.LEAVES_LIGHT, Blocks.LEAVES,
            Blocks.GRASS_TUFT, 0f),
        f(Survival.Biome.SAVANNA, UMBRELLA, 4, 2, 3,
            Blocks.LEAVES_LIGHT, Blocks.DEAD_BUSH,
            Blocks.GRASS_TUFT, 0f),
        f(Survival.Biome.BADLANDS, SNAG, 2, 2, 1,
            Blocks.AIR, Blocks.DEAD_BUSH,
            Blocks.DEAD_BUSH, 0f),
        f(Survival.Biome.TUNDRA, CONE, 3, 2, 1,
            Blocks.LEAVES_DARK, Blocks.SNOW,
            Blocks.DEAD_BUSH, 0f, snowCap = true),
        f(Survival.Biome.SWAMP, WEEPING, 4, 3, 2,
            Blocks.LEAVES_DARK, Blocks.VINE,
            Blocks.GLOW_MUSHROOM, 0.05f, vine = true),
        f(Survival.Biome.GOBI, MULTI, 2, 2, 1,
            Blocks.LEAVES_LIGHT, Blocks.DEAD_BUSH,
            Blocks.DEAD_BUSH, 0f),
        f(Survival.Biome.SALT_FLAT, CRYSTAL_CLUSTER, 2, 2, 1,
            Blocks.CRYSTAL, Blocks.GLOW_BLOOM,
            Blocks.GLOW_BLOOM, 0.12f),
        f(Survival.Biome.FLOWER_PLAINS, FLAT_TOP, 3, 2, 2,
            Blocks.LEAVES_LIGHT, Blocks.FLOWER,
            Blocks.RAIN_FLOWER, 0.03f),
        f(Survival.Biome.BLACK_SAND, CONE, 3, 2, 1,
            Blocks.BASALT, Blocks.LEAVES_DARK,
            Blocks.DEAD_BUSH, 0.01f)
    )

    private val byBiome: Map<Survival.Biome, Family> =
        FAMILIES.associateBy { it.biome }

    /** Family of a biome; plains round oak as fallback. */
    fun familyOf(biome: Survival.Biome): Family =
        byBiome[biome] ?: FAMILIES[0]

    /** Age class: 0 sapling, 1 mature, 2 ancient. */
    fun ageClass(roll: Float): Int = when {
        roll < 0.12f -> 0
        roll > 0.85f -> 2
        else -> 1
    }

    /**
     * Trunk height caused by age, moisture, aspect
     * and slope: wet sunny flat ground grows tall,
     * dry shaded steep ground stays stunted, saplings
     * are 1-2, ancients run a quarter taller.
     */
    fun trunkHeight(
        family: Family, age: Int, moisture: Float,
        sunlit: Float, slope: Int, hash: Float
    ): Int {
        if (age == 0) return 1 + (hash * 2f).toInt().coerceIn(0, 1)
        val base = family.trunkMin +
            (hash.coerceIn(0f, 0.999f) * family.trunkSpan).toInt()
        val cause = (0.82f + 0.36f * moisture.coerceIn(0f, 1f)) *
            (0.92f + 0.16f * sunlit.coerceIn(0f, 1f)) *
            (1f - 0.05f * slope.coerceIn(0, 4))
        val aged = if (age == 2) cause * 1.25f else cause
        return (base * aged).toInt().coerceIn(2, 16)
    }

    /** Canopy radius by age and moisture, 1..4. */
    fun canopyRadius(
        family: Family, age: Int, moisture: Float
    ): Int {
        val r = family.radius + when {
            age == 0 -> -1
            age == 2 && moisture > 0.55f -> 1
            else -> 0
        }
        return r.coerceIn(1, 4)
    }

    /**
     * Fallen-log probability in forest floor cells:
     * wet shaded gentle ground rots old trunks down;
     * dry sunny steep ground keeps them standing.
     * Bounded, monotone in moisture, anti in sunlit.
     */
    fun fallenChance(
        moisture: Float, sunlit: Float, slope: Int
    ): Float {
        if (slope > 2) return 0f
        val m = moisture.coerceIn(0f, 1f)
        val shade = 1f - sunlit.coerceIn(0f, 1f)
        return (0.002f + 0.006f * m * (0.5f + 0.5f * shade))
            .coerceIn(0f, 0.008f)
    }

    /** Stump probability: old forest, moist floor. */
    fun stumpChance(moisture: Float, sunlit: Float): Float {
        val m = moisture.coerceIn(0f, 1f)
        val shade = 1f - sunlit.coerceIn(0f, 1f)
        return (0.0015f + 0.0045f * m * shade)
            .coerceIn(0f, 0.006f)
    }

    /** Sapling ring probability around a mature tree. */
    fun saplingChance(moisture: Float, age: Int): Float {
        if (age == 0) return 0f
        val m = moisture.coerceIn(0f, 1f)
        val base = if (age == 2) 0.30f else 0.16f
        return (base * (0.4f + 0.6f * m)).coerceIn(0f, 0.30f)
    }
}
