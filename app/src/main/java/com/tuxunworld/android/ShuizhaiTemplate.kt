package com.tuxunworld.android

import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.floor

/**
 * Shuizhai town template (v6.10.0), baked offline from
 * OpenStreetMap data (ODbL, (c) OpenStreetMap
 * contributors): 700 roads, Qinjiang/Wuhua rivers,
 * 212 POIs, 25 real building outlines; housing filled
 * procedurally inside residential polygons. Surface
 * codes drive the template-only model-block system:
 * 0 grass 1 water 2 road 3 home 4 shop 5 school
 * 6 hospital 7 gov/bank 8 farmland 9 plaza/park
 * 10 bridge 11 industrial 12 motorway 13 main road.
 * New categories add a code + a stamp rule here only.
 */
object ShuizhaiTemplate {
    const val WIDTH = 6105
    const val HEIGHT = 6011
    const val SPAWN_X = -600
    const val SPAWN_Z = 300

    data class Label(
        val name: String, val x: Int, val z: Int,
        val kind: String
    )

    @Volatile private var surface: ByteArray? = null
    @Volatile private var heights: ByteArray? = null
    @Volatile var labels: List<Label> = emptyList()
        private set

    val loaded: Boolean
        get() = surface != null && heights != null

    fun load(s: InputStream, h: InputStream, labelsJson: String) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            surface = GZIPInputStream(s).readBytes()
            heights = GZIPInputStream(h).readBytes()
            labels = parseLabels(labelsJson)
        }
    }

    internal fun injectForTest(s: ByteArray, h: ByteArray) {
        surface = s; heights = h
    }

    internal fun clearForTest() {
        surface = null; heights = null; labels = emptyList()
    }

    fun parseLabels(json: String): List<Label> {
        val out = ArrayList<Label>()
        val re = Regex(
            "\\{\"name\":\\s*\"([^\"]+)\",\\s*\"x\":\\s*(-?\\d+)," +
                "\\s*\"z\":\\s*(-?\\d+),\\s*\"kind\":\\s*\"([^\"]+)\"\\}"
        )
        for (m in re.findAll(json)) {
            out.add(
                Label(
                    m.groupValues[1], m.groupValues[2].toInt(),
                    m.groupValues[3].toInt(), m.groupValues[4]
                )
            )
        }
        return out
    }

    private fun cell(x: Int, z: Int, scale: Float): Int {
        val tx = floor(x / scale).toInt() + WIDTH / 2
        val tz = floor(z / scale).toInt() + HEIGHT / 2
        if (tx !in 0 until WIDTH || tz !in 0 until HEIGHT) {
            return -1
        }
        return tz * WIDTH + tx
    }

    fun codeAt(x: Int, z: Int, scale: Float): Int {
        val i = cell(x, z, scale)
        if (i < 0) return 0
        return surface?.get(i)?.toInt()?.and(0xFF) ?: 0
    }

    fun buildingHeightAt(x: Int, z: Int, scale: Float): Int {
        val i = cell(x, z, scale)
        if (i < 0) return 0
        return heights?.get(i)?.toInt()?.and(0xFF) ?: 0
    }

    fun isBuilding(code: Int): Boolean = code in 3..7
    fun isRoad(code: Int): Boolean =
        code == 2 || code == 10 || code == 12 || code == 13

    /** Nearest real place name for the HUD (template only). */
    fun placeNameAt(x: Int, z: Int, scale: Float): String {
        var best: Label? = null
        var bestD = Double.MAX_VALUE
        for (l in labels) {
            val dx = (l.x * scale - x).toDouble()
            val dz = (l.z * scale - z).toDouble()
            val d = dx * dx + dz * dz
            if (d < bestD) { bestD = d; best = l }
        }
        val b = best ?: return "水寨镇"
        val radius = when (b.kind) {
            "poi" -> 90.0
            "road" -> 60.0
            else -> 500.0
        } * scale
        return if (bestD <= radius * radius) b.name else "水寨镇"
    }
}
