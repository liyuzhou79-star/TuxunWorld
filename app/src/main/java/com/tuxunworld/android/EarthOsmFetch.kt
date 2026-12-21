package com.tuxunworld.android

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.abs

/**
 * On-demand real OSM city packs (v6.513.0, layer 2):
 * wherever the player goes -- any city, town or
 * village in any country -- the real roads and
 * buildings of that area download from OpenStreetMap
 * (ODbL 1.0, attribution in CREDITS and in every
 * cached pack header) via the Overpass API, cache
 * to filesDir as a v2 city pack, and load offline
 * forever after. Global street data is tens of GB
 * and cannot ship in the APK; this layer fetches
 * exactly the places the player visits.
 *
 * Pure functions (query build, cache naming, JSON
 * parse, pack write) are unit-tested; the network
 * call itself lives in MainActivity with endpoint
 * rotation, timeouts and honest failure toasts.
 * Failure never blocks play: the skeleton roads
 * and irregular fallback fabric stay.
 */
object EarthOsmFetch {
    /** Overpass endpoints, tried in order. */
    val ENDPOINTS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://overpass.nchc.org.tw/api/interpreter",
        "https://overpass.private.coffee/api/interpreter"
    )

    /** Half-width of the fetch box, metres, by pop. */
    fun halfWidthM(pop: Int): Int = when {
        pop >= 5_000_000 -> 6000
        pop >= 1_000_000 -> 5000
        pop >= 100_000 -> 3500
        pop >= 10_000 -> 2500
        pop >= 1_000 -> 1800
        else -> 1200
    }

    /**
     * Cache file name by 0.05-degree grid cell so
     * revisits hit the cache and neighbouring
     * villages share nothing they should not.
     */
    fun cacheFileName(lon: Double, lat: Double): String {
        val gx = Math.floor(lon / 0.05).toInt()
        val gz = Math.floor(lat / 0.05).toInt()
        return "osm_${gx}_$gz"
    }

    /** Bbox (south,west,north,east) around a place. */
    fun bbox(
        lon: Double, lat: Double, pop: Int
    ): DoubleArray {
        val half = halfWidthM(pop)
        val dLat = half / Earth1to1.M_PER_DEG_LAT
        val cosLat = kotlin.math.cos(
            Math.toRadians(lat.coerceIn(-80.0, 80.0))
        ).coerceAtLeast(0.2)
        val dLon = half /
            (Earth1to1.M_PER_DEG_LON * cosLat)
        return doubleArrayOf(
            lat - dLat, lon - dLon,
            lat + dLat, lon + dLon
        )
    }

    /** Overpass QL for roads+rail+buildings. */
    fun buildQuery(
        lon: Double, lat: Double, pop: Int
    ): String {
        val b = bbox(lon, lat, pop)
        val box = "%.5f,%.5f,%.5f,%.5f".format(
            java.util.Locale.US, b[0], b[1], b[2], b[3]
        )
        return "[out:json][timeout:120];(" +
            "way[\"highway\"]($box);" +
            "way[\"railway\"]($box);" +
            "way[\"building\"]($box);" +
            "relation[\"building\"]($box);" +
            ");out geom;"
    }

    private val ROAD_CLASS = mapOf(
        "motorway" to 0, "trunk" to 1, "primary" to 2,
        "secondary" to 3, "tertiary" to 4,
        "unclassified" to 5, "residential" to 6,
        "living_street" to 7, "service" to 8,
        "pedestrian" to 9, "footway" to 10,
        "path" to 10, "cycleway" to 10, "steps" to 11,
        "track" to 11, "bridleway" to 10,
        "corridor" to 10
    )

    private val BUILDING_TYPE = mapOf(
        "yes" to 0, "apartments" to 1,
        "residential" to 1, "dormitory" to 1,
        "house" to 2, "detached" to 2,
        "semidetached_house" to 2, "terrace" to 2,
        "bungalow" to 2, "school" to 3,
        "university" to 3, "college" to 3,
        "kindergarten" to 3, "hospital" to 4,
        "office" to 5, "commercial" to 5,
        "retail" to 5, "hotel" to 5,
        "government" to 5, "industrial" to 6,
        "warehouse" to 6, "church" to 7,
        "temple" to 7, "mosque" to 7, "chapel" to 7,
        "cathedral" to 7
    )

    private fun parseNum(v: Any?): Double? {
        val s = (v as? String) ?: return null
        return s.split(' ')[0].replace(',', '.')
            .toDoubleOrNull()
    }

    private fun geomPts(
        geom: Any?, originLon: Double, originLat: Double
    ): IntArray? {
        val list = geom as? List<*> ?: return null
        if (list.size < 2) return null
        val out = ArrayList<Int>(list.size * 2)
        var lastX = Int.MIN_VALUE
        var lastZ = Int.MIN_VALUE
        for (g in list) {
            val m = g as? Map<*, *> ?: continue
            val lon = (m["lon"] as? Number)?.toDouble()
                ?: continue
            val lat = (m["lat"] as? Number)?.toDouble()
                ?: continue
            val x = Math.round(
                Earth1to1.wrapLon(lon - originLon) *
                    Earth1to1.M_PER_DEG_LON
            ).toInt()
            val z = Math.round(
                (originLat - lat) *
                    Earth1to1.M_PER_DEG_LAT
            ).toInt()
            if (x == lastX && z == lastZ) continue
            if (abs(x) > 200_000 || abs(z) > 200_000) {
                continue
            }
            out.add(x); out.add(z)
            lastX = x; lastZ = z
        }
        if (out.size < 4) return null
        return out.toIntArray()
    }

    /**
     * Parse an Overpass `out geom` JSON response
     * into a city pack centred on the origin.
     * Returns null on malformed/empty responses so
     * the caller keeps the fallback fabric.
     */
    fun parseOverpass(
        json: String, originLon: Double,
        originLat: Double, name: String
    ): EarthCity.Data? {
        val root = try {
            MiniJson.parse(json) as? Map<*, *>
        } catch (e: Throwable) {
            null
        } ?: return null
        val elements = root["elements"] as? List<*>
            ?: return null
        val offX = Earth1to1.localXOfLon(originLon)
            .toInt()
        val offZ = Earth1to1.localZOfLat(originLat)
            .toInt()
        val roads = ArrayList<EarthCity.Road>()
        val buildings = ArrayList<EarthCity.Building>()
        for (e in elements) {
            val el = e as? Map<*, *> ?: continue
            val tags = el["tags"] as? Map<*, *>
                ?: continue
            val id = (el["id"] as? Number)?.toLong() ?: 0L
            val type = el["type"] as? String
            when {
                tags.containsKey("highway") ||
                    tags.containsKey("railway") -> {
                    if (type != "way") continue
                    if (roads.size >=
                        EarthCity.MAX_ROADS
                    ) continue
                    val code: Int
                    val lanes: Int
                    if (tags.containsKey("railway")) {
                        code = 12
                        lanes = parseNum(tags["tracks"])
                            ?.toInt() ?: 0
                    } else {
                        val hw = tags["highway"]
                            as? String ?: continue
                        val link = hw.endsWith("_link")
                        val base = if (link) {
                            hw.dropLast(5)
                        } else hw
                        val c = ROAD_CLASS[base]
                            ?: continue
                        code = c + if (link) 100 else 0
                        lanes = parseNum(tags["lanes"])
                            ?.toInt() ?: 0
                    }
                    val rel = geomPts(
                        el["geometry"], originLon,
                        originLat
                    ) ?: continue
                    val pts = IntArray(rel.size)
                    var i = 0
                    while (i < rel.size) {
                        pts[i] = rel[i] + offX
                        pts[i + 1] = rel[i + 1] + offZ
                        i += 2
                    }
                    val bridge = tags["bridge"] != null &&
                        tags["bridge"] != "no"
                    roads.add(
                        EarthCity.Road(
                            code, lanes, bridge, pts
                        )
                    )
                }
                tags.containsKey("building") -> {
                    if (buildings.size >=
                        EarthCity.MAX_BUILDINGS
                    ) continue
                    val rings = ArrayList<Any?>()
                    if (type == "way") {
                        rings.add(el["geometry"])
                    } else if (type == "relation") {
                        val members = el["members"]
                            as? List<*> ?: continue
                        for (m in members) {
                            val mm = m as? Map<*, *>
                                ?: continue
                            if (mm["role"] == "outer") {
                                rings.add(mm["geometry"])
                            }
                        }
                    }
                    val height = parseNum(
                        tags["height"]
                            ?: tags["building:height"]
                    )
                    val levels = parseNum(
                        tags["building:levels"]
                    )
                    val tcode = BUILDING_TYPE[
                        tags["building"] as? String
                    ] ?: 8
                    val hM = EarthCity.buildingHeightM(
                        if (height != null) {
                            Math.round(height * 10)
                                .toInt()
                        } else -1,
                        levels?.toInt() ?: -1, tcode
                    )
                    for ((ri, ring) in rings.withIndex()) {
                        val rel = geomPts(
                            ring, originLon, originLat
                        ) ?: continue
                        var pts = rel
                        if (pts.size >= 4 &&
                            pts[0] == pts[pts.size - 2] &&
                            pts[1] == pts[pts.size - 1]
                        ) {
                            pts = pts.copyOf(
                                pts.size - 2
                            )
                        }
                        if (pts.size < 6) continue
                        val absPts = IntArray(pts.size)
                        var i = 0
                        while (i < pts.size) {
                            absPts[i] = pts[i] + offX
                            absPts[i + 1] =
                                pts[i + 1] + offZ
                            i += 2
                        }
                        buildings.add(
                            EarthCity.Building(
                                id * 10 + ri, hM, absPts
                            )
                        )
                    }
                }
            }
        }
        if (roads.isEmpty() && buildings.isEmpty()) {
            return null
        }
        return EarthCity.Data(
            roads, buildings, name, originLon, originLat
        )
    }

    /**
     * Serialise a parsed pack back to v2 gz TSV for
     * the on-disk cache (coordinates relative to the
     * origin again, ODbL header included).
     */
    fun writePack(data: EarthCity.Data): ByteArray {
        val offX = Earth1to1.localXOfLon(data.originLon)
            .toInt()
        val offZ = Earth1to1.localZOfLat(data.originLat)
            .toInt()
        val sb = StringBuilder()
        sb.append("#TWEC2\t")
            .append(Math.round(data.originLon * 100000))
            .append('\t')
            .append(Math.round(data.originLat * 100000))
            .append('\t').append(data.name).append('\n')
        sb.append(
            "# (c) OpenStreetMap contributors, " +
                "ODbL 1.0 https://www.openstreetmap" +
                ".org/copyright\n"
        )
        sb.append(
            "# On-demand pack fetched via Overpass; " +
                "heights from tags or type estimate.\n"
        )
        fun ptsField(pts: IntArray): String {
            val b = StringBuilder()
            var i = 0
            while (i < pts.size) {
                if (i > 0) b.append(';')
                b.append(pts[i] - offX).append(',')
                    .append(pts[i + 1] - offZ)
                i += 2
            }
            return b.toString()
        }
        for (r in data.roads) {
            sb.append("R\t").append(r.classCode)
                .append('\t').append(r.lanes)
                .append('\t')
                .append(if (r.bridge) 1 else 0)
                .append('\t').append(ptsField(r.pts))
                .append('\n')
        }
        for (bd in data.buildings) {
            // Height already resolved; store as
            // heightX10 so reload keeps it exact.
            sb.append("B\t").append(bd.osmId)
                .append('\t').append(bd.heightM * 10)
                .append("\t-1\t0\t")
                .append(ptsField(bd.pts)).append('\n')
        }
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use {
            it.write(sb.toString().toByteArray(
                Charsets.UTF_8
            ))
        }
        return bos.toByteArray()
    }
}

