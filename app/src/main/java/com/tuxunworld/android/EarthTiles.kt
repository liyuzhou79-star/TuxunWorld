package com.tuxunworld.android

import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.floor

/**
 * Earth map tile pyramid (v6.508.0, 8K-tile phase 1).
 *
 * The Earth map used to be one bitmap cache sampled at
 * a 2px floor and stretched by pinch zoom. It is now a
 * real tile pyramid: level 0 renders the whole planet
 * 8192 px wide (8K-class render resolution), each
 * level halves metres-per-pixel, and the level picked
 * for a scale always has tile pixels no larger than
 * screen pixels -- the draw ratio stays in (0.5, 1],
 * so a tile is never stretched up. Zooming only swaps
 * levels and pans; global view down to street level
 * (3.2 px/m) is 15 levels.
 *
 * Honest data bound: the shipped elevation source is
 * still the L0 grid (2160x1080, ~18 km per cell). This
 * phase is the rendering pyramid + sampling quality
 * (hillshade, ecology colour, LOD supersampling so
 * coasts/ranges survive zooming out, shaped relief
 * detail at fine levels -- noise, never claimed as
 * measured). Finer measured data arrives as tile
 * packs: [TilePack] is the on-disk format and cache
 * flow (gzip int16 elevation tile, SHA-256 pinned via
 * EarthPacks). Since v6.509.0 the Meizhou regional
 * pack (Terrarium z12, ~30 m class, ~78x78 km) is
 * hosted as a Release asset; outside its coverage
 * the L0 grid still rules, so nothing here claims
 * global fine or 8K measured data.
 *
 * Isolation: only the Earth 1:1 map uses this. Main
 * world and template maps keep the single-bitmap path
 * byte-identical. Fragment shader untouched.
 */
object EarthTiles {
    const val TILE_PX = 512
    /** Level 0 global width in pixels (8K class). */
    const val GLOBAL_PX = 8192
    const val MAX_LEVEL = 14
    /**
     * Coarsest level for spans beyond the planet
     * (portrait global view): global 1024 px, still
     * screen-native, no tile-count explosion.
     */
    const val MIN_LEVEL = -3
    /** Memory cache bound: 96 tiles ~ 96 MB worst-case, visible set ~66 ARGB. */
    const val MAX_CACHED_TILES = 96

    /** Metres per tile pixel at [level]. */
    fun metresPerPixel(level: Int): Double {
        val l = level.coerceIn(MIN_LEVEL, MAX_LEVEL)
        val px = if (l >= 0) {
            (GLOBAL_PX shl l).toDouble()
        } else {
            (GLOBAL_PX shr -l).toDouble()
        }
        return Earth1to1.WIDTH_M.toDouble() / px
    }

    /** Tile edge length in metres at [level]. */
    fun tileSpanM(level: Int): Double =
        metresPerPixel(level) * TILE_PX

    /** Tiles across the whole planet at [level]. */
    fun tilesAcross(level: Int): Int {
        val l = level.coerceIn(MIN_LEVEL, MAX_LEVEL)
        val base = GLOBAL_PX / TILE_PX
        return if (l >= 0) base shl l else base shr -l
    }

    /**
     * Finest-needed level for [scale] px per metre:
     * the coarsest level whose tile pixel is still no
     * larger than a screen pixel (mpp <= 1/scale), so
     * tiles draw at ratio (0.5, 1] and never stretch.
     * Zoomed past the finest level stays at MAX_LEVEL.
     */
    fun levelForScale(scale: Float): Int {
        if (scale <= 0f) return 0
        val screenMpp = 1.0 / scale
        var level = MIN_LEVEL
        while (level < MAX_LEVEL &&
            metresPerPixel(level) > screenMpp
        ) {
            level++
        }
        return level
    }

    /** Draw ratio of a tile pixel on screen, (0.5, 1]. */
    fun drawRatio(level: Int, scale: Float): Double =
        metresPerPixel(level) * scale

