package com.tuxunworld.android

/**
 * Farming rules (v1.8.0), pure logic for JVM unit tests.
 *
 * Simplified model, stated plainly in the help text: crops only grow
 * while the game is running and their chunk is loaded. Farmland is wet
 * when water is within 4 blocks horizontally (and one block up/down),
 * or when rain falls on exposed farmland; wet crops grow about twice
 * as fast as dry ones.
 */
object Farming {
    /** Seconds between growth checks for loaded crops. */
    const val GROWTH_INTERVAL = 5f

    /** Horizontal distance water can moisten farmland. */
    const val MOISTURE_RADIUS = 4

    fun canTill(block: Byte): Boolean =
        block == Blocks.GRASS || block == Blocks.JUNGLE_GRASS ||
            block == Blocks.DIRT

    fun isBerryCrop(block: Byte): Boolean =
        block in Blocks.BERRY_CROP_1..Blocks.BERRY_CROP_3

    fun isWheatCrop(block: Byte): Boolean =
        block in Blocks.WHEAT_CROP_1..Blocks.WHEAT_CROP_3

    /** 1 = sprout, 2 = growing, 3 = mature; 0 = not a crop. */
    fun stageOf(block: Byte): Int = when (block) {
        Blocks.BERRY_CROP_1, Blocks.WHEAT_CROP_1 -> 1
        Blocks.BERRY_CROP_2, Blocks.WHEAT_CROP_2 -> 2
        Blocks.BERRY_CROP_3, Blocks.WHEAT_CROP_3 -> 3
        else -> 0
    }

    fun isMature(block: Byte): Boolean = stageOf(block) == 3

    /** Next growth stage, or the same block when already mature. */
    fun nextStage(block: Byte): Byte = when (block) {
        Blocks.BERRY_CROP_1 -> Blocks.BERRY_CROP_2
        Blocks.BERRY_CROP_2 -> Blocks.BERRY_CROP_3
        Blocks.WHEAT_CROP_1 -> Blocks.WHEAT_CROP_2
        Blocks.WHEAT_CROP_2 -> Blocks.WHEAT_CROP_3
        else -> block
    }

    /**
     * Stage left behind after a gentle harvest with the place button:
     * berry plants keep a grown bush, wheat is cut back to a sprout.
     */
    fun afterHarvest(block: Byte): Byte = when (block) {
        Blocks.BERRY_CROP_3 -> Blocks.BERRY_CROP_2
        Blocks.WHEAT_CROP_3 -> Blocks.WHEAT_CROP_1
        else -> block
    }

    fun cropForSeed(seedItem: Int): Byte? = when (seedItem) {
        Items.BERRY_SEEDS -> Blocks.BERRY_CROP_1
        Items.WHEAT_SEEDS -> Blocks.WHEAT_CROP_1
        else -> null
    }

    fun seedForCrop(block: Byte): Int? = when {
        isBerryCrop(block) -> Items.BERRY_SEEDS
        isWheatCrop(block) -> Items.WHEAT_SEEDS
        else -> null
    }

    fun isSeed(item: Int): Boolean =
        item == Items.BERRY_SEEDS || item == Items.WHEAT_SEEDS

    /** Moisture rule: nearby water, or rain on exposed farmland. */
    fun isMoist(hasWaterNearby: Boolean, raining: Boolean, exposed: Boolean): Boolean =
        hasWaterNearby || (raining && exposed)

    /** Chance to advance one stage per growth check. */
    fun growthChance(moist: Boolean, raining: Boolean): Float = when {
        moist && raining -> 0.55f
        moist -> 0.45f
        raining -> 0.30f
        else -> 0.22f
    }

    fun shouldGrow(roll: Float, moist: Boolean, raining: Boolean): Boolean =
        roll < growthChance(moist, raining)

    /**
     * Extra seed drop when digging [block] with a [roll] in 0..1.
     * Grass hides wheat seeds; berry bushes sometimes drop berry seeds.
     */
    fun seedDropFor(block: Byte, roll: Float): Int? = when (block) {
        Blocks.GRASS, Blocks.JUNGLE_GRASS ->
            if (roll < 0.35f) Items.WHEAT_SEEDS else null
        Blocks.BERRY_BUSH ->
            if (roll < 0.50f) Items.BERRY_SEEDS else null
        else -> null
    }

    /**
     * Full yield of digging a crop up (main drop + extra drops combined
     * as item to count). Immature crops only give their seed back.
     */
    fun digYield(block: Byte): Map<Int, Int> = when (block) {
        Blocks.BERRY_CROP_3 -> mapOf(Items.BERRY to 2, Items.BERRY_SEEDS to 1)
        Blocks.WHEAT_CROP_3 -> mapOf(Items.WHEAT to 1, Items.WHEAT_SEEDS to 1)
        Blocks.BERRY_CROP_1, Blocks.BERRY_CROP_2 ->
            mapOf(Items.BERRY_SEEDS to 1)
        Blocks.WHEAT_CROP_1, Blocks.WHEAT_CROP_2 ->
            mapOf(Items.WHEAT_SEEDS to 1)
        else -> emptyMap()
    }

    /** Yield of a gentle mature harvest (place button, plant stays). */
    fun harvestYield(block: Byte): Map<Int, Int> = when (block) {
        Blocks.BERRY_CROP_3 -> mapOf(Items.BERRY to 2)
        Blocks.WHEAT_CROP_3 -> mapOf(Items.WHEAT to 1)
        else -> emptyMap()
    }
}
