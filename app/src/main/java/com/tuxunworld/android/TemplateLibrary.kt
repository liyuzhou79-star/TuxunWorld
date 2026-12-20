package com.tuxunworld.android

/**
 * Template library (v6.10.0): real-Earth templates live
 * here, isolated from the main world. The catalog is
 * data-driven: add an entry + baked grids, no
 * main-world changes. A template only ships when the
 * real place is recognisable (v6.11.0 lesson: the
 * procedural Shuizhai town was delisted for low
 * fidelity; old saves migrate to the main world).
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
        val heightCells: Int,
        val attribution: String = "",
        val kind: String = ""
    )

    val CATALOG = listOf(
        Entry(
            EarthTemplate.ICELAND, "冰岛", "欧洲", "北欧",
            "全国",
            "冰川 · 峡湾 · 黑沙滩 · 火山 · 蓝湖 · " +
                "黄金瀑布 · 冰河湖 · 间歇泉 · 钻石沙滩",
            "earth/iceland_preview.png", 82f, 8000, 5543,
            "数据：Natural Earth（公有领域）· Terrarium 高程",
            "自然模板 · 真实地形"
        ),
        Entry(
            EarthTemplate.BEIJING, "北京 · 二环", "亚洲", "华北",
            "北京",
            "故宫 · 天安门 · 胡同 · 长安街 · 正阳门 · " +
                "国家大剧院 · 祈年殿",
            "earth/beijing_preview.png", 0.5f, 13660, 18860,
            "数据 © OpenStreetMap contributors · ODbL 1.0",
            "城市模板 · 超平坦草地"
        ),
        Entry(
            EarthTemplate.BEIJING5, "北京 · 五环", "亚洲", "华北",
            "北京",
            "鸟巢 · 水立方 · 中国尊 · 颐和园 · 望京 · " +
                "城门楼 · 胡同",
            "earth/beijing_preview_ring5.png", 0.5f,
            56360, 52380,
            "数据 © OpenStreetMap contributors · ODbL 1.0",
            "城市模板 · 超平坦草地"
        ),
        Entry(
            EarthTemplate.SHANGHAI, "上海 · 内环", "亚洲",
            "华东", "上海",
            "外滩 · 陆家嘴 · 东方明珠 · 豫园 · " +
                "国际饭店 · 南浦大桥 · 武康大楼 · " +
                "中华艺术宫 · 石库门 · 夜景",
            "earth/shanghai_preview.png", 0.5f,
            22848, 20866,
            "数据 © OpenStreetMap contributors · ODbL 1.0",
            "城市模板 · 超平坦草地 · 按需下载"
        ),
        Entry(
            Earth1to1.TEMPLATE_ID, "地球 · 1:1", "全球",
            "全世界", "地球",
            "整个地球 · 真实地形海底 · 气候生态 · " +
                "城市小镇村庄地名 · 3D地图",
            "earth/earth_preview.jpg", 1f,
            Earth1to1.WIDTH_M, Earth1to1.HEIGHT_M,
            "数据：Terrarium 高程合成（SRTM/GMTED/ETOPO）" +
                "· Natural Earth（公有领域）",
            "自然模板 · 粗地球可玩（高度暂压缩；垂直band地基已落地，真1:1渲染下一期）"
        )
    )

    // Filter cache (v6.492.0): chips built
    // once; every library open re-mapped
    // and de-duplicated the catalog.
    // Read-only, contents unchanged.
    private val filterCache: List<String> =
        listOf("全部") +
            CATALOG.map { it.continent }.distinct()

    /** Filter chips: all + continents only (v6.118.0). */
    fun filters(): List<String> = filterCache

    fun filter(chip: String): List<Entry> =
        if (chip == "全部") CATALOG
        else CATALOG.filter { it.continent == chip }

    // Range scan (v6.496.0): query bounds
    // scanned in place, fields matched with
    // regionMatches; no trim copy on
    // every search keystroke.
    private fun containsRange(
        field: String, query: String,
        start: Int, end: Int
    ): Boolean {
        val len = end - start
        if (len <= 0) return true
        val last = field.length - len
        var i = 0
        while (i <= last) {
            if (field.regionMatches(
                    i, query, start, len)
            ) return true
            i++
        }
        return false
    }

    /**
     * Search (v6.16.0): name/city/region/tags substring,
     * stacked on the filter chip. Blank = chip only.
     */
    fun search(query: String, chip: String): List<Entry> {
        val base = filter(chip)
        var start = 0
        var end = query.length
        while (start < end &&
            query[start].isWhitespace()) start++
        while (end > start &&
            query[end - 1].isWhitespace()) end--
        if (start >= end) return base
        return base.filter {
            containsRange(it.name, query, start, end) ||
                containsRange(it.city, query, start, end) ||
                containsRange(it.region, query, start, end) ||
                containsRange(it.continent, query, start, end) ||
                containsRange(it.tags, query, start, end) ||
                containsRange(it.kind, query, start, end)
        }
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
        )
    }

    /** Template-only model block range (v6.10.0). */
    fun isModelBlock(b: Int): Boolean =
        // Bounds hoist (v6.336.0): direct comparisons.
        b >= Blocks.MODEL_FIRST && b <= Blocks.MODEL_LAST
}