    /**
     * Tile key packed into one Long (level, tx, tz).
     * Level and tz are biased so negative values
     * round-trip instead of aliasing (v6.512.0: the
     * old packing read level -3 back as 253 and a
     * negative tz as a huge positive).
     */
    fun key(level: Int, tx: Int, tz: Int): Long =
        ((level + 8).toLong() shl 56) or
            ((tx.toLong() and 0xFFFFFFFL) shl 28) or
            ((tz + 134_217_728).toLong() and 0xFFFFFFFL)

    fun keyLevel(k: Long): Int =
        (k ushr 56).toInt() - 8
    fun keyTx(k: Long): Int =
        ((k ushr 28) and 0xFFFFFFFL).toInt()
    fun keyTz(k: Long): Int =
        (k and 0xFFFFFFFL).toInt() - 134_217_728

    /**
     * Wrap a tile x into the planet ring. Local x is
     * spawn-origin metres; tile indices follow the
     * same origin, and the ring repeats every
     * WIDTH_M metres, so tx wraps modulo tilesAcross
     * after shifting by the spawn tile offset. The
     * shift is constant per level, keeping wrap exact
     * at the antimeridian (no seam tile duplicated).
     */
    fun wrapTx(level: Int, tx: Int): Int {
        val n = tilesAcross(level)
        var r = tx % n
        if (r < 0) r += n
        return r
    }

    /** Tile index containing local metre [x]. */
    fun tileOf(level: Int, x: Double): Int =
        floor(x / tileSpanM(level)).toInt()

    /**
     * Visible tile range for a view, plus [margin]
     * tiles on each side. Bounded: at the picked level
     * a tile covers 128..256 screen px, so the count
     * stays in the dozens at any zoom.
     */
    fun visibleRange(
        level: Int,
        centreX: Double, centreZ: Double,
        scale: Float, widthPx: Int, heightPx: Int,
        margin: Int = 1
    ): IntArray {
        val halfW = widthPx / 2.0 / scale
        val halfH = heightPx / 2.0 / scale
        // Clamp rows to the planet (pole to pole in
        // local metres): portrait global view spans
        // past the poles, rendering empty rows there
        // would explode the tile count.
        val zNorth = Earth1to1.localZOfLat(90.0)
        val zSouth = Earth1to1.localZOfLat(-90.0)
        return intArrayOf(
            tileOf(level, centreX - halfW) - margin,
            maxOf(
                tileOf(level, centreZ - halfH) - margin,
                tileOf(level, zNorth)
            ),
            tileOf(level, centreX + halfW) + margin,
            minOf(
                tileOf(level, centreZ + halfH) + margin,
                tileOf(level, zSouth)
            )
        )
    }

    /**
     * Bounded LRU of rendered tiles. Access-ordered;
     * evicts eldest past [MAX_CACHED_TILES] so panning
     * the planet cannot grow memory without bound.
     */
    class TileCache<V>(
        private val maxEntries: Int = MAX_CACHED_TILES
    ) {
        private val map =
            object : LinkedHashMap<Long, V>(
                128, 0.75f, true
            ) {
                override fun removeEldestEntry(
                    eldest: MutableMap.MutableEntry<Long, V>
                ): Boolean = size > maxEntries
            }

        @Synchronized
        fun get(k: Long): V? = map[k]

        @Synchronized
        fun put(k: Long, v: V) {
            map[k] = v
        }

        @Synchronized
        fun size(): Int = map.size

        @Synchronized
        fun clear() = map.clear()
    }

    // ---- Tile sampling (hillshade + ecology) ----

    /**
     * Supersample factor per level: zoomed far out a
     * tile pixel covers kilometres, so average a 2x2
     * sub-grid of elevation + land fraction (LOD
     * anti-aliasing) -- coastlines and ranges survive
     * instead of point-sample speckle. Fine levels
     * sample 1:1 (native resolution, no averaging).
     */
    fun supersample(level: Int): Int =
        if (level <= 1) 2 else 1

