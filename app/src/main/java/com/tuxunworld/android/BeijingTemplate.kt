package com.tuxunworld.android

import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Beijing ring-2 city template (v6.12.0). Real building
 * outlines, roads, water and green areas baked offline
 * from OpenStreetMap (c) OpenStreetMap contributors,
 * ODbL 1.0; see CREDITS.md. The bake pipeline follows
 * the semantic-layer idea of Arnis (Apache-2.0) and
 * VoxCity (MIT) and the Simple 3D Buildings tags of
 * OSM2World (MIT); this code is an original
 * implementation, no upstream code is included.
 *
 * City templates are superflat: one flat grass plain,
 * no height difference, no plants or creatures; the
 * buildings and roads stand on it. Default scale is
 * 1 block = 0.5 m (asset units are 0.5 m), adjustable
 * through the template scale slider. North is -z,
 * origin is the ring-2 centre. Outside the ring the
 * flat grass plain extends forever.
 */
object BeijingTemplate {
    /** Spawn: south side of Tiananmen Square. */
    const val SPAWN_X = 974
    const val SPAWN_Z = 998

    /** Ring-5 origin differs; same square, other offset. */
    const val SPAWN5_X = 2989
    const val SPAWN5_Z = -1221

    /**
     * Shanghai spawn (v6.22.0): the Bund promenade
     * grass strip west of the Huangpu, Lujiazui
     * skyline across the river. Same city engine,
     * Shanghai origin (121.485E, 31.225N).
     */
    const val SPAWN_SH_X = 250
    const val SPAWN_SH_Z = -3263

    /**
     * Shanghai inner-ring data pack (v6.22.0): the
     * whole city template is an on-demand download
     * (about 1.1 MB) so the APK stays near 20 MB;
     * only the preview image ships in-app.
     */
    const val SHANGHAI_PACK_FILE = "shanghai_inner"
    const val SHANGHAI_PACK_URL =
        "https://github.com/liyuzhou79-star/TuxunWorld/" +
            "releases/download/v6.22.0/" + SHANGHAI_PACK_FILE

    /**
     * On-demand footway pack (v6.21.0): ring-5 small
     * paths excluded from the APK for size, hosted as
     * a release asset, downloaded from the template
     * detail page into filesDir and merged on entry.
     */
    const val FOOTWAY_PACK_FILE = "beijing_ring5_footway"
    const val FOOTWAY_PACK_URL =
        "https://github.com/liyuzhou79-star/TuxunWorld/" +
            "releases/download/v6.21.0/" + FOOTWAY_PACK_FILE

    @Volatile var extraRoadsLoaded: Boolean = false
        private set

    /** Which Beijing asset is resident (3 ring2, 4 ring5). */
    @Volatile var loadedId: Int = 0
        private set

    /** Flat ground surface y (legacy coordinates). */
    const val GROUND = World.SEA + 2

    // Column kinds.
    const val GRASS = 0
    const val ROAD = 1
    const val WATER = 2
    const val GREEN = 3
    const val PLAZA = 4
    const val FIELD = 5
    const val SPORT = 6
    const val BUILDING = 7
    const val BRIDGE = 8

    class Col(
        val kind: Int,
        val style: Int = 0,
        val heightM: Int = 0,
        val roadClass: Int = 0,
        val roadDistU: Float = 0f,
        val roadHalfU: Float = 0f,
        val name: String = "",
        /** Normalised position in the footprint box. */
        val u: Float = 0.5f,
        val v: Float = 0.5f,
        /** Handmade landmark recipe id, 0 = none. */
        val landmark: Int = 0
    )

    private class Building(
        val style: Int, val heightM: Int, val name: Int,
        val verts: IntArray, val minX: Int, val minZ: Int,
        val maxX: Int, val maxZ: Int
    )

    private class Road(
        val x1: Int, val z1: Int, val x2: Int, val z2: Int,
        val halfU: Float, val cls: Int, val name: Int
    )

    private class Area(
        val kind: Int, val verts: IntArray,
        val minX: Int, val minZ: Int,
        val maxX: Int, val maxZ: Int
    )

    private class Poi(val x: Int, val z: Int, val name: Int)

    @Volatile private var names: Array<String> = emptyArray()
    @Volatile private var buildings: Array<Building> = emptyArray()
    @Volatile private var roads: Array<Road> = emptyArray()
    @Volatile private var areas: Array<Area> = emptyArray()
    @Volatile private var pois: Array<Poi> = emptyArray()
    /** CCTV boxes only, for the cantilever pass. */
    @Volatile private var cctv: Array<Building> = emptyArray()

    // Spatial index: 256-unit (128 m) cells.
    private const val CELL = 256
    @Volatile private var bIndex: Map<Long, IntArray> = emptyMap()
    @Volatile private var rIndex: Map<Long, IntArray> = emptyMap()
    @Volatile private var aIndex: Map<Long, IntArray> = emptyMap()

    val loaded: Boolean get() = buildings.isNotEmpty()
    val buildingCount: Int get() = buildings.size
    val roadCount: Int get() = roads.size
    val namedBuildings: Int
        get() = buildings.count { it.name > 0 }

    private fun cellKey(cx: Int, cz: Int): Long =
        (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)

    private fun index(
        boxes: List<IntArray>
    ): Map<Long, IntArray> {
        val map = HashMap<Long, MutableList<Int>>()
        for ((i, b) in boxes.withIndex()) {
            val cx0 = Math.floorDiv(b[0], CELL)
            val cz0 = Math.floorDiv(b[1], CELL)
            val cx1 = Math.floorDiv(b[2], CELL)
            val cz1 = Math.floorDiv(b[3], CELL)
            for (cx in cx0..cx1) for (cz in cz0..cz1) {
                map.getOrPut(cellKey(cx, cz)) { mutableListOf() }
                    .add(i)
            }
        }
        return map.mapValues { it.value.toIntArray() }
    }

