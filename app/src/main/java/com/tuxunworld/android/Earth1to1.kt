package com.tuxunworld.android

import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Whole-Earth 1:1 template core (v6.500.0, phase 0/1
 * foundation). Scale is true 1:1 -- one block is one
 * metre horizontally AND vertically (Everest 8849,
 * Mariana trench -10935) -- while data detail is
 * bounded by the public sources (land elevation 30 m,
 * cover 10 m, seabed ~450 m); finer detail is filled
 * by terrain-shaped noise, never claimed as measured.
 * See EARTH-1TO1-DESIGN.md.
 *
 * Coordinates: equirectangular unfolding. x grows east
 * from the prime meridian and wraps at the antimeridian
 * (Fiji -> Hawaii with no wall), z grows south from
 * the equator (north is -z, same as every template),
 * y is metres above sea level. High latitudes stretch
 * east-west (60N about 2x); |lat| > 85 belongs to the
 * polar disc sub-worlds (phase 5), not this map.
 *
 * Nature only: no buildings, roads or farms are
 * generated. Place names are the one human layer kept
 * (user order): labels only, the ground under a city
 * name is natural terrain.
 */
object Earth1to1 {
    /** Template id in the library catalog. */
    const val TEMPLATE_ID = 6

    /** Metres per degree of longitude at the equator. */
    const val M_PER_DEG_LON = 111319.49

    /** Metres per degree of latitude (mean). */
    const val M_PER_DEG_LAT = 111132.92

    /** World width in blocks: one full equator lap. */
    const val WIDTH_M = 40075017

    /** World height in blocks, pole to pole. */
    const val HEIGHT_M = 20015087

    /** True vertical range, metres above sea level. */
    const val MIN_Y = -11000
    const val MAX_Y = 9000
    const val EVEREST_M = 8849
    const val TRENCH_M = -10935

    /** Main map latitude limit; beyond = polar discs. */
    const val LAT_LIMIT = 85.0

    /** Spawn: Meizhou, Guangdong (user home area). */
    const val SPAWN_LON = 116.12
    const val SPAWN_LAT = 24.29

    /** Wrap a block x into [-WIDTH_M/2, WIDTH_M/2). */
    fun wrapX(x: Int): Int {
        var r = (x + WIDTH_M / 2) % WIDTH_M
        if (r < 0) r += WIDTH_M
        return r - WIDTH_M / 2
    }

    /** Longitude degrees -> block x (wraps). */
    fun xOfLon(lon: Double): Int {
        var l = (lon + 180.0) % 360.0
        if (l < 0) l += 360.0
        return floor((l - 180.0) * M_PER_DEG_LON).toInt()
    }

    /** Latitude degrees -> block z (north is -z). */
    fun zOfLat(lat: Double): Int =
        floor(-lat.coerceIn(-90.0, 90.0) * M_PER_DEG_LAT)
            .toInt()

    /** Block x -> longitude degrees in [-180, 180). */
    fun lonOfX(x: Int): Double =
        wrapX(x) / M_PER_DEG_LON

    /** Block z -> latitude degrees in [-90, 90]. */
    fun latOfZ(z: Int): Double =
        (-z / M_PER_DEG_LAT).coerceIn(-90.0, 90.0)

    fun inMainMap(lat: Double): Boolean =
        abs(lat) <= LAT_LIMIT

    /**
     * East-west stretch factor of the unfolding at a
     * latitude (1 at the equator, ~2 at 60N). Shown in
     * the template notes; never silently corrected by
     * shrinking the world.
     */
    fun stretchAt(lat: Double): Double {
        val c = cos(lat * PI / 180.0)
        return if (c < 0.087) 1.0 / 0.087 else 1.0 / c
    }

    /**
     * Climate first guess from latitude + elevation
     * (phase 1; ERA5 climate normals replace the
     * coefficients in phase 4). Returns mean annual
     * temperature in Celsius: equator 27, poles -30,
     * lapse rate 6.5 C/km.
     */
    fun meanTempC(lat: Double, elevM: Int): Double {
        val a = abs(lat)
        val seaLevel = 27.0 - 57.0 * (a / 90.0) *
            (a / 90.0)
        return seaLevel - elevM.coerceAtLeast(0) * 0.0065
    }