    /**
     * Render one tile into [out] (TILE_PX^2 ARGB).
     * Elevation grid first (one bilinear sample per
     * sub-cell), then colour from the grid: NW-light
     * hillshade from the grid gradient, ecology colour
     * from the shared surfaceKind判定, depth-graded
     * sea, mixed coast cells blended by land fraction.
     * Fine levels add shaped relief-noise gradient so
     * street-level ground is not a flat wash (noise,
     * labelled as such -- not measured detail).
     * A downloaded [TilePack] tile, when registered,
     * replaces the L0 elevation for this tile.
     */
    fun renderTile(
        level: Int, tx: Int, tz: Int, out: IntArray,
        px: Int = TILE_PX
    ) {
        val span = tileSpanM(level)
        // Coarse fallback renders the same tile span
        // into fewer pixels (v6.512.0 synchronous
        // first paint, never a blank map).
        val mpp = metresPerPixel(level) * TILE_PX / px
        val sub = if (px == TILE_PX) supersample(level)
            else 1
        val gw = px * sub + 1
        val x0 = tx * span
        val z0 = tz * span
        val useFine = mpp <= 200.0 &&
            TilePack.count() > 0
        val grid = FloatArray(gw * gw)
        var gy = 0
        while (gy < gw) {
            val wz = z0 + gy * (mpp / sub)
            var gx = 0
            while (gx < gw) {
                val wx = x0 + gx * (mpp / sub)
                grid[gy * gw + gx] =
                    (if (useFine) {
                        TilePack.elevAtLocal(
                            wx.toInt(), wz.toInt()
                        )
                    } else null) ?: Earth1to1
                        .coarseElevAtLocalFast(wx, wz)
                gx++
            }
            gy++
        }
        val fineDetail = mpp < 60.0
        var py = 0
        while (py < px) {
            var pxI = 0
            while (pxI < px) {
                // Average the sub-cells of this pixel.
                var elevSum = 0f
                var land = 0
                var sy = 0
                while (sy < sub) {
                    var sx = 0
                    while (sx < sub) {
                        val e = grid[
                            (py * sub + sy) * gw +
                                pxI * sub + sx
                        ]
                        elevSum += e
                        if (e > 0f) land++
                        sx++
                    }
                    sy++
                }
                val cells = (sub * sub).toFloat()
                val elev = elevSum / cells
                val landFrac = land / cells
                // Gradient from grid neighbours (east /
                // south pixel), NW light hillshade.
                val eE = grid[
                    py * sub * gw +
                        minOf(pxI * sub + sub, gw - 1)
                ]
                val eS = grid[
                    minOf(py * sub + sub, gw - 1) * gw +
                        pxI * sub
                ]
                var gradE = (eE - elev) / mpp.toFloat()
                var gradS = (eS - elev) / mpp.toFloat()
                val wx = x0 + pxI * mpp
                val wz = z0 + py * mpp
                if (fineDetail && elev > 0f) {
                    val ix = wx.toInt()
                    val iz = wz.toInt()
                    val n0 = Earth1to1.reliefNoise(
                        ix, iz, 90
                    ) * 9f + Earth1to1.reliefNoise(
                        ix, iz, 23
                    ) * 3.5f
                    val stepM = maxOf(4, mpp.toInt())
                    val nE = Earth1to1.reliefNoise(
                        ix + stepM, iz, 90
                    ) * 9f + Earth1to1.reliefNoise(
                        ix + stepM, iz, 23
                    ) * 3.5f
                    val nS = Earth1to1.reliefNoise(
                        ix, iz + stepM, 90
                    ) * 9f + Earth1to1.reliefNoise(
                        ix, iz + stepM, 23
                    ) * 3.5f
                    gradE += (nE - n0) / stepM
                    gradS += (nS - n0) / stepM
                }
                // NW light: slopes facing NW brighten.
                val shadeF = (1f - (gradE + gradS) *
                    0.55f).coerceIn(0.55f, 1.45f)
                out[py * px + pxI] = colour(
                    elev, landFrac, shadeF, wx, wz
                )
                pxI++
            }
            py++
        }
    }