    private class Reader(val buf: ByteArray) {
        var pos = 0
        fun u8(): Int = buf[pos++].toInt() and 0xFF
        fun u16(): Int {
            val v = (buf[pos].toInt() and 0xFF) or
                ((buf[pos + 1].toInt() and 0xFF) shl 8)
            pos += 2; return v
        }
        fun i16(): Int {
            val v = u16()
            return if (v >= 32768) v - 65536 else v
        }
        fun u32(): Int {
            var v = 0
            for (i in 0 until 4) {
                v = v or ((buf[pos++].toInt() and 0xFF) shl (8 * i))
            }
            return v
        }
        fun bytes(n: Int): ByteArray {
            val b = buf.copyOfRange(pos, pos + n)
            pos += n; return b
        }
    }

    /** Load the baked vector asset (gzipped). */
    fun load(gz: InputStream, id: Int = EarthTemplate.BEIJING) {
        if (loaded && loadedId == id) return
        synchronized(this) {
            if (loaded && loadedId == id) return
            loadedId = id
            extraRoadsLoaded = false
            val raw = GZIPInputStream(gz).readBytes()
            val r = Reader(raw)
            require(String(r.bytes(4)) == "TWBJ") { "beijing magic" }
            require(r.u8() == 1) { "beijing version" }
            val nameCount = r.u32()
            names = Array(nameCount) {
                String(r.bytes(r.u16()), Charsets.UTF_8)
            }
            val nb = r.u32()
            buildings = Array(nb) {
                val style = r.u8(); val h = r.u8()
                val nm = r.u16(); val nv = r.u16()
                val verts = IntArray(nv * 2)
                var minX = Int.MAX_VALUE; var minZ = Int.MAX_VALUE
                var maxX = Int.MIN_VALUE; var maxZ = Int.MIN_VALUE
                for (i in 0 until nv) {
                    val x = r.i16(); val z = r.i16()
                    verts[i * 2] = x; verts[i * 2 + 1] = z
                    if (x < minX) minX = x
                    if (z < minZ) minZ = z
                    if (x > maxX) maxX = x
                    if (z > maxZ) maxZ = z
                }
                Building(style, h, nm, verts, minX, minZ, maxX, maxZ)
            }
            val nr = r.u32()
            roads = Array(nr) {
                val x1 = r.i16(); val z1 = r.i16()
                val x2 = r.i16(); val z2 = r.i16()
                val w = r.u8(); val cls = r.u8(); val nm = r.u16()
                Road(x1, z1, x2, z2, w / 2f, cls, nm)
            }
            val na = r.u32()
            areas = Array(na) {
                val kind = r.u8(); val nv = r.u16()
                val verts = IntArray(nv * 2)
                var minX = Int.MAX_VALUE; var minZ = Int.MAX_VALUE
                var maxX = Int.MIN_VALUE; var maxZ = Int.MIN_VALUE
                for (i in 0 until nv) {
                    val x = r.i16(); val z = r.i16()
                    verts[i * 2] = x; verts[i * 2 + 1] = z
                    if (x < minX) minX = x
                    if (z < minZ) minZ = z
                    if (x > maxX) maxX = x
                    if (z > maxZ) maxZ = z
                }
                Area(kind, verts, minX, minZ, maxX, maxZ)
            }
            val np = r.u32()
            pois = Array(np) {
                Poi(r.i16(), r.i16(), r.u16())
            }
            cctv = buildings.filter {
                landmarkOf(names.getOrElse(it.name) { "" }) ==
                    LM_CCTV
            }.toTypedArray()
            bIndex = index(buildings.map {
                intArrayOf(it.minX, it.minZ, it.maxX, it.maxZ)
            })
            rIndex = index(roads.map {
                val m = it.halfU.toInt() + 2
                intArrayOf(
                    minOf(it.x1, it.x2) - m, minOf(it.z1, it.z2) - m,
                    maxOf(it.x1, it.x2) + m, maxOf(it.z1, it.z2) + m
                )
            })
            aIndex = index(areas.map {
                intArrayOf(it.minX, it.minZ, it.maxX, it.maxZ)
            })
        }
    }

    /**
     * Merge an on-demand road pack (same TWBJ format,
     * roads only) into the resident template and
     * rebuild the road index. Returns segments added;
     * a second call without reloading the main asset
     * adds nothing.
     */
    fun loadExtraRoads(gz: InputStream): Int {
        synchronized(this) {
            if (extraRoadsLoaded || !loaded) return 0
            val raw = GZIPInputStream(gz).readBytes()
            val r = Reader(raw)
            require(String(r.bytes(4)) == "TWBJ") {
                "footway magic"
            }
            require(r.u8() == 1) { "footway version" }
            val nameCount = r.u32()
            repeat(nameCount) { r.bytes(r.u16()) }
            val nb = r.u32()
            repeat(nb) {
                r.u8(); r.u8(); r.u16()
                val nv = r.u16()
                repeat(nv * 2) { r.i16() }
            }
            val nr = r.u32()
            val extra = Array(nr) {
                val x1 = r.i16(); val z1 = r.i16()
                val x2 = r.i16(); val z2 = r.i16()
                val w = r.u8(); val cls = r.u8(); r.u16()
                Road(x1, z1, x2, z2, w / 2f, cls, 0)
            }
            roads = roads + extra
            rIndex = index(roads.map {
                val m = it.halfU.toInt() + 2
                intArrayOf(
                    minOf(it.x1, it.x2) - m,
                    minOf(it.z1, it.z2) - m,
                    maxOf(it.x1, it.x2) + m,
                    maxOf(it.z1, it.z2) + m
                )
            })
            extraRoadsLoaded = true
            return nr
        }
    }

    /** Test hook: one synthetic named building + road. */
    internal fun injectForTest() {
        names = arrayOf("", "天安门", "长安街")
        buildings = arrayOf(
            Building(
                5, 34, 1,
                intArrayOf(-20, -20, 20, -20, 20, 20, -20, 20),
                -20, -20, 20, 20
            )
        )
        roads = arrayOf(Road(-200, 60, 200, 60, 26f, 2, 2))
        areas = emptyArray()
        pois = arrayOf(Poi(0, 0, 1))
        bIndex = index(listOf(intArrayOf(-20, -20, 20, 20)))
        rIndex = index(listOf(intArrayOf(-228, 32, 228, 88)))
        aIndex = emptyMap()
    }

