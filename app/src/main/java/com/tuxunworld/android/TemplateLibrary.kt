package com.tuxunworld.android

/**
 * Template library (v6.10.0): real-Earth templates live
 * here, isolated from the main world. Model blocks are
 * template-only (never in bag/crafting/creative), the
 * catalog is data-driven: add an entry + baked grids,
 * no main-world changes. Categories cover buildings,
 * roads, bridges, lamps, signs, street trees, banks,
 * fields, plazas and parking via surface codes.
 */
object TemplateLibrary {
    data class Entry(
        val id: Int,
        val name: String,
        val continent: String,
        val region: String,
        val city: String,
        val tags: String,
        val previewAsset: String,
        val baseMetersPerCell: Float,
        val widthCells: Int,
        val heightCells: Int
    )

    val CATALOG = listOf(
        Entry(
            EarthTemplate.ICELAND, "冰岛", "欧洲", "北欧",
            "全国", "冰川 · 峡湾 · 黑沙滩 · 火山",
            "earth/iceland_preview.png", 82f, 8000, 5543
        ),
        Entry(
            EarthTemplate.SHUIZHAI, "水寨镇", "亚洲", "中国 · 广东",
            "五华县", "琴江 · 街区 · 学校医院 · 县城建筑",
            "earth/shuizhai_preview.png", 1f, 6105, 6011
        )
    )

    /** Filter chips: all + continents + regions + cities. */
    fun filters(): List<String> =
        listOf("全部") +
            CATALOG.map { it.continent }.distinct() +
            CATALOG.map { it.region }.distinct() +
            CATALOG.map { it.city }.distinct()

    fun filter(chip: String): List<Entry> =
        if (chip == "全部") CATALOG
        else CATALOG.filter {
            it.continent == chip || it.region == chip ||
                it.city == chip
        }

    /** Save tabs: template saves vs main-world saves. */
    fun isTemplateSave(earthTemplate: Int): Boolean =
        earthTemplate != EarthTemplate.NONE

    fun tabSaves(
        entries: List<SaveEntry>, templateTab: Boolean
    ): List<SaveEntry> = entries.filter {
        isTemplateSave(it.earthTemplate) == templateTab
    }

    /** Scale slider 0..100 -> 0.5x..2x generation scale. */
    fun scaleFromSlider(v: Int): Float =
        0.5f + v.coerceIn(0, 100) / 100f * 1.5f

    fun scaleLabel(entry: Entry, scale: Float): String {
        val w = (entry.widthCells * scale).toInt()
        val h = (entry.heightCells * scale).toInt()
        val m = entry.baseMetersPerCell / scale
        return "比例 " + String.format(
            java.util.Locale.US, "%.2fx", scale
        ) + " · 全图 $w×$h 格 · 每格约 " +
            String.format(java.util.Locale.US, "%.1f", m) + " 米"
    }

    /** Template-only model block range (v6.10.0). */
    fun isModelBlock(b: Int): Boolean =
        b in Blocks.MODEL_FIRST..Blocks.MODEL_LAST
}
