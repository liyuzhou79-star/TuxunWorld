package com.tuxunworld.android

/**
 * Experience levels and tool enchanting (v1.19.0). Pure logic, unit
 * tested on the JVM.
 *
 * An enchanted tool is its own item variant encoded into the item id
 * (single: 1000 + (base-100)*100 + type*10 + level; two slots since
 * v1.34.0: 10000 + (base-100)*10000 + t1*1000 + l1*100 + t2*10 + l2),
 * so it stacks, saves, drops and picks up separately from plain tools
 * of the same kind and enchantments never mix into a plain stack.
 */
class Experience {
    var level: Int = 0
        private set
    var points: Int = 0
        private set

    /** Points needed to go from [level] to level+1. */
    inline fun need(): Int = needFor(level)

    inline fun fraction(): Float =
        (points.toFloat() / need()).coerceIn(0f, 1f)

    /** Add points; returns how many levels were gained. */
    fun gain(amount: Int): Int {
        if (amount <= 0) return 0
        points += amount
        var gained = 0
        while (points >= need()) {
            points -= need()
            level++
            gained++
        }
        return gained
    }

    /**
     * Spend whole levels (enchanting), keeping the progress fraction
     * of the bar. False (and no change) when levels are short.
     */
    fun spendLevels(count: Int): Boolean {
        if (count <= 0) return true
        if (level < count) return false
        val frac = fraction()
        level -= count
        points = (frac * need()).toInt().coerceIn(0, need() - 1)
        return true
    }

    /** Death keeps the level, halves current progress (v1.19.0). */
    fun onDeath() {
        points /= 2
    }

    fun reset() {
        level = 0
        points = 0
    }

    fun encode(): String = "$level:$points"

    /** Tolerant decode: garbage or old-save emptiness resets to 0. */
    fun decode(text: String?) {
        reset()
        if (text.isNullOrBlank()) return
        // Scalar colon (v6.450.0): indexOf scan, no
        // split list; format/bounds unchanged.
        // Int range parse (v6.468.0): no substring.
        val colon = text.indexOf(':')
        if (colon < 0 ||
            text.indexOf(':', colon + 1) >= 0
        ) return
        val lv = Inventory.parseIntRange(
            text, 0, colon) ?: return
        val pt = Inventory.parseIntRange(
            text, colon + 1, text.length) ?: return
        if (lv < 0 || pt < 0) return
        level = lv.coerceAtMost(100000)
        points = pt.coerceAtMost(need() - 1)
    }

    companion object {
        inline fun needFor(level: Int): Int = 12 + 8 * level.coerceAtLeast(0)

        // Experience sources (survival only).
        const val XP_COAL = 3
        const val XP_IRON = 5
        const val XP_GOLD = 8
        const val XP_CRYSTAL = 12
        const val XP_MONSTER = 6
        const val XP_JUMPER = 4
        const val XP_FISH = 5
        const val XP_HARVEST = 4
        const val XP_EMBER_ORE = 10
        const val XP_EMBER_BEAST = 8
        const val XP_WATCHER = 10
        // v1.34.0: villager trades and first chest opening.
        const val XP_TRADE = 3
        const val XP_CHEST = 6
        // Five newer ores (v6.59.0), graded by rarity.
        const val XP_COPPER = 4
        const val XP_AZURE = 9
        const val XP_STARLIGHT = 11
        const val XP_JADE = 13
        const val XP_YAO = 16

        inline fun xpForBlock(block: Int): Int = when (block) {
            Blocks.COAL -> XP_COAL
            Blocks.IRON_ORE -> XP_IRON
            Blocks.GOLD -> XP_GOLD
            Blocks.CRYSTAL -> XP_CRYSTAL
            Blocks.EMBER_ORE -> XP_EMBER_ORE
            Blocks.COPPER_ORE -> XP_COPPER
            Blocks.AZURE_ORE -> XP_AZURE
            Blocks.STARLIGHT_ORE -> XP_STARLIGHT
            Blocks.JADE_ORE -> XP_JADE
            Blocks.YAO_DIAMOND_ORE -> XP_YAO
            else -> 0
        }
    }
}