    /** Snow line elevation in metres at a latitude. */
    // ESA WorldCover 11类基色（§13真实地表着色；建筑50/农田40自然化后着色）
    fun coverColorArgb(cls: Int): Int = when (cls) {
        10 -> 0xFF1E5C2E.toInt()
        20 -> 0xFF6B7F3A.toInt()
        30 -> 0xFF8FBF5A.toInt()
        40 -> 0xFFA8C46A.toInt()
        50 -> 0xFF7FA65C.toInt()
        60 -> 0xFFD6B26A.toInt()
        70 -> 0xFFF2F4F6.toInt()
        80 -> 0xFF1D5FA8.toInt()
        90 -> 0xFF3E8E6E.toInt()
        95 -> 0xFF14452E.toInt()
        100 -> 0xFF8A9484.toInt()
        else -> 0xFF6E9A4E.toInt()
    }

    fun snowLineM(lat: Double): Int {
        val a = abs(lat)
        return (5200.0 * (1.0 - a / 90.0)).toInt()
            .coerceAtLeast(0)
    }

    // ---- L0 coarse global grid (随包) ----
    // 2160x1080 int16 metres (big-endian, gzipped),
    // 10 arc-minutes per cell (~18 km at the equator),
    // baked offline from Terrarium elevation tiles
    // (public composite, attribution in CREDITS).
    // Drives the 3D globe texture, place preview and
    // phase-1 coarse terrain before finer packs land.
    const val L0_W = 2160
    const val L0_H = 1080

    @Volatile
    private var l0: ShortArray? = null

    val l0Loaded: Boolean get() = l0 != null

    fun loadL0(gz: InputStream) {
        if (l0Loaded) return
        synchronized(this) {
            if (l0Loaded) return
            val bytes = EarthTemplate.readBoundedGrid(
                gz, L0_W * L0_H * 2
            )
            require(bytes.size == L0_W * L0_H * 2) {
                "earth L0 grid size ${bytes.size}"
            }
            val out = ShortArray(L0_W * L0_H)
            var i = 0
            while (i < out.size) {
                out[i] = ((bytes[i * 2].toInt() shl 8) or
                    (bytes[i * 2 + 1].toInt() and 0xFF))
                    .toShort()
                i++
            }
            l0 = out
        }
    }

    internal fun injectL0ForTest(grid: ShortArray) {
        l0 = grid
    }

    internal fun clearL0ForTest() {
        l0 = null
    }

    /**
     * Coarse elevation in metres at lon/lat, bilinear
     * over the L0 grid with antimeridian wrap.
     * 0 when the grid is not loaded yet.
     */
    fun coarseElevM(lon: Double, lat: Double): Float {
        val g = l0 ?: return 0f
        val fx = ((lon + 180.0) / 360.0 * L0_W)
        val fy = ((90.0 - lat.coerceIn(-90.0, 90.0)) /
            180.0 * L0_H)
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = (fx - x0).toFloat()
        val ty = (fy - y0).toFloat()
        fun at(cx: Int, cy: Int): Float {
            val wx = ((cx % L0_W) + L0_W) % L0_W
            val wy = cy.coerceIn(0, L0_H - 1)
            return g[wy * L0_W + wx].toFloat()
        }
        val top = at(x0, y0) * (1 - tx) + at(x0 + 1, y0) * tx
        val bot = at(x0, y0 + 1) * (1 - tx) +
            at(x0 + 1, y0 + 1) * tx
        return top * (1 - ty) + bot * ty
    }

    // ---- Place-name tiers (城市/小镇/村庄) ----
    /** Zoom tiers for labels, widest first. */
    enum class PlaceTier(val minPop: Int) {
        GLOBAL(5_000_000),
        CONTINENT(1_000_000),
        REGION(100_000),
        TOWN(10_000),
        LOCAL(0)
    }

