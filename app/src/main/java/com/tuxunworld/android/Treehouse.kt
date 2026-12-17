package com.tuxunworld.android

/**
 * Treehouse (v6.146.0, generator v43 new saves
 * only): a super giant tree with a roomy wooden
 * platform house in its canopy, a loot chest in
 * the corner and vines to climb in. One candidate
 * per 384-block region, forest biomes only.
 */
object Treehouse {
    const val REGION = 384
    const val PASS_RATE = 0.45f
    const val TRUNK_H = 16
    const val PLATFORM_R = 3

    fun isForest(biome: Survival.Biome, gen65: Boolean = true): Boolean =
        GiantTree.species(biome, gen65) != null
}
