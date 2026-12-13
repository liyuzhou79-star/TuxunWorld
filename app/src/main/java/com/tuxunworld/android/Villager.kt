package com.tuxunworld.android

/**
 * Village villagers (v1.15.0): original blocky residents for the
 * villages that have stood empty since v1.7.0. Pure logic here —
 * schedule, names, lines and trades — so it is unit tested on the
 * JVM; the renderer owns movement and drawing.
 *
 * A villager is identified deterministically by (village centre,
 * index): walking back to the same village always meets the same
 * three people with the same jobs. Villagers are not saved; they
 * respawn from the seed when the player comes near, and trade
 * counts do not persist (stated plainly in the release notes).
 */
object Villagers {
    const val PER_VILLAGE = 3

    /** Professions: 0 farmer, 1 woodcutter, 2 fisher. */
    const val FARMER = 0
    const val WOODCUTTER = 1
    const val FISHER = 2

    val PROFESSION_NAMES = listOf("农夫", "樵夫", "渔夫")

    private val NAMES = listOf(
        "阿禾", "老松", "小渔", "青禾", "大山", "阿蓝",
        "麦子", "石头", "阿泉", "春芽", "老柏", "小满"
    )

    /** Deterministic name for villager [index] of a village. */
    fun nameFor(centerX: Int, centerZ: Int, index: Int): String {
        val h = mix(centerX, centerZ, index * 7 + 1)
        return NAMES[(h % NAMES.size).toInt()]
    }

    /** Each village gets one of each profession, order by seed. */
    fun professionFor(centerX: Int, centerZ: Int, index: Int): Int =
        ((index + mix(centerX, centerZ, 3) % PER_VILLAGE) % PER_VILLAGE)
            .toInt()

    private fun mix(x: Int, z: Int, salt: Int): Long {
        var h = x.toLong() * 374761393L + z.toLong() * 668265263L +
            salt.toLong() * 2246822519L
        h = (h xor (h shr 13)) * 1274126177L
        h = h xor (h shr 16)
        return h and 0x7FFFFFFFL
    }

    enum class Phase { WANDER, HEAD_HOME, AT_HOME }

    /**
     * Daily schedule from timeOfDay (0 sunrise, 0.25 noon,
     * 0.5 sunset, 0.75 midnight): wander the village by day, head
     * home at dusk, stay by the house through the night.
     */
    fun phaseAt(timeOfDay: Float): Phase = when {
        timeOfDay in 0.02f..0.44f -> Phase.WANDER
        timeOfDay in 0.44f..0.56f -> Phase.HEAD_HOME
        timeOfDay >= 0.56f || timeOfDay < 0.02f -> Phase.AT_HOME
        else -> Phase.WANDER
    }

    /** One trade: pay [giveCount] of [giveItem], receive the goods. */
    class Trade(
        val giveItem: Int, val giveCount: Int,
        val getItem: Int, val getCount: Int
    ) {
        fun describe(): String =
            "${Items.name(giveItem)}×$giveCount 换 " +
                "${Items.name(getItem)}×$getCount"
    }

    /** The standing offer of a profession (one clear deal each). */
    fun tradeFor(profession: Int): Trade = when (profession) {
        FARMER -> Trade(Items.WHEAT, 3, Items.BREAD, 1)
        WOODCUTTER -> Trade(Blocks.LOG.toInt(), 4, Items.STICK, 8)
        else -> Trade(Items.RAW_FISH, 2, Items.COOKED_FISH, 1)
    }

    fun canTrade(inventory: Inventory, profession: Int): Boolean {
        if (inventory.creative) return true
        val trade = tradeFor(profession)
        return inventory.count(trade.giveItem) >= trade.giveCount
    }

    /**
     * Settle a trade: deduct the payment and hand over the goods.
     * Returns false (and changes nothing) when the player cannot pay.
     * Creative mode trades free, matching crafting.
     */
    fun applyTrade(inventory: Inventory, profession: Int): Boolean {
        val trade = tradeFor(profession)
        if (!inventory.creative) {
            if (inventory.count(trade.giveItem) < trade.giveCount) {
                return false
            }
            inventory.remove(trade.giveItem, trade.giveCount)
        }
        inventory.add(trade.getItem, trade.getCount)
        return true
    }

    private val DAY_LINES = mapOf(
        FARMER to listOf(
            "今年的麦子长得不错，河边的水浇地最肥。",
            "种地先耕地，靠水近的土湿润，长得快。",
            "浆果丛在丛林里最多，采的时候轻一点。"
        ),
        WOODCUTTER to listOf(
            "砍树记得留几棵，村子周围绿一点好看。",
            "巨树在平原和丛林里，粗得很，一棵够盖小屋。",
            "原木换木棍，找我准没错。"
        ),
        FISHER to listOf(
            "河里鱼多，浮漂下沉的时候再收竿。",
            "雨天鱼咬钩快，就是衣裳容易湿。",
            "鲜鱼烤熟了更顶饿，我这儿能换。"
        )
    )

    private val NIGHT_LINE = "天黑了，夜里有怪，早点回屋休息吧。"

    /** A line of dialogue; rotates by [talkCount], night line at dark. */
    fun lineFor(profession: Int, timeOfDay: Float, talkCount: Int): String {
        if (phaseAt(timeOfDay) == Phase.AT_HOME) return NIGHT_LINE
        val lines = DAY_LINES[profession] ?: DAY_LINES.getValue(FARMER)
        return lines[((talkCount % lines.size) + lines.size) % lines.size]
    }
}
