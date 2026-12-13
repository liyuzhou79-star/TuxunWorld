package com.tuxunworld.android

/**
 * Experience levels and tool enchanting (v1.19.0). Pure logic, unit
 * tested on the JVM.
 *
 * An enchanted tool is its own item variant encoded into the item id
 * (1000 + (base-100)*100 + type*10 + level), so it stacks, saves,
 * drops and picks up separately from plain tools of the same kind and
 * the enchantment is never mixed into a plain stack.
 */
class Experience {
    var level: Int = 0
        private set
    var points: Int = 0
        private set

    /** Points needed to go from [level] to level+1. */
    fun need(): Int = needFor(level)

    fun fraction(): Float =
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
        val parts = text.split(":")
        if (parts.size != 2) return
        val lv = parts[0].toIntOrNull() ?: return
        val pt = parts[1].toIntOrNull() ?: return
        if (lv < 0 || pt < 0) return
        level = lv.coerceAtMost(100000)
        points = pt.coerceAtMost(need() - 1)
    }

    companion object {
        fun needFor(level: Int): Int = 12 + 8 * level.coerceAtLeast(0)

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

        fun xpForBlock(block: Byte): Int = when (block) {
            Blocks.COAL -> XP_COAL
            Blocks.IRON_ORE -> XP_IRON
            Blocks.GOLD -> XP_GOLD
            Blocks.CRYSTAL -> XP_CRYSTAL
            Blocks.EMBER_ORE -> XP_EMBER_ORE
            else -> 0
        }
    }
}

object Enchants {
    const val SWIFT = 1   // 疾掘: dig speed
    const val TOUGH = 2   // 坚韧: slower durability wear
    const val EDGE = 3    // 锋芒: monster damage
    const val FORTUNE = 4 // 聚宝: bonus drops

    val TYPES = listOf(SWIFT, TOUGH, EDGE, FORTUNE)
    const val MAX_LEVEL = 3

    fun typeName(type: Int): String = when (type) {
        SWIFT -> "疾掘"
        TOUGH -> "坚韧"
        EDGE -> "锋芒"
        FORTUNE -> "聚宝"
        else -> ""
    }

    fun roman(level: Int): String = when (level) {
        1 -> "I"
        2 -> "II"
        3 -> "III"
        else -> ""
    }

    /** Item id of [base] tool carrying [type] at [level]. */
    fun variantOf(base: Int, type: Int, level: Int): Int =
        1000 + (base - 100) * 100 + type * 10 + level

    fun isVariant(item: Int): Boolean {
        if (item < 1000) return false
        val base = baseItem(item)
        val type = typeOf(item)
        val level = levelOf(item)
        return Items.isTool(base) && type in TYPES &&
            level in 1..MAX_LEVEL &&
            variantOf(base, type, level) == item
    }

    /** Plain tool id behind a variant (identity for plain items). */
    fun baseItem(item: Int): Int =
        if (item >= 1000) 100 + (item - 1000) / 100 else item

    fun typeOf(item: Int): Int =
        if (item >= 1000) (item - 1000) % 100 / 10 else 0

    fun levelOf(item: Int): Int =
        if (item >= 1000) (item - 1000) % 10 else 0

    /** "石镐·疾掘II" for a variant, plain name otherwise. */
    fun displayName(item: Int): String {
        if (!isVariant(item)) return Items.name(item)
        return Items.name(baseItem(item)) + "·" +
            typeName(typeOf(item)) + roman(levelOf(item))
    }

    /** Level cost to reach [targetLevel] (1..3). */
    fun costLevels(targetLevel: Int): Int = when (targetLevel) {
        1 -> 2
        2 -> 3
        else -> 5
    }

    /** Crystal ore cost to reach [targetLevel] (1..3). */
    fun costCrystal(targetLevel: Int): Int =
        if (targetLevel >= 3) 2 else 1

    /** Target level when applying [type] to [source], 0 = not allowed. */
    fun targetLevel(source: Int, type: Int): Int {
        if (!Items.isTool(baseItem(source))) return 0
        if (isVariant(source) && typeOf(source) == type) {
            val next = levelOf(source) + 1
            return if (next <= MAX_LEVEL) next else 0
        }
        return 1
    }

    fun effectText(type: Int, level: Int): String = when (type) {
        SWIFT -> "挖掘速度 +" + (35 * level) + "%"
        TOUGH -> "每 " + (level + 1) + " 次使用才扣 1 点耐久"
        EDGE -> "打怪伤害 +" + (2 * level)
        FORTUNE -> "挖矿石/成熟作物每第 " + (5 - level) +
            " 次多掉 1 个"
        else -> ""
    }

    /** Dig-speed factor of 疾掘 (1f for other/no enchantment). */
    fun digFactor(item: Int, correctTool: Boolean): Float {
        if (!isVariant(item) || typeOf(item) != SWIFT) return 1f
        val level = levelOf(item)
        return if (correctTool) {
            1f + 0.35f * level
        } else {
            1f + 0.15f * level
        }
    }

    /** Uses per durability point for 坚韧 (1 = normal wear). */
    fun wearInterval(item: Int): Int =
        if (isVariant(item) && typeOf(item) == TOUGH) {
            levelOf(item) + 1
        } else {
            1
        }

    /** Extra monster damage from 锋芒. */
    fun damageBonus(item: Int): Int =
        if (isVariant(item) && typeOf(item) == EDGE) {
            2 * levelOf(item)
        } else {
            0
        }

    /** Every Nth qualifying dig drops one extra (0 = no 聚宝). */
    fun fortuneInterval(item: Int): Int =
        if (isVariant(item) && typeOf(item) == FORTUNE) {
            5 - levelOf(item)
        } else {
            0
        }

    /** One enchant-panel row: apply [type] to one [source] tool. */
    class Option(
        val source: Int,
        val type: Int,
        val targetLevel: Int,
        /** True when this replaces a different existing enchantment. */
        val overwrites: Boolean
    ) {
        val result: Int get() =
            variantOf(baseItem(source), type, targetLevel)
    }

    /**
     * Panel options for the tools in [inventory]: plain kinds owned
     * (every kind in creative) plus owned variants, four types each,
     * skipping same-type already at max level.
     */
    fun optionsFor(inventory: Inventory): List<Option> {
        val sources = ArrayList<Int>()
        for (tool in Items.ALL) {
            if (!Items.isTool(tool)) continue
            if (inventory.creative || inventory.count(tool) > 0) {
                sources.add(tool)
            }
        }
        for ((item, count) in inventory.snapshot()) {
            if (count > 0 && isVariant(item)) sources.add(item)
        }
        val options = ArrayList<Option>()
        for (source in sources.sorted()) {
            for (type in TYPES) {
                val target = targetLevel(source, type)
                if (target == 0) continue
                options.add(
                    Option(
                        source, type, target,
                        overwrites = isVariant(source) &&
                            typeOf(source) != type
                    )
                )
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