object Enchants {
    const val SWIFT = 1   // 疾掘: dig speed
    const val TOUGH = 2   // 坚韧: slower durability wear
    const val EDGE = 3    // 锋芒: monster damage
    const val FORTUNE = 4 // 聚宝: bonus drops
    const val SMELT = 5   // 熔炼: smelted drops (v1.34.0)
    const val BREATH = 6  // 潜息: longer underwater air (v1.34.0)

    val TYPES = listOf(SWIFT, TOUGH, EDGE, FORTUNE, SMELT, BREATH)
    const val MAX_LEVEL = 3
    /** A tool carries at most two different enchantments (v1.34.0). */
    const val MAX_SLOTS = 2

    inline fun typeName(type: Int): String = when (type) {
        SWIFT -> "疾掘"
        TOUGH -> "坚韧"
        EDGE -> "锋芒"
        FORTUNE -> "聚宝"
        SMELT -> "熔炼"
        BREATH -> "潜息"
        else -> ""
    }

    inline fun roman(level: Int): String = when (level) {
        1 -> "I"
        2 -> "II"
        3 -> "III"
        else -> ""
    }

    /**
     * Item id of [base] tool carrying only [type] at [level]
     * (v1.19.0 encoding, unchanged so old saves keep their tools).
     */
    inline fun variantOf(base: Int, type: Int, level: Int): Int =
        1000 + (base - 100) * 100 + type * 10 + level

    /**
     * Item id of [base] tool carrying two enchantments (v1.34.0):
     * 10000 + (base-100)*10000 + t1*1000 + l1*100 + t2*10 + l2 with
     * t1 < t2, so the same pair always encodes to the same id no
     * matter which was applied first, and never collides with the
     * single-enchantment range below 10000.
     */
    inline fun dualVariantOf(
        base: Int, type1: Int, level1: Int, type2: Int, level2: Int
    ): Int {
        return if (type1 < type2) {
            10000 + (base - 100) * 10000 +
                type1 * 1000 + level1 * 100 + type2 * 10 + level2
        } else {
            10000 + (base - 100) * 10000 +
                type2 * 1000 + level2 * 100 + type1 * 10 + level1
        }
    }

    // Scalar type check (v1.35.0): TYPES is exactly 1..6, and
    // `t in TYPES` boxed the Int and scanned the list on every
    // call — breath drain and hotbar diamonds ask per frame.
    @PublishedApi internal inline fun isType(type: Int): Boolean =
        // Bounds hoist VI (v6.322.0): direct
        // comparisons, no range contains.
        type >= SWIFT && type <= BREATH

    inline fun isDual(item: Int): Boolean {
        if (item < 10000) return false
        val rest = (item - 10000) % 10000
        val t1 = rest / 1000
        val l1 = rest % 1000 / 100
        val t2 = rest % 100 / 10
        val l2 = rest % 10
        val base = baseItem(item)
        return Items.isTool(base) && isType(t1) &&
            isType(t2) && t1 < t2 &&
            l1 >= 1 && l1 <= MAX_LEVEL &&
            l2 >= 1 && l2 <= MAX_LEVEL &&
            dualVariantOf(base, t1, l1, t2, l2) == item
    }

    inline fun isVariant(item: Int): Boolean {
        if (item >= 10000) return isDual(item)
        if (item < 1000) return false
        val base = baseItem(item)
        val type = typeOf(item)
        val level = levelOf(item)
        return Items.isTool(base) && isType(type) &&
            level >= 1 && level <= MAX_LEVEL &&
            variantOf(base, type, level) == item
    }

    /** Plain tool id behind a variant (identity for plain items). */
    inline fun baseItem(item: Int): Int = when {
        item >= 10000 -> 100 + (item - 10000) / 10000
        item >= 1000 -> 100 + (item - 1000) / 100
        else -> item
    }

    /** First (lowest-numbered) enchantment type, 0 = none. */
    inline fun typeOf(item: Int): Int = when {
        item >= 10000 -> (item - 10000) % 10000 / 1000
        item >= 1000 -> (item - 1000) % 100 / 10
        else -> 0
    }

    /** Level of the first enchantment, 0 = none. */
    inline fun levelOf(item: Int): Int = when {
        item >= 10000 -> (item - 10000) % 1000 / 100
        item >= 1000 -> (item - 1000) % 10
        else -> 0
    }