/**
 * Minimal JSON parser (objects, arrays, strings,
 * numbers, booleans, null) so Overpass responses
 * parse identically on device and in JVM tests
 * without a JSON library dependency.
 */
object MiniJson {
    fun parse(text: String): Any? {
        val p = Parser(text)
        val v = p.value()
        p.ws()
        if (!p.end()) throw IllegalArgumentException(
            "trailing json"
        )
        return v
    }

    private class Parser(val s: String) {
        var i = 0
        fun end(): Boolean = i >= s.length
        fun ws() {
            while (i < s.length && s[i] <= ' ') i++
        }
        fun value(): Any? {
            ws()
            if (end()) throw IllegalArgumentException(
                "eof"
            )
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> num()
            }
        }
        private fun lit(word: String, v: Any?): Any? {
            if (!s.startsWith(word, i)) {
                throw IllegalArgumentException("lit")
            }
            i += word.length
            return v
        }
        private fun obj(): Map<String, Any?> {
            val out = HashMap<String, Any?>()
            i++; ws()
            if (!end() && s[i] == '}') {
                i++; return out
            }
            while (true) {
                ws()
                val k = str()
                ws()
                if (end() || s[i] != ':') {
                    throw IllegalArgumentException(":")
                }
                i++
                out[k] = value()
                ws()
                if (end()) throw IllegalArgumentException(
                    "}"
                )
                if (s[i] == ',') { i++; continue }
                if (s[i] == '}') { i++; return out }
                throw IllegalArgumentException(",")
            }
        }
        private fun arr(): List<Any?> {
            val out = ArrayList<Any?>()
            i++; ws()
            if (!end() && s[i] == ']') {
                i++; return out
            }
            while (true) {
                out.add(value())
                ws()
                if (end()) throw IllegalArgumentException(
                    "]"
                )
                if (s[i] == ',') { i++; continue }
                if (s[i] == ']') { i++; return out }
                throw IllegalArgumentException(",")
            }
        }
        private fun str(): String {
            if (end() || s[i] != '"') {
                throw IllegalArgumentException("str")
            }
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (end()) break
                        when (val e = s[i++]) {
                            'n' -> sb.append('\n')
                            't' -> sb.append('\t')
                            'r' -> sb.append('\r')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                val hex = s.substring(
                                    i, minOf(i + 4, s.length)
                                )
                                sb.append(
                                    hex.toInt(16).toChar()
                                )
                                i += 4
                            }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("unterminated")
        }
        private fun num(): Double {
            val start = i
            while (i < s.length &&
                (s[i].isDigit() || s[i] in "-+.eE")
            ) i++
            if (start == i) {
                throw IllegalArgumentException("num")
            }
            return s.substring(start, i).toDouble()
        }
    }
}