    internal fun clearForTest() {
        names = emptyArray(); buildings = emptyArray()
        roads = emptyArray(); areas = emptyArray()
        pois = emptyArray(); cctv = emptyArray()
        extraRoadsLoaded = false
        bIndex = emptyMap(); rIndex = emptyMap()
        aIndex = emptyMap(); loadedId = 0
    }

    private fun inPoly(verts: IntArray, x: Float, z: Float): Boolean {
        var inside = false
        val n = verts.size / 2
        var j = n - 1
        for (i in 0 until n) {
            val xi = verts[i * 2].toFloat()
            val zi = verts[i * 2 + 1].toFloat()
            val xj = verts[j * 2].toFloat()
            val zj = verts[j * 2 + 1].toFloat()
            if ((zi > z) != (zj > z) &&
                x < (xj - xi) * (z - zi) / (zj - zi) + xi
            ) {
                inside = !inside
            }
            j = i
        }
        return inside
    }

    private fun segDist(
        px: Float, pz: Float, r: Road
    ): Float {
        val dx = (r.x2 - r.x1).toFloat()
        val dz = (r.z2 - r.z1).toFloat()
        val len2 = dx * dx + dz * dz
        val t = if (len2 <= 0f) 0f else
            (((px - r.x1) * dx + (pz - r.z1) * dz) / len2)
                .coerceIn(0f, 1f)
        val cx = r.x1 + t * dx
        val cz = r.z1 + t * dz
        return hypot(px - cx, pz - cz)
    }

    private fun candidates(
        index: Map<Long, IntArray>, ux: Float, uz: Float
    ): IntArray? = index[cellKey(
        Math.floorDiv(ux.toInt(), CELL),
        Math.floorDiv(uz.toInt(), CELL)
    )]

    /**
     * What stands at a world column. Asset units are
     * 0.5 m; at scale 1 one block is one unit, so
     * unit = block / scale. Buildings win over roads,
     * roads over areas, areas over the grass plain;
     * bridge decks and water lines are roads too.
     */
    fun columnAt(x: Int, z: Int, scale: Float = 1f): Col {
        if (!loaded) return Col(GRASS)
        val ux = x / scale
        val uz = z / scale
        var best: Building? = null
        candidates(bIndex, ux, uz)?.forEach { i ->
            val b = buildings[i]
            if (ux >= b.minX && ux <= b.maxX &&
                uz >= b.minZ && uz <= b.maxZ &&
                inPoly(b.verts, ux, uz) &&
                (best == null || b.heightM > best!!.heightM)
            ) {
                best = b
            }
        }
        if (best != null) {
            val b = best!!
            val nm = names.getOrElse(b.name) { "" }
            val w = (b.maxX - b.minX).coerceAtLeast(1)
            val d = (b.maxZ - b.minZ).coerceAtLeast(1)
            return Col(
                BUILDING, b.style, b.heightM,
                name = nm,
                u = ((ux - b.minX) / w).coerceIn(0f, 1f),
                v = ((uz - b.minZ) / d).coerceIn(0f, 1f),
                landmark = landmarkAt(
                    nm, b.style, b.heightM, ux, uz
                )
            )
        }
        var bestRoad: Road? = null
        var bestDist = Float.MAX_VALUE
        candidates(rIndex, ux, uz)?.forEach { i ->
            val r = roads[i]
            val d = segDist(ux, uz, r)
            if (d <= r.halfU && d - r.halfU < bestDist) {
                bestDist = d - r.halfU
                bestRoad = r
            }
        }
        if (bestRoad != null) {
            val r = bestRoad!!
            val d = segDist(ux, uz, r)
            val kind = when {
                r.cls == 200 -> WATER
                r.cls >= 128 -> BRIDGE
                else -> ROAD
            }
            return Col(
                kind, roadClass = r.cls and 127,
                roadDistU = d, roadHalfU = r.halfU,
                name = names.getOrElse(r.name) { "" }
            )
        }
        candidates(aIndex, ux, uz)?.forEach { i ->
            val a = areas[i]
            if (ux >= a.minX && ux <= a.maxX &&
                uz >= a.minZ && uz <= a.maxZ &&
                inPoly(a.verts, ux, uz)
            ) {
                return Col(
                    when (a.kind) {
                        1 -> WATER
                        2 -> GREEN
                        3 -> PLAZA
                        4 -> FIELD
                        else -> SPORT
                    }
                )
            }
        }
        return Col(GRASS)
    }

    /**
     * Area-layer kind under a column (v6.32.0),
     * ignoring buildings and roads: what a bridge
     * deck actually crosses. GRASS when no area.
     */
    fun areaKindAt(
        x: Int, z: Int, scale: Float = 1f
    ): Int {
        if (!loaded) return GRASS
        val ux = x / scale
        val uz = z / scale
        candidates(aIndex, ux, uz)?.forEach { i ->
            val a = areas[i]
            if (ux >= a.minX && ux <= a.maxX &&
                uz >= a.minZ && uz <= a.maxZ &&
                inPoly(a.verts, ux, uz)
            ) {
                return when (a.kind) {
                    1 -> WATER
                    2 -> GREEN
                    3 -> PLAZA
                    4 -> FIELD
                    else -> SPORT
                }
            }
        }
        return GRASS
    }