    /**
     * Level of [type] on [item], 0 when absent. Pure digit parsing,
     * no allocation: effect checks run per dig/hit/frame.
     */
    inline fun levelOfType(item: Int, type: Int): Int {
        if (item >= 10000) {
            val rest = (item - 10000) % 10000
            if (rest / 1000 == type) return rest % 1000 / 100
            if (rest % 100 / 10 == type) return rest % 10
            return 0
        }
        if (item >= 1000 && typeOf(item) == type) return levelOf(item)
        return 0
    }

    /** (type, level) pairs on [item], lowest type first. */
    fun enchantsOf(item: Int): List<Pair<Int, Int>> {
        if (!isVariant(item)) return emptyList()
        if (item < 10000) return listOf(typeOf(item) to levelOf(item))
        val rest = (item - 10000) % 10000
        return listOf(
            rest / 1000 to rest % 1000 / 100,
            rest % 100 / 10 to rest % 10
        )
    }

    /** "石镐·疾掘II+聚宝I" for a variant, plain name otherwise. */
    fun displayName(item: Int): String {
        if (!isVariant(item)) return Items.name(item)
        // Scalar build (v1.35.0): was a list + joinToString
        // lambda per panel/hotbar name.
        val first = typeName(typeOf(item)) + roman(levelOf(item))
        if (item < 10000) {
            return Items.name(baseItem(item)) + "·" + first
        }
        val rest = (item - 10000) % 10000
        return Items.name(baseItem(item)) + "·" + first + "+" +
            typeName(rest % 100 / 10) + roman(rest % 10)
    }

    /** Level cost to reach [targetLevel] (1..3). */
    inline fun costLevels(targetLevel: Int): Int = when (targetLevel) {
        1 -> 2
        2 -> 3
        else -> 5
    }

    /** Crystal ore cost to reach [targetLevel] (1..3). */
    inline fun costCrystal(targetLevel: Int): Int =
        if (targetLevel >= 3) 2 else 1

    /**
     * Target level when applying [type] to [source], 0 = not allowed
     * (not a tool, or that type is already at max level). A type the
     * tool does not carry yet always starts at I: into the second
     * slot when free, replacing one slot when both are taken.
     */
    fun targetLevel(source: Int, type: Int): Int {
        if (!Items.isTool(baseItem(source))) return 0
        val current = levelOfType(source, type)
        if (current > 0) {
            val next = current + 1
            return if (next <= MAX_LEVEL) next else 0
        }
        return 1
    }

    /**
     * Which existing enchantment applying [type] to [source] would
     * replace, as (type, level); (0, 0) when nothing is lost (plain
     * tool, free second slot, or upgrading a carried type). With
     * both slots taken by other types the lower-level one goes;
     * ties replace the higher-numbered type. Deterministic, and the
     * panel names it before the player commits.
     */
    fun replacedBy(source: Int, type: Int): Pair<Int, Int> {
        // Scalar parse (v1.35.0): only a dual can replace, and
        // the victim is the lower level (ties: higher type) —
        // exactly the old list minWith order, no allocations.
        if (!isDual(source)) return 0 to 0
        val rest = (source - 10000) % 10000
        val t1 = rest / 1000
        val l1 = rest % 1000 / 100
        val t2 = rest % 100 / 10
        val l2 = rest % 10
        if (type == t1 || type == t2) return 0 to 0
        return if (l1 < l2) t1 to l1 else t2 to l2
    }

    /**
     * Result id of applying [type] to [source] (assumes
     * [targetLevel] > 0): upgrade in place, fill the second slot,
     * or replace per [replacedBy].
     */
    fun withEnchant(source: Int, type: Int): Int {
        // Scalar slots (v1.35.0): same upgrade / second-slot /
        // replace rules as the old list version, no allocations.
        val base = baseItem(source)
        if (!isVariant(source)) return variantOf(base, type, 1)
        if (source < 10000) {
            val t1 = typeOf(source)
            val l1 = levelOf(source)
            return if (t1 == type) {
                variantOf(base, type, l1 + 1)
            } else {
                dualVariantOf(base, t1, l1, type, 1)
            }
        }
        val rest = (source - 10000) % 10000
        val t1 = rest / 1000
        val l1 = rest % 1000 / 100
        val t2 = rest % 100 / 10
        val l2 = rest % 10
        return when {
            type == t1 -> dualVariantOf(base, t1, l1 + 1, t2, l2)
            type == t2 -> dualVariantOf(base, t1, l1, t2, l2 + 1)
            l1 < l2 -> dualVariantOf(base, t2, l2, type, 1)
            else -> dualVariantOf(base, t1, l1, type, 1)
        }
    }

