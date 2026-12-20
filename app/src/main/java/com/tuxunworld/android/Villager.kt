package com.tuxunworld.android

/**
 * Village villagers (v1.15.0): original blocky residents for the
 * villages that have stood empty since v1.7.0. Pure logic here —
 * schedule, names, lines and trades — so it is unit tested on the
 * JVM; the renderer owns movement and drawing.
 *
 * A villager is identified deterministically by (village centre,
 * index): walking back to the same village always meets the same
 * four people with the same jobs. Villagers are not saved; they
 * respawn from the seed when the player comes near, and trade
 * counts do not persist (stated plainly in the release notes).
 */
object Villagers {
    const val PER_VILLAGE = 4

    /** Professions: 0 farmer, 1 woodcutter, 2 fisher, 3 mason. */
    const val FARMER = 0
    const val WOODCUTTER = 1
    const val FISHER = 2
    const val MASON = 3

    val PROFESSION_NAMES = listOf("农夫", "樵夫", "渔夫", "石匠")

    @PublishedApi internal val NAMES = listOf(
        "阿禾", "老松", "小渔", "青禾", "大山", "阿蓝",
        "麦子", "石头", "阿泉", "春芽", "老柏", "小满",
        "老岩", "青砖", "阿瓦", "大柱"
    )

    /** Deterministic name for villager [index] of a village. */
    inline fun nameFor(centerX: Int, centerZ: Int, index: Int): String {
        val h = mix(centerX, centerZ, index * 7 + 1)
        return NAMES[(h % NAMES.size).toInt()]
    }

    /** Each village gets one of each profession, order by seed. */
    inline fun professionFor(centerX: Int, centerZ: Int, index: Int): Int =
        ((index + mix(centerX, centerZ, 3) % PER_VILLAGE) % PER_VILLAGE)
            .toInt()