    private fun colour(
        elev: Float, landFrac: Float, shadeF: Float,
        wx: Double, wz: Double
    ): Int {
        if (landFrac < 0.5f && elev <= 0f) {
            val depth = (-elev).coerceIn(0f, 6000f) /
                6000f
            val r = (0x3E + (0x0A - 0x3E) * depth).toInt()
            val g = (0x8E + (0x2A - 0x8E) * depth).toInt()
            val b = (0xC8 + (0x55 - 0xC8) * depth).toInt()
            return shade(
                (0xFF shl 24) or (r shl 16) or
                    (g shl 8) or b, shadeF
            )
        }
        val lon = Earth1to1.lonAtLocal(wx.toInt())
        val lat = Earth1to1.latAtLocal(wz.toInt())
        val base = when (
            Earth1to1.surfaceKind(lon, lat, elev)
        ) {
            Earth1to1.SURF_SNOW -> 0xFFF2F4F6.toInt()
            Earth1to1.SURF_STONE -> 0xFF8A7A68.toInt()
            Earth1to1.SURF_DESERT -> 0xFFD6B26A.toInt()
            Earth1to1.SURF_SAND -> 0xFFE3D29B.toInt()
            else -> when {
                elev > 2000f -> 0xFF8A7A5E.toInt()
                elev > 1200f -> 0xFF7D8A5A.toInt()
                elev > 600f -> 0xFF5E7D44.toInt()
                abs(lat) < 12.0 -> 0xFF1E5C2E.toInt()
                abs(lat) > 60.0 -> 0xFF9AA88A.toInt()
                else -> 0xFF4E8A3E.toInt()
            }
        }
        val mixed = if (landFrac in 0.01f..0.99f) {
            val seaCol = 0xFF2A6EA8.toInt()
            fun mix(a: Int, b: Int): Int =
                (a * landFrac + b * (1 - landFrac))
                    .toInt()
            (0xFF shl 24) or
                (mix(
                    (base shr 16) and 0xFF,
                    (seaCol shr 16) and 0xFF
                ) shl 16) or
                (mix(
                    (base shr 8) and 0xFF,
                    (seaCol shr 8) and 0xFF
                ) shl 8) or
                mix(base and 0xFF, seaCol and 0xFF)
        } else base
        return shade(mixed, shadeF)
    }

    private fun shade(c: Int, f: Float): Int {
        val r = (((c shr 16) and 0xFF) * f).toInt()
            .coerceIn(0, 255)
        val g = (((c shr 8) and 0xFF) * f).toInt()
            .coerceIn(0, 255)
        val b = ((c and 0xFF) * f).toInt()
            .coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or
            (g shl 8) or b
    }

    // ---- Country borders (Natural Earth 50m) ----

    /**
     * One border polyline in lon/lat degrees with its
     * bounding box, so drawing skips off-view lines
     * without touching their points.
     */
    class BorderLine(val pts: FloatArray) {
        var minLon = Float.MAX_VALUE
        var maxLon = -Float.MAX_VALUE
        var minLat = Float.MAX_VALUE
        var maxLat = -Float.MAX_VALUE

        init {
            var i = 0
            while (i < pts.size) {
                if (pts[i] < minLon) minLon = pts[i]
                if (pts[i] > maxLon) maxLon = pts[i]
                if (pts[i + 1] < minLat) {
                    minLat = pts[i + 1]
                }
                if (pts[i + 1] > maxLat) {
                    maxLat = pts[i + 1]
                }
                i += 2
            }
        }

