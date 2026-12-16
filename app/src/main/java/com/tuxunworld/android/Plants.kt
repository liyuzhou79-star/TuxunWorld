package com.tuxunworld.android

/**
 * Plant overhaul (v6.6.0): leaf hue table per biome
 * and falling-leaf rules. Healthy greens live at
 * 115-150 degrees; the old dirty yellow-green band
 * (70-90) is banned for green canopies. Cherry and
 * maple keep their blossom/autumn hues.
 */
object Plants {

    /** Main canopy hue (degrees) per biome. */
    fun leafHue(biome: Survival.Biome): Int = when (biome) {
        Survival.Biome.PLAINS -> 128
        Survival.Biome.OAK_FOREST -> 132
        Survival.Biome.GRASSLAND -> 118
        Survival.Biome.CONIFER_FOREST -> 148
        Survival.Biome.RAINFOREST -> 142
        Survival.Biome.JUNGLE -> 138
        Survival.Biome.CHERRY -> 338
        Survival.Biome.BAMBOO -> 122
        Survival.Biome.MAPLE -> 24
        Survival.Biome.SAVANNA -> 96
        Survival.Biome.MANGROVE -> 144
        Survival.Biome.WETLAND -> 130
        Survival.Biome.SWAMP -> 136
        Survival.Biome.MEADOW -> 126
        Survival.Biome.FLOWER_PLAINS -> 124
        Survival.Biome.SNOW, Survival.Biome.GLACIER,
        Survival.Biome.TUNDRA -> 150
        Survival.Biome.DESERT, Survival.Biome.GOBI,
        Survival.Biome.BADLANDS, Survival.Biome.OASIS -> 116
        else -> 130
    }

    /** True for blocks that shed falling leaves. */
    fun shedsLeaves(block: Int): Boolean =
        block == Blocks.LEAVES ||
            block == Blocks.LEAVES_DARK ||
            block == Blocks.LEAVES_LIGHT ||
            block == Blocks.CHERRY_LEAVES ||
            block == Blocks.MAPLE_LEAVES ||
            // Rainforest big leaves and bamboo
            // shed too (v6.56.0).
            block == Blocks.BIG_LEAF ||
            block == Blocks.BAMBOO

    /** Falling-leaf particle colour (ARGB) per leaf block. */
    fun leafParticleColor(block: Int): Int = when (block) {
        Blocks.LEAVES_DARK -> 0xFF1E6B4A.toInt()
        Blocks.LEAVES_LIGHT -> 0xFF7ED957.toInt()
        Blocks.CHERRY_LEAVES -> 0xFFF6B8D0.toInt()
        Blocks.MAPLE_LEAVES -> 0xFFE07B2A.toInt()
        Blocks.BIG_LEAF -> 0xFF2E8A3E.toInt()
        Blocks.BAMBOO -> 0xFF8ED957.toInt()
        else -> 0xFF4CAF50.toInt()
    }

    /**
     * Trunk material per biome (v6.9.0): pine for
     * cold conifers, cherry dark bark, mangrove wet
     * red wood, palm fibre rings on warm shores,
     * weathered dead wood on volcanic ground.
     */
    fun trunkBlockFor(biome: Survival.Biome): Int =
        when (biome) {
            Survival.Biome.CONIFER_FOREST,
            Survival.Biome.SNOW, Survival.Biome.GLACIER,
            Survival.Biome.TUNDRA -> Blocks.PINE_LOG
            Survival.Biome.CHERRY -> Blocks.CHERRY_LOG
            Survival.Biome.MANGROVE,
            Survival.Biome.SWAMP -> Blocks.MANGROVE_LOG
            Survival.Biome.OASIS,
            Survival.Biome.BLACK_SAND -> Blocks.PALM_LOG
            Survival.Biome.VOLCANO -> Blocks.DEAD_LOG
            else -> Blocks.LOG
        }

    /** Fluffy canopy edge-tuft probability. */
    const val FLUFF_CHANCE = 0.30f

    /** Shed cadence: one probe every this many seconds. */
    const val SHED_INTERVAL = 0.22f

    /** Probe radius around the player (blocks). */
    const val SHED_RADIUS = 9

    /** Slow fall speed for shed leaves (blocks/s). */
    const val SHED_FALL_SPEED = 0.55f

    /** Sway amplitude for shed leaves (blocks/s). */
    const val SHED_SWAY = 0.45f
}
