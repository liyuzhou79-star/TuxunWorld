package com.tuxunworld.android

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.atan2
import kotlin.math.PI

/**
 * Generated pure-black city/road fabric for the whole
 * Earth (v6.512.0). Anchored on real named places
 * (GeoNames pack, shipped in-APK since this version):
 * every named place grows a deterministic black city
 * -- whole buildings solid black, streets left as
 * gaps in a 90 m grid, main avenues through the
 * centre -- and black road corridors link each place
 * to its nearest neighbours (bridge deck over water).
 *
 * Honest bound: positions and populations are real;
 * the street pattern is generated, NOT surveyed.
 * Real street data exists only for the Meizhou OSM
 * pack, which still wins inside its coverage (World
 * checks the pack bbox before stamping this fabric).
 *
 * Performance: places live in a 1-degree grid index;
 * a chunk query only touches cells around the chunk
 * (city radius cap 12 km + corridor reach), never
 * scans all 34k places per column. Links are built
 * once lazily on the chunk-gen thread.
 */
object EarthUrban {
    const val NONE = 0
    const val ROAD = 1
    const val BUILDING = 2

    /** Street grid pitch / street width, metres. */
    const val GRID_M = 90
    const val STREET_M = 14

    /** City radius by population (1 block = 1 m). */
    fun cityRadiusM(pop: Int): Int =
        (250.0 + sqrt(pop.coerceAtLeast(0).toDouble()) *
            3.2).toInt().coerceIn(250, 12000)

    /** Tallest building near the centre, by population. */
    fun maxHeightM(pop: Int): Int = when {
        pop >= 5_000_000 -> 90
        pop >= 1_000_000 -> 60
        pop >= 100_000 -> 36
        pop >= 10_000 -> 18
        else -> 9
    }

    /** Corridor road width by the smaller endpoint. */
    fun corridorWidthM(popA: Int, popB: Int): Int =
        when (minOf(popA, popB)) {
            in 1_000_000..Int.MAX_VALUE -> 24
            in 100_000 until 1_000_000 -> 16
            in 10_000 until 100_000 -> 10
            else -> 6
        }

    // ---- Spatial index over the place list ----
    private class Index(val places: List<Earth1to1.Place>) {
        // 0.25-degree cells (v6.513.0, 172k places):
        // key -> place indices.
        val cells = HashMap<Long, IntArray>()
        // Per place: local-metre centre (spawn origin).
        val cx = IntArray(places.size)
        val cz = IntArray(places.size)
        // Corridor links: place index -> neighbour ids.
        val links = Array(places.size) { IntArray(0) }

        init {
            val tmp = HashMap<Long, ArrayList<Int>>()
            for ((i, p) in places.withIndex()) {
                cx[i] = Earth1to1.localXOfLon(p.lon).toInt()
                cz[i] = Earth1to1.localZOfLat(p.lat).toInt()
                tmp.getOrPut(cellKey(p.lon, p.lat)) {
                    ArrayList()
                }.add(i)
            }
            for ((k, v) in tmp) cells[k] = v.toIntArray()
            buildLinks()
        }

        private fun buildLinks() {
            for (i in places.indices) {
                val p = places[i]
                var nearId = -1
                var nearD = Double.MAX_VALUE
                var bigId = -1
                var bigD = Double.MAX_VALUE
                for (j in candidates(p.lon, p.lat, 1)) {
                    if (j == i) continue
                    val q = places[j]
                    val d = hypot(
                        (cx[j] - cx[i]).toDouble(),
                        (cz[j] - cz[i]).toDouble()
                    )
                    if (d < 3000.0 || d > 90000.0) continue
                    if (d < nearD) {
                        nearD = d; nearId = j
                    }
                    if (q.pop >= p.pop && d < bigD) {
                        bigD = d; bigId = j
                    }
                }
                val out = ArrayList<Int>(2)
                if (nearId >= 0) out.add(nearId)
                if (bigId >= 0 && bigId != nearId) {
                    out.add(bigId)
                }
                links[i] = out.toIntArray()
            }
        }

        /** Place ids in cells within [ring] degrees. */
        fun candidates(
            lon: Double, lat: Double, ring: Int
        ): List<Int> {
            val out = ArrayList<Int>()
            val cLon = floor(lon * 4).toInt()
            val cLat = floor(lat * 4).toInt()
            val r = ring * 4
            for (dx in -r..r) {
                for (dy in -r..r) {
                    val key = cellKeyRaw(
                        wrapCellLon(cLon + dx), cLat + dy
                    )
                    cells[key]?.let { out.addAll(it.asList()) }
                }
            }
            return out
        }
    }

    private fun wrapCellLon(c: Int): Int {
        var r = (c + 720) % 1440
        if (r < 0) r += 1440
        return r - 720
    }

