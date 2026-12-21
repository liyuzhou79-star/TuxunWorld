package com.tuxunworld.android

import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Earth 1:1 city overlay pack (v6.506.0, phase 1:
 * Meizhou around spawn). Real OpenStreetMap roads and
 * building outlines (ODbL, separate pack, attribution
 * in CREDITS and in the pack header), baked offline by
 * tools/bake_earth_meizhou.py into gzipped TSV in local
 * metres relative to spawn. Downloaded on demand,
 * SHA-256 pinned in [EarthPacks]; absent pack = coarse
 * Earth exactly as before. Only the Earth template
 * reads this; the main world never does (isolation).
 *
 * Chunk generation queries a 256 m spatial index and
 * only tests candidates whose bounding box touches the
 * chunk, clipped per column -- no per-frame cost and
 * no fragment-shader work.
 */
object EarthCity {
    /** One road polyline (local metres). */
    class Road(
        val classCode: Int,
        val lanes: Int,
        val bridge: Boolean,
        val pts: IntArray // x,z,x,z...
    ) {
        val widthM: Int = roadWidthM(classCode, lanes)
        var minX = Int.MAX_VALUE; var maxX = Int.MIN_VALUE
        var minZ = Int.MAX_VALUE; var maxZ = Int.MIN_VALUE

        init {
            var i = 0
            while (i < pts.size) {
                minX = min(minX, pts[i])
                maxX = max(maxX, pts[i])
                minZ = min(minZ, pts[i + 1])
                maxZ = max(maxZ, pts[i + 1])
                i += 2
            }
        }
    }

    /** One building footprint ring (local metres). */
    class Building(
        val osmId: Long,
        val heightM: Int,
        val pts: IntArray // ring, x,z,x,z...
    ) {
        var minX = Int.MAX_VALUE; var maxX = Int.MIN_VALUE
        var minZ = Int.MAX_VALUE; var maxZ = Int.MIN_VALUE
        val centreX: Int
        val centreZ: Int
        /** Cached foundation y, -1 = not computed. */
        @Volatile var baseY: Int = -1

        init {
            var sx = 0L; var sz = 0L
            var i = 0
            while (i < pts.size) {
                minX = min(minX, pts[i])
                maxX = max(maxX, pts[i])
                minZ = min(minZ, pts[i + 1])
                maxZ = max(maxZ, pts[i + 1])
                sx += pts[i]; sz += pts[i + 1]
                i += 2
            }
            val n = max(1, pts.size / 2)
            centreX = (sx / n).toInt()
            centreZ = (sz / n).toInt()
        }
    }

    class Data(
        val roads: List<Road>,
        val buildings: List<Building>,
        val name: String = "",
        val originLon: Double = Earth1to1.SPAWN_LON,
        val originLat: Double = Earth1to1.SPAWN_LAT
    ) {
        // 256 m grid index: cell key -> candidate ids.
        private val roadCells = HashMap<Long, IntArray>()
        private val buildingCells = HashMap<Long, IntArray>()
        val minX: Int; val maxX: Int
        val minZ: Int; val maxZ: Int

        init {
            var a = Int.MAX_VALUE; var b = Int.MIN_VALUE
            var c = Int.MAX_VALUE; var d = Int.MIN_VALUE
            fun index(
                cells: HashMap<Long, IntArray>,
                count: Int,
                box: (Int) -> IntArray
            ) {
                val tmp = HashMap<Long, ArrayList<Int>>()
                for (i in 0 until count) {
                    val bb = box(i)
                    a = min(a, bb[0]); b = max(b, bb[1])
                    c = min(c, bb[2]); d = max(d, bb[3])
                    var cx = cellOf(bb[0])
                    while (cx <= cellOf(bb[1])) {
                        var cz = cellOf(bb[2])
                        while (cz <= cellOf(bb[3])) {
                            tmp.getOrPut(cellKey(cx, cz)) {
                                ArrayList()
                            }.add(i)
                            cz++
                        }
                        cx++
                    }
                }
                for ((k, v) in tmp) {
                    cells[k] = v.toIntArray()
                }
            }
            index(roadCells, roads.size) {
                val r = roads[it]
                val m = r.widthM / 2 + 2
                intArrayOf(
                    r.minX - m, r.maxX + m,
                    r.minZ - m, r.maxZ + m
                )
            }
            index(buildingCells, buildings.size) {
                val bd = buildings[it]
                intArrayOf(bd.minX, bd.maxX, bd.minZ, bd.maxZ)
            }
            minX = a; maxX = b; minZ = c; maxZ = d
        }

        fun roadsNear(
            x0: Int, z0: Int, x1: Int, z1: Int
        ): List<Road> = query(roadCells, x0, z0, x1, z1)
            .map { roads[it] }

        fun buildingsNear(
            x0: Int, z0: Int, x1: Int, z1: Int
        ): List<Building> =
            query(buildingCells, x0, z0, x1, z1)
                .map { buildings[it] }

        private fun query(
            cells: HashMap<Long, IntArray>,
            x0: Int, z0: Int, x1: Int, z1: Int
        ): IntArray {
            if (x1 < minX || x0 > maxX ||
                z1 < minZ || z0 > maxZ
            ) {
                return IntArray(0)
            }
            val seen = HashSet<Int>()
            var cx = cellOf(x0)
            while (cx <= cellOf(x1)) {
                var cz = cellOf(z0)
                while (cz <= cellOf(z1)) {
                    cells[cellKey(cx, cz)]?.let {
                        for (id in it) seen.add(id)
                    }
                    cz++
                }
                cx++
            }
            return seen.toIntArray()
        }

        companion object {
            const val CELL_M = 256
            fun cellOf(v: Int): Int =
                Math.floorDiv(v, CELL_M)
            fun cellKey(cx: Int, cz: Int): Long =
                (cx.toLong() shl 32) or
                    (cz.toLong() and 0xFFFFFFFFL)
        }
    }

