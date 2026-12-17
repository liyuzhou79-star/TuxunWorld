package com.tuxunworld.android

/**
 * Giant tree per biome (v6.144.0, generator v41
 * new saves only): every forest biome grows its
 * own giant, leaf and trunk matched to the biome.
 * Treeless biomes (desert, snow, ocean...) return
 * null and never get a forced giant.
 */
object GiantTree {
    /** [leaf, log] for [biome], or null. */
    fun species(biome: Survival.Biome, gen65: Boolean = true): IntArray? =
        when (biome) {
            Survival.Biome.PLAINS,
            Survival.Biome.GRASSLAND,
            Survival.Biome.FLOWER_PLAINS ->
                intArrayOf(Blocks.LEAVES, Blocks.LOG)
            Survival.Biome.JUNGLE,
            Survival.Biome.RAINFOREST ->
                intArrayOf(Blocks.LEAVES_DARK, Blocks.LOG)
            Survival.Biome.OAK_FOREST ->
                intArrayOf(Blocks.LEAVES_DARK, Blocks.LOG)
            Survival.Biome.CONIFER_FOREST,
            Survival.Biome.TUNDRA ->
                intArrayOf(Blocks.LEAVES_DARK, Blocks.PINE_LOG)
            Survival.Biome.CHERRY ->
                intArrayOf(
                    Blocks.CHERRY_LEAVES, Blocks.CHERRY_LOG
                )
            Survival.Biome.MAPLE ->
                intArrayOf(Blocks.MAPLE_LEAVES, Blocks.LOG)
            // Bamboo grows no giant canopy from
            // gen65 (v6.210.0 device order);
            // older saves keep theirs.
            Survival.Biome.BAMBOO -> if (gen65) {
                null
            } else {
                intArrayOf(Blocks.LEAVES_LIGHT, Blocks.BAMBOO)
            }
            Survival.Biome.SAVANNA ->
                intArrayOf(Blocks.LEAVES_LIGHT, Blocks.LOG)
            Survival.Biome.SWAMP,
            Survival.Biome.WETLAND,
            Survival.Biome.MANGROVE ->
                intArrayOf(
                    Blocks.LEAVES_DARK, Blocks.MANGROVE_LOG
                )
            Survival.Biome.MEADOW ->
                intArrayOf(Blocks.LEAVES, Blocks.LOG)
            else -> null
        }

    fun density(exaggerated: Boolean, gen41: Boolean): Float =
        if (gen41) {
            if (exaggerated) 0.0032f else 0.0011f
        } else {
            if (exaggerated) 0.0024f else 0.0007f
        }
}