    inline fun effectText(type: Int, level: Int): String = when (type) {
        SWIFT -> "挖掘速度 +" + (35 * level) + "%"
        TOUGH -> "每 " + (level + 1) + " 次使用才扣 1 点耐久"
        EDGE -> "打怪伤害 +" + (2 * level)
        FORTUNE -> "挖矿石/成熟作物每第 " + (5 - level) +
            " 次多掉 1 个"
        SMELT -> when (level) {
            1 -> "挖铁/铜矿石直接掉锭"
            2 -> "铁/铜矿石掉锭、沙子/星沙掉玻璃"
            else -> "熔炼直掉，每第 3 次多掉 1 个"
        }
        BREATH -> "手持时水下憋气 " + breathSeconds(level) + " 秒"
        else -> ""
    }

    /** Dig-speed factor of 疾掘 (1f for other/no enchantment). */
    inline fun digFactor(item: Int, correctTool: Boolean): Float {
        if (!isVariant(item)) return 1f
        val level = levelOfType(item, SWIFT)
        if (level == 0) return 1f
        return if (correctTool) {
            1f + 0.35f * level
        } else {
            1f + 0.15f * level
        }
    }

    /** Uses per durability point for 坚韧 (1 = normal wear). */
    inline fun wearInterval(item: Int): Int {
        if (!isVariant(item)) return 1
        val level = levelOfType(item, TOUGH)
        return if (level > 0) level + 1 else 1
    }

    /** Extra monster damage from 锋芒. */
    inline fun damageBonus(item: Int): Int =
        if (isVariant(item)) 2 * levelOfType(item, EDGE) else 0

    /** Every Nth qualifying dig drops one extra (0 = no 聚宝). */
    inline fun fortuneInterval(item: Int): Int {
        if (!isVariant(item)) return 0
        val level = levelOfType(item, FORTUNE)
        return if (level > 0) 5 - level else 0
    }

    /**
     * Drop replacement from 熔炼 (v1.34.0), or null to keep the
     * normal drop: iron ore -> iron ingot from I, sand -> glass
     * from II. Blocks with no smelted form are untouched.
     */
    inline fun smeltDrop(block: Int, item: Int): Int? {
        if (!isVariant(item)) return null
        val level = levelOfType(item, SMELT)
        if (level == 0) return null
        return when (block) {
            Blocks.IRON_ORE -> Items.IRON_INGOT
            // Copper smelts like iron (v6.69.0).
            Blocks.COPPER_ORE -> Items.COPPER_INGOT
            Blocks.SAND -> if (level >= 2) Blocks.GLASS.toInt() else null
            Blocks.STAR_SAND ->
                if (level >= 2) Blocks.GLASS.toInt() else null
            else -> null
        }
    }

    /** Every Nth smelted drop yields one extra (0 = below III). */
    inline fun smeltBonusInterval(item: Int): Int =
        if (isVariant(item) && levelOfType(item, SMELT) >= 3) 3 else 0

    /** Underwater air seconds at 潜息 [level] (12 = unenchanted). */
    inline fun breathSeconds(level: Int): Int = 12 + 8 * level.coerceAtLeast(0)

    /**
     * Air drain factor while holding [item]: 1f normally, slower
     * with 潜息 so total air matches [breathSeconds]. Refill above
     * water is unchanged.
     */
    inline fun breathDrainFactor(item: Int): Float {
        if (!isVariant(item)) return 1f
        val level = levelOfType(item, BREATH)
        if (level == 0) return 1f
        return 12f / breathSeconds(level)
    }

    /** One enchant-panel row: apply [type] to one [source] tool. */
    class Option(
        val source: Int,
        val type: Int,
        val targetLevel: Int
    ) {
        val result: Int = withEnchant(source, type)
        // One scalar parse for both replaced fields (v1.35.0):
        // the constructor used to run replacedBy twice plus
        // enchantsOf, each allocating lists/pairs per panel row.
        private val replaced: Pair<Int, Int> =
            replacedBy(source, type)
        /** Enchantment this would replace (0 = nothing is lost). */
        val replacedType: Int = replaced.first
        val replacedLevel: Int = replaced.second
        /** True when this fills the free second slot. */
        val addsSecond: Boolean =
            source >= 1000 && source < 10000 &&
                isVariant(source) &&
                levelOfType(source, type) == 0
        /** True when this replaces an existing enchantment. */
        val overwrites: Boolean get() = replacedType != 0
    }