    /** First loaded pack (compat); null = none. */
    @Volatile var data: Data? = null
        set(value) {
            field = value
            if (value != null) register(value)
        }

    // All registered real city packs (v6.513.0):
    // Meizhou + pre-baked cities + on-demand OSM
    // cache packs, each in global local metres.
    private val packsLock = Any()
    @Volatile private var packList: List<Data> =
        emptyList()

    val packs: List<Data> get() = packList

    fun register(d: Data) {
        synchronized(packsLock) {
            val key = d.name + "@" +
                (d.originLon * 1000).toInt() + "," +
                (d.originLat * 1000).toInt()
            val rest = packList.filter {
                it.name + "@" +
                    (it.originLon * 1000).toInt() + "," +
                    (it.originLat * 1000).toInt() != key
            }
            packList = rest + d
            if (data == null) data = d
        }
    }

    /** Packs whose bbox touches the box. */
    fun packsNear(
        x0: Int, z0: Int, x1: Int, z1: Int
    ): List<Data> = packList.filter {
        x1 >= it.minX && x0 <= it.maxX &&
            z1 >= it.minZ && z0 <= it.maxZ
    }

    fun covers(x: Int, z: Int): Boolean =
        packList.any {
            x in it.minX..it.maxX &&
                z in it.minZ..it.maxZ
        }

    internal fun clearForTest() {
        synchronized(packsLock) {
            packList = emptyList()
            data = null
        }
    }

    const val MAX_ROADS = 300_000
    const val MAX_BUILDINGS = 300_000
    const val MAX_POINTS = 2_000

    /**
     * Road width in metres (1 block = 1 m) by OSM class;
     * a lanes tag wins (3.5 m per lane, clamped to the
     * class band). *_link ramps bake as class+100 and
     * run narrower. Railway: 6 m, +4 per extra track.
     */
    fun roadWidthM(classCode: Int, lanes: Int): Int {
        val link = classCode >= 100
        val base = when (if (link) classCode - 100
            else classCode) {
            0 -> 28 // motorway
            1 -> 24 // trunk
            2 -> 20 // primary
            3 -> 16 // secondary
            4 -> 12 // tertiary
            5 -> 8 // unclassified
            6 -> 8 // residential street
            7 -> 6 // living street
            8 -> 5 // service
            9 -> 6 // pedestrian
            10 -> 3 // footway / path / cycleway
            11 -> 3 // steps / track
            12 -> 6 // railway
            else -> 6
        }
        if (classCode == 12) {
            return (6 + max(0, lanes - 1) * 4)
                .coerceAtMost(16)
        }
        val byLanes = if (lanes > 0) {
            (lanes * 7 + 1) / 2 // 3.5 m per lane
        } else {
            base
        }
        val w = byLanes.coerceIn(
            max(3, base / 2), base + 12
        )
        return if (link) max(4, w * 2 / 3) else w
    }

    /**
     * Building height in metres: surveyed height tag
     * first, then building:levels at 3 m per floor,
     * else a conservative per-type estimate (labelled
     * as an estimate in the pack header; never claimed
     * as surveyed). Clamped 3..120.
     */
    fun buildingHeightM(
        heightX10: Int, levels: Int, typeCode: Int
    ): Int {
        val h = when {
            heightX10 > 0 -> (heightX10 + 5) / 10
            levels > 0 -> levels * 3
            else -> when (typeCode) {
                1 -> 12 // apartments / residential
                2 -> 6 // house
                3 -> 12 // school
                4 -> 15 // hospital
                5 -> 15 // office / commercial / hotel
                6 -> 8 // industrial
                7 -> 12 // worship / landmark
                else -> 9
            }
        }
        return h.coerceIn(3, 120)
    }

    /** Whole-building pure-black block (v6.512.0). */
    fun buildingBlock(osmId: Long): Int {
        // Pure black whole-building block (user order
        // v6.512.0: cities pure black, roads pure
        // black -- same ASPHALT as the road deck).
        return Blocks.ASPHALT
    }