    /**
     * Nearest real name near a world column, for the
     * pin preview and HUD: named building under the
     * point first, then nearest named POI / building /
     * road within [radiusM] metres. Empty when nothing
     * named is near (the map itself stays label-free).
     */
    fun nameAt(
        x: Int, z: Int, scale: Float = 1f,
        radiusM: Float = 120f
    ): String {
        if (!loaded) return ""
        val col = columnAt(x, z, scale)
        if (col.name.isNotEmpty()) return col.name
        val ux = x / scale
        val uz = z / scale
        val radU = radiusM * 2f
        var bestName = ""
        var bestD = radU
        // POIs in the surrounding index cells.
        val cx = Math.floorDiv(ux.toInt(), CELL)
        val cz = Math.floorDiv(uz.toInt(), CELL)
        val span = (radU / CELL).toInt() + 1
        for (p in pois) {
            if (abs(p.x - ux) > radU || abs(p.z - uz) > radU) {
                continue
            }
            val d = hypot(p.x - ux, p.z - uz)
            if (d < bestD) {
                bestD = d
                bestName = names.getOrElse(p.name) { "" }
            }
        }
        for (gx in cx - span..cx + span) {
            for (gz in cz - span..cz + span) {
                bIndex[cellKey(gx, gz)]?.forEach { i ->
                    val b = buildings[i]
                    if (b.name == 0) return@forEach
                    val bx = (b.minX + b.maxX) / 2f
                    val bz = (b.minZ + b.maxZ) / 2f
                    val d = hypot(bx - ux, bz - uz)
                    if (d < bestD) {
                        bestD = d
                        bestName = names.getOrElse(b.name) { "" }
                    }
                }
                rIndex[cellKey(gx, gz)]?.forEach { i ->
                    val r = roads[i]
                    if (r.name == 0 || r.cls == 200) return@forEach
                    val d = segDist(ux, uz, r)
                    if (d < bestD) {
                        bestD = d
                        bestName = names.getOrElse(r.name) { "" }
                    }
                }
            }
        }
        return bestName
    }

    /**
     * True when a neighbour column is a different kind
     * (building outline / shoreline / plaza edge).
     */
    fun isEdge(
        x: Int, z: Int, scale: Float, kind: Int
    ): Boolean =
        columnAt(x + 1, z, scale).kind != kind ||
            columnAt(x - 1, z, scale).kind != kind ||
            columnAt(x, z + 1, scale).kind != kind ||
            columnAt(x, z - 1, scale).kind != kind

    /**
     * Four neighbour kinds in one pass (v6.20.0):
     * building columns used to run columnAt nine
     * times (self + isEdge 4 + touchesRoad 4); now
     * self + this one pass of four.
     */
    fun neighborKinds(
        x: Int, z: Int, scale: Float
    ): IntArray = intArrayOf(
        columnAt(x + 1, z, scale).kind,
        columnAt(x - 1, z, scale).kind,
        columnAt(x, z + 1, scale).kind,
        columnAt(x, z - 1, scale).kind
    )

    /** Edge test on a [neighborKinds] table. */
    fun edgeOf(kinds: IntArray, kind: Int): Boolean =
        kinds.any { it != kind }

    /** Road-touch test on a [neighborKinds] table. */
    fun touchesRoadOf(kinds: IntArray): Boolean =
        kinds.any { it == ROAD }

    /** True when any neighbour column is a road. */
    fun touchesRoad(x: Int, z: Int, scale: Float): Boolean =
        columnAt(x + 1, z, scale).kind == ROAD ||
            columnAt(x - 1, z, scale).kind == ROAD ||
            columnAt(x, z + 1, scale).kind == ROAD ||
            columnAt(x, z - 1, scale).kind == ROAD

    /**
     * Deterministic street-lamp spacing on major-road
     * sidewalks: one lamp every 40 blocks along a
     * hashed grid, never two in the same cell.
     */
    fun lampAt(x: Int, z: Int, roadClass: Int): Boolean {
        if (roadClass >= 5) return false
        val gx = Math.floorMod(x, 40)
        val gz = Math.floorMod(z, 40)
        return gx == 0 && gz == 20
    }

    /**
     * Crosswalk stripes (v6.17.0): on major roads near
     * a hashed intersection grid, alternating bands
     * across the carriageway.
     */
    fun zebraAt(
        x: Int, z: Int, roadClass: Int,
        distU: Float, halfU: Float
    ): Boolean {
        if (roadClass >= 5) return false
        if (distU > halfU - 4f) return false
        val nearGrid = Math.floorMod(x, 160) < 14 ||
            Math.floorMod(z, 160) < 14
        if (!nearGrid) return false
        return ((x + z) / 3) % 2 == 0
    }

    /**
     * Lane dashes (v6.33.0): white dashed lane line
     * at about half carriageway width on major
     * roads. Pure function of position + road shape.
     */
    fun laneDashAt(
        x: Int, z: Int, roadClass: Int,
        distU: Float, halfU: Float
    ): Boolean {
        if (roadClass >= 3 || halfU < 10f) return false
        val lane = halfU * 0.5f
        if (kotlin.math.abs(distU - lane) > 1.2f) {
            return false
        }
        return Math.floorMod(x + z, 12) < 6
    }

    /**
     * Rooftop clutter (v6.34.0): 0 none, 1 AC unit,
     * 2 water tank. Sparse deterministic hash so
     * flat roofs read as real city roofs from above.
     */
    fun rooftopAt(x: Int, z: Int): Int =
        when (Math.floorMod(x * 31 + z * 17, 89)) {
            0 -> 1
            1 -> 2
            else -> 0
        }

    /** Park path grid (v6.39.0), deterministic. */
    fun parkPathAt(x: Int, z: Int): Boolean =
        Math.floorMod(x, 32) < 2 ||
            Math.floorMod(z, 32) < 2

    /** Embankment lamp spacing (v6.39.0). */
    fun embankLampAt(x: Int, z: Int): Boolean =
        Math.floorMod(x * 31 + z * 17, 37) == 0

    /** Elevated deck lamp spacing (v6.45.0). */
    fun deckLampAt(x: Int, z: Int): Boolean =
        Math.floorMod(x * 31 + z * 17, 29) == 0

    /** Bridge pier spacing (v6.17.0), deterministic. */
    fun pierAt(x: Int, z: Int): Boolean =
        Math.floorMod(x, 48) == 0 &&
            Math.floorMod(z, 48) == 0

    // Nanpu Bridge twin pylons (v6.29.0), asset
    // units on the main-span line verified in the
    // shanghai_inner pack: span segment
    // (2298,3583)-(3778,4212), pylons near 22% / 78%.
    val NANPU_PYLONS = arrayOf(
        floatArrayOf(2624f, 3721f),
        floatArrayOf(3452f, 4074f)
    )