        fun intersects(
            lon0: Double, lat0: Double,
            lon1: Double, lat1: Double
        ): Boolean = maxLon >= lon0 && minLon <= lon1 &&
            maxLat >= lat0 && minLat <= lat1
    }

    @Volatile
    var borders: List<BorderLine> = emptyList()
        private set

    /**
     * Parse the baked border asset: gzip text, one
     * polyline per line, points "lonE4,latE4" spaced.
     * Baked offline from Natural Earth 50m shared
     * country arcs (public domain; tools/
     * bake_earth_borders.py), simplified ~1 km.
     * Malformed lines are skipped, never fatal.
     */
    fun parseBorders(gz: InputStream): List<BorderLine> {
        val out = ArrayList<BorderLine>(512)
        GZIPInputStream(gz).bufferedReader(
            Charsets.UTF_8
        ).useLines { lines ->
            for (line in lines) {
                if (line.isEmpty()) continue
                val parts = line.split(' ')
                if (parts.size < 2) continue
                val pts = FloatArray(parts.size * 2)
                var ok = true
                for ((i, p) in parts.withIndex()) {
                    val comma = p.indexOf(',')
                    if (comma <= 0) {
                        ok = false
                        break
                    }
                    val lon = p.substring(0, comma)
                        .toIntOrNull()
                    val lat = p.substring(comma + 1)
                        .toIntOrNull()
                    if (lon == null || lat == null ||
                        lon !in -1_800_000..1_800_000 ||
                        lat !in -900_000..900_000
                    ) {
                        ok = false
                        break
                    }
                    pts[i * 2] = lon / 10000f
                    pts[i * 2 + 1] = lat / 10000f
                }
                if (ok) out.add(BorderLine(pts))
            }
        }
        return out
    }

    fun loadBorders(gz: InputStream) {
        if (borders.isNotEmpty()) return
        synchronized(this) {
            if (borders.isEmpty()) {
                borders = parseBorders(gz)
            }
        }
    }

    /** Border stroke width in dp by tile level. */
    fun borderWidthDp(level: Int): Float = when {
        level <= 1 -> 1.0f
        level <= 4 -> 1.4f
        level <= 8 -> 1.8f
        else -> 2.4f
    }

    // ---- Fine tile pack format + cache flow ----

    /**
     * Downloaded fine-elevation tiles. One file per
     * tile in filesDir/earth-tiles named
     * "t<level>_<tx>_<tz>", gzip of TILE_PX^2 big-endian
     * int16 metres; regional packs ship as one TWET1
     * container (see [parseRegionPack]) and unpack to
     * those files. Registered tiles win over the L0
     * grid in [elevAtLocal]; outside coverage it
     * returns null and callers fall back to L0.
     * Downloads verify SHA-256 through EarthPacks
     * before registration; corrupt files are rejected
     * by [parse] size check and never registered.
     */
    object TilePack {
        class Tile(val elev: ShortArray) {
            fun elevAt(px: Int, py: Int): Float =
                elev[py * TILE_PX + px].toFloat()
        }

        private val tiles = HashMap<Long, Tile>()

        fun fileName(level: Int, tx: Int, tz: Int):
            String = "t${level}_${tx}_$tz"

        /** Parse a pack tile; null when malformed. */
        fun parse(gz: InputStream): Tile? {
            val want = TILE_PX * TILE_PX * 2
            val bytes = try {
                GZIPInputStream(gz).readBytes()
            } catch (e: Throwable) {
                return null
            }
            if (bytes.size != want) return null
            val out = ShortArray(TILE_PX * TILE_PX)
            var i = 0
            while (i < out.size) {
                out[i] = ((bytes[i * 2].toInt() shl 8) or
                    (bytes[i * 2 + 1].toInt() and 0xFF))
                    .toShort()
                i++
            }
            return Tile(out)
        }