    data class Place(
        val name: String,
        val lon: Double,
        val lat: Double,
        val pop: Int,
        val capital: Boolean = false
    ) {
        val tier: PlaceTier
            get() = when {
                capital || pop >= 5_000_000 ->
                    PlaceTier.GLOBAL
                pop >= 1_000_000 -> PlaceTier.CONTINENT
                pop >= 100_000 -> PlaceTier.REGION
                pop >= 10_000 -> PlaceTier.TOWN
                else -> PlaceTier.LOCAL
            }
    }

    /** Hard cap of labels on screen at once. */
    const val MAX_LABELS = 60

    /**
     * Pick labels for a view: tier filter, biggest
     * first, greedy de-collision on a coarse screen
     * grid so names never糊满屏. Pure function; the
     * GeoNames pack feeds [places] in phase 1/3.
     */
    fun pickLabels(
        places: List<Place>,
        tier: PlaceTier,
        centreLon: Double,
        centreLat: Double,
        spanDeg: Double
    ): List<Place> {
        val half = spanDeg / 2
        // Never an empty screen (v6.512.0): if the
        // tier gate leaves almost nothing in view
        // (sparse region / built-in list only), relax
        // one tier at a time until names appear.
        var gate = tier
        var visible = places.filter {
            it.tier.ordinal <= gate.ordinal &&
                abs(it.lat - centreLat) <= half &&
                abs(wrapLon(it.lon - centreLon)) <= half
        }.sortedByDescending { it.pop }
        while (visible.size < 8 &&
            gate != PlaceTier.LOCAL
        ) {
            gate = PlaceTier.entries[gate.ordinal + 1]
            visible = places.filter {
                it.tier.ordinal <= gate.ordinal &&
                    abs(it.lat - centreLat) <= half &&
                    abs(wrapLon(it.lon - centreLon)) <= half
            }.sortedByDescending { it.pop }
        }
        val out = ArrayList<Place>(MAX_LABELS)
        val cells = HashSet<Long>()
        // The nearest place to the view centre always
        // shows, whatever the tier (v6.506.0): zoomed
        // to a town the player must see its name, not
        // an empty map because it missed a pop gate.
        val nearest = places.minByOrNull {
            val dx = wrapLon(it.lon - centreLon)
            val dy = it.lat - centreLat
            dx * dx + dy * dy
        }
        if (nearest != null &&
            abs(nearest.lat - centreLat) <= half &&
            abs(wrapLon(nearest.lon - centreLon)) <= half
        ) {
            out.add(nearest)
        }
        for (p in visible) {
            if (p === nearest) continue
            if (out.size >= MAX_LABELS) break
            // 12x8 screen cells over the view span.
            val cx = ((wrapLon(p.lon - centreLon) +
                half) / spanDeg * 12).toInt()
            val cy = ((p.lat - centreLat + half) /
                spanDeg * 8).toInt()
            val key = cx.toLong() * 100 + cy
            if (cells.add(key)) out.add(p)
        }
        return out
    }

    fun wrapLon(lon: Double): Double {
        var l = (lon + 180.0) % 360.0
        if (l < 0) l += 360.0
        return l - 180.0
    }

    /** Downloaded place pack (v6.505.0); empty = built-in. */
    @Volatile var packPlaces: List<Place> = emptyList()

    /** Labels source: real pack when present. */
    val places: List<Place>
        get() = if (packPlaces.isNotEmpty()) packPlaces
            else GLOBE_PLACES