    private fun cellKeyRaw(clon: Int, clat: Int): Long =
        ((clon + 720).toLong() shl 32) or
            (clat + 360).toLong()

    private fun cellKey(lon: Double, lat: Double): Long =
        cellKeyRaw(
            wrapCellLon(floor(lon * 4).toInt()),
            floor(lat * 4).toInt()
        )

    @Volatile
    private var cached: Index? = null

    private fun index(): Index {
        val places = Earth1to1.places
        cached?.let {
            if (it.places === places) return it
        }
        synchronized(this) {
            cached?.let {
                if (it.places === places) return it
            }
            val idx = Index(places)
            cached = idx
            return idx
        }
    }

    /** Test hook: drop the cached index. */
    internal fun clearForTest() {
        cached = null
    }

    /** Build the index off the UI thread (entry hook). */
    fun warmUp() {
        index()
    }

    /**
     * Places whose city disc or corridor may touch the
     * local-metre box, via the grid index only.
     */
    fun placesNearBox(
        x0: Int, z0: Int, x1: Int, z1: Int
    ): List<Earth1to1.Place> {
        val idx = index()
        val cLon = Earth1to1.lonAtLocal((x0 + x1) / 2)
        val cLat = Earth1to1.latAtLocal((z0 + z1) / 2)
        val spanDeg = maxOf(
            (x1 - x0) / Earth1to1.M_PER_DEG_LON,
            (z1 - z0) / Earth1to1.M_PER_DEG_LAT
        )
        val ring = (spanDeg / 2).toInt() + 1
        val out = ArrayList<Earth1to1.Place>()
        for (i in idx.candidates(cLon, cLat, ring)) {
            val p = idx.places[i]
            val r = cityRadiusM(p.pop) + 64
            if (idx.cx[i] + r >= x0 && idx.cx[i] - r <= x1 &&
                idx.cz[i] + r >= z0 && idx.cz[i] - r <= z1
            ) {
                out.add(p)
            }
        }
        return out
    }

    /** Corridor segments (x0,z0,x1,z1,widthM) near a box. */
    fun corridorsNearBox(
        x0: Int, z0: Int, x1: Int, z1: Int
    ): List<IntArray> {
        val idx = index()
        val cLon = Earth1to1.lonAtLocal((x0 + x1) / 2)
        val cLat = Earth1to1.latAtLocal((z0 + z1) / 2)
        val spanDeg = maxOf(
            (x1 - x0) / Earth1to1.M_PER_DEG_LON,
            (z1 - z0) / Earth1to1.M_PER_DEG_LAT
        )
        val ring = (spanDeg / 2).toInt() + 2
        val seen = HashSet<Long>()
        val out = ArrayList<IntArray>()
        for (i in idx.candidates(cLon, cLat, ring)) {
            for (j in idx.links[i]) {
                val key = if (i < j) {
                    i.toLong() shl 32 or j.toLong()
                } else {
                    j.toLong() shl 32 or i.toLong()
                }
                if (!seen.add(key)) continue
                val ax = idx.cx[i]; val az = idx.cz[i]
                val bx = idx.cx[j]; val bz = idx.cz[j]
                if (maxOf(ax, bx) < x0 - 64 ||
                    minOf(ax, bx) > x1 + 64 ||
                    maxOf(az, bz) < z0 - 64 ||
                    minOf(az, bz) > z1 + 64
                ) continue
                out.add(
                    intArrayOf(
                        ax, az, bx, bz,
                        corridorWidthM(
                            idx.places[i].pop,
                            idx.places[j].pop
                        )
                    )
                )
            }
        }
        return out
    }

    private fun hash2(a: Int, b: Int, seed: Int): Int {
        var h = a * 374761393 + b * 668265263 + seed * 974634
        h = (h xor (h shr 13)) * 1274126177
        return h xor (h shr 16)
    }

    /**
     * Fallback street directions for a city seed
     * (v6.513.0): main axis at a seed angle plus
     * spokes with jitter -- deliberately NOT an
     * orthogonal grid (user: centres were all
     * net-shaped). Radians, 0 = east.
     */
    fun spokeAngles(seed: Int): DoubleArray {
        val base = (hash2(seed, 7919, 13) and 0xFFFF) /
            65535.0 * PI
        val n = 7 + ((hash2(seed, 104729, 7) ushr 8)
            and 3)
        return DoubleArray(n) { k ->
            val jitter = ((hash2(seed, k * 31 + 5, 3)
                and 0xFF) / 255.0 - 0.5) * 0.35
            base + k * 2.0 * PI / n + jitter
        }
    }

    fun mainAxisAngle(seed: Int): Double =
        (hash2(seed, 7919, 13) and 0xFFFF) /
            65535.0 * PI

