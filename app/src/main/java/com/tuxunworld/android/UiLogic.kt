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
    fun terms(query: String): List<String> {
        // Manual scan (v6.416.0): no Regex build per call.
        val lower = query.lowercase()
        val out = ArrayList<String>()
        var start = -1
        for (i in lower.indices) {
            val c = lower[i]
            val ws = c == ' ' || c == '\t' || c == '\n' ||
                c == '\u000B' || c == '\u000C' || c == '\r'
            if (ws) {
                if (start >= 0) {
                    out.add(lower.substring(start, i))
                    start = -1
                }
            } else if (start < 0) {
                start = i
            }
        }
        if (start >= 0) out.add(lower.substring(start))
        return out
    }

    // Case scan (v6.484.0): regionMatches
    // ignore-case in place, no lowercase copy
    // of every field on every search.
    private fun containsTerm(
        field: String, term: String
    ): Boolean {
        if (term.isEmpty()) return true
        val last = field.length - term.length
        var i = 0
        while (i <= last) {
            if (field.regionMatches(
                    i, term, 0, term.length,
                    ignoreCase = true)
            ) return true
            i++
        }
        return false
    }

    /**
     * True when every query term appears in the haystack
     * (name + description + category). Empty query matches
     * everything.
     */
    fun matches(query: String, vararg fields: String): Boolean {
        val ts = terms(query)
        if (ts.isEmpty()) return true
        // Per-field check (v6.416.0): terms carry no
        // whitespace, so a joined haystack could never
        // match across a field boundary either.
        return ts.all { term ->
            fields.any { containsTerm(it, term) }
        }
    }

    /** Filter item ids by a search query over name/desc/cat. */
    fun filterItems(
        items: List<Int>,
        query: String,
        name: (Int) -> String,
        describe: (Int) -> String,
        category: (Int) -> String
    ): List<Int> {
        // Terms once (v6.416.0): was re-split and
        // re-joined for every catalog item.
        val ts = terms(query)
        if (ts.isEmpty()) return items
        val out = ArrayList<Int>()
        for (item in items) {
            val n = name(item)
            val d = describe(item)
            val c = category(item)
            var ok = true
            for (term in ts) {
                if (!containsTerm(n, term) &&
                    !containsTerm(d, term) &&
                    !containsTerm(c, term)) {
                    ok = false
                    break
                }
            }
            if (ok) out.add(item)
        }
        return out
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