    /** Built-in globe labels until the GeoNames pack. */
    val GLOBE_PLACES = listOf(
        Place("梅州", 116.12, 24.29, 500_000),
        Place("北京", 116.40, 39.90, 21_000_000, true),
        Place("上海", 121.47, 31.23, 24_000_000),
        Place("广州", 113.26, 23.13, 18_000_000),
        Place("深圳", 114.06, 22.55, 17_000_000),
        Place("成都", 104.07, 30.57, 20_000_000),
        Place("武汉", 114.30, 30.59, 13_000_000),
        Place("西安", 108.94, 34.34, 12_000_000),
        Place("哈尔滨", 126.53, 45.80, 9_000_000),
        Place("乌鲁木齐", 87.62, 43.83, 4_000_000),
        Place("拉萨", 91.10, 29.65, 800_000),
        Place("东京", 139.69, 35.69, 37_000_000, true),
        Place("首尔", 126.98, 37.57, 26_000_000, true),
        Place("曼谷", 100.50, 13.76, 10_000_000, true),
        Place("雅加达", 106.85, -6.21, 10_000_000, true),
        Place("德里", 77.10, 28.70, 32_000_000, true),
        Place("莫斯科", 37.62, 55.76, 12_000_000, true),
        Place("伦敦", -0.13, 51.51, 14_000_000, true),
        Place("巴黎", 2.35, 48.86, 11_000_000, true),
        Place("柏林", 13.40, 52.52, 6_000_000, true),
        Place("开罗", 31.24, 30.04, 21_000_000, true),
        Place("拉各斯", 3.39, 6.45, 15_000_000),
        Place("约翰内斯堡", 28.05, -26.20, 9_000_000),
        Place("纽约", -74.01, 40.71, 19_000_000),
        Place("洛杉矶", -118.24, 34.05, 12_000_000),
        Place("墨西哥城", -99.13, 19.43, 22_000_000, true),
        Place("圣保罗", -46.63, -23.55, 22_000_000),
        Place("布宜诺斯艾利斯", -58.38, -34.60, 15_000_000, true),
        Place("悉尼", 151.21, -33.87, 5_000_000),
        Place("雷克雅未克", -21.94, 64.15, 140_000, true),
        Place("珠穆朗玛峰", 86.93, 27.99, 0),
        Place("马里亚纳海沟", 142.20, 11.35, 0)
    )

    // ---- 3D globe math (independent render path) ----
    /** Sphere segments: ~16k triangles, 60 fps budget. */
    const val GLOBE_LON_SEG = 128
    const val GLOBE_LAT_SEG = 64

    /** Unit-sphere point for lon/lat (y up, -z north). */
    fun globePoint(
        lon: Double, lat: Double, out: FloatArray, at: Int
    ) {
        val lo = lon * PI / 180.0
        val la = lat * PI / 180.0
        val c = cos(la)
        out[at] = (c * sin(lo)).toFloat()
        out[at + 1] = sin(la).toFloat()
        out[at + 2] = (-c * cos(lo)).toFloat()
    }

    /**
     * Label on the far side of the globe is hidden:
     * true when the place normal faces the camera.
     * [camDir] is the unit direction from globe centre
     * to camera in globe space.
     */
    fun labelFacing(
        lon: Double, lat: Double,
        camX: Float, camY: Float, camZ: Float
    ): Boolean {
        val p = FloatArray(3)
        globePoint(lon, lat, p, 0)
        return p[0] * camX + p[1] * camY + p[2] * camZ >
            0.12f
    }

    /** Nearest named place to lon/lat, or null. */
    fun nearestPlace(
        lon: Double, lat: Double,
        from: List<Place> = places
    ): Place? = from.minByOrNull {
        val dx = wrapLon(it.lon - lon)
        val dy = it.lat - lat
        dx * dx + dy * dy
    }

    /** Local metres of a lon/lat (spawn origin). */
    fun localXOfLon(lon: Double): Double =
        wrapLon(lon - SPAWN_LON) * M_PER_DEG_LON
    fun localZOfLat(lat: Double): Double =
        (SPAWN_LAT - lat) * M_PER_DEG_LAT

    // ---- Surface kind (v6.506.0 urgent fix) ----
    // One判定 shared by chunk generation and the map.
    // The old inline rule painted every 15-35 degree
    // lowland as sand, which made subtropical Meizhou
    // a desert; true deserts are lon/lat boxes until
    // the WorldCover cover pack lands.
    const val SURF_SEA = 0
    const val SURF_SAND = 1
    const val SURF_GRASS = 2
    const val SURF_STONE = 3
    const val SURF_SNOW = 4
    const val SURF_DESERT = 5