    /**
     * Urban stamps for a whole chunk box, candidates
     * resolved once (not per column): [outKind] and
     * [outHeight] are size*size, row-major z*x.
     * Deterministic: same box, same stamps, always.
     * Buildings only on land; corridors cross water
     * as bridges (caller lifts the deck).
     */
    fun stampChunk(
        baseX: Int, baseZ: Int, size: Int,
        elevAt: (Int, Int) -> Float,
        outKind: IntArray, outHeight: IntArray
    ) {
        val idx = index()
        val cLon = Earth1to1.lonAtLocal(baseX + size / 2)
        val cLat = Earth1to1.latAtLocal(baseZ + size / 2)
        // Places whose disc touches the box, plus
        // corridor segments crossing it. The 1-degree
        // ring covers the 12 km radius cap and any
        // corridor endpoint that can reach the box
        // (links cap at 90 km, endpoints of a crossing
        // segment can sit one cell away).
        val cityIds = ArrayList<Int>()
        val corridors = ArrayList<IntArray>()
        val seenSeg = HashSet<Long>()
        for (i in idx.candidates(cLon, cLat, 1)) {
            val p = idx.places[i]
            val r = cityRadiusM(p.pop)
            if (idx.cx[i] + r >= baseX &&
                idx.cx[i] - r < baseX + size &&
                idx.cz[i] + r >= baseZ &&
                idx.cz[i] - r < baseZ + size
            ) {
                cityIds.add(i)
            }
            for (j in idx.links[i]) {
                val key = if (i < j) {
                    i.toLong() shl 32 or j.toLong()
                } else {
                    j.toLong() shl 32 or i.toLong()
                }
                if (!seenSeg.add(key)) continue
                val ax = idx.cx[i]; val az = idx.cz[i]
                val bx = idx.cx[j]; val bz = idx.cz[j]
                if (maxOf(ax, bx) < baseX - 32 ||
                    minOf(ax, bx) >= baseX + size + 32 ||
                    maxOf(az, bz) < baseZ - 32 ||
                    minOf(az, bz) >= baseZ + size + 32
                ) continue
                corridors.add(
                    intArrayOf(
                        ax, az, bx, bz,
                        corridorWidthM(
                            p.pop, idx.places[j].pop
                        )
                    )
                )
            }
        }
        if (cityIds.isEmpty() && corridors.isEmpty()) {
            outKind.fill(NONE)
            return
        }
        val spokesByCity = HashMap<Int, DoubleArray>()
        val axisByCity = HashMap<Int, Double>()
        for (i in cityIds) {
            spokesByCity[i] = spokeAngles(i)
            axisByCity[i] = mainAxisAngle(i)
        }
        for (lz in 0 until size) {
            for (lx in 0 until size) {
                val x = baseX + lx
                val z = baseZ + lz
                val ci = lz * size + lx
                var road = false
                var bestBuilding = 0
                for (seg in corridors) {
                    if (segDist(
                            x, z, seg[0], seg[1],
                            seg[2], seg[3]
                        ) <= seg[4] / 2.0
                    ) {
                        road = true
                        break
                    }
                }
                if (!road) {
                    val elevM = elevAt(x, z)
                    for (i in cityIds) {
                        val p = idx.places[i]
                        val dx = x - idx.cx[i]
                        val dz = z - idx.cz[i]
                        val r = cityRadiusM(p.pop)
                        val d2 = dx.toLong() * dx +
                            dz.toLong() * dz
                        if (d2 > r.toLong() * r) continue
                        // Irregular fallback fabric
                        // (v6.513.0): seed-angled main
                        // axis, radial spokes, ring
                        // roads, diagonal avenues and
                        // varied blocks in the rotated
                        // frame. No orthogonal net.
                        val dist = sqrt(d2.toDouble())
                        val ang = atan2(
                            dz.toDouble(), dx.toDouble()
                        )
                        var onSpoke = false
                        if (dist > 30.0) {
                            for (sa in spokesByCity[i]!!) {
                                var da = ang - sa
                                while (da > PI) da -= 2 * PI
                                while (da < -PI) da += 2 * PI
                                if (abs(da) * dist <= 7.0) {
                                    onSpoke = true
                                    break
                                }
                            }
                        }
                        val ringFrac = dist / r
                        val onRing = listOf(
                            0.22, 0.45, 0.68, 0.88
                        ).any {
                            abs(ringFrac - it) * r <= 7.0
                        }
                        if (onSpoke || onRing ||
                            dist <= 26.0
                        ) {
                            road = true
                            break
                        }
                        val axis = axisByCity[i]!!
                        val ca = cos(axis); val sa2 = sin(axis)
                        val u = dx * ca + dz * sa2
                        val v = -dx * sa2 + dz * ca
                        // Varied block pitch per band.
                        val bandU = Math.floorDiv(
                            u.toInt(), 140
                        )
                        val bandV = Math.floorDiv(
                            v.toInt(), 140
                        )
                        val pitchU = 70 + (hash2(
                            bandU, i, 41
                        ) and 0x3F)
                        val pitchV = 70 + (hash2(
                            bandV, i, 43
                        ) and 0x3F)
                        val mu = Math.floorMod(
                            u.toInt(), pitchU
                        )
                        val mv = Math.floorMod(
                            v.toInt(), pitchV
                        )
                        if (mu < STREET_M || mv < STREET_M) {
                            road = true
                            break
                        }
                        if (elevM <= 0f) continue
                        val bx = Math.floorDiv(
                            u.toInt(), pitchU
                        )
                        val bz = Math.floorDiv(
                            v.toInt(), pitchV
                        )
                        // Building inset varies per
                        // block so footprints differ.
                        val inset = 16 + (hash2(
                            bx, bz, i + 97
                        ) and 0xF)
                        if (mu !in inset..pitchU - inset ||
                            mv !in inset..pitchV - inset
                        ) continue
                        val h = hash2(bx, bz, i)
                        val frac = dist / r
                        val density = 0.92 - frac * 0.55
                        val roll = (h and 0xFFFF) / 65535.0
                        if (roll >= density) continue
                        val hf = ((h ushr 16) and 0xFF) /
                            255.0
                        val height = (4 +
                            maxHeightM(p.pop) *
                            (1.0 - frac * 0.6) *
                            (0.35 + hf * 0.65)).toInt()
                            .coerceAtLeast(4)
                        if (height > bestBuilding) {
                            bestBuilding = height
                        }
                    }
                }
                outKind[ci] = when {
                    road -> ROAD
                    bestBuilding > 0 -> BUILDING
                    else -> NONE
                }
                outHeight[ci] = bestBuilding
            }
        }
    }