    /** True on a Nanpu pylon footprint column. */
    fun nanpuPylonAt(
        x: Int, z: Int, scale: Float
    ): Boolean {
        if (loadedId != EarthTemplate.SHANGHAI) {
            return false
        }
        val ux = x / scale
        val uz = z / scale
        return NANPU_PYLONS.any {
            hypot(ux - it[0], uz - it[1]) <= 10f
        }
    }

    // ---- Handmade landmark recipes (v6.18.0) ----
    // Named landmarks are not plain extrusions: the
    // Bird's Nest is a steel-lattice bowl, CCTV is two
    // leaning legs joined by a cantilever with a real
    // hole under it, and the Temple of Heaven hall is
    // a three-tier eaved circle. Recipes are pure
    // functions of the normalised footprint position,
    // so they are unit-tested without the asset.

    const val LM_NONE = 0
    const val LM_BIRDNEST = 1
    const val LM_CCTV = 2
    const val LM_QINIAN = 3
    // Shanghai Lujiazui four (v6.23.0).
    const val LM_PEARL = 4
    const val LM_SH_TOWER = 5
    const val LM_SWFC = 6
    const val LM_JINMAO = 7
    // Shanghai Bund row (v6.24.0).
    const val LM_BUND_CLOCK = 8
    const val LM_BUND_PEACE = 9
    const val LM_BUND_CLASSIC = 10
    // Yuyuan / Shanghai old-town eaves (v6.25.0).
    const val LM_EAVES = 11
    // Old Shanghai / Expo landmarks (v6.28.0).
    const val LM_DECO = 12
    const val LM_DASHIJIE = 13
    const val LM_CHINA_PAV = 14
    const val LM_MUSEUM = 15
    const val LM_THEATRE = 16
    // Beijing landmarks II (v6.30.0).
    const val LM_CITIC = 17
    const val LM_WATERCUBE = 18
    const val LM_EGG = 19
    const val LM_MONUMENT = 20
    const val LM_GATE = 21
    // Old-town shikumen roofs (v6.35.0).
    const val LM_SHIKUMEN = 22
    // Beijing hutong grey-tile roofs (v6.37.0).
    const val LM_HUTONG = 23
    // Railway station vault roofs (v6.38.0).
    const val LM_STATION = 24
    // Arena domes (v6.40.0).
    const val LM_ARENA = 25
    // Old Shanghai theatres (v6.41.0).
    const val LM_THEATRE_OLD = 26
    // Wukang / Broadway Mansions (v6.42.0).
    const val LM_WUKANG = 27
    const val LM_BROADWAY = 28
    // Beijing pagodas (v6.52.0).
    const val LM_PAGODA = 29
    // Shanghai church spires (v6.53.0).
    const val LM_CHURCH = 30
    const val OLDTOWN_RADIUS_U = 1100f

    // Yuyuan garden centre (Huxinting), asset units,
    // verified in the shanghai_inner pack.
    const val YUYUAN_CX = 461f
    const val YUYUAN_CZ = -812f
    const val YUYUAN_RADIUS_U = 300f

    /** Bund international-architecture row (v6.24.0). */
    val BUND_CLASSIC_NAMES = setOf(
        "中国银行大楼", "怡和洋行大楼",
        "东方汇理银行大楼", "轮船招商局大楼",
        "上海亚细亚大楼", "外滩五号", "外滩六号",
        "外滩18号", "仁记洋行大楼", "格林邮船大楼",
        "有利大楼", "友邦大厦"
    )

    /** Named palace halls with eaved roofs. */
    val PALACE_HALL_NAMES = setOf(
        "太和殿", "保和殿", "乾清宫", "坤宁宫",
        "慈宁宫", "午门", "神武门", "皇穹宇",
        "佛香阁", "万春亭"
    )

    /** Named Shanghai churches with spires. */
    val CHURCH_NAMES = setOf(
        "圣三一堂", "新乐路东正教堂",
        "董家渡圣方济各沙勿略堂", "基督教诸圣堂",
        "大田路天主堂"
    )

    /** Landmark recipe id for a real building name. */
    fun landmarkOf(name: String): Int = when {
        name.contains("国家体育场") ||
            name.contains("鸟巢") -> LM_BIRDNEST
        name.contains("中央电视台") -> LM_CCTV
        name.contains("祈年殿") -> LM_QINIAN
        // Full names only: a plain "上海中心" would
        // also catch 招商局上海中心 across the river.
        name.contains("东方明珠") -> LM_PEARL
        name.contains("上海中心大厦") -> LM_SH_TOWER
        name.contains("环球金融中心") -> LM_SWFC
        name.contains("金茂大厦") -> LM_JINMAO
        // Bund row, full names verified in the pack.
        // HSBC tower is in Lujiazui and the SPD bank
        // building is across town: neither is listed.
        name.contains("上海海关") -> LM_BUND_CLOCK
        name.contains("和平饭店") -> LM_BUND_PEACE
        name in BUND_CLASSIC_NAMES -> LM_BUND_CLASSIC
        // Exact names: Beijing has its own
        // international hotel, and the museum east
        // hall / shop must not wear the dome.
        name == "国际饭店" -> LM_DECO
        name == "大世界" -> LM_DASHIJIE
        name.contains("中华艺术宫") -> LM_CHINA_PAV
        name == "上海博物馆" -> LM_MUSEUM
        name.contains("上海大剧院") -> LM_THEATRE
        name == "中国尊" -> LM_CITIC
        name == "国家游泳中心" -> LM_WATERCUBE
        name == "国家大剧院" -> LM_EGG
        name == "人民英雄纪念碑" -> LM_MONUMENT
        name == "正阳门" || name == "正阳门箭楼" ||
            name == "德胜门箭楼" || name == "永定门" ||
            name == "北京城东南角楼" ||
            name == "左安门角楼" || name == "钟楼" ||
            name == "鼓楼" -> LM_GATE
        name == "上海站" || name == "北京南站" ||
            name == "北京北站" -> LM_STATION
        name == "国家体育馆" || name == "首都体育馆" ||
            name == "上海科技馆" -> LM_ARENA
        name == "上海音乐厅" || name == "兰心大戏院" ||
            name == "美琪大戏院" ||
            name == "大光明电影院" ||
            name == "国泰电影院" -> LM_THEATRE_OLD
        name == "武康大楼" -> LM_WUKANG
        name == "上海大厦" -> LM_BROADWAY
        name == "河滨大楼" -> LM_BUND_CLASSIC
        // Beijing classical stone facades (v6.43.0)
        // reuse the Bund shell.
        name == "北京展览馆" || name == "民族文化宫" ||
            name == "北京饭店" || name == "民族饭店" ||
            name == "昆仑饭店" -> LM_BUND_CLASSIC
        // Forbidden City halls (v6.51.0) wear the
        // flying-eaves recipe by exact name.
        name in PALACE_HALL_NAMES -> LM_EAVES
        name == "白塔" || name == "天宁寺塔" ||
            name == "博雅塔" -> LM_PAGODA
        name in CHURCH_NAMES -> LM_CHURCH
        else -> LM_NONE
    }

