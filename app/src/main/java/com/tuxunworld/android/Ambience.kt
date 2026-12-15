package com.tuxunworld.android

/**
 * Ambience + music selection (v4.1.0): pure mapping from
 * where the player is (biome, night, underground, in
 * water, dimension, weather) to one of the shipped
 * original loops in assets/sounds (tools/
 * build_audio_v410.py, see CREDITS.md). Playback lives in
 * SoundFx; this object only decides, so it unit-tests
 * without Android.
 */
object Ambience {
    const val FOREST_DAY = "amb_forest_day"
    const val FOREST_NIGHT = "amb_forest_night"
    const val JUNGLE = "amb_jungle"
    const val DESERT = "amb_desert"
    const val SNOW = "amb_snow"
    const val OCEAN = "amb_ocean"
    const val CAVE = "amb_cave"
    const val SWAMP = "amb_swamp"

    val LOOPS = listOf(
        FOREST_DAY, FOREST_NIGHT, JUNGLE, DESERT,
        SNOW, OCEAN, CAVE, SWAMP
    )

    const val MUSIC_DAY = "music_day"
    const val MUSIC_NIGHT = "music_night"
    const val MUSIC_MENU = "music_menu"
    val MUSIC = listOf(MUSIC_DAY, MUSIC_NIGHT, MUSIC_MENU)

    /** Silence between music tracks, seconds. */
    const val MUSIC_GAP_SECONDS = 18

    data class Choice(val loop: String, val gain: Float)

    /**
     * Pick the ambience loop. Priority: dimension and
     * deep underground hear the cave; in water the ocean
     * muffles through; otherwise the biome decides, with
     * night swapping forest birds for crickets. Rain or
     * snow weather ducks the gain so the weather loop
     * stays in front.
     */
    fun choose(
        biome: Survival.Biome,
        night: Boolean,
        underground: Boolean,
        inWater: Boolean,
        dimension: Boolean,
        weatherKind: Int
    ): Choice {
        val loop = when {
            dimension || underground -> CAVE
            inWater -> OCEAN
            else -> when (biome) {
                Survival.Biome.JUNGLE,
                Survival.Biome.RAINFOREST,
                Survival.Biome.MANGROVE,
                Survival.Biome.BAMBOO -> JUNGLE
                Survival.Biome.DESERT,
                Survival.Biome.CANYON,
                Survival.Biome.OASIS,
                Survival.Biome.BADLANDS,
                Survival.Biome.GOBI,
                Survival.Biome.SALT_FLAT,
                Survival.Biome.SAVANNA,
                Survival.Biome.VOLCANO,
                Survival.Biome.BLACK_SAND -> DESERT
                Survival.Biome.SNOW,
                Survival.Biome.GLACIER,
                Survival.Biome.TUNDRA -> SNOW
                Survival.Biome.REEF -> OCEAN
                Survival.Biome.WETLAND,
                Survival.Biome.SWAMP,
                Survival.Biome.MUSHROOM_ISLE -> SWAMP
                Survival.Biome.CAVE,
                Survival.Biome.STALACTITE,
                Survival.Biome.CRYSTAL_CAVE -> CAVE
                else -> if (night) FOREST_NIGHT else FOREST_DAY
            }
        }
        var gain = when (loop) {
            CAVE -> 0.85f
            DESERT, SNOW -> 0.8f
            OCEAN -> 0.9f
            else -> 1f
        }
        if (inWater && loop == OCEAN) gain = 0.55f
        // WeatherSystem.Kind: 0 clear, 1 rain, 2 snow,
        // 3 thunder, 4 fog. Wet weather ducks hardest.
        if (loop != CAVE) {
            gain *= when (weatherKind) {
                1, 2, 3 -> 0.45f
                4 -> 0.8f
                else -> 1f
            }
        }
        return Choice(loop, gain.coerceIn(0f, 1f))
    }

    /** Music track for the moment; cave/dimension duck. */
    fun musicFor(
        playing: Boolean,
        night: Boolean,
        underground: Boolean,
        dimension: Boolean
    ): Choice {
        val track = when {
            !playing -> MUSIC_MENU
            night -> MUSIC_NIGHT
            else -> MUSIC_DAY
        }
        val gain = when {
            dimension -> 0.45f
            underground -> 0.55f
            else -> 1f
        }
        return Choice(track, gain)
    }
}
