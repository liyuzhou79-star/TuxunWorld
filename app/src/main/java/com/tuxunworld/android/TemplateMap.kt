package com.tuxunworld.android

import kotlin.math.floor

/**
 * Template-world map rendering (v6.11.0): real
 * cartographic style from the baked geographic data,
 * never the main world's biome colour blocks.
 * Coastline outline, glacier/river/lake/black-sand/
 * land-cover colours, elevation hillshade and
 * contour lines. No labels, legend or text on the
 * map (v6.11.0). The detail preview image is painted with
 * this same palette (tools/paint_template_preview.py).
 * Future city templates follow the same rule:
 * road network / buildings / rivers, no labels.
 */
object TemplateMap {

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