    /**
     * Landmark for a building column (v6.25.0): named
     * recipes first; in Shanghai, ancient-style
     * buildings (style 7: temples, halls, pavilions)
     * and the low halls of the Yuyuan garden quarter
     * get the flying-eaves recipe. Beijing style 7
     * (Forbidden City etc.) keeps its current look.
     */
    fun landmarkAt(
        name: String, style: Int, heightM: Int,
        ux: Float, uz: Float
    ): Int {
        val named = landmarkOf(name)
        if (named != LM_NONE) return named
        // Beijing hutong (v6.37.0): low grey-tile
        // courtyard houses in both ring assets.
        if (loadedId == EarthTemplate.BEIJING ||
            loadedId == EarthTemplate.BEIJING5
        ) {
            return if (heightM <= 7 && style <= 1) {
                LM_HUTONG
            } else {
                LM_NONE
            }
        }
        if (loadedId != EarthTemplate.SHANGHAI) {
            return LM_NONE
        }
        if (style == 7) return LM_EAVES
        val distYuyuan =
            hypot(ux - YUYUAN_CX, uz - YUYUAN_CZ)
        if (heightM <= 16 &&
            distYuyuan <= YUYUAN_RADIUS_U
        ) {
            return LM_EAVES
        }
        // Old-town ring (v6.35.0): low shikumen
        // lane houses get sloped tile roofs.
        if (heightM <= 9 && style <= 2 &&
            distYuyuan <= OLDTOWN_RADIUS_U
        ) {
            return LM_SHIKUMEN
        }
        return LM_NONE
    }

    /** Radial distance in footprint space, 0 centre. */
    fun radial(u: Float, v: Float): Float =
        hypot((u - 0.5f) * 2f, (v - 0.5f) * 2f)

    /**
     * One column of a landmark: [heightFrac] of the
     * baked height to build up to, [baseFrac] below
     * which the column stays air (cantilever hole),
     * [shell] 1 lattice, 2 diagonal glass, 3 eaves,
     * 4 pearl sphere, 5 twisting tower, 6 bottle
     * opener, 7 stepped pagoda tower, 8 Bund stone
     * classical, 9 Peace Hotel green pyramid roof.
     * [gapBaseFrac]
     * ..[gapTopFrac] is an air slot inside the column
     * (the SWFC trapezoid hole, v6.23.0); -1 = none.
     * Shanghai tops are scaled to compressed real
     * relative heights (632/492/468/421 m) because
     * the baked height caps all four at 255 m.
     */
    class Recipe(
        val heightFrac: Float,
        val baseFrac: Float,
        val shell: Int,
        val gapBaseFrac: Float = -1f,
        val gapTopFrac: Float = -1f
    )

