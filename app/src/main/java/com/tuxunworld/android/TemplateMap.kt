package com.tuxunworld.android

import kotlin.math.floor

/**
 * Template-world map rendering (v6.11.0): real
 * cartographic style from the baked geographic data,
 * never the main world's biome colour blocks.
 * Coastline outline, glacier/river/lake/black-sand/
 * land-cover colours, elevation hillshade and
 * contour lines, real place-name labels by zoom
 * tier. The detail preview image is painted with
 * this same palette (tools/paint_template_preview.py).
 * Future city templates follow the same rule:
 * road network / buildings / rivers / place names.
 */
object TemplateMap {

    data class Place(
        val name: String, val x: Int, val z: Int,
        val tier: Int
    )

    /** Iceland places in template world coords (scale 1). */
    val ICELAND_PLACES = listOf(
        Place("雷克雅未克", -2251, 1482, 1),
        Place("阿克雷里", -50, -844, 1),
        Place("瓦特纳冰川", 686, 1102, 1),
        Place("埃伊尔斯塔济", 2064, -220, 2),
        Place("伊萨菲厄泽", -2931, -1436, 2),
        Place("赫本", 1595, 1330, 2),
        Place("维克", -576, 2592, 2),
        Place("朗格冰川", -1028, 569, 2),
        Place("凯夫拉维克", -2606, 1710, 3),
        Place("塞尔福斯", -1714, 1816, 3),
        Place("辛格韦德利", -1788, 1315, 3),
        Place("盖歇尔", -1314, 1238, 3),
        Place("胡萨维克", 378, -1391, 3),
        Place("博尔加内斯", -2240, 889, 3),
        Place("教会山", -3034, 281, 3)
    )

    /** Labels visible at a map scale (px per block). */
    fun labelVisible(tier: Int, scale: Float): Boolean =
        when (tier) {
            1 -> scale >= 0.02f
            2 -> scale >= 0.06f
            else -> scale >= 0.14f
        }

    fun placesFor(template: Int): List<Place> =
        if (template == EarthTemplate.ICELAND) {
            ICELAND_PLACES
        } else {
            emptyList()
        }

    /** Nearest place name within [radius] blocks. */
    fun nearestPlace(
        template: Int, x: Int, z: Int, radius: Int
    ): String? {
        var best: Place? = null
        var bestD = Long.MAX_VALUE
        for (p in placesFor(template)) {
            val dx = (p.x - x).toLong()
            val dz = (p.z - z).toLong()
            val d = dx * dx + dz * dz
            if (d < bestD) { bestD = d; best = p }
        }
        val b = best ?: return null
        return if (bestD <= radius.toLong() * radius) {
            b.name
        } else {
            null
        }
    }

    /** Surface-type name for the tap popup / legend. */
    fun surfaceName(code: Int): String = when (code) {
        0 -> "海洋"
        1 -> "黑沙滩"
        2 -> "草原"
        3 -> "苔原"
        4 -> "高地"
        5 -> "冰川"
        6 -> "雪原"
        7, 8 -> "火山熔岩"
        9 -> "湖泊"
        10 -> "河流"
        11 -> "森林"
        12 -> "湿地"
        else -> "陆地"
    }

    /** Legend rows: surface name to swatch colour. */
    val LEGEND: List<Pair<String, Int>> = listOf(
        "冰川" to baseColor(5, 1200f),
        "河流湖泊" to baseColor(10, 100f),
        "黑沙滩" to baseColor(1, 10f),
        "草原" to baseColor(2, 100f),
        "森林" to baseColor(11, 100f),
        "湿地" to baseColor(12, 50f),
        "苔原" to baseColor(3, 400f),
        "高地" to baseColor(4, 800f),
        "火山熔岩" to baseColor(7, 600f),
        "海洋" to baseColor(0, -200f)
    )

    private fun rgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /**
     * Real land-cover colour for a template code at an
     * elevation: muted topographic palette, ocean by
     * depth, glacier near-white blue, rivers bright.
     */
    fun baseColor(code: Int, meters: Float): Int =
        when (code) {
            0 -> {
                val t = (-meters / 400f).coerceIn(0f, 1f)
                rgb(
                    (86 - 48 * t).toInt(),
                    (138 - 62 * t).toInt(),
                    (176 - 66 * t).toInt()
                )
            }
            1 -> rgb(58, 56, 58)
            2 -> rgb(128, 164, 96)
            3 -> rgb(154, 158, 110)
            4 -> rgb(150, 128, 102)
            5 -> rgb(238, 246, 252)
            6 -> rgb(244, 248, 250)
            7 -> rgb(84, 70, 66)
            8 -> rgb(112, 78, 62)
            9, 10 -> rgb(84, 156, 214)
            11 -> rgb(74, 122, 78)
            12 -> rgb(110, 158, 128)
            else -> rgb(140, 160, 110)
        }

    /** Contour line every 200 m of elevation. */
    fun isContour(meters: Float, metersEast: Float): Boolean {
        if (meters <= 0f) return false
        val band = floor(meters / 200f)
        val bandE = floor(metersEast / 200f)
        return band != bandE
    }

    /**
     * Full cell colour: base land-cover colour with
     * hillshade, contour darkening and coastline
     * outline where land meets ocean.
     */
    fun colorFor(
        code: Int, meters: Float, shade: Float,
        contour: Boolean, coast: Boolean
    ): Int {
        var c = MapEngine.shade(baseColor(code, meters), shade)
        if (contour && code != 0 && code != 5) {
            c = MapEngine.shade(c, 0.78f)
        }
        if (coast) {
            c = if (code == 0) {
                MapEngine.shade(c, 1.18f)
            } else {
                rgb(52, 74, 88)
            }
        }
        return c
    }
}
