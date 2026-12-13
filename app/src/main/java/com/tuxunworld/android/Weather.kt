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
        Survival.Biome.DESERT, Survival.Biome.VOLCANO,
        Survival.Biome.CANYON -> Kind.CLEAR
        Survival.Biome.SNOW, Survival.Biome.GLACIER -> Kind.SNOW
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
            val rainforest = biome == Survival.Biome.RAINFOREST ||
                biome == Survival.Biome.MANGROVE ||
                biome == Survival.Biome.WETLAND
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
 * Snow accumulation (v1.25.0): falling snow settles as a thin
 * layer on ground and tree canopies, thickens to a full snow
 * block, and can stack a second layer; clear daytime melts it
 * back gradually (full -> layer -> gone). Pure transition logic,
 * budgeted sampling in the renderer; desert/volcano never settle.
 */
object SnowCover {
    const val SAMPLES_PER_TICK = 24
    const val TICK_SECONDS = 0.5f
    const val RADIUS = 24

    fun canSettle(biome: Survival.Biome): Boolean =
        biome != Survival.Biome.DESERT &&
            biome != Survival.Biome.VOLCANO &&
            biome != Survival.Biome.CANYON &&
            biome != Survival.Biome.RAINFOREST &&
            biome != Survival.Biome.JUNGLE &&
            biome != Survival.Biome.MANGROVE &&
            biome != Survival.Biome.REEF &&
            biome != Survival.Biome.OASIS

    /**
     * Next block for a column top cell [top] with [below] under it
     * while snowing; null = no change. [top] is the first air cell
     * above the surface when settling fresh, or the snow cell
     * itself when thickening (renderer passes both cases).
     */
    fun settle(top: Byte, below: Byte): Byte? = when {
        top == Blocks.SNOW_LAYER -> Blocks.SNOW
        top == Blocks.AIR && below == Blocks.SNOW -> Blocks.SNOW_LAYER
        top == Blocks.AIR && (below == Blocks.GRASS ||
            below == Blocks.DIRT || below == Blocks.LOG ||
            below == Blocks.LEAVES || below == Blocks.LEAVES_DARK ||
            below == Blocks.LEAVES_LIGHT ||
            below == Blocks.CHERRY_LEAVES ||
            below == Blocks.MAPLE_LEAVES ||
            below == Blocks.JUNGLE_GRASS ||
            below == Blocks.RAIN_GRASS ||
            below == Blocks.MYCELIUM ||
            below == Blocks.STONE || below == Blocks.GRAVEL) ->
            Blocks.SNOW_LAYER
        else -> null
    }

    /** Melt step for a snow cell; null = stays. */
    fun melt(top: Byte, below: Byte): Byte? = when {
        top == Blocks.SNOW_LAYER -> Blocks.AIR
        top == Blocks.SNOW && (below == Blocks.LEAVES ||
            below == Blocks.LEAVES_DARK ||
            below == Blocks.LEAVES_LIGHT ||
            below == Blocks.CHERRY_LEAVES ||
            below == Blocks.MAPLE_LEAVES ||
            below == Blocks.LOG || below == Blocks.GRASS ||
            below == Blocks.DIRT) -> Blocks.SNOW_LAYER
        else -> null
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
    const val RABBIT = 4
    const val CRAB = 5
    const val GOAT = 6
    // Density pass (v1.27.0): more animals, wider coverage.
    // The cap bounds per-frame cost; far animals think on
    // alternate frames and drawing culls by distance.
    const val MAX_ANIMALS = 28
    const val SPAWN_INTERVAL_SECONDS = 0.7f
    const val SPAWN_CANDIDATES = 10
    const val SPAWN_RING_MIN = 8f
    const val SPAWN_RING_MAX = 40f
    const val DESPAWN_RADIUS = 80f
    /** Beyond this, animals update on alternate frames. */
    const val FAR_TICK_RADIUS = 48f
    /** Beyond this, animals are not drawn. */
    const val DRAW_RADIUS = 72f
    const val SHEEP_HEALTH = 8
    const val CHICKEN_HEALTH = 4
    const val WANDER_SPEED = 1.1f
    const val FLEE_SPEED = 3.6f
    const val FLEE_SECONDS = 2.5f

    /**
     * Animals spawn almost everywhere now (v1.25.0 density pass):
     * only volcano/cave/stalactite/reef-open-water stay empty.
     */
    fun canSpawnIn(biome: Survival.Biome): Boolean =
        biome != Survival.Biome.VOLCANO &&
            biome != Survival.Biome.CAVE &&
            biome != Survival.Biome.STALACTITE &&
            biome != Survival.Biome.REEF

    /** Biome fauna table: which kind a [roll] in 0..1 produces. */
    fun kindFor(biome: Survival.Biome, roll: Float): Int = when (biome) {
        Survival.Biome.RAINFOREST, Survival.Biome.JUNGLE ->
            if (roll < 0.5f) PARROT else FROG
        Survival.Biome.MANGROVE, Survival.Biome.WETLAND ->
            if (roll < 0.55f) CRAB else FROG
        Survival.Biome.DESERT, Survival.Biome.OASIS ->
            if (roll < 0.7f) RABBIT else CHICKEN
        Survival.Biome.SNOW, Survival.Biome.GLACIER ->
            if (roll < 0.6f) RABBIT else GOAT
        Survival.Biome.MEADOW, Survival.Biome.STONE_FOREST,
        Survival.Biome.CANYON ->
            if (roll < 0.55f) GOAT else SHEEP
        Survival.Biome.MUSHROOM_ISLE ->
            if (roll < 0.6f) CHICKEN else FROG
        Survival.Biome.BAMBOO ->
            if (roll < 0.5f) CHICKEN else RABBIT
        else -> if (roll < 0.55f) SHEEP else CHICKEN
    }

    /** Herd size for a spawn event (v1.27.0: bigger groups). */
    fun herdSize(kind: Int, roll: Float): Int = when (kind) {
        SHEEP, GOAT -> when {
            roll < 0.30f -> 5
            roll < 0.60f -> 4
            roll < 0.85f -> 3
            else -> 2
        }
        CHICKEN, RABBIT -> when {
            roll < 0.25f -> 4
            roll < 0.55f -> 3
            roll < 0.85f -> 2
            else -> 1
        }
        else -> if (roll < 0.45f) 2 else 1
    }

    /** Expected animal spawns per minute at full candidate success. */
    fun spawnsPerMinute(successRate: Float): Float =
        60f / SPAWN_INTERVAL_SECONDS * successRate *
            herdSize(SHEEP, 0.5f)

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
        SHEEP, GOAT -> Blocks.WOOL.toInt()
        PARROT -> Blocks.RAIN_FLOWER.toInt()
        FROG, CRAB -> Items.BERRY
        RABBIT -> Items.BERRY
        else -> Items.BERRY
    }
}