        @Synchronized
        fun register(
            level: Int, tx: Int, tz: Int, tile: Tile
        ) {
            tiles[key(level, wrapTx(level, tx), tz)] =
                tile
        }

        @Synchronized
        fun tile(level: Int, tx: Int, tz: Int): Tile? =
            tiles[key(level, tx, tz)]

        @Synchronized
        fun count(): Int = tiles.size

        @Synchronized
        fun clearForTest() = tiles.clear()

        /** One tile entry of a TWET1 region pack. */
        class RegionTile(
            val level: Int, val tx: Int, val tz: Int,
            val gz: ByteArray, val tile: Tile
        )

        /**
         * Parse a TWET1 region pack: magic "TWET1\n",
         * int32 BE count, then per tile int8 level,
         * int32 BE tx/tz/len and the gzip tile bytes.
         * Any malformation rejects the whole pack
         * (empty list) -- a half-registered region
         * would seam against L0 mid-hill.
         */
        fun parseRegionPack(
            bytes: ByteArray
        ): List<RegionTile> {
            fun i32(o: Int): Int =
                ((bytes[o].toInt() and 0xFF) shl 24) or
                    ((bytes[o + 1].toInt() and 0xFF)
                        shl 16) or
                    ((bytes[o + 2].toInt() and 0xFF)
                        shl 8) or
                    (bytes[o + 3].toInt() and 0xFF)
            val magic = "TWET1\n"
            if (bytes.size < 10) return emptyList()
            for (i in magic.indices) {
                if (bytes[i] != magic[i].code.toByte()) {
                    return emptyList()
                }
            }
            val count = i32(6)
            if (count !in 1..256) return emptyList()
            val out = ArrayList<RegionTile>(count)
            var o = 10
            repeat(count) {
                if (o + 13 > bytes.size) {
                    return emptyList()
                }
                val level = bytes[o].toInt()
                val tx = i32(o + 1)
                val tz = i32(o + 5)
                val len = i32(o + 9)
                o += 13
                if (level !in 0..MAX_LEVEL ||
                    len !in 1..2_000_000 ||
                    o + len > bytes.size
                ) return emptyList()
                val gz = bytes.copyOfRange(o, o + len)
                o += len
                val tile = parse(gz.inputStream())
                    ?: return emptyList()
                out.add(RegionTile(level, tx, tz, gz, tile))
            }
            if (o != bytes.size) return emptyList()
            return out
        }

        /**
         * Fine elevation at local metres, bilinear
         * inside the finest registered tile covering
         * the point; null outside coverage (caller
         * falls back to the L0 grid). Tile pixels are
         * cell centres, matching the bake.
         */
        fun elevAtLocal(x: Int, z: Int): Float? {
            var level = MAX_LEVEL
            while (level >= 0) {
                val span = tileSpanM(level)
                val tx = floor(x / span).toInt()
                val tz = floor(z / span).toInt()
                val t = tile(level, wrapTx(level, tx), tz)
                if (t != null) {
                    val mpp = metresPerPixel(level)
                    val fx = ((x - tx * span) / mpp - 0.5)
                        .coerceIn(0.0, TILE_PX - 1.0)
                    val fz = ((z - tz * span) / mpp - 0.5)
                        .coerceIn(0.0, TILE_PX - 1.0)
                    val x0 = floor(fx).toInt()
                    val z0 = floor(fz).toInt()
                    val x1 = minOf(x0 + 1, TILE_PX - 1)
                    val z1 = minOf(z0 + 1, TILE_PX - 1)
                    val ax = (fx - x0).toFloat()
                    val az = (fz - z0).toFloat()
                    val a = t.elevAt(x0, z0)
                    val b = t.elevAt(x1, z0)
                    val c = t.elevAt(x0, z1)
                    val d = t.elevAt(x1, z1)
                    return a + (b - a) * ax +
                        (c - a) * az +
                        (a - b - c + d) * ax * az
                }
                level--
            }
            return null
        }
    }
}