    /** Single-column stamp (tests / labels). */
    fun urbanAt(
        x: Int, z: Int, elevM: Float, outHeight: IntArray
    ): Int {
        val kind = IntArray(1)
        val height = IntArray(1)
        stampChunk(x, z, 1, { _, _ -> elevM }, kind, height)
        outHeight[0] = height[0]
        return kind[0]
    }

    private fun segDist(
        x: Int, z: Int, ax: Int, az: Int,
        bx: Int, bz: Int
    ): Double {
        val dx = (bx - ax).toDouble()
        val dz = (bz - az).toDouble()
        val len2 = dx * dx + dz * dz
        val t = if (len2 <= 0.0) 0.0 else
            (((x - ax) * dx + (z - az) * dz) / len2)
                .coerceIn(0.0, 1.0)
        return hypot(x - (ax + dx * t), z - (az + dz * t))
    }

    /**
     * Real place label for a column (v6.512.0): inside
     * a city radius just the name; outside, nearest
     * name + terrain + distance; far ocean names the
     * sea first. Never a bare terrain word on Earth.
     */
    fun placeLabelAt(
        x: Int, z: Int, terrainName: String,
        elevM: Float
    ): String {
        val idx = index()
        val lon = Earth1to1.lonAtLocal(x)
        val lat = Earth1to1.latAtLocal(z)
        var best: Earth1to1.Place? = null
        var bestD = Double.MAX_VALUE
        // Widen the ring until something is found
        // (mid-ocean needs several degrees).
        var ring = 1
        while (best == null && ring <= 32) {
            for (i in idx.candidates(lon, lat, ring)) {
                val d = hypot(
                    (x - idx.cx[i]).toDouble(),
                    (z - idx.cz[i]).toDouble()
                )
                if (d < bestD) {
                    bestD = d
                    best = idx.places[i]
                }
            }
            ring *= 2
        }
        val nearest = best ?: return terrainName
        // Inside several overlapping places (Paris and
        // its arrondissements) the biggest one names
        // the spot, not the nearest sub-district.
        var place = nearest
        var placeD = bestD
        for (i in idx.candidates(lon, lat, 1)) {
            val q = idx.places[i]
            if (q.pop <= place.pop) continue
            val d = hypot(
                (x - idx.cx[i]).toDouble(),
                (z - idx.cz[i]).toDouble()
            )
            if (d <= cityRadiusM(q.pop)) {
                place = q
                placeD = d
            }
        }
        val distKm = (bestD / 1000.0).toInt()
        return when {
            placeD <= cityRadiusM(place.pop) -> place.name
            elevM <= 0f && bestD > 50_000.0 ->
                "海洋 · 距${place.name}约${distKm}公里"
            bestD <= 3000.0 ->
                "${place.name}附近 · $terrainName"
            else ->
                "${place.name}附近 · $terrainName" +
                    " · 约${distKm}公里"
        }
    }
}
