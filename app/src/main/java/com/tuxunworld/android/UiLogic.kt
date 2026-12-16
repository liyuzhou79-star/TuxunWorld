package com.tuxunworld.android

/**
 * Pure UI logic for the v6.7.0 UI overhaul: inventory /
 * creative-catalog search, crosshair info card text,
 * food drumstick tiers and settings search matching.
 * Ideas follow the Jade / AppleSkin / Searchables /
 * Controlling design patterns (see MODS-RESEARCH reports);
 * implementation is original.
 */
object UiLogic {

    /** Split a query into lowercase terms (space separated). */
    fun terms(query: String): List<String> =
        query.lowercase().split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

    /**
     * True when every query term appears in the haystack
     * (name + description + category). Empty query matches
     * everything.
     */
    fun matches(query: String, vararg fields: String): Boolean {
        val ts = terms(query)
        if (ts.isEmpty()) return true
        val hay = fields.joinToString(" ").lowercase()
        return ts.all { hay.contains(it) }
    }

    /** Filter item ids by a search query over name/desc/cat. */
    fun filterItems(
        items: List<Int>,
        query: String,
        name: (Int) -> String,
        describe: (Int) -> String,
        category: (Int) -> String
    ): List<Int> {
        if (terms(query).isEmpty()) return items
        return items.filter {
            matches(query, name(it), describe(it), category(it))
        }
    }

    /**
     * Food tier text: one drumstick per 2 hunger points,
     * plus the exact value. Empty for non-food.
     */
    fun foodLabel(hunger: Float): String {
        if (hunger <= 0f) return ""
        val sticks = ((hunger + 1f) / 2f).toInt().coerceIn(1, 10)
        return "🍗".repeat(sticks) + " 恢复 " +
            hunger.toInt() + " 点饥饿"
    }

    /** Recommended tool hint for a target block. */
    fun toolHint(block: Int): String = when {
        Items.isStoneLike(block) -> "镐挖更快"
        Items.isWoodLike(block) -> "斧砍更快"
        Items.isSoilLike(block) -> "锄挖更快"
        else -> "徒手可挖"
    }

    /** Hardness tier label from a hardness value. */
    fun hardnessLabel(hardness: Float): String = when {
        hardness <= 0f -> "一碰就碎"
        hardness < 0.6f -> "很软"
        hardness < 1.6f -> "普通"
        hardness < 3.5f -> "较硬"
        else -> "很硬"
    }

    /**
     * Crosshair info card line: name, tool hint and
     * hardness tier. Empty name hides the card.
     */
    /**
     * Crosshair label (v6.83.0): name only. Tool and
     * hardness hints moved out; mining feedback is
     * the progress bar alone.
     */
    fun crosshairCard(
        name: String,
        block: Int,
        hardness: Float
    ): String = name

    /**
     * Settings search: a row stays visible when the query
     * matches its title or its group header.
     */
    fun settingVisible(
        query: String,
        group: String,
        title: String
    ): Boolean = matches(query, group, title)
}