    fun isDesert(lon: Double, lat: Double): Boolean {
        val l = wrapLon(lon)
        return when {
            // Sahara + Arabia
            lat in 15.0..35.0 && l in -17.0..60.0 -> true
            // Central Asia / Thar / Taklamakan
            lat in 24.0..45.0 && l in 60.0..92.0 &&
                !(lat < 32.0 && l > 78.0) -> true
            // Kalahari / Namib
            lat in -32.0..-17.0 && l in 12.0..30.0 -> true
            // Atacama / Patagonia steppe
            lat in -35.0..-15.0 && l in -72.0..-65.0 -> true
            // SW North America
            lat in 23.0..38.0 && l in -118.0..-103.0 -> true
            // Australian interior
            lat in -30.0..-19.0 && l in 115.0..142.0 -> true
            else -> false
        }
    }

    fun surfaceKind(
        lon: Double, lat: Double, elevM: Float
    ): Int = when {
        elevM <= 0f -> SURF_SEA
        elevM > snowLineM(lat) && elevM > 600f -> SURF_SNOW
        abs(lat) > 66.0 && elevM < 1200f -> SURF_SNOW
        elevM > 2500f -> SURF_STONE
        isDesert(lon, lat) -> SURF_DESERT
        elevM <= 2f -> SURF_SAND // beach / shore
        else -> SURF_GRASS
    }

    // ---- Coarse playable earth (v6.504.0) ----
    // Local coordinates: origin at spawn (Meizhou) so
    // rendering stays near origin; lon wraps globally.
    // Horizontal 1 block = 1 m. Playable vertical is
    // still COMPRESSED (sqrt mapping below) in
    // v6.507.0: the sparse band storage + true-height
    // generation landed (EarthBand.kt, Everest 8849 /
    // trench -10935 reachable in storage), but band
    // snapshot/mesh/streaming switch the playable
    // terrain over next phase. Labelled as such
    // in-game, never claimed as true vertical yet.
    // The sqrt functions stay byte-identical so old
    // Earth saves keep their terrain and edits.
    fun lonAtLocal(x: Int): Double =
        wrapLon(SPAWN_LON + x / M_PER_DEG_LON)
    fun latAtLocal(z: Int): Double =
        (SPAWN_LAT - z / M_PER_DEG_LAT)
            .coerceIn(-85.0, 85.0)
    /**
     * Fine-elevation sampler hook (v6.509.0): set by
     * MainActivity once a regional tile pack is
     * registered; returns null outside pack coverage.
     * Only Earth paths call [elevAtLocal], so the main
     * world never sees this. No pack = pure L0, the
     * pre-pack terrain byte-identical.
     */
    @Volatile
    var fineElev: ((Int, Int) -> Float?)? = null

    /** L0-grid elevation only (map fallback path). */
    fun coarseElevAtLocal(x: Int, z: Int): Float =
        coarseElevM(lonAtLocal(x), latAtLocal(z))

    /**
     * Same bilinear L0 sample as [coarseElevAtLocal]
     * but linear in local metres (no lon/lat division
     * or wrap per sample): tile rendering samples a
     * million points per coarse tile, and the slow
     * path left the map blank for seconds (v6.512.0).
     * Values match to float rounding.
     */
    fun coarseElevAtLocalFast(x: Double, z: Double): Float {
        val g = l0 ?: return 0f
        val fx = ((SPAWN_LON + 180.0) +
            x / M_PER_DEG_LON) / 360.0 * L0_W
        val lat = (SPAWN_LAT - z / M_PER_DEG_LAT)
            .coerceIn(-90.0, 90.0)
        val fy = (90.0 - lat) / 180.0 * L0_H
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = (fx - x0).toFloat()
        val ty = (fy - y0).toFloat()
        fun at(cx: Int, cy: Int): Float {
            val wx = ((cx % L0_W) + L0_W) % L0_W
            val wy = cy.coerceIn(0, L0_H - 1)
            return g[wy * L0_W + wx].toFloat()
        }
        val top = at(x0, y0) * (1 - tx) + at(x0 + 1, y0) * tx
        val bot = at(x0, y0 + 1) * (1 - tx) +
            at(x0 + 1, y0 + 1) * tx
        return top * (1 - ty) + bot * ty
    }

