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
    enum class Kind { CLEAR, RAIN, SNOW, THUNDER, FOG }

    var kind: Kind = Kind.CLEAR
        private set

    /** 0..1 fade-in/out so changes are gradual. */
    var intensity: Float = 0f
        private set

    /** Rainbow strength 0..1 after daytime rain (v1.32.0). */
    var rainbow: Float = 0f
        private set

    /** Lightning sky-flash 0..1, decays fast (v1.32.0). */
    var flash: Float = 0f
        private set

    /** Wind direction (unit XZ) and strength 0..1 (v1.32.0). */
    var windX: Float = 1f
        private set
    var windZ: Float = 0f
        private set
    var windStrength: Float = 0f
        private set

    /** Last lightning bolt offset from the player (blocks). */
    var boltX: Float = 60f
        private set
    var boltZ: Float = 0f
        private set
    var boltSeed: Int = 1
        private set

    private val rnd = Random(seed)
    private var timer = 90f + rnd.nextFloat() * 120f // first rain comes soon-ish
    // Episode: 0 clear, 1 precipitation, 2 fog.
    private var episode = 0
    private var thunderEpisode = false
    private var rainbowTimer = 0f
    private var strikeTimer = 6f
    private var thunderDelay = -1f
    @PublishedApi internal var thunderPending = false
    private var elapsed = 0f
    private var windAngle = rnd.nextFloat() * 6.2832f

    fun reset() {
        kind = Kind.CLEAR
        intensity = 0f
        episode = 0
        thunderEpisode = false
        rainbow = 0f
        rainbowTimer = 0f
        flash = 0f
        thunderDelay = -1f
        thunderPending = false
        timer = 90f + rnd.nextFloat() * 120f
    }

    /** Precipitation form for a biome; desert never precipitates. */
    inline fun formFor(biome: Survival.Biome): Kind = when (biome) {
        Survival.Biome.DESERT, Survival.Biome.VOLCANO,
        Survival.Biome.CANYON, Survival.Biome.BADLANDS,
        Survival.Biome.GOBI, Survival.Biome.SALT_FLAT,
        Survival.Biome.SAVANNA,
        // Underground biomes never precipitate
        // (v6.57.0); cave mist comes via fog.
        Survival.Biome.CAVE, Survival.Biome.STALACTITE,
        Survival.Biome.CRYSTAL_CAVE -> Kind.CLEAR
        Survival.Biome.SNOW, Survival.Biome.GLACIER,
        Survival.Biome.TUNDRA,
        Survival.Biome.CONIFER_FOREST -> Kind.SNOW
        else -> Kind.RAIN
    }

    /** Chance a rain episode turns into a thunderstorm (v1.32.0). */
    inline fun thunderChance(biome: Survival.Biome): Float = when (biome) {
        Survival.Biome.RAINFOREST, Survival.Biome.JUNGLE,
        Survival.Biome.MANGROVE, Survival.Biome.WETLAND,
        Survival.Biome.SWAMP -> 0.35f
        Survival.Biome.PLAINS, Survival.Biome.MEADOW,
        Survival.Biome.CHERRY, Survival.Biome.MAPLE,
        Survival.Biome.BAMBOO, Survival.Biome.MUSHROOM_ISLE,
        Survival.Biome.OAK_FOREST, Survival.Biome.GRASSLAND,
        Survival.Biome.FLOWER_PLAINS,
        Survival.Biome.SAVANNA -> 0.25f
        Survival.Biome.SNOW, Survival.Biome.GLACIER,
        Survival.Biome.DESERT, Survival.Biome.VOLCANO,
        Survival.Biome.CANYON, Survival.Biome.BADLANDS,
        Survival.Biome.GOBI, Survival.Biome.SALT_FLAT,
        Survival.Biome.TUNDRA,
        Survival.Biome.CONIFER_FOREST,
        Survival.Biome.CAVE, Survival.Biome.STALACTITE,
        Survival.Biome.CRYSTAL_CAVE -> 0f
        else -> 0.15f
    }

    /** Chance a clear episode turns to fog instead of rain. */
    inline fun fogChance(biome: Survival.Biome): Float = when (biome) {
        Survival.Biome.WETLAND, Survival.Biome.MANGROVE,
        Survival.Biome.REEF, Survival.Biome.MEADOW,
        Survival.Biome.MUSHROOM_ISLE, Survival.Biome.SWAMP,
        Survival.Biome.CONIFER_FOREST,
        Survival.Biome.OAK_FOREST,
        Survival.Biome.CAVE, Survival.Biome.STALACTITE,
        Survival.Biome.CRYSTAL_CAVE -> 0.35f
        Survival.Biome.SNOW, Survival.Biome.GLACIER,
        Survival.Biome.TUNDRA,
        Survival.Biome.BLACK_SAND -> 0.20f
        Survival.Biome.DESERT, Survival.Biome.VOLCANO,
        Survival.Biome.CANYON, Survival.Biome.BADLANDS,
        Survival.Biome.GOBI, Survival.Biome.SALT_FLAT -> 0f
        else -> 0.12f
    }

    /** True once when delayed thunder should sound; consumes it. */
    inline fun consumeThunder(): Boolean {
        if (!thunderPending) return false
        thunderPending = false
        return true
    }

    /**
     * Advance the cycle. [enabled] false forces clear skies
     * immediately. [daylight] 0..1 gates the post-rain rainbow.
     * Returns the kind to render this frame.
     */
    fun tick(
        dt: Float, biome: Survival.Biome, enabled: Boolean,
        daylight: Float = 1f
    ): Kind {
        elapsed += dt
        flash = (flash - dt * 2.6f).coerceAtLeast(0f)
        if (thunderDelay > 0f) {
            thunderDelay -= dt
            if (thunderDelay <= 0f) thunderPending = true
        }
        if (rainbowTimer > 0f) {
            rainbowTimer -= dt
            val t = (RAINBOW_SECONDS - rainbowTimer) / RAINBOW_SECONDS
            rainbow = kotlin.math.sin(
                (t.coerceIn(0f, 1f) * Math.PI).toFloat()
            ).coerceIn(0f, 1f)
            if (rainbowTimer <= 0f) rainbow = 0f
        }
        if (!enabled) {
            episode = 0
            thunderEpisode = false
            rainbow = 0f
            rainbowTimer = 0f
            flash = 0f
            thunderDelay = -1f
            thunderPending = false
            timer = 90f + rnd.nextFloat() * 120f
            intensity = (intensity - dt * 0.5f).coerceAtLeast(0f)
            kind = if (intensity > 0.02f) kind else Kind.CLEAR
            updateWind(dt)
            return kind
        }
        timer -= dt
        if (timer <= 0f) {
            val wasPrecip = episode == 1
            val wasRain = wasPrecip &&
                formFor(biome) == Kind.RAIN
            episode = when (episode) {
                0 -> {
                    // Clear ends: fog roll first, else rain/snow;
                    // dry biomes (form CLEAR, fog 0) stay clear.
                    if (rnd.nextFloat() < fogChance(biome)) {
                        2
                    } else if (formFor(biome) != Kind.CLEAR) {
                        1
                    } else {
                        0
                    }
                }
                else -> 0
            }
            thunderEpisode = episode == 1 &&
                formFor(biome) == Kind.RAIN &&
                rnd.nextFloat() < thunderChance(biome)
            if (episode == 1) strikeTimer = 2f + rnd.nextFloat() * 5f
            // Rainbow after daytime rain (v1.32.0).
            if (wasRain && episode == 0 && daylight > 0.35f) {
                rainbowTimer = RAINBOW_SECONDS
            }
            val rainforest = biome == Survival.Biome.RAINFOREST ||
                biome == Survival.Biome.MANGROVE ||
                biome == Survival.Biome.WETLAND
            timer = when (episode) {
                1 -> if (rainforest) {
                    90f + rnd.nextFloat() * 90f
                } else {
                    45f + rnd.nextFloat() * 55f
                }
                2 -> 60f + rnd.nextFloat() * 60f
                else -> if (rainforest) {
                    45f + rnd.nextFloat() * 60f
                } else {
                    150f + rnd.nextFloat() * 150f
                }
            }
        }
        val form = when (episode) {
            1 -> {
                val f = formFor(biome)
                if (f == Kind.RAIN && thunderEpisode) {
                    Kind.THUNDER
                } else {
                    f
                }
            }
            2 -> if (fogChance(biome) > 0f) Kind.FOG else Kind.CLEAR
            else -> Kind.CLEAR
        }
        if (form == Kind.CLEAR) {
            intensity = (intensity - dt * 0.25f).coerceAtLeast(0f)
            if (intensity <= 0.02f) kind = Kind.CLEAR
        } else {
            kind = form
            intensity = (intensity + dt * 0.25f).coerceAtMost(1f)
        }
        // Lightning strikes during thunderstorms (v1.32.0):
        // distant bolt + sky flash now, thunder sound delayed
        // by distance. Never harms the player or blocks.
        if (kind == Kind.THUNDER && intensity > 0.4f) {
            strikeTimer -= dt
            if (strikeTimer <= 0f) {
                strikeTimer = 4f + rnd.nextFloat() * 7f
                flash = 1f
                val ang = rnd.nextFloat() * 6.2832f
                val dist = 40f + rnd.nextFloat() * 50f
                boltX = kotlin.math.cos(ang) * dist
                boltZ = kotlin.math.sin(ang) * dist
                boltSeed = rnd.nextInt()
                thunderDelay = 0.4f + dist / 90f * 1.4f
            }
        }
        updateWind(dt)
        return kind
    }

    /** Wind veers slowly; strength follows the weather kind. */
    private fun updateWind(dt: Float) {
        windAngle += dt * 0.02f *
            kotlin.math.sin(elapsed * 0.05f)
        windX = kotlin.math.cos(windAngle)
        windZ = kotlin.math.sin(windAngle)
        val gust = 0.5f + 0.5f *
            kotlin.math.sin(elapsed * 0.45f) *
            kotlin.math.sin(elapsed * 0.13f + 1.7f)
        val base = when (kind) {
            Kind.THUNDER -> 0.75f + 0.25f * gust
            Kind.RAIN -> 0.40f + 0.30f * gust
            Kind.SNOW -> 0.30f + 0.25f * gust
            Kind.FOG -> 0.06f + 0.08f * gust
            Kind.CLEAR -> 0.14f + 0.30f * gust
        }
        val target = base * (0.35f + 0.65f * intensity.coerceAtLeast(
            if (kind == Kind.CLEAR) 1f else 0f
        ))
        windStrength += (target - windStrength) *
            (dt * 0.8f).coerceAtMost(1f)
    }

    /** Extra fog density (fog thickest, then thunder/rain). */
    inline fun fogBonus(): Float = when (kind) {
        Kind.FOG -> 0.020f * intensity
        Kind.THUNDER -> 0.013f * intensity
        Kind.RAIN -> 0.010f * intensity
        Kind.SNOW -> 0.006f * intensity
        Kind.CLEAR -> 0f
    }

    /** Fog-window shrink factor for the view-distance fog. */
    inline fun fogShrink(): Float = when (kind) {
        Kind.FOG -> 1f - 0.55f * intensity
        Kind.THUNDER -> 1f - 0.32f * intensity
        Kind.RAIN -> 1f - 0.25f * intensity
        Kind.SNOW -> 1f - 0.18f * intensity
        Kind.CLEAR -> 1f
    }

    /** Sky darkening factor 0..1 multiplied into daylight colour. */
    inline fun skyDim(): Float = when (kind) {
        Kind.THUNDER -> 1f - 0.48f * intensity
        Kind.RAIN -> 1f - 0.38f * intensity
        Kind.FOG -> 1f - 0.18f * intensity
        Kind.SNOW -> 1f - 0.18f * intensity
        Kind.CLEAR -> 1f
    }

    /** Rain-sound level: thunder rains too, fog is silent. */
    inline fun rainLevel(): Float = when (kind) {
        Kind.RAIN, Kind.THUNDER -> intensity
        else -> 0f
    }

    inline fun label(): String = when (kind) {
        Kind.THUNDER -> "雷雨"
        Kind.RAIN -> "雨天"
        Kind.SNOW -> "雪天"
        Kind.FOG -> "雾天"
        Kind.CLEAR -> "晴天"
    }

    companion object {
        const val RAINBOW_SECONDS = 45f

        /**
         * True when falling precipitation particles are drawn.
         * Fog is mist only (drawn by the wind-leaf pool); before
         * v1.33.0 fog also drew the full 1600 rain streaks.
         */
        inline fun drawsPrecipitation(kind: Kind): Boolean =
            kind == Kind.RAIN || kind == Kind.SNOW ||
                kind == Kind.THUNDER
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

    inline fun canSettle(biome: Survival.Biome): Boolean =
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
    inline fun settle(top: Int, below: Int): Int? = when {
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
    inline fun melt(top: Int, below: Int): Int? = when {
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
    // v1.32.0 ecosystem additions.
    const val BIRD = 7
    const val LIZARD = 8
    const val FOX = 9
    // v1.38.0 ecosystem additions.
    const val BAMBOO_BEAR = 10
    const val REEF_FISH = 11
    const val LAVA_BEAST = 12
    // v1.40.0 ecosystem additions.
    const val MAPLE_DEER = 13
    const val MUSHROOM_BEAST = 14
    // v1.42.0 ecosystem additions.
    const val MARMOT = 15
    const val REED_HERON = 16
    // v1.44.0 ecosystem additions.
    const val CANYON_SWIFT = 17
    const val STONE_BADGER = 18
    // v1.49.0 ecosystem additions.
    const val MANGROVE_OTTER = 19
    const val OASIS_JERBOA = 20
    // v1.51.0 ecosystem additions.
    const val CHERRY_HEDGEHOG = 21
    const val GLACIER_PENGUIN = 22
    // v1.53.0 ecosystem additions.
    const val DUNE_FENNEC = 23
    const val MOSS_SLOTH = 24
    // v1.55.0 ecosystem additions.
    const val SNOW_YAK = 25
    const val PLAINS_GAZELLE = 26
    // v1.57.0 ecosystem additions.
    const val BAMBOO_PANDA = 27
    const val MUSHROOM_SNAIL = 28
    // v1.59.0 ecosystem additions.
    const val MAPLE_SQUIRREL = 29
    const val WETLAND_BEAVER = 30
    // v1.61.0 ecosystem additions.
    const val MANGROVE_MUDSKIPPER = 31
    const val STONE_PANGOLIN = 32
    // v1.63.0 ecosystem additions.
    const val CANYON_HYRAX = 33
    const val MEADOW_PIKA = 34
    // v1.65.0 ecosystem additions.
    const val GLACIER_SEAL = 35
    const val OASIS_GERBIL = 36
    // v1.67.0 ecosystem additions.
    const val RAINFOREST_TOUCAN = 37
    const val DESERT_CAMEL = 38
    // v1.69.0 ecosystem additions.
    const val CHERRY_PHEASANT = 39
    const val SNOW_REINDEER = 40
    // v1.71.0 ecosystem additions.
    const val PLAINS_MEERKAT = 41
    const val LAVA_SALAMANDER = 42
    // v1.78.0 ecosystem additions.
    const val REEF_TURTLE = 43
    const val JUNGLE_TAPIR = 44
    // v6.147.0 fauna diversity: four biomes that
    // borrowed another biome's table get their own.
    const val SALT_FLAMINGO = 45
    const val BLACKSAND_GULL = 46
    const val OAK_BOAR = 47
    const val CONIFER_LYNX = 48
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
     * Animals spawn almost everywhere now (v1.25.0 density pass);
     * v1.38.0 gives the volcano its lava beast and the reef its
     * fish, so only the unlit cave biomes stay empty.
     */
    inline fun canSpawnIn(biome: Survival.Biome): Boolean =
        biome != Survival.Biome.CAVE &&
            biome != Survival.Biome.STALACTITE &&
            biome != Survival.Biome.CRYSTAL_CAVE

    /** Reef fish and turtles live in water; the rest walk. */
    inline fun isSwimmer(kind: Int): Boolean =
        kind == REEF_FISH || kind == REEF_TURTLE

    /**
     * Pure water check for a reef-fish spawn column (v1.38.0):
     * the fish cell and the cell below must both be water, so a
     * school never appears on a beach or inside coral rock.
     */
    inline fun fishWaterOk(atFish: Int, below: Int): Boolean =
        (atFish == Blocks.WATER || WaterFlow.isFlowing(atFish)) &&
            (below == Blocks.WATER || WaterFlow.isFlowing(below))

    /** Biome fauna table: which kind a [roll] in 0..1 produces. */
    inline fun kindFor(biome: Survival.Biome, roll: Float): Int = when (biome) {
        // Rainforest toucan (v1.67.0) hops the forest floor;
        // moss sloth (v1.53.0) keeps a share.
        Survival.Biome.RAINFOREST -> when {
            roll < 0.35f -> RAINFOREST_TOUCAN
            roll < 0.70f -> MOSS_SLOTH
            roll < 0.90f -> PARROT
            else -> FROG
        }
        // Jungle tapir (v1.78.0) ambles the jungle floor;
        // the jungle splits from the rainforest table.
        Survival.Biome.JUNGLE -> when {
            roll < 0.35f -> JUNGLE_TAPIR
            roll < 0.65f -> MOSS_SLOTH
            roll < 0.85f -> PARROT
            else -> FROG
        }
        // Mangrove mudskipper (v1.61.0) hops the mudflats;
        // mangrove otter (v1.49.0) keeps a share.
        Survival.Biome.MANGROVE -> when {
            roll < 0.35f -> MANGROVE_MUDSKIPPER
            roll < 0.70f -> MANGROVE_OTTER
            roll < 0.85f -> CRAB
            else -> FROG
        }
        // Wetland beaver (v1.59.0) gnaws among the reeds;
        // reed heron (v1.42.0) keeps a share.
        Survival.Biome.WETLAND -> when {
            roll < 0.35f -> WETLAND_BEAVER
            roll < 0.70f -> REED_HERON
            roll < 0.85f -> CRAB
            else -> FROG
        }
        // Desert camel (v1.67.0) ambles the dunes;
        // dune fennec (v1.53.0) keeps a share.
        Survival.Biome.DESERT -> when {
            roll < 0.35f -> DESERT_CAMEL
            roll < 0.70f -> DUNE_FENNEC
            roll < 0.85f -> RABBIT
            roll < 0.95f -> LIZARD
            else -> CHICKEN
        }
        // Oasis gerbil (v1.65.0) hops the spring grass;
        // oasis jerboa (v1.49.0) keeps a share.
        Survival.Biome.OASIS -> when {
            roll < 0.35f -> OASIS_GERBIL
            roll < 0.70f -> OASIS_JERBOA
            roll < 0.90f -> LIZARD
            else -> FROG
        }
        // Snow reindeer (v1.69.0) paws the snowfields;
        // snow yak (v1.55.0) keeps a share.
        Survival.Biome.SNOW -> when {
            roll < 0.35f -> SNOW_REINDEER
            roll < 0.70f -> SNOW_YAK
            roll < 0.85f -> RABBIT
            roll < 0.95f -> FOX
            else -> GOAT
        }
        // Glacier seal (v1.65.0) basks on the ice;
        // glacier penguin (v1.51.0) keeps a share.
        Survival.Biome.GLACIER -> when {
            roll < 0.35f -> GLACIER_SEAL
            roll < 0.70f -> GLACIER_PENGUIN
            roll < 0.90f -> FOX
            else -> GOAT
        }
        // Meadow pika (v1.63.0) hops the high pasture;
        // meadow marmot (v1.42.0) keeps a share.
        Survival.Biome.MEADOW -> when {
            roll < 0.35f -> MEADOW_PIKA
            roll < 0.70f -> MARMOT
            roll < 0.85f -> GOAT
            roll < 0.95f -> SHEEP
            else -> BIRD
        }
        // Stone-forest pangolin (v1.61.0) shuffles between
        // the pillars; stone badger (v1.44.0) keeps a share.
        Survival.Biome.STONE_FOREST -> when {
            roll < 0.35f -> STONE_PANGOLIN
            roll < 0.70f -> STONE_BADGER
            roll < 0.90f -> GOAT
            else -> SHEEP
        }
        // Canyon hyrax (v1.63.0) grazes the rock shelves;
        // canyon swift (v1.44.0) keeps a share.
        Survival.Biome.CANYON -> when {
            roll < 0.35f -> CANYON_HYRAX
            roll < 0.70f -> CANYON_SWIFT
            roll < 0.90f -> GOAT
            else -> LIZARD
        }
        // Mushroom snail (v1.57.0) creeps the mushroom isle;
        // mushroom beast (v1.40.0) keeps a share.
        Survival.Biome.MUSHROOM_ISLE -> when {
            roll < 0.35f -> MUSHROOM_SNAIL
            roll < 0.75f -> MUSHROOM_BEAST
            roll < 0.90f -> CHICKEN
            else -> FROG
        }
        // Bamboo panda (v1.57.0) nibbles in the bamboo grove;
        // bamboo bear (v1.38.0) keeps a share.
        Survival.Biome.BAMBOO -> when {
            roll < 0.35f -> BAMBOO_PANDA
            roll < 0.70f -> BAMBOO_BEAR
            roll < 0.85f -> CHICKEN
            else -> RABBIT
        }
        // Reef turtle (v1.78.0) paddles the coral lagoon;
        // reef fish keep the larger share.
        Survival.Biome.REEF -> when {
            roll < 0.35f -> REEF_TURTLE
            else -> REEF_FISH
        }
        // Lava salamander (v1.71.0) creeps the ember rock;
        // lava beast keeps the larger share.
        Survival.Biome.VOLCANO -> when {
            roll < 0.35f -> LAVA_SALAMANDER
            else -> LAVA_BEAST
        }
        // Cherry pheasant (v1.69.0) hops the petal floor;
        // cherry hedgehog (v1.51.0) keeps a share.
        Survival.Biome.CHERRY -> when {
            roll < 0.35f -> CHERRY_PHEASANT
            roll < 0.65f -> CHERRY_HEDGEHOG
            roll < 0.85f -> BIRD
            roll < 0.95f -> CHICKEN
            else -> RABBIT
        }
        // Maple squirrel (v1.59.0) bounds through the maple
        // woods; maple deer (v1.40.0) keep a share.
        Survival.Biome.MAPLE -> when {
            roll < 0.35f -> MAPLE_SQUIRREL
            roll < 0.70f -> MAPLE_DEER
            roll < 0.85f -> BIRD
            roll < 0.95f -> SHEEP
            else -> CHICKEN
        }
        // 32-ecosystem fauna (v3.4.0): each new biome
        // reuses the closest existing kinds.
        // Oak boar (v6.147.0) roots under the oaks;
        // deer and squirrel keep shares.
        Survival.Biome.OAK_FOREST -> when {
            roll < 0.35f -> OAK_BOAR
            roll < 0.60f -> MAPLE_DEER
            roll < 0.80f -> MAPLE_SQUIRREL
            roll < 0.92f -> BIRD
            else -> CHICKEN
        }
        // Conifer lynx (v6.147.0) pads the pine
        // floor; fox and rabbit keep shares.
        Survival.Biome.CONIFER_FOREST -> when {
            roll < 0.35f -> CONIFER_LYNX
            roll < 0.60f -> FOX
            roll < 0.80f -> RABBIT
            roll < 0.92f -> BIRD
            else -> SNOW_YAK
        }
        Survival.Biome.GRASSLAND,
        Survival.Biome.FLOWER_PLAINS -> when {
            roll < 0.35f -> PLAINS_GAZELLE
            roll < 0.65f -> SHEEP
            roll < 0.85f -> RABBIT
            else -> BIRD
        }
        Survival.Biome.SAVANNA -> when {
            roll < 0.35f -> PLAINS_GAZELLE
            roll < 0.65f -> PLAINS_MEERKAT
            roll < 0.85f -> LIZARD
            else -> CHICKEN
        }
        Survival.Biome.BADLANDS,
        Survival.Biome.GOBI -> when {
            roll < 0.35f -> DUNE_FENNEC
            roll < 0.65f -> LIZARD
            roll < 0.85f -> RABBIT
            else -> DESERT_CAMEL
        }
        Survival.Biome.TUNDRA -> when {
            roll < 0.35f -> SNOW_REINDEER
            roll < 0.65f -> FOX
            roll < 0.85f -> RABBIT
            else -> GOAT
        }
        Survival.Biome.SWAMP -> when {
            roll < 0.35f -> FROG
            roll < 0.65f -> WETLAND_BEAVER
            roll < 0.85f -> REED_HERON
            else -> CRAB
        }
        // Salt flamingo (v6.147.0) wades the salt
        // pans; crab and lizard keep shares.
        Survival.Biome.SALT_FLAT -> when {
            roll < 0.40f -> SALT_FLAMINGO
            roll < 0.70f -> CRAB
            roll < 0.88f -> LIZARD
            else -> BIRD
        }
        // Black-sand gull (v6.147.0) rides the shore
        // wind; crab and lizard keep shares.
        Survival.Biome.BLACK_SAND -> when {
            roll < 0.40f -> BLACKSAND_GULL
            roll < 0.70f -> CRAB
            roll < 0.88f -> LIZARD
            else -> BIRD
        }
        // Plains meerkat (v1.71.0) hops and digs on the
        // plains; plains gazelle keeps a share.
        else -> when {
            roll < 0.35f -> PLAINS_MEERKAT
            roll < 0.65f -> PLAINS_GAZELLE
            roll < 0.85f -> SHEEP
            roll < 0.95f -> CHICKEN
            else -> BIRD
        }
    }

    /** Herd size for a spawn event (v1.27.0: bigger groups). */
    inline fun herdSize(kind: Int, roll: Float): Int = when (kind) {
        SHEEP, GOAT -> when {
            roll < 0.30f -> 5
            roll < 0.60f -> 4
            roll < 0.85f -> 3
            else -> 2
        }
        BIRD -> when {
            roll < 0.30f -> 5
            roll < 0.60f -> 4
            roll < 0.85f -> 3
            else -> 2
        }
        REEF_FISH -> when {
            roll < 0.30f -> 5
            roll < 0.60f -> 4
            roll < 0.85f -> 3
            else -> 2
        }
        MAPLE_DEER -> when {
            roll < 0.30f -> 4
            roll < 0.65f -> 3
            else -> 2
        }
        MUSHROOM_BEAST -> when {
            roll < 0.35f -> 3
            roll < 0.75f -> 2
            else -> 1
        }
        MARMOT -> when {
            roll < 0.30f -> 4
            roll < 0.65f -> 3
            else -> 2
        }
        REED_HERON -> if (roll < 0.40f) 2 else 1
        CANYON_SWIFT -> when {
            roll < 0.35f -> 4
            roll < 0.70f -> 3
            else -> 2
        }
        STONE_BADGER -> when {
            roll < 0.30f -> 3
            roll < 0.65f -> 2
            else -> 1
        }
        MANGROVE_OTTER -> if (roll < 0.40f) 2 else 1
        OASIS_JERBOA -> when {
            roll < 0.35f -> 3
            else -> 2
        }
        CHERRY_HEDGEHOG -> if (roll < 0.40f) 2 else 1
        DUNE_FENNEC -> if (roll < 0.35f) 3 else 2
        MOSS_SLOTH -> if (roll < 0.40f) 2 else 1
        SNOW_YAK -> if (roll < 0.35f) 3 else 2
        PLAINS_GAZELLE -> when {
            roll < 0.30f -> 4
            roll < 0.65f -> 3
            else -> 2
        }
        BAMBOO_PANDA -> if (roll < 0.40f) 2 else 1
        MUSHROOM_SNAIL -> if (roll < 0.35f) 3 else 2
        MAPLE_SQUIRREL -> if (roll < 0.40f) 2 else 1
        WETLAND_BEAVER -> if (roll < 0.40f) 2 else 1
        MANGROVE_MUDSKIPPER -> if (roll < 0.35f) 3 else 2
        STONE_PANGOLIN -> if (roll < 0.40f) 2 else 1
        CANYON_HYRAX -> if (roll < 0.35f) 3 else 2
        MEADOW_PIKA -> when {
            roll < 0.30f -> 4
            roll < 0.65f -> 3
            else -> 2
        }
        GLACIER_SEAL -> if (roll < 0.35f) 3 else 2
        OASIS_GERBIL -> when {
            roll < 0.30f -> 4
            roll < 0.65f -> 3
            else -> 2
        }
        RAINFOREST_TOUCAN -> if (roll < 0.35f) 3 else 2
        DESERT_CAMEL -> if (roll < 0.40f) 2 else 1
        CHERRY_PHEASANT -> if (roll < 0.35f) 3 else 2
        SNOW_REINDEER -> if (roll < 0.35f) 3 else 2
        PLAINS_MEERKAT -> when {
            roll < 0.30f -> 4
            roll < 0.65f -> 3
            else -> 2
        }
        LAVA_SALAMANDER -> if (roll < 0.40f) 2 else 1
        REEF_TURTLE -> if (roll < 0.40f) 2 else 1
        JUNGLE_TAPIR -> if (roll < 0.40f) 2 else 1
        SALT_FLAMINGO -> when {
            roll < 0.30f -> 5
            roll < 0.60f -> 4
            else -> 3
        }
        BLACKSAND_GULL -> when {
            roll < 0.35f -> 4
            roll < 0.70f -> 3
            else -> 2
        }
        OAK_BOAR -> if (roll < 0.40f) 3 else 2
        CONIFER_LYNX -> if (roll < 0.35f) 2 else 1
        GLACIER_PENGUIN -> when {
            roll < 0.30f -> 4
            roll < 0.65f -> 3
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
    inline fun spawnsPerMinute(successRate: Float): Float =
        60f / SPAWN_INTERVAL_SECONDS * successRate *
            herdSize(SHEEP, 0.5f)

    /** Daytime window for animal spawning (not the monster night). */
    inline fun spawnWindow(timeOfDay: Float): Boolean = !Survival.isNight(timeOfDay)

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
    inline fun lootFor(kind: Int): Int = when (kind) {
        SHEEP, GOAT, FOX -> Blocks.WOOL.toInt()
        PARROT -> Blocks.RAIN_FLOWER.toInt()
        BIRD -> Items.BERRY_SEEDS
        BAMBOO_BEAR -> Blocks.BAMBOO.toInt()
        REEF_FISH -> Items.RAW_FISH
        LAVA_BEAST -> Items.EMBER_CRYSTAL
        MAPLE_DEER -> Blocks.WOOL.toInt()
        MUSHROOM_BEAST -> Blocks.MUSHROOM_RED.toInt()
        MARMOT -> Items.BERRY
        REED_HERON -> Items.RAW_FISH
        CANYON_SWIFT -> Items.BERRY_SEEDS
        STONE_BADGER -> Blocks.STONE.toInt()
        MANGROVE_OTTER -> Items.RAW_FISH
        OASIS_JERBOA -> Items.BERRY_SEEDS
        CHERRY_HEDGEHOG -> Items.BERRY
        GLACIER_PENGUIN -> Items.RAW_FISH
        DUNE_FENNEC -> Items.BERRY_SEEDS
        MOSS_SLOTH -> Blocks.LEAVES.toInt()
        SNOW_YAK -> Blocks.WOOL.toInt()
        PLAINS_GAZELLE -> Items.BERRY_SEEDS
        BAMBOO_PANDA -> Items.BERRY
        MUSHROOM_SNAIL -> Blocks.MUSHROOM_RED.toInt()
        MAPLE_SQUIRREL -> Items.BERRY_SEEDS
        WETLAND_BEAVER -> Blocks.LOG.toInt()
        MANGROVE_MUDSKIPPER -> Items.RAW_FISH
        STONE_PANGOLIN -> Blocks.STONE.toInt()
        CANYON_HYRAX -> Items.BERRY
        MEADOW_PIKA -> Items.BERRY_SEEDS
        GLACIER_SEAL -> Items.RAW_FISH
        OASIS_GERBIL -> Items.BERRY_SEEDS
        RAINFOREST_TOUCAN -> Items.BERRY_SEEDS
        DESERT_CAMEL -> Blocks.WOOL.toInt()
        CHERRY_PHEASANT -> Items.BERRY_SEEDS
        SNOW_REINDEER -> Blocks.WOOL.toInt()
        PLAINS_MEERKAT -> Items.BERRY_SEEDS
        LAVA_SALAMANDER -> Blocks.COAL.toInt()
        REEF_TURTLE -> Items.BERRY
        JUNGLE_TAPIR -> Items.BERRY
        SALT_FLAMINGO -> Items.RAW_FISH
        BLACKSAND_GULL -> Items.RAW_FISH
        OAK_BOAR -> Items.BERRY
        CONIFER_LYNX -> Blocks.WOOL.toInt()
        else -> Items.BERRY
    }

    /** Health per kind (v1.32.0 table; sheep/chicken unchanged). */
    inline fun healthFor(kind: Int): Int = when (kind) {
        SHEEP, GOAT -> SHEEP_HEALTH
        FOX -> 6
        BIRD, REEF_FISH -> 3
        BAMBOO_BEAR -> 12
        LAVA_BEAST -> 14
        MAPLE_DEER -> 9
        MUSHROOM_BEAST -> 10
        MARMOT -> 6
        REED_HERON -> 5
        CANYON_SWIFT -> 3
        STONE_BADGER -> 8
        MANGROVE_OTTER -> 7
        OASIS_JERBOA -> 4
        CHERRY_HEDGEHOG -> 5
        GLACIER_PENGUIN -> 6
        DUNE_FENNEC -> 5
        MOSS_SLOTH -> 7
        SNOW_YAK -> 10
        PLAINS_GAZELLE -> 5
        BAMBOO_PANDA -> 6
        MUSHROOM_SNAIL -> 5
        MAPLE_SQUIRREL -> 4
        WETLAND_BEAVER -> 7
        MANGROVE_MUDSKIPPER -> 4
        STONE_PANGOLIN -> 8
        CANYON_HYRAX -> 6
        MEADOW_PIKA -> 4
        GLACIER_SEAL -> 7
        OASIS_GERBIL -> 4
        RAINFOREST_TOUCAN -> 4
        DESERT_CAMEL -> 9
        CHERRY_PHEASANT -> 4
        SNOW_REINDEER -> 8
        PLAINS_MEERKAT -> 4
        LAVA_SALAMANDER -> 7
        REEF_TURTLE -> 9
        JUNGLE_TAPIR -> 10
        SALT_FLAMINGO -> 5
        BLACKSAND_GULL -> 4
        OAK_BOAR -> 11
        CONIFER_LYNX -> 7
        else -> CHICKEN_HEALTH
    }

    /** Wander speed per kind: lizards dart, foxes trot. */
    inline fun wanderSpeed(kind: Int): Float = when (kind) {
        LIZARD -> 2.1f
        BIRD -> 1.6f
        FOX -> 1.5f
        REEF_FISH -> 1.4f
        LAVA_BEAST -> 0.9f
        BAMBOO_BEAR -> 0.8f
        MAPLE_DEER -> 1.3f
        MUSHROOM_BEAST -> 0.9f
        MARMOT -> 1.0f
        REED_HERON -> 0.7f
        CANYON_SWIFT -> 1.8f
        STONE_BADGER -> 0.9f
        MANGROVE_OTTER -> 1.2f
        OASIS_JERBOA -> 1.5f
        CHERRY_HEDGEHOG -> 0.9f
        GLACIER_PENGUIN -> 1.0f
        DUNE_FENNEC -> 1.4f
        MOSS_SLOTH -> 0.5f
        SNOW_YAK -> 0.8f
        PLAINS_GAZELLE -> 1.6f
        BAMBOO_PANDA -> 1.0f
        MUSHROOM_SNAIL -> 0.4f
        MAPLE_SQUIRREL -> 1.5f
        WETLAND_BEAVER -> 0.9f
        MANGROVE_MUDSKIPPER -> 1.3f
        STONE_PANGOLIN -> 0.7f
        CANYON_HYRAX -> 1.0f
        MEADOW_PIKA -> 1.4f
        GLACIER_SEAL -> 0.8f
        OASIS_GERBIL -> 1.5f
        RAINFOREST_TOUCAN -> 1.4f
        DESERT_CAMEL -> 0.9f
        CHERRY_PHEASANT -> 1.3f
        SNOW_REINDEER -> 1.0f
        PLAINS_MEERKAT -> 1.4f
        LAVA_SALAMANDER -> 0.7f
        REEF_TURTLE -> 0.8f
        JUNGLE_TAPIR -> 0.8f
        SALT_FLAMINGO -> 0.9f
        BLACKSAND_GULL -> 1.4f
        OAK_BOAR -> 1.0f
        CONIFER_LYNX -> 1.3f
        else -> WANDER_SPEED
    }

    /** Flee speed per kind: the new kinds are quick. */
    inline fun fleeSpeed(kind: Int): Float = when (kind) {
        BIRD -> 5.2f
        LIZARD -> 4.6f
        FOX -> 4.4f
        REEF_FISH -> 4.8f
        LAVA_BEAST -> 3.2f
        BAMBOO_BEAR -> 3.0f
        MAPLE_DEER -> 4.6f
        MUSHROOM_BEAST -> 3.4f
        MARMOT -> 4.2f
        REED_HERON -> 4.8f
        CANYON_SWIFT -> 5.4f
        STONE_BADGER -> 3.6f
        MANGROVE_OTTER -> 4.0f
        OASIS_JERBOA -> 4.6f
        CHERRY_HEDGEHOG -> 3.8f
        GLACIER_PENGUIN -> 4.2f
        DUNE_FENNEC -> 5.0f
        MOSS_SLOTH -> 2.6f
        SNOW_YAK -> 3.4f
        PLAINS_GAZELLE -> 5.2f
        BAMBOO_PANDA -> 4.0f
        MUSHROOM_SNAIL -> 1.8f
        MAPLE_SQUIRREL -> 5.0f
        WETLAND_BEAVER -> 3.2f
        MANGROVE_MUDSKIPPER -> 4.6f
        STONE_PANGOLIN -> 2.8f
        CANYON_HYRAX -> 4.2f
        MEADOW_PIKA -> 4.8f
        GLACIER_SEAL -> 3.8f
        OASIS_GERBIL -> 4.8f
        RAINFOREST_TOUCAN -> 4.6f
        DESERT_CAMEL -> 3.6f
        CHERRY_PHEASANT -> 4.4f
        SNOW_REINDEER -> 4.0f
        PLAINS_MEERKAT -> 4.8f
        LAVA_SALAMANDER -> 3.0f
        REEF_TURTLE -> 2.6f
        JUNGLE_TAPIR -> 3.4f
        SALT_FLAMINGO -> 4.8f
        BLACKSAND_GULL -> 5.0f
        OAK_BOAR -> 4.2f
        CONIFER_LYNX -> 4.8f
        else -> FLEE_SPEED
    }

    // Hop launch speed per kind (v1.68.0 table): the
    // animal tick used to walk a sixteen-way or-chain to
    // decide whether a kind hops, then a when for the
    // launch speed, for every animal every tick. Zero
    // means the kind does not hop; every nonzero value
    // is the old when's value for that kind, unchanged.
    @PublishedApi internal val HOP_VY = floatArrayOf(
        0f, 0f, 6.4f, 5.2f, 5.8f, 0f, 0f, 7.2f, 0f, 0f,
        0f, 0f, 0f, 0f, 0f, 0f, 6.8f, 7.6f, 0f, 0f,
        6.0f, 0f, 4.6f, 5.0f, 0f, 0f, 6.4f, 0f, 0f, 5.6f,
        0f, 4.8f, 0f, 0f, 5.4f, 4.2f, 5.8f, 6.6f, 0f,
        6.2f, 0f, 5.2f, 0f, 0f, 0f,
        0f, 0f, 0f, 0f
    )

    /** Hop launch speed for [kind], 0f when it never hops. */
    inline fun hopVy(kind: Int): Float =
        // Fauna bounds hoist (v6.296.0): direct
        // size checks, no indices ranges.
        if (kind >= 0 && kind < HOP_VY.size) HOP_VY[kind] else 0f

    const val KIND_COUNT = 49

    /**
     * Front face per species (v4.4.0): head anchor,
     * eye placement, nose/beak/muzzle and mouth line,
     * drawn over the body so every animal reads face-on.
     * Coordinates are animal-local (forward +z).
     */
    class Face(
        val headY: Float, val headZ: Float,
        val headHalfW: Float, val eyeDx: Float,
        val eyeSize: Float, val noseW: Float,
        val noseH: Float, val muzzle: Float,
        val eyeR: Float, val eyeG: Float, val eyeB: Float,
        val noseR: Float, val noseG: Float, val noseB: Float
    )

    private fun face(
        headY: Float, headZ: Float, halfW: Float,
        muzzle: Float = 0.10f,
        nose: FloatArray = floatArrayOf(0.16f, 0.13f, 0.13f),
        eye: FloatArray = floatArrayOf(0.07f, 0.07f, 0.09f)
    ): Face = Face(
        headY, headZ, halfW, halfW * 0.55f,
        maxOf(0.035f, halfW * 0.30f),
        maxOf(0.05f, halfW * 0.55f),
        maxOf(0.04f, halfW * 0.42f), muzzle,
        eye[0], eye[1], eye[2], nose[0], nose[1], nose[2]
    )

    // Face cache (v6.164.0): drawAnimals asked faceFor
    // for every visible animal every frame, building a
    // fresh Face plus one or two FloatArrays each time
    // for parameters that never change. The table is
    // built once; Face is all-val and drawing only
    // reads it, so sharing one instance per kind is
    // value-identical. Out-of-range kinds keep the
    // old default face through buildFace.
    private val FACE_CACHE: Array<Face> =
        Array(KIND_COUNT) { buildFace(it) }

    fun faceFor(kind: Int): Face =
        if (kind >= 0 && kind < FACE_CACHE.size) {
            FACE_CACHE[kind]
        } else {
            buildFace(kind)
        }

    private fun buildFace(kind: Int): Face = when (kind) {
        SHEEP -> face(0.72f, 0.70f, 0.20f, 0.06f,
            floatArrayOf(0.20f, 0.17f, 0.17f))
        CHICKEN -> face(0.62f, 0.34f, 0.14f, 0.16f,
            floatArrayOf(0.96f, 0.62f, 0.16f))
        PARROT -> face(0.62f, 0.36f, 0.16f, 0.18f,
            floatArrayOf(0.95f, 0.88f, 0.72f))
        FROG -> face(0.34f, 0.40f, 0.24f, 0.04f,
            floatArrayOf(0.20f, 0.50f, 0.22f),
            floatArrayOf(0.10f, 0.10f, 0.08f))
        RABBIT -> face(0.46f, 0.51f, 0.17f, 0.06f,
            floatArrayOf(0.92f, 0.52f, 0.60f),
            floatArrayOf(0.55f, 0.16f, 0.20f))
        CRAB -> face(0.26f, 0.30f, 0.30f, 0.03f,
            floatArrayOf(0.70f, 0.24f, 0.16f))
        GOAT -> face(0.74f, 0.72f, 0.18f, 0.08f)
        BIRD -> face(0.52f, 0.32f, 0.14f, 0.16f,
            floatArrayOf(0.96f, 0.72f, 0.20f))
        LIZARD -> face(0.20f, 0.54f, 0.16f, 0.08f,
            floatArrayOf(0.55f, 0.42f, 0.24f))
        FOX, DUNE_FENNEC -> face(0.62f, 0.68f, 0.20f, 0.22f)
        BAMBOO_BEAR, BAMBOO_PANDA ->
            face(0.72f, 0.68f, 0.30f, 0.08f)
        REEF_FISH -> face(0.32f, 0.38f, 0.13f, 0.06f,
            floatArrayOf(0.85f, 0.45f, 0.40f))
        LAVA_BEAST -> face(0.58f, 0.62f, 0.28f, 0.12f,
            floatArrayOf(0.98f, 0.45f, 0.12f),
            floatArrayOf(1f, 0.55f, 0.15f))
        MAPLE_DEER, SNOW_REINDEER, PLAINS_GAZELLE ->
            face(0.86f, 0.66f, 0.18f, 0.18f)
        MUSHROOM_BEAST -> face(0.52f, 0.54f, 0.26f, 0.08f,
            floatArrayOf(0.85f, 0.55f, 0.55f))
        MARMOT, MEADOW_PIKA, CANYON_HYRAX, PLAINS_MEERKAT ->
            face(0.44f, 0.46f, 0.18f, 0.08f,
            floatArrayOf(0.55f, 0.35f, 0.30f))
        REED_HERON -> face(0.92f, 0.42f, 0.13f, 0.34f,
            floatArrayOf(0.96f, 0.72f, 0.24f))
        CANYON_SWIFT -> face(0.44f, 0.36f, 0.13f, 0.12f,
            floatArrayOf(0.30f, 0.26f, 0.30f))
        STONE_BADGER, WETLAND_BEAVER, MANGROVE_OTTER ->
            face(0.46f, 0.56f, 0.20f, 0.12f)
        OASIS_JERBOA, OASIS_GERBIL ->
            face(0.42f, 0.42f, 0.16f, 0.06f,
                floatArrayOf(0.92f, 0.55f, 0.60f))
        CHERRY_HEDGEHOG, STONE_PANGOLIN ->
            face(0.34f, 0.52f, 0.16f, 0.20f,
                floatArrayOf(0.25f, 0.18f, 0.16f))
        GLACIER_PENGUIN -> face(0.78f, 0.30f, 0.18f, 0.20f,
            floatArrayOf(0.96f, 0.62f, 0.18f))
        MOSS_SLOTH -> face(0.60f, 0.48f, 0.22f, 0.05f,
            floatArrayOf(0.45f, 0.35f, 0.28f))
        SNOW_YAK, DESERT_CAMEL, JUNGLE_TAPIR ->
            face(0.84f, 0.78f, 0.24f, 0.20f,
                floatArrayOf(0.35f, 0.26f, 0.22f))
        MUSHROOM_SNAIL -> face(0.34f, 0.42f, 0.14f, 0.04f,
            floatArrayOf(0.80f, 0.60f, 0.55f))
        MAPLE_SQUIRREL -> face(0.48f, 0.46f, 0.16f, 0.08f,
            floatArrayOf(0.60f, 0.38f, 0.30f))
        MANGROVE_MUDSKIPPER -> face(0.30f, 0.44f, 0.18f, 0.04f,
            floatArrayOf(0.40f, 0.45f, 0.35f),
            floatArrayOf(0.95f, 0.80f, 0.25f))
        GLACIER_SEAL -> face(0.42f, 0.58f, 0.22f, 0.10f,
            floatArrayOf(0.25f, 0.22f, 0.24f))
        RAINFOREST_TOUCAN -> face(0.66f, 0.40f, 0.16f, 0.42f,
            floatArrayOf(0.98f, 0.62f, 0.14f))
        CHERRY_PHEASANT -> face(0.58f, 0.40f, 0.14f, 0.18f,
            floatArrayOf(0.85f, 0.70f, 0.45f))
        LAVA_SALAMANDER -> face(0.24f, 0.52f, 0.16f, 0.06f,
            floatArrayOf(0.90f, 0.40f, 0.15f),
            floatArrayOf(1f, 0.60f, 0.20f))
        REEF_TURTLE -> face(0.34f, 0.62f, 0.16f, 0.10f,
            floatArrayOf(0.35f, 0.55f, 0.38f))
        SALT_FLAMINGO -> face(1.02f, 0.44f, 0.13f, 0.30f,
            floatArrayOf(0.96f, 0.55f, 0.45f))
        BLACKSAND_GULL -> face(0.56f, 0.40f, 0.14f, 0.26f,
            floatArrayOf(0.98f, 0.72f, 0.20f))
        OAK_BOAR -> face(0.52f, 0.66f, 0.22f, 0.14f,
            floatArrayOf(0.62f, 0.45f, 0.42f))
        CONIFER_LYNX -> face(0.60f, 0.60f, 0.19f, 0.10f)
        else -> face(0.52f, 0.52f, 0.20f)
    }

    /** True flyers; chicken/pheasant only flutter. */
    inline fun isFlyer(kind: Int): Boolean =
        kind == BIRD || kind == PARROT ||
            kind == REED_HERON || kind == CANYON_SWIFT ||
            kind == RAINFOREST_TOUCAN ||
            kind == SALT_FLAMINGO || kind == BLACKSAND_GULL

    inline fun isFlutterer(kind: Int): Boolean =
        kind == CHICKEN || kind == CHERRY_PHEASANT

    /** Cruise height above ground per flyer. */
    fun cruiseHeight(kind: Int): Float = when (kind) {
        CANYON_SWIFT -> 16f
        BLACKSAND_GULL -> 13f
        REED_HERON -> 12f
        SALT_FLAMINGO -> 11f
        RAINFOREST_TOUCAN, PARROT -> 10f
        BIRD -> 9f
        else -> 2.5f
    }

    fun flightSpeed(kind: Int): Float = when (kind) {
        CANYON_SWIFT -> 7.5f
        BLACKSAND_GULL -> 6.0f
        REED_HERON -> 5.5f
        SALT_FLAMINGO -> 5.2f
        RAINFOREST_TOUCAN, PARROT -> 5.0f
        BIRD -> 4.6f
        else -> 3.2f
    }
}

/**
 * Bird flight state machine (v4.4.0, pure): perch,
 * takeoff climb, circling at cruise height, landing
 * descent. The renderer owns position/collision; this
 * decides vertical speed, turn rate and wing rate, and
 * guarantees ground clearance while airborne.
 */
object BirdFlight {
    const val PERCH = 0
    const val TAKEOFF = 1
    const val CIRCLE = 2
    const val LAND = 3

    /** Wing flap rate multiplier per state. */
    fun wingRate(state: Int): Float = when (state) {
        TAKEOFF -> 2.6f
        CIRCLE -> 1.1f
        LAND -> 1.9f
        else -> 0.25f
    }

    /** Wing amplitude per state (glide = shallow). */
    fun wingAmp(state: Int): Float = when (state) {
        TAKEOFF -> 0.30f
        CIRCLE -> 0.13f
        LAND -> 0.24f
        else -> 0.03f
    }

    /**
     * Vertical speed toward [targetY] with ground
     * clearance: airborne birds never sink below
     * ground + 1.2 unless landing on the target.
     */
    fun verticalSpeed(
        state: Int, y: Float, targetY: Float, groundY: Float
    ): Float {
        val want = when (state) {
            TAKEOFF -> 3.4f
            CIRCLE -> (targetY - y).coerceIn(-1.6f, 1.6f)
            LAND -> (targetY - y).coerceIn(-2.0f, 0.6f)
            else -> 0f
        }
        return if (state != LAND && state != PERCH &&
            y < groundY + 1.2f
        ) {
            maxOf(want, 2.2f)
        } else {
            want
        }
    }

    /** Next state when the state timer expires. */
    fun nextState(state: Int, flutterer: Boolean): Int =
        when (state) {
            PERCH -> TAKEOFF
            TAKEOFF -> if (flutterer) LAND else CIRCLE
            CIRCLE -> LAND
            else -> PERCH
        }

    /** Seconds a state lasts, from a 0..1 roll. */
    fun stateSeconds(
        state: Int, flutterer: Boolean, roll: Float
    ): Float = when (state) {
        PERCH -> 3f + roll * 7f
        TAKEOFF -> if (flutterer) 0.9f else 2.2f
        CIRCLE -> 8f + roll * 14f
        else -> 6f
    }

    /** Unstick: collision while airborne climbs+turns. */
    fun unstickVy(state: Int): Float =
        if (state == PERCH) 0f else 4.2f
}