    fun landmarkRecipe(
        landmark: Int, u: Float, v: Float
    ): Recipe? {
        val r = radial(u, v)
        return when (landmark) {
            LM_BIRDNEST -> {
                // Bowl: low field in the middle, stands
                // rising outward, full-height lattice
                // shell; long-axis ends a touch higher
                // for the saddle silhouette.
                val t = minOf(r, 1f)
                val saddle = 0.06f * abs(u - 0.5f) * 2f
                val h = (0.18f + 0.82f * t * t + saddle)
                    .coerceAtMost(1f)
                Recipe(h, 0f, if (r > 0.70f) 1 else 0)
            }
            LM_CCTV -> {
                // Two legs land, the middle only carries
                // the top cantilever; air underneath.
                if (u < 0.30f || u > 0.70f) {
                    Recipe(1f, 0f, 2)
                } else {
                    Recipe(1f, 0.72f, 2)
                }
            }
            LM_QINIAN -> {
                // Three eaved tiers stepping down
                // outward over the round footprint.
                val h = when {
                    r <= 0.38f -> 1f
                    r <= 0.64f -> 0.72f
                    r <= 0.88f -> 0.45f
                    else -> 0.28f
                }
                Recipe(h, 0f, 3)
            }
            LM_PEARL -> pearlRecipe(u, v, r)
            LM_SH_TOWER -> {
                // Tapering twist tower: full height at
                // the core, sides stepping down outward
                // so the silhouette narrows to the crown.
                val t = minOf(r, 1.15f)
                val h = (1f - 0.34f * t * t)
                    .coerceAtLeast(0.58f)
                Recipe(h, 0f, 5)
            }
            LM_SWFC -> {
                // Bottle opener: gentle taper plus a
                // trapezoid hole near the top. The hole
                // floor rises away from the centre band,
                // so the opening widens upward; tower
                // below and bridge above stay in-column.
                val edge = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                val h = 0.86f - 0.07f * edge
                val du = abs(u - 0.5f) * 2f
                if (du < 0.36f) {
                    val gapBase = 0.64f + 0.10f *
                        (du / 0.36f)
                    Recipe(h, 0f, 6, gapBase, 0.82f)
                } else {
                    Recipe(h, 0f, 6)
                }
            }
            LM_JINMAO -> {
                // Pagoda setbacks: five radial tiers
                // stepping down from the spire.
                val h = when {
                    r <= 0.12f -> 0.74f
                    r <= 0.30f -> 0.70f
                    r <= 0.47f -> 0.62f
                    r <= 0.64f -> 0.53f
                    r <= 0.82f -> 0.44f
                    else -> 0.35f
                }
                Recipe(h, 0f, 7)
            }
            LM_BUND_CLOCK -> {
                // Customs House: full-height clock
                // tower in the middle, shoulder ring,
                // low wings either side.
                val e = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                val h = when {
                    e <= 0.30f -> 1f
                    e <= 0.48f -> 0.58f
                    else -> 0.40f
                }
                Recipe(h, 0f, 8)
            }
            LM_BUND_PEACE -> {
                // Green copper pyramid roof: columns
                // slope up from the eaves to the apex.
                val e = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                Recipe(1f - 0.22f * e * e, 0f, 9)
            }
            LM_BUND_CLASSIC -> {
                // Stone classical block: slight cornice
                // setback at the footprint edge.
                val e = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                Recipe(1f - 0.06f * e, 0f, 8)
            }
            LM_EAVES -> {
                // Flying eaves: ridge high in the
                // middle, roof sloping down to the
                // eave line, corners kicked back up.
                val du = abs(u - 0.5f) * 2f
                val dv = abs(v - 0.5f) * 2f
                val e = maxOf(du, dv)
                val corner = if (du > 0.72f &&
                    dv > 0.72f
                ) {
                    0.10f
                } else {
                    0f
                }
                Recipe(
                    (1f - 0.34f * e * e + corner)
                        .coerceAtMost(1f),
                    0f, 3
                )
            }
            LM_DECO -> {
                // Park Hotel art-deco setbacks.
                val e = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                val h = when {
                    e <= 0.18f -> 1f
                    e <= 0.38f -> 0.88f
                    e <= 0.62f -> 0.76f
                    else -> 0.64f
                }
                Recipe(h, 0f, 10)
            }
            LM_DASHIJIE -> {
                // Great World centre tower over a
                // two-step podium.
                val h = when {
                    r <= 0.22f -> 1f
                    r <= 0.45f -> 0.55f
                    else -> 0.38f
                }
                Recipe(h, 0f, 11)
            }
            LM_CHINA_PAV -> {
                // China Pavilion inverted pyramid:
                // columns rise toward the rim crown.
                val e = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                Recipe(0.52f + 0.48f * e, 0f, 12)
            }
            LM_MUSEUM -> {
                // Shanghai Museum round dome.
                val s = sqrt(
                    maxOf(0f, 1f - minOf(r, 1f) *
                        minOf(r, 1f))
                )
                Recipe(0.62f + 0.38f * s, 0f, 13)
            }
            LM_THEATRE -> {
                // Grand Theatre curved roof rising
                // to one side.
                Recipe(0.55f + 0.45f * u, 0f, 14)
            }
            LM_CITIC -> {
                // CITIC Tower crown rim: columns
                // rise slightly toward the edge.
                val e = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                Recipe(0.90f + 0.10f * e, 0f, 15)
            }
            LM_WATERCUBE -> Recipe(1f, 0f, 16)
            LM_EGG -> {
                // National Centre dome ellipsoid.
                val s = sqrt(
                    maxOf(0f, 1f - minOf(r, 1f) *
                        minOf(r, 1f))
                )
                Recipe(0.35f + 0.65f * s, 0f, 17)
            }
            LM_MONUMENT -> {
                val e = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                Recipe(1f - 0.25f * e, 0f, 18)
            }
            LM_GATE -> {
                // Zhengyangmen gate tower tiers.
                val e = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                val h = when {
                    e <= 0.34f -> 1f
                    e <= 0.66f -> 0.72f
                    else -> 0.48f
                }
                Recipe(h, 0f, 3)
            }
            LM_SHIKUMEN -> {
                // Sloped tile roof, ridge to eave.
                val e = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                Recipe(1f - 0.34f * e * e, 0f, 19)
            }
            LM_HUTONG -> {
                val e = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                Recipe(1f - 0.34f * e * e, 0f, 20)
            }
            LM_STATION -> {
                // Barrel-vault station roof across v.
                val t = (v - 0.5f) * 2f
                val s = sqrt(maxOf(0f, 1f - t * t))
                Recipe(0.60f + 0.40f * s, 0f, 21)
            }
            LM_ARENA -> {
                val s = sqrt(
                    maxOf(0f, 1f - minOf(r, 1f) *
                        minOf(r, 1f))
                )
                Recipe(0.55f + 0.45f * s, 0f, 22)
            }
            LM_THEATRE_OLD -> Recipe(
                0.72f + 0.28f * u, 0f, 23
            )
            LM_WUKANG -> Recipe(
                0.62f + 0.38f * u, 0f, 24
            )
            LM_BROADWAY -> {
                val e = maxOf(
                    abs(u - 0.5f), abs(v - 0.5f)
                ) * 2f
                val h = when {
                    e <= 0.30f -> 1f
                    e <= 0.58f -> 0.84f
                    else -> 0.68f
                }
                Recipe(h, 0f, 8)
            }
            LM_PAGODA -> Recipe(
                1f - 0.28f * minOf(r, 1f), 0f, 25
            )
            LM_CHURCH -> {
                val h = when {
                    r <= 0.20f -> 1f
                    r <= 0.42f -> 0.62f
                    else -> 0.45f
                }
                Recipe(h, 0f, 26)
            }
            else -> null
        }
    }