    /**
     * Panel options for the tools in [inventory], six types each,
     * skipping a type already at max level. Order: owned enchanted
     * tools first, then owned plain tools, then (creative only)
     * unowned plain kinds, so the native panel's 60-row cap cuts
     * the least useful rows.
     */
    fun optionsFor(inventory: Inventory): List<Option> {
        // No whole-bag snapshot copy and one pass over the item
        // table (v1.35.0); ordering is exactly as before:
        // variants sorted, owned plain, creative unowned.
        val variants = ArrayList<Int>()
        inventory.forEachCount { item, count ->
            if (count > 0 && isVariant(item)) variants.add(item)
        }
        variants.sort()
        val ownedPlain = ArrayList<Int>()
        val creativePlain = ArrayList<Int>()
        for (item in Items.ALL) {
            if (!Items.isTool(item)) continue
            if (inventory.count(item) > 0) {
                ownedPlain.add(item)
            } else if (inventory.creative) {
                creativePlain.add(item)
            }
        }
        val options = ArrayList<Option>()
        for (source in variants + ownedPlain + creativePlain) {
            for (type in TYPES) {
                val target = targetLevel(source, type)
                if (target == 0) continue
                options.add(Option(source, type, target))
            }
        }
        return options
    }

    fun canAfford(
        inventory: Inventory, experience: Experience, option: Option
    ): Boolean {
        if (inventory.creative) return true
        if (inventory.count(option.source) <= 0) return false
        return experience.level >= costLevels(option.targetLevel) &&
            inventory.count(Blocks.CRYSTAL.toInt()) >=
            costCrystal(option.targetLevel)
    }

    /**
     * Why [option] cannot be afforded as "还差 X 级、Y 水晶矿石",
     * or null when it can (creative always can).
     */
    fun missingText(
        inventory: Inventory, experience: Experience, option: Option
    ): String? {
        if (inventory.creative) return null
        if (inventory.count(option.source) <= 0) {
            return "背包里没有这件工具"
        }
        // Manual build (v6.414.0): no parts list.
        val levelShort = costLevels(option.targetLevel) - experience.level
        val crystalShort = costCrystal(option.targetLevel) -
            inventory.count(Blocks.CRYSTAL.toInt())
        if (levelShort <= 0 && crystalShort <= 0) return null
        val sb = StringBuilder()
        if (levelShort > 0) {
            sb.append("还差 ").append(levelShort).append(" 级")
        }
        if (crystalShort > 0) {
            if (sb.isNotEmpty()) sb.append('、')
            sb.append("还差 ").append(crystalShort)
                .append(" 水晶矿石")
        }
        return sb.toString()
    }

    /**
     * Apply one enchantment: take one source tool, pay levels and
     * crystal (never in creative), add the variant. Returns the
     * variant id, or -1 without changing anything when unaffordable.
     */
    fun apply(
        inventory: Inventory, experience: Experience, option: Option
    ): Int {
        if (!canAfford(inventory, experience, option)) return -1
        if (!inventory.creative) {
            if (!experience.spendLevels(costLevels(option.targetLevel))) {
                return -1
            }
            if (!inventory.remove(
                    Blocks.CRYSTAL.toInt(),
                    costCrystal(option.targetLevel)
                )
            ) {
                return -1
            }
            if (!inventory.remove(option.source, 1)) return -1
        } else if (inventory.count(option.source) > 0) {
            inventory.remove(option.source, 1)
        }
        inventory.add(option.result, 1)
        return option.result
    }
}

/**
 * Deterministic use counter for 坚韧/聚宝: tick(key, interval) is
 * true every interval-th call for that key. No randomness, so the
 * behaviour is exactly testable and predictable in game.
 */
class UseCounter {
    private val counts = HashMap<Int, Int>()

    fun tick(key: Int, interval: Int): Boolean {
        if (interval <= 1) return true
        val next = (counts[key] ?: 0) + 1
        return if (next >= interval) {
            counts[key] = 0
            true
        } else {
            counts[key] = next
            false
        }
    }

    fun reset() = counts.clear()
}