    @PublishedApi internal inline fun mix(x: Int, z: Int, salt: Int): Long {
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
    inline fun phaseAt(timeOfDay: Float): Phase = when {
        timeOfDay >= 0.02f && timeOfDay <= 0.44f -> Phase.WANDER
        timeOfDay >= 0.44f && timeOfDay <= 0.56f -> Phase.HEAD_HOME
        timeOfDay >= 0.56f || timeOfDay < 0.02f -> Phase.AT_HOME
        else -> Phase.WANDER
    }

    /** One trade tier: pay [cost], receive the goods. */
    class Trade(
        val cost: Map<Int, Int>,
        val getItem: Int, val getCount: Int
    ) {
        constructor(
            giveItem: Int, giveCount: Int, getItem: Int, getCount: Int
        ) : this(mapOf(giveItem to giveCount), getItem, getCount)

        /** First cost entry, for the original one-item deal shape. */
        val giveItem: Int get() = cost.keys.first()
        val giveCount: Int get() = cost.values.first()

        fun describe(costOverride: Map<Int, Int> = cost): String {
            // Manual build (v6.412.0): trade lists
            // refresh this per row.
            val sb = StringBuilder()
            var first = true
            for ((id, count) in costOverride) {
                if (!first) sb.append('+')
                first = false
                sb.append(Items.name(id)).append('×')
                    .append(count)
            }
            sb.append(" 换 ").append(Items.name(getItem))
                .append('×').append(getCount)
            return sb.toString()
        }
    }

    /**
     * Four trade tiers per profession (v1.18.0 three tiers,
     * v1.36.0 adds a fourth "good goods" tier). Tier 2 unlocks at
     * affection [AFFECTION_UNLOCK], tier 3 at [AFFECTION_UNLOCK2];
     * talking settles the highest tier the player can pay for and
     * the villager stocks.
     */
    // Static trade tables (v1.37.0): tradesFor used to rebuild
    // the list, four Trade objects and their cost maps on every
    // call, and chooseTier/costFor rebuilt them per tier again.
    // Trades are read-only everywhere, so one table per
    // profession (index 3 = fisher, the old else branch) plus
    // prebuilt discounted costs serve every call.
    @PublishedApi internal val TRADE_TABLES: Array<List<Trade>> = arrayOf(
        buildTrades(FARMER), buildTrades(WOODCUTTER),
        buildTrades(FISHER), buildTrades(MASON)
    )

    private val DISCOUNTED_COSTS: Array<Array<Map<Int, Int>>> =
        Array(TRADE_TABLES.size) { profession ->
            Array(TIERS) { tier ->
                if (tier < 2) {
                    TRADE_TABLES[profession][tier].cost.mapValues {
                        maxOf(1, it.value - 1)
                    }
                } else {
                    TRADE_TABLES[profession][tier].cost
                }
            }
        }

    // Villager bounds hoist (v6.296.0):
    // direct size check, no indices range.
    inline fun tradesFor(profession: Int): List<Trade> =
        if (profession >= 0 &&
            profession < TRADE_TABLES.size) {
            TRADE_TABLES[profession]
        } else {
            TRADE_TABLES[FISHER]
        }

    private fun buildTrades(profession: Int): List<Trade> =
        when (profession) {
        FARMER -> listOf(
            Trade(Items.WHEAT, 3, Items.BREAD, 1),
            Trade(Items.BERRY, 2, Items.BERRY_BREAD, 1),
            Trade(Items.WHEAT, 6, Items.BREAD, 2),
            Trade(
                mapOf(Items.WHEAT to 4, Items.BERRY to 2),
                Items.BERRY_BREAD, 2
            )
        )
        WOODCUTTER -> listOf(
            Trade(Blocks.LOG.toInt(), 4, Items.STICK, 8),
            Trade(Blocks.PLANKS.toInt(), 2, Items.STICK, 4),
            Trade(Blocks.LOG.toInt(), 8, Blocks.PLANKS.toInt(), 6),
            Trade(Blocks.LOG.toInt(), 3, Items.FENCE_GATE, 2)
        )
        MASON -> listOf(
            // The mason (v1.30.0) sells building material, tying
            // village trade into the building expansion.
            Trade(Blocks.STONE.toInt(), 4, Blocks.STONE_BRICK.toInt(), 2),
            Trade(
                mapOf(
                    Blocks.STONE_BRICK.toInt() to 2,
                    Blocks.PLANKS.toInt() to 1
                ),
                Items.PILLAR, 1
            ),
            Trade(Blocks.BRICK.toInt(), 3, Items.ROOF_TILE, 4),
            Trade(Blocks.BRICK.toInt(), 3, Items.CHIMNEY_BRICK, 4)
        )
        else -> listOf(
            Trade(Items.RAW_FISH, 2, Items.COOKED_FISH, 1),
            Trade(Items.BERRY, 3, Items.RAW_FISH, 1),
            Trade(
                mapOf(
                    Items.RAW_FISH to 2, Blocks.COAL.toInt() to 1
                ),
                Items.COOKED_FISH, 2
            ),
            Trade(
                mapOf(
                    Items.RAW_FISH to 3, Blocks.COAL.toInt() to 1
                ),
                Items.COOKED_FISH, 3
            )
        )
        }

    /** The original standing offer (tier 0) of a profession. */
    inline fun tradeFor(profession: Int): Trade = tradesFor(profession)[0]

    const val MAX_AFFECTION = 10
    const val AFFECTION_UNLOCK = 3
    const val AFFECTION_UNLOCK2 = 7
    const val AFFECTION_DISCOUNT = 6
    const val STOCK_PER_TIER = 4
    const val TIERS = 4

    /** Per-villager affection + remaining stock per tier. */
    class VillagerState(
        var affection: Int = 0,
        val stock: IntArray = IntArray(TIERS) { STOCK_PER_TIER }
    ) {
        fun restock() {
            // Stock scan hoist (v6.258.0): while steps.
            val stockCount = stock.size
            var i = -1
            while (++i < stockCount) {
                stock[i] = STOCK_PER_TIER
            }
        }
    }

    /**
     * Cost of [tier] at [affection]: from [AFFECTION_DISCOUNT] the
     * first two tiers each cost one less per item (minimum 1).
     */
    fun costFor(
        profession: Int, tier: Int, affection: Int
    ): Map<Int, Int> {
        val base = tradesFor(profession)[tier].cost
        if (affection < AFFECTION_DISCOUNT || tier >= 2) return base
        return DISCOUNTED_COSTS[
            if (profession >= 0 &&
                profession < TRADE_TABLES.size) {
                profession
            } else {
                FISHER
            }
        ][tier]
    }

    inline fun tierUnlocked(tier: Int, affection: Int): Boolean = when {
        tier < 2 -> true
        tier == 2 -> affection >= AFFECTION_UNLOCK
        else -> affection >= AFFECTION_UNLOCK2
    }

    /** Affection still needed for the next locked tier, or 0. */
    inline fun affectionToNextTier(affection: Int): Int = when {
        affection < AFFECTION_UNLOCK -> AFFECTION_UNLOCK - affection
        affection < AFFECTION_UNLOCK2 -> AFFECTION_UNLOCK2 - affection
        else -> 0
    }

    /**
     * Highest tier that is unlocked, in stock and affordable, or -1.
     * Creative mode affords everything but still respects stock.
     */
    fun chooseTier(
        inventory: Inventory, profession: Int, state: VillagerState
    ): Int {
        for (tier in TIERS - 1 downTo 0) {
            if (!tierUnlocked(tier, state.affection)) continue
            if (state.stock.getOrElse(tier) { 0 } <= 0) continue
            if (inventory.creative ||
                inventory.canAfford(
                    costFor(profession, tier, state.affection)
                )
            ) return tier
        }
        return -1
    }

    /**
     * Settle the chosen tier: deduct, hand over, affection +1,
     * stock -1. Returns the tier settled, or -1 (nothing changes).
     */
    fun applyTrade(
        inventory: Inventory, profession: Int, state: VillagerState
    ): Int {
        val tier = chooseTier(inventory, profession, state)
        if (tier < 0) return -1
        val trade = tradesFor(profession)[tier]
        if (!inventory.creative) {
            if (!inventory.pay(
                    costFor(profession, tier, state.affection)
                )
            ) return -1
        }
        inventory.add(trade.getItem, trade.getCount)
        state.stock[tier] = maxOf(0, state.stock[tier] - 1)
        state.affection = minOf(MAX_AFFECTION, state.affection + 1)
        return tier
    }

    fun canTrade(inventory: Inventory, profession: Int): Boolean {
        if (inventory.creative) return true
        val trade = tradeFor(profession)
        return inventory.count(trade.giveItem) >= trade.giveCount
    }

    /** Original one-deal settle (tier 0), kept for compatibility. */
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

    // ---- going home: door route state machine (v1.18.0) ---------------
    // Simplified on purpose (stated in the notes): no full pathfinding,
    // just outside-the-door -> through the door hole -> inside spot,
    // and the reverse in the morning. The renderer walks each leg,
    // opens the door, and teleports only when truly stuck for 6s.

    enum class Route { WANDER, TO_DOOR_OUT, ENTER, INSIDE, TO_DOOR_IN, EXIT }

    /** Next route leg from the daily [phase] and leg completion. */
    inline fun nextRoute(route: Route, phase: Phase, reached: Boolean): Route =
        when (phase) {
            Phase.WANDER -> when (route) {
                Route.INSIDE -> Route.TO_DOOR_IN
                Route.TO_DOOR_IN -> if (reached) Route.EXIT else route
                Route.EXIT -> if (reached) Route.WANDER else route
                else -> Route.WANDER
            }
            Phase.HEAD_HOME, Phase.AT_HOME -> when (route) {
                Route.WANDER -> Route.TO_DOOR_OUT
                Route.TO_DOOR_OUT -> if (reached) Route.ENTER else route
                Route.ENTER -> if (reached) Route.INSIDE else route
                Route.INSIDE -> Route.INSIDE
                Route.TO_DOOR_IN, Route.EXIT -> Route.TO_DOOR_OUT
            }
        }

    private val DAY_LINES = mapOf(
        FARMER to listOf(
            "今年的麦子长得不错，河边的水浇地最肥。",
            "种地先耕地，靠水近的土湿润，长得快。",
            "浆果丛在丛林里最多，采的时候轻一点。",
            "混熟了有好货：小麦浆果一起拿来，浆果面包管够。",
            "听说野外有瞭望塔，塔顶有宝箱，就是有守望者守着。",
            "山边有花海梯田，台阶上种着麦子和浆果，采花也方便。",
            "雨林的大叶子和竹林也开始飘落叶了，站树下能看见。",
            "新矿石挖了也涨经验，曜钻矿石给得最多。"
        ),
        WOODCUTTER to listOf(
            "砍树记得留几棵，村子周围绿一点好看。",
            "巨树在平原和丛林里，粗得很，一棵够盖小屋。",
            "原木换木棍，找我准没错。",
            "围院子缺篱笆门？混熟了拿原木来，我这儿有现成的。",
            "林子外头立着瞭望塔，爬螺旋梯能上塔顶看风景。",
            "老矿洞的木架子还在，巷道里有轨道，就是黑，得带火把。",
            "竹林飘竹叶，嫩绿嫩绿的，跟樱花瓣一个样。",
            "洞里现在不下雨了，就是雾气重，火把多带几根。"
        ),
        FISHER to listOf(
            "河里鱼多，浮漂下沉的时候再收竿。",
            "雨天鱼咬钩快，就是衣裳容易湿。",
            "鲜鱼烤熟了更顶饿，我这儿能换。",
            "村口新集市热闹吧？混熟了，鲜鱼加煤换三条熟鱼。",
            "夜里塔顶的星辉灯亮着，远远就能看见瞭望塔。",
            "海底有沉下去的遗迹，断柱子中间有宝箱，憋气够长才行。",
            "河底藏着宝，运气好能钓起金块，极稀罕能钓起水晶。",
            "钓鱼别急着收竿，浮漂沉下去那一下最准。"
        ),
        MASON to listOf(
            "盖房先打地基，石柱撑门廊最稳当。",
            "砖瓦一排压一排，雨水顺着瓦沟走，不漏。",
            "石头拿来，我给你凿成石砖，比自己合成省料。",
            "砌烟囱用烟囱砖，混熟了拿砖块来换，比自己烧省煤。",
            "瞭望塔的石砖砌得讲究，圆石也能砌，配方在合成页。",
            "地下有晶洞和暗河，温泉泡一泡还回血，盐湖的白盐壳能挖。",
            "铜矿蓝晶星辉翠玉，越往深处越值钱，经验也给得多。",
            "水晶洞里雾气缭绕，柱子亮晶晶的，值得下去一趟。"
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

/**
 * Affection/stock book for every villager the player has traded
 * with, keyed by (village centre, index) so the same person keeps
 * their affection across visits and saves (v1.18.0). Encoding:
 * "cx:cz:index:affection:s0-s1-s2-s3;..." — empty means nobody
 * met. The old three-tier stock (v1.18.0-v1.35.0) still decodes,
 * with the new fourth tier starting full (v1.36.0).
 */
class VillagerBook {
    // Recent-use order with a hard cap (v6.102.0):
    // the book used to grow without bound as the
    // player met villages, inflating heap and the
    // save field until truncation cut an entry.
    private val states =
        LinkedHashMap<String, Villagers.VillagerState>()

    private inline fun key(centerX: Int, centerZ: Int, index: Int): String =
        "$centerX:$centerZ:$index"

    fun stateFor(
        centerX: Int, centerZ: Int, index: Int
    ): Villagers.VillagerState {
        val k = key(centerX, centerZ, index)
        val existing = states.remove(k)
        if (existing != null) {
            states[k] = existing
            return existing
        }
        val created = Villagers.VillagerState()
        states[k] = created
        while (states.size > MAX_STATES) {
            states.remove(states.keys.first())
        }
        return created
    }

    val size: Int get() = states.size

    /** Dawn restock: every known villager refills every tier. */
    fun restockAll() {
        for (state in states.values) state.restock()
    }

    fun encode(): String {
        // Manual build (v6.398.0): no entry list,
        // takeLast copy or joinToString lambdas on
        // the save path. Newest MAX_STATES, same
        // order and bytes as before.
        if (states.isEmpty()) return ""
        var skip = states.size - MAX_STATES
        if (skip < 0) skip = 0
        val sb = StringBuilder()
        for ((k, v) in states) {
            if (skip > 0) {
                skip--
                continue
            }
            if (sb.isNotEmpty()) sb.append(';')
            sb.append(k).append(':').append(v.affection)
                .append(':')
            var i = 0
            while (i < v.stock.size) {
                if (i > 0) sb.append('-')
                sb.append(v.stock[i])
                i++
            }
        }
        return sb.toString()
    }

    /** Tolerant decode: garbage entries are skipped, never crash. */
    fun decode(text: String?) {
        states.clear()
        if (text.isNullOrBlank()) return
        // Scalar decode (v6.438.0): char split +
        // colon indices, no field sub-list.
        // Scalar villager decode (v6.456.0):
        // semicolon/dash indices, no split lists.
        // Int range parse (v6.466.0): no substring.
        var start = 0
        while (start <= text.length) {
            val semi = text.indexOf(';', start)
            val end = if (semi < 0) text.length else semi
            fun colon(from: Int): Int {
                val c = text.indexOf(':', from)
                return if (c < 0 || c >= end) -1 else c
            }
            val s1 = colon(start)
            val s2 = if (s1 < 0) -1 else colon(s1 + 1)
            val s3 = if (s2 < 0) -1 else colon(s2 + 1)
            val s4 = if (s3 < 0) -1 else colon(s3 + 1)
            if (s1 > start && s2 > s1 && s3 > s2 &&
                s4 > s3 && colon(s4 + 1) < 0
            ) {
                val cx = Inventory.parseIntRange(
                    text, start, s1)
                val cz = Inventory.parseIntRange(
                    text, s1 + 1, s2)
                val index = Inventory.parseIntRange(
                    text, s2 + 1, s3)
                // Bounds (v6.165.0): a corrupt entry
                // with a far-away centre or an index
                // no village spawns used to take a
                // MAX_STATES slot and evict a real
                // villager.
                if (cx != null && cz != null &&
                    index != null &&
                    cx >= -20_000_000 &&
                    cx <= 20_000_000 &&
                    cz >= -20_000_000 &&
                    cz <= 20_000_000 &&
                    index >= 0 &&
                    index < Villagers.PER_VILLAGE
                ) {
                    val affection =
                        Inventory.parseIntRange(
                            text, s3 + 1, s4)
                    val stock = IntArray(Villagers.TIERS) {
                        Villagers.STOCK_PER_TIER
                    }
                    var ok = affection != null
                    var count = 0
                    var seg = s4 + 1
                    while (seg <= end) {
                        val dash = text.indexOf('-', seg)
                        val segEnd = if (dash < 0 ||
                            dash > end
                        ) end else dash
                        if (count < Villagers.TIERS) {
                            val v =
                                Inventory.parseIntRange(
                                    text, seg, segEnd)
                            if (v == null) {
                                ok = false
                            } else {
                                stock[count] = v.coerceIn(
                                    0,
                                    Villagers.STOCK_PER_TIER
                                )
                            }
                        }
                        count++
                        if (segEnd >= end) break
                        seg = segEnd + 1
                    }
                    if (ok && count >= 3 &&
                        count <= Villagers.TIERS
                    ) {
                        // Duplicate keys move to the
                        // tail (v6.122.0).
                        val k = key(cx, cz, index)
                        states.remove(k)
                        states[k] =
                            Villagers.VillagerState(
                                affection!!.coerceIn(
                                    0,
                                    Villagers.MAX_AFFECTION
                                ), stock
                            )
                        while (states.size > MAX_STATES) {
                            states.remove(
                                states.keys.first()
                            )
                        }
                    }
                }
            }
            if (semi < 0) break
            start = semi + 1
        }
    }

    companion object {
        const val MAX_STATES = 2048
    }
}

/** Waterfall splash/sound falloff (v1.18.0, pure and tested). */
object WaterfallFx {
    const val AUDIBLE_RADIUS = 48f

    /** 0..1 loop level at [dist] blocks from the plunge pool. */
    inline fun levelForDistance(dist: Float): Float {
        if (dist >= AUDIBLE_RADIUS) return 0f
        val t = 1f - dist.coerceAtLeast(0f) / AUDIBLE_RADIUS
        return t * t
    }
}
