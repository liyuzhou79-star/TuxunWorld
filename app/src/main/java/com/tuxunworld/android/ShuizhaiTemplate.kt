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

    // ---- v6.11.0 densify + facade facing + arcade ----
    // Facing dirs: 0=+x 1=-x 2=+z 3=-z.
    val DIR_DX = intArrayOf(1, -1, 0, 0)
    val DIR_DZ = intArrayOf(0, 0, 1, -1)

    /** Road rank for facade facing: main > motorway > minor > bridge. */
    fun roadPriority(code: Int): Int = when (code) {
        13 -> 4
        12 -> 3
        2 -> 2
        10 -> 1
        else -> 0
    }

    /**
     * Facade facing from the four neighbour codes in
     * +x/-x/+z/-z order: toward the best road, else
     * toward the first open (non-building) side, else
     * -1 (fully enclosed interior cell).
     */
    fun facingDir(e: Int, w: Int, s: Int, n: Int): Int {
        val codes = intArrayOf(e, w, s, n)
        var best = -1
        var bestP = 0
        for (d in 0..3) {
            val p = roadPriority(codes[d])
            if (p > bestP) { bestP = p; best = d }
        }
        if (best >= 0) return best
        for (d in 0..3) if (!isBuilding(codes[d])) return d
        return -1
    }

    /** Arcade columns every 4 cells along the facade. */
    fun arcadeColumn(tangent: Int): Boolean =
        Math.floorMod(tangent, 4) == 0

    /** Sign board on alternate 4-cell facade segments. */
    fun signSegment(tangent: Int): Boolean =
        Math.floorMod(Math.floorDiv(tangent, 4), 2) == 0

    const val LOT_W = 8
    const val LOT_D = 10
    const val INFILL_OCCUPANCY = 0.88f
    const val INFILL_URBAN_MIN = 40

    data class Infill(val code: Int, val height: Int)

    /** Deterministic lot hash in [0,1). */
    fun lotHash(lotX: Int, lotZ: Int): Float {
        var v = lotX * 374761393 + lotZ * 668265263
        v = (v xor (v ushr 13)) * 1274126177
        v = v xor (v ushr 16)
        return (v and 0xFFFF) / 65536f
    }

    /**
     * Densify decision for one 8x10 lot (footprint
     * 6x8, 2-cell alleys): only inside the built-up
     * town (existing buildings nearby), only on clear
     * grass, only near a road. Main-road lots become
     * shops, minor-road lots half shops, alley lots
     * self-built homes. Null = leave open.
     */
    fun infillForLot(
        lotX: Int, lotZ: Int, codeAt: (Int, Int) -> Int
    ): Infill? {
        var grass = 0
        for (z in lotZ + 1 until lotZ + LOT_D - 1) {
            for (x in lotX + 1 until lotX + LOT_W - 1) {
                val c = codeAt(x, z)
                if (c == 0) grass++
                else if (c != 3 && c != 4) return null
                else return null
            }
        }
        if (grass < 45) return null
        var urban = 0
        for (z in lotZ - 16 until lotZ + 26) {
            for (x in lotX - 16 until lotX + 24) {
                if (isBuilding(codeAt(x, z))) urban++
            }
        }
        if (urban < INFILL_URBAN_MIN) return null
        var roadNear = false
        var mainNear = false
        var minorNear = false
        for (z in lotZ - 9 until lotZ + LOT_D + 9) {
            for (x in lotX - 9 until lotX + LOT_W + 9) {
                val c = codeAt(x, z)
                if (isRoad(c)) roadNear = true
                if (x in lotX - 3 until lotX + LOT_W + 3 &&
                    z in lotZ - 3 until lotZ + LOT_D + 3
                ) {
                    if (c == 13) mainNear = true
                    if (c == 2) minorNear = true
                }
            }
        }
        if (!roadNear) return null
        val h1 = lotHash(lotX, lotZ)
        if (h1 >= INFILL_OCCUPANCY) return null
        val h2 = lotHash(lotX + 7919, lotZ - 104729)
        val shop = mainNear || (minorNear && h2 < 0.5f)
        val height = if (shop) {
            9 + (h2 * 3).toInt().coerceIn(0, 2) * 3
        } else {
            6 + (h2 * 5).toInt().coerceIn(0, 4) * 3
        }
        return Infill(if (shop) 4 else 3, height)
    }

    /** Infill covering world cell (x,z), or null. */
    fun infillAt(
        x: Int, z: Int, codeAt: (Int, Int) -> Int
    ): Infill? {
        val lotX = Math.floorDiv(x, LOT_W) * LOT_W
        val lotZ = Math.floorDiv(z, LOT_D) * LOT_D
        if (x !in lotX + 1 until lotX + LOT_W - 1 ||
            z !in lotZ + 1 until lotZ + LOT_D - 1
        ) return null
        return infillForLot(lotX, lotZ, codeAt)
    }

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