    fun elevAtLocal(x: Int, z: Int): Float =
        fineElev?.invoke(x, z)
            ?: coarseElevAtLocal(x, z)
    /** Compressed height offset from sea level. */
    fun heightOffset(elevM: Float): Int {
        val a = kotlin.math.abs(elevM.toDouble())
        val k = if (elevM >= 0) 2.2 else 1.1
        val v = (kotlin.math.sqrt(a) * k).toInt()
        return if (elevM >= 0) v else -v
    }
    /** Deterministic value noise -1..1 (local relief). */
    fun reliefNoise(x: Int, z: Int, scale: Int): Float {
        fun hash(ix: Int, iz: Int): Float {
            var h = ix * 374761393 + iz * 668265263
            h = (h xor (h shr 13)) * 1274126177
            return ((h xor (h shr 16)) and 0xFFFF) /
                32767.5f - 1f
        }
        val fx = x.toFloat() / scale
        val fz = z.toFloat() / scale
        val ix = kotlin.math.floor(fx).toInt()
        val iz = kotlin.math.floor(fz).toInt()
        val tx = fx - ix; val tz = fz - iz
        val sx = tx * tx * (3 - 2 * tx)
        val sz = tz * tz * (3 - 2 * tz)
        val a = hash(ix, iz); val b = hash(ix + 1, iz)
        val c = hash(ix, iz + 1); val d = hash(ix + 1, iz + 1)
        return a + (b - a) * sx + (c - a) * sz +
            (a - b - c + d) * sx * sz
    }

    /**
     * Smooth base height (no local relief): road decks
     * and building foundations sit on this so streets
     * stay level while open ground rolls (v6.506.0).
     */
    fun baseHeightAt(x: Int, z: Int, sea: Int): Int {
        val elev = elevAtLocal(x, z)
        // Low elevations keep a linear term so nearby
        // hills are not sqrt-flattened (v6.505.0).
        val linear = (elev * 0.03f).toInt()
            .coerceIn(-40, 60)
        return (sea + heightOffset(elev) + linear)
            .coerceIn(2, 900)
    }

    fun coarseHeightAt(x: Int, z: Int, sea: Int): Int {
        val elev = elevAtLocal(x, z)
        // Deterministic local relief: L0 cells are
        // ~18 km, without this spawn was dead flat.
        // Amplitude raised v6.506.0 (real-device report:
        // flat desert) -- rolling hills, still far
        // below true relief, never claimed as measured.
        val relief = if (elev > 2f) {
            (reliefNoise(x, z, 90) * 9f +
                reliefNoise(x, z, 23) * 3.5f +
                reliefNoise(x, z, 7) * 1f).toInt()
        } else if (elev < -2f) {
            (reliefNoise(x, z, 120) * 3f).toInt()
        } else 0
        return (baseHeightAt(x, z, sea) + relief)
            .coerceIn(2, 900)
    }

    // ---- True 1:1 vertical (v6.507.0 phase 1) ----
    // One block = one metre vertically, sea = 0.
    // Feeds band generation now and playable terrain
    // when band rendering lands; the sqrt mapping
    // above remains the playable/save height until
    // then, so nothing already built moves.

    /** True height offset: elevation metres as-is. */
    fun trueHeightOffset(elevM: Float): Int =
        kotlin.math.round(elevM).toInt()
            .coerceIn(MIN_Y, MAX_Y)

    /** True smooth base height (roads/buildings). */
    fun trueBaseHeightAt(x: Int, z: Int): Int =
        trueHeightOffset(elevAtLocal(x, z))

    /**
     * True surface height with the same local relief
     * as the coarse terrain (L0 cells are ~18 km;
     * relief is shaped noise, never claimed as
     * measured). Everest data reads 8849, trench
     * data -10935, both inside [MIN_Y, MAX_Y].
     */
    fun trueHeightAt(x: Int, z: Int): Int {
        val elev = elevAtLocal(x, z)
        val relief = if (elev > 2f) {
            (reliefNoise(x, z, 90) * 9f +
                reliefNoise(x, z, 23) * 3.5f +
                reliefNoise(x, z, 7) * 1f).toInt()
        } else if (elev < -2f) {
            (reliefNoise(x, z, 120) * 3f).toInt()
        } else 0
        return (trueHeightOffset(elev) + relief)
            .coerceIn(MIN_Y, MAX_Y)
    }
}