    private fun parsePts(
        field: String, offX: Int = 0, offZ: Int = 0
    ): IntArray? {
        val parts = field.split(';')
        if (parts.size < 2 || parts.size > MAX_POINTS) {
            return null
        }
        val out = IntArray(parts.size * 2)
        for ((i, p) in parts.withIndex()) {
            val comma = p.indexOf(',')
            if (comma <= 0) return null
            val x = p.substring(0, comma).toIntOrNull()
                ?: return null
            val z = p.substring(comma + 1).toIntOrNull()
                ?: return null
            if (x !in -200_000..200_000 ||
                z !in -200_000..200_000
            ) {
                return null
            }
            out[i * 2] = x + offX
            out[i * 2 + 1] = z + offZ
        }
        return out
    }

    /**
     * Parse the gzipped TSV city pack. Malformed lines
     * are skipped, never fatal; counts are capped so a
     * bad pack cannot OOM the parser.
     */
    fun parse(gz: InputStream): Data {
        val roads = ArrayList<Road>()
        val buildings = ArrayList<Building>()
        // v2 packs (v6.513.0) carry an origin header
        // and coordinates relative to it, so a pack
        // can sit anywhere on Earth; v1 Meizhou has
        // no header and is already spawn-relative.
        var originLon = Earth1to1.SPAWN_LON
        var originLat = Earth1to1.SPAWN_LAT
        var packName = ""
        var offX = 0
        var offZ = 0
        GZIPInputStream(gz).bufferedReader(
            Charsets.UTF_8
        ).useLines { lines ->
            for (line in lines) {
                if (line.startsWith("#TWEC2\t")) {
                    val f = line.split('\t')
                    val lo = f.getOrNull(1)
                        ?.toIntOrNull()
                    val la = f.getOrNull(2)
                        ?.toIntOrNull()
                    if (lo != null && la != null) {
                        originLon = lo / 100000.0
                        originLat = la / 100000.0
                        packName = f.getOrNull(3) ?: ""
                        offX = Earth1to1.localXOfLon(
                            originLon
                        ).toInt()
                        offZ = Earth1to1.localZOfLat(
                            originLat
                        ).toInt()
                    }
                    continue
                }
                if (line.isEmpty() || line[0] == '#') {
                    continue
                }
                val f = line.split('\t')
                when (f[0]) {
                    "R" -> {
                        if (roads.size >= MAX_ROADS ||
                            f.size < 5
                        ) {
                            continue
                        }
                        val code = f[1].toIntOrNull()
                            ?: continue
                        val lanes = f[2].toIntOrNull()
                            ?: continue
                        val pts = parsePts(f[4], offX, offZ) ?: continue
                        roads.add(
                            Road(code, lanes, f[3] == "1", pts)
                        )
                    }
                    "B" -> {
                        if (buildings.size >= MAX_BUILDINGS ||
                            f.size < 6
                        ) {
                            continue
                        }
                        val id = f[1].toLongOrNull()
                            ?: continue
                        val hx = f[2].toIntOrNull() ?: continue
                        val lv = f[3].toIntOrNull() ?: continue
                        val tc = f[4].toIntOrNull() ?: continue
                        val pts = parsePts(f[5], offX, offZ) ?: continue
                        if (pts.size < 6) continue
                        buildings.add(
                            Building(
                                id,
                                buildingHeightM(hx, lv, tc),
                                pts
                            )
                        )
                    }
                }
            }
        }
        return Data(
            roads, buildings, packName,
            originLon, originLat
        )
    }

    /** Point in building ring (ray cast, metres). */
    fun insideBuilding(b: Building, x: Int, z: Int): Boolean {
        if (x < b.minX || x > b.maxX ||
            z < b.minZ || z > b.maxZ
        ) {
            return false
        }
        var inside = false
        val p = b.pts
        var j = p.size - 2
        var i = 0
        while (i < p.size) {
            val xi = p[i]; val zi = p[i + 1]
            val xj = p[j]; val zj = p[j + 1]
            if ((zi > z) != (zj > z) &&
                x < (xj - xi).toDouble() * (z - zi) /
                    (zj - zi) + xi
            ) {
                inside = !inside
            }
            j = i
            i += 2
        }
        return inside
    }

    /** Distance from (x,z) to a road centreline. */
    fun roadDist(r: Road, x: Int, z: Int): Float {
        var best = Float.MAX_VALUE
        val p = r.pts
        var i = 0
        while (i + 3 < p.size) {
            val ax = p[i].toFloat(); val az = p[i + 1].toFloat()
            val dx = p[i + 2] - ax; val dz = p[i + 3] - az
            val len2 = dx * dx + dz * dz
            val t = if (len2 <= 0f) 0f else
                (((x - ax) * dx + (z - az) * dz) / len2)
                    .coerceIn(0f, 1f)
            val ex = x - (ax + dx * t)
            val ez = z - (az + dz * t)
            val d = sqrt(ex * ex + ez * ez)
            if (d < best) best = d
            i += 2
        }
        return best
    }
}