    /**
     * Oriental Pearl (v6.23.0): antenna core, two
     * sphere bands whose column top/base follow the
     * sphere surface (thick at centre, lens-thin at
     * the rim), air between and below the spheres
     * around the core, three inclined legs picked by
     * 120-degree angular sectors, low podium skirt.
     */
    private fun pearlRecipe(
        u: Float, v: Float, r: Float
    ): Recipe {
        if (r <= 0.07f) return Recipe(0.82f, 0f, 4)
        if (r <= 0.16f) return Recipe(0.61f, 0f, 4)
        if (r <= 0.54f) {
            // Both spheres in one column: lower band,
            // air gap, upper band (upper only inside
            // its smaller radius).
            val sL = sqrt(
                maxOf(0f, 1f - (r / 0.54f) * (r / 0.54f))
            )
            if (r > 0.46f) {
                return Recipe(
                    0.235f + 0.085f * sL,
                    0.235f - 0.085f * sL, 4
                )
            }
            val sU = sqrt(
                maxOf(0f, 1f - (r / 0.46f) * (r / 0.46f))
            )
            return Recipe(
                0.525f + 0.085f * sU,
                0.235f - 0.085f * sL, 4,
                0.235f + 0.085f * sL,
                0.525f - 0.085f * sU
            )
        }
        // Three legs: angular sectors every 120
        // degrees, column segment sloping from the
        // ground at the rim up to the lower sphere.
        val ang = atan2(v - 0.5f, u - 0.5f)
        if (r <= 0.88f && cos(3f * ang) > 0.82f) {
            val t = (0.88f - r) / 0.88f * 0.20f
            return Recipe(
                t + 0.045f, maxOf(0f, t - 0.01f), 4
            )
        }
        return Recipe(0.04f, 0f, 4)
    }

    /**
     * CCTV cantilever outside the baked footprint:
     * inside the landmark box's middle band but not
     * on a building column, the top segment still
     * hangs over. Returns its height in metres, or
     * 0 when this column is not under the cantilever.
     */
    fun cantileverHeightM(
        x: Int, z: Int, scale: Float = 1f
    ): Int {
        if (!loaded) return 0
        val ux = x / scale
        val uz = z / scale
        for (b in cctv) {
            if (ux < b.minX || ux > b.maxX ||
                uz < b.minZ || uz > b.maxZ
            ) {
                continue
            }
            val w = (b.maxX - b.minX).coerceAtLeast(1)
            val d = (b.maxZ - b.minZ).coerceAtLeast(1)
            val u = (ux - b.minX) / w
            val v = (uz - b.minZ) / d
            if (u in 0.30f..0.70f && v in 0.12f..0.88f) {
                return b.heightM
            }
        }
        return 0
    }

    /** Surface word for the HUD when no real name is near. */
    fun surfaceName(kind: Int): String = when (kind) {
        ROAD, BRIDGE -> "道路"
        WATER -> "水面"
        GREEN -> "绿地"
        PLAZA -> "广场"
        FIELD -> "田地"
        SPORT -> "运动场"
        BUILDING -> "建筑"
        else -> "草地"
    }

    /**
     * High-detail city map colour: real roads, building
     * footprints shaded by height, water and green --
     * the city itself, no legend, no labels.
     */
    fun mapColor(col: Col): Int = when (col.kind) {
        BUILDING -> buildingMapColor(
            col.heightM, col.style, col.landmark
        )
        ROAD, BRIDGE ->
            if (col.roadClass < 3) 0xFFFAF0C8.toInt()
            else 0xFFF5F5F0.toInt()
        WATER -> 0xFF6EAADE.toInt()
        GREEN -> 0xFF8CBE78.toInt()
        PLAZA -> 0xFFC8C8C3.toInt()
        FIELD -> 0xFFDCCDA0.toInt()
        SPORT -> 0xFFA8CDA0.toInt()
        else -> 0xFFA8C68C.toInt()
    }

    /**
     * Building map colour by height (v6.27.0): a log
     * scale so supertalls stay distinguishable (the
     * old linear shade saturated above 62 m). Low
     * warm paper, mid terracotta, high slate blue;
     * ancient style 7 runs an ochre ramp; handmade
     * landmarks blend toward gold so they pop on the
     * label-free map.
     */
    // 256 heights x ancient/plain x landmark/plain
    // (v6.50.0): map rendering calls this per pixel,
    // so cache the 1024 possible results.
    private val mapColorCache = IntArray(256 * 4) { -1 }

    fun buildingMapColor(
        heightM: Int, style: Int, landmark: Int
    ): Int {
        val h = heightM.coerceIn(0, 255)
        val slot = h * 4 +
            (if (style == 7) 2 else 0) +
            (if (landmark != LM_NONE) 1 else 0)
        val cached = mapColorCache[slot]
        if (cached != -1) return cached
        val computed = buildingMapColorDirect(
            h, style, landmark
        )
        mapColorCache[slot] = computed
        return computed
    }

    /** Uncached ramp computation (v6.27.0). */
    fun buildingMapColorDirect(
        heightM: Int, style: Int, landmark: Int
    ): Int {
        val t = (ln(1f + heightM.coerceIn(0, 255)) /
            ln(256f)).coerceIn(0f, 1f)
        fun lerp(a: Int, b: Int, f: Float): Int =
            (a + (b - a) * f).toInt()
        fun ramp(
            stops: Array<IntArray>, f: Float
        ): IntArray {
            // stops: [t*100, r, g, b] rows, ascending.
            for (i in 1 until stops.size) {
                if (f * 100 <= stops[i][0]) {
                    val a = stops[i - 1]
                    val b = stops[i]
                    val g = (f * 100 - a[0]) /
                        (b[0] - a[0]).toFloat()
                    return intArrayOf(
                        lerp(a[1], b[1], g),
                        lerp(a[2], b[2], g),
                        lerp(a[3], b[3], g)
                    )
                }
            }
            val last = stops[stops.size - 1]
            return intArrayOf(last[1], last[2], last[3])
        }
        var rgb = if (style == 7) {
            ramp(
                arrayOf(
                    intArrayOf(0, 205, 164, 96),
                    intArrayOf(55, 178, 128, 70),
                    intArrayOf(100, 142, 96, 48)
                ), t
            )
        } else {
            ramp(
                arrayOf(
                    intArrayOf(0, 240, 230, 208),
                    intArrayOf(38, 218, 182, 142),
                    intArrayOf(62, 172, 132, 108),
                    intArrayOf(82, 104, 118, 146),
                    intArrayOf(100, 52, 64, 98)
                ), t
            )
        }
        if (landmark != LM_NONE) {
            rgb = intArrayOf(
                lerp(rgb[0], 214, 0.35f),
                lerp(rgb[1], 166, 0.35f),
                lerp(rgb[2], 64, 0.35f)
            )
        }
        return (0xFF shl 24) or (rgb[0] shl 16) or
            (rgb[1] shl 8) or rgb[2]
    }
}
