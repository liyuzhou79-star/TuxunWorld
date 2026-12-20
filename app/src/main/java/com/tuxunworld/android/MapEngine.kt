package com.tuxunworld.android

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Unified map engine (v6.4.0 map redo). One sampler feeds
 * the fullscreen map, the minimap, the distribution
 * legend and the highlight layer, so colour, shares and
 * highlight can never disagree with each other.
 *
 * Old architecture convicted in DESIGN.md v6.4.0: two
 * colour paths (big map vs minimap), legend re-sampling
 * on its own thread, highlight baked into the base
 * bitmap (full re-render per tap), single-thread render,
 * a name+info chip on every building dot, no scale bar,
 * unexplored land dimmed to grey mud.
 */
object MapEngine {

    /** Sea cell marker in [Grid.biomeIds]. */
    const val SEA_ID: Byte = 0

    /**
     * One sampled map rectangle: colour plus the display
     * and parent biome identity of every cell, so legend
     * shares and highlight masks are pure array counts
     * over exactly what is on screen.
     */
    class Grid(
        val x0: Int,
        val z0: Int,
        val cell: Int,
        val cols: Int,
        val rows: Int,
        val colors: IntArray,
        /** ordinal+1, [SEA_ID] for open water. */
        val biomeIds: ByteArray,
        /** ordinal+1 of the fused parent biome. */
        val parentIds: ByteArray
    ) {
        fun worldX(col: Int): Int = x0 + col * cell + cell / 2
        fun worldZ(row: Int): Int = z0 + row * cell + cell / 2
    }

    /** Packed single-cell sample for the minimap path. */
    class Cell(
        val color: Int,
        val display: Survival.Biome?,
        val parent: Survival.Biome?
    )

    /**
     * Directional hillshade (v6.4.0): light from the
     * north-west, so NW slopes brighten and SE slopes
     * darken -- relief reads at every zoom. The old
     * slope-magnitude shade brightened every steep cell
     * the same way and flattened ridges.
     */
    fun hillshade(
        height: Int, heightEast: Int, heightSouth: Int,
        sea: Int, step: Int
    ): Float {
        val dx = (heightEast - height).toFloat() /
            maxOf(1, step)
        val dz = (heightSouth - height).toFloat() /
            maxOf(1, step)
        // NW light: rising toward SE faces the light.
        val facing = (dx + dz) * 0.09f
        val byHeight = (height - sea).coerceIn(-24, 90) *
            0.0032f
        return (1f + facing + byHeight).coerceIn(0.55f, 1.45f)
    }

    /** Depth-graded water: bright shallows, deep blue. */
    fun waterColor(height: Int, sea: Int): Int {
        val depth = (sea - height).coerceIn(0, 40)
        val t = depth / 40f
        // 0xFF4FA8C8 shallow -> 0xFF173F66 deep.
        val r = (0x4F + (0x17 - 0x4F) * t).toInt()
        val g = (0xA8 + (0x3F - 0xA8) * t).toInt()
        val b = (0xC8 + (0x66 - 0xC8) * t).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /**
     * One contrast/saturation step (v6.4.0): push each
     * channel away from the cell's grey by [sat], then
     * stretch around mid-grey by [contrast]. Bounded,
     * hue-preserving, pure.
     */
    fun vivid(color: Int, sat: Float = 1.35f,
              contrast: Float = 1.18f): Int {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        val grey = (r * 0.30f + g * 0.59f + b * 0.11f)
        fun ch(v: Int): Int {
            val s = grey + (v - grey) * sat
            val c = 128f + (s - 128f) * contrast
            return c.toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(r) shl 16) or
            (ch(g) shl 8) or ch(b)
    }

    fun shade(color: Int, factor: Float): Int {
        val r = (((color shr 16) and 0xFF) * factor)
            .toInt().coerceIn(0, 255)
        val g = (((color shr 8) and 0xFF) * factor)
            .toInt().coerceIn(0, 255)
        val b = ((color and 0xFF) * factor)
            .toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /**
     * Unexplored dimming that keeps the hue (v6.4.0):
     * 0.62 factor toward a cool tint instead of the old
     * 0.45 grey mud, so unexplored country still reads
     * as desert/snow/forest, just darker.
     */
    fun unexplored(color: Int): Int {
        val r = (((color shr 16) and 0xFF) * 0.60f).toInt()
        val g = (((color shr 8) and 0xFF) * 0.62f).toInt()
        val b = (((color and 0xFF) * 0.72f) + 10f)
            .toInt().coerceAtMost(255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /**
     * Sample one cell: colour + identity in a single
     * pass. [patternScratch] is caller-owned (one per
     * thread) so parallel rows never share it.
     */
    fun sample(
        w: World, x: Int, z: Int, cell: Int,
        patternScratch: IntArray
    ): Cell {
        if (w.isEarth1to1) return earthSample(w, x, z, cell)
        if (w.isEarth) return templateSample(w, x, z, cell)
        if (w.generatorVersion >= 14 && !w.isDimension) {
            val pc = w.patternCenterInto(
                Math.floorDiv(x, GiantPattern.REGION),
                Math.floorDiv(z, GiantPattern.REGION),
                patternScratch
            )
            if (GiantPattern.mapCoverage(
                    x, z, cell, pc[0], pc[2]
                )
            ) {
                val display = w.displayBiomeAt(x, z)
                return Cell(
                    vivid(Blocks.color(Blocks.OBSIDIAN)),
                    display, w.parentBiomeOf(display, x, z)
                )
            }
        }
        val h = w.terrainHeight(x, z)
        val step = maxOf(2, cell)
        val hEast = w.terrainHeight(x + step, z)
        val hSouth = w.terrainHeight(x, z + step)
        var shadeF = hillshade(
            h, hEast, hSouth, w.seaLevel, step
        )
        // Contour line (v6.141.0): crossing a
        // 16-block height band darkens the cell,
        // so mountain tiers read at every zoom.
        if (h >= w.seaLevel &&
            (h / 16 != hEast / 16 || h / 16 != hSouth / 16)
        ) {
            shadeF *= 0.82f
        }
        if (h < w.seaLevel && !w.isDimension) {
            val display = w.displayBiomeAt(x, z)
            val parent = w.parentBiomeOf(display, x, z)
            // Reef / mangrove keep their identity in the
            // legend and highlight (v4.4.0 behaviour).
            val identity = if (
                parent == Survival.Biome.REEF ||
                parent == Survival.Biome.MANGROVE
            ) parent else null
            return Cell(
                vivid(shade(waterColor(h, w.seaLevel),
                    0.92f + (shadeF - 1f) * 0.4f)),
                identity, identity
            )
        }
        if (w.generatorVersion >= 15 && !w.isDimension) {
            val display = w.displayBiomeAt(x, z)
            val base = w.mapSurfaceColor(x, z, h, display)
            val mild = shadeF
            return Cell(
                vivid(shade(base, mild)),
                display, w.parentBiomeOf(display, x, z)
            )
        }
        // Legacy worlds / dimension: loaded top block,
        // else biome colour, same shading pipeline.
        val display = w.displayBiomeAt(x, z)
        val parent = w.parentBiomeOf(display, x, z)
        if (h < w.seaLevel) {
            return Cell(
                vivid(waterColor(h, w.seaLevel)), null, null
            )
        }
        if (w.isChunkLoaded(w.chunkXOf(x), w.chunkZOf(z))) {
            val b = w.topBlockAt(x, z)
            if (b != Blocks.AIR) {
                return Cell(
                    vivid(shade(Blocks.color(b), shadeF)),
                    display, parent
                )
            }
            return Cell(
                vivid(waterColor(h, w.seaLevel)), null, null
            )
        }
        if (h <= w.seaLevel + 1) {
            return Cell(
                vivid(shade(Blocks.color(Blocks.SAND), shadeF)),
                display, parent
            )
        }
        val base = when (w.biomeAt(x, z)) {
            Survival.Biome.DESERT -> Blocks.color(Blocks.SAND)
            Survival.Biome.SNOW -> Blocks.color(Blocks.SNOW)
            Survival.Biome.RAINFOREST ->
                Blocks.color(Blocks.RAIN_GRASS)
            Survival.Biome.MUSHROOM_ISLE ->
                Blocks.color(Blocks.MYCELIUM)
            Survival.Biome.VOLCANO -> Blocks.color(Blocks.BASALT)
            Survival.Biome.GLACIER -> Blocks.color(Blocks.ICE)
            Survival.Biome.CHERRY ->
                Blocks.color(Blocks.CHERRY_LEAVES)
            Survival.Biome.MAPLE ->
                Blocks.color(Blocks.MAPLE_LEAVES)
            Survival.Biome.CANYON ->
                Blocks.color(Blocks.SANDSTONE)
            else -> Blocks.color(Blocks.GRASS)
        }
        return Cell(vivid(shade(base, shadeF)), display, parent)
    }

    /**
     * Template-world cell (v6.11.0): real cartographic
     * rendering from the baked geographic grids --
     * coastline, glacier, rivers, black sand, land
     * cover, hillshade, contours. No biome identity:
     * template maps never show biome colour blocks,
     * distribution shares or biome highlight.
     */
    fun templateSample(
        w: World, x: Int, z: Int, cell: Int
    ): Cell {
        if (w.isBeijing) {
            // High-detail city map (v6.12.0): real
            // roads/buildings/water, no labels. At
            // coarse cells supersample 2x2 so roads
            // and footprints survive zooming out.
            val col = BeijingTemplate.columnAt(
                x, z, w.earthScale
            )
            if (cell < 8) {
                // Footprint/shoreline outline at fine
                // zoom (v6.13.0), still no labels.
                val outline = (
                    col.kind == BeijingTemplate.BUILDING ||
                        col.kind == BeijingTemplate.WATER
                    ) && BeijingTemplate.isEdge(
                        x, z, w.earthScale, col.kind
                    )
                val base = BeijingTemplate.mapColor(col)
                return Cell(
                    if (outline) shade(base, 0.72f) else base,
                    null, null
                )
            }
            val half = cell / 2
            var best = col
            for (dx in intArrayOf(-half, half)) {
                for (dz in intArrayOf(-half, half)) {
                    val c = BeijingTemplate.columnAt(
                        x + dx, z + dz, w.earthScale
                    )
                    // Buildings and roads win the cell.
                    if (c.kind == BeijingTemplate.BUILDING ||
                        (c.kind == BeijingTemplate.ROAD &&
                            best.kind == BeijingTemplate.GRASS)
                    ) {
                        best = c
                    }
                }
            }
            return Cell(
                BeijingTemplate.mapColor(best), null, null
            )
        }
        val scale = w.earthScale
        val code = EarthTemplate.codeAt(x, z, scale)
        val meters = EarthTemplate.metersAt(x, z, scale)
        val step = maxOf(2, cell)
        val metersE = EarthTemplate.metersAt(x + step, z, scale)
        val metersS = EarthTemplate.metersAt(x, z + step, scale)
        val shadeF = (1f + ((metersE - meters) +
            (metersS - meters)) / step * 0.0022f)
            .coerceIn(0.72f, 1.28f)
        val codeE = EarthTemplate.codeAt(x + step, z, scale)
        val codeS = EarthTemplate.codeAt(x, z + step, scale)
        val coast = (code == 0) != (codeE == 0) ||
            (code == 0) != (codeS == 0)
        val color = TemplateMap.colorFor(
            code, meters, shadeF,
            TemplateMap.isContour(meters, metersE), coast
        )
        return Cell(color, null, null)
    }

    /**
     * Earth 1:1 cell (v6.505.0): real elevation colour
     * + hillshade + depth-graded sea. Coarse cells
     * supersample-average elevation and land fraction
     * (LOD anti-aliasing) so coastlines and ranges
     * survive zooming out to the whole planet instead
     * of point-sample speckle. No main-world pattern,
     * legend identity or biome blocks (isolation).
     */
    fun earthSample(w: World, x: Int, z: Int, cell: Int): Cell {
        val n = when {
            cell >= 4096 -> 4
            cell >= 256 -> 3
            cell >= 32 -> 2
            else -> 1
        }
        var elevSum = 0f
        var land = 0
        var i = 0
        while (i < n) {
            var j = 0
            while (j < n) {
                val ox = if (n == 1) 0 else
                    (i * 2 - n + 1) * cell / (2 * n)
                val oz = if (n == 1) 0 else
                    (j * 2 - n + 1) * cell / (2 * n)
                val e = Earth1to1.elevAtLocal(x + ox, z + oz)
                elevSum += e
                if (e > 0f) land++
                j++
            }
            i++
        }
        val total = (n * n).toFloat()
        val elev = elevSum / total
        val landFrac = land / total
        val step = maxOf(2, cell)
        val eE = Earth1to1.elevAtLocal(x + step, z)
        val eS = Earth1to1.elevAtLocal(x, z + step)
        val shadeF = (1f + ((eE - elev) + (eS - elev)) /
            step * 0.35f).coerceIn(0.62f, 1.38f)
        if (landFrac < 0.5f && elev <= 0f) {
            val depth = (-elev).coerceIn(0f, 6000f) / 6000f
            val r = (0x3E + (0x0A - 0x3E) * depth).toInt()
            val g = (0x8E + (0x2A - 0x8E) * depth).toInt()
            val b = (0xC8 + (0x55 - 0xC8) * depth).toInt()
            val seaCol = (0xFF shl 24) or (r shl 16) or
                (g shl 8) or b
            return Cell(vivid(shade(seaCol, shadeF)), null, null)
        }
        // Same surface判定 as chunk generation
        // (v6.506.0): subtropical lowland is green,
        // only true desert boxes are sand-coloured.
        val lon = Earth1to1.lonAtLocal(x)
        val latDeg = Earth1to1.latAtLocal(z)
        val base = when (
            Earth1to1.surfaceKind(lon, latDeg, elev)
        ) {
            Earth1to1.SURF_SNOW -> 0xFFF2F4F6.toInt()
            Earth1to1.SURF_STONE -> 0xFF8A7A68.toInt()
            Earth1to1.SURF_DESERT -> 0xFFD6B26A.toInt()
            Earth1to1.SURF_SAND -> 0xFFE3D29B.toInt()
            else -> when {
                elev > 1200f -> 0xFF7D8A5A.toInt()
                kotlin.math.abs(latDeg) < 12.0 ->
                    0xFF1E5C2E.toInt()
                kotlin.math.abs(latDeg) > 60.0 ->
                    0xFF9AA88A.toInt()
                else -> 0xFF4E8A3E.toInt()
            }
        }
        // Mixed coast cell: blend toward sea by land
        // fraction so shorelines stay smooth at LOD.
        val mixed = if (landFrac in 0.01f..0.99f) {
            val seaCol = 0xFF2A6EA8.toInt()
            fun mix(a: Int, b: Int): Int =
                (a * landFrac + b * (1 - landFrac)).toInt()
            (0xFF shl 24) or
                (mix((base shr 16) and 0xFF,
                    (seaCol shr 16) and 0xFF) shl 16) or
                (mix((base shr 8) and 0xFF,
                    (seaCol shr 8) and 0xFF) shl 8) or
                mix(base and 0xFF, seaCol and 0xFF)
        } else base
        return Cell(vivid(shade(mixed, shadeF)), null, null)
    }

    /** Colour only (minimap): same pipeline as big map. */
    fun colorAt(
        w: World, x: Int, z: Int, cell: Int,
        patternScratch: IntArray
    ): Int = sample(w, x, z, cell, patternScratch).color

    /**
     * Highlight mask over a sampled grid (v6.4.0):
     * translucent solid fill where display OR parent
     * matches (derived biomes light with their parent),
     * transparent elsewhere. Pure array work -- tapping
     * a legend row never re-renders the base map.
     */
    fun highlightMask(
        grid: Grid, highlight: Survival.Biome
    ): IntArray {
        val hc = Ecology32.mapColor(highlight)
        val fill = (0xB4 shl 24) or (hc and 0x00FFFFFF)
        val want = (highlight.ordinal + 1).toByte()
        val out = IntArray(grid.cols * grid.rows)
        // Map highlight scan hoist (v6.272.0):
        // count once, no indices range.
        val outCount = out.size
        var i = -1
        while (++i < outCount) {
            if (grid.biomeIds[i] == want ||
                grid.parentIds[i] == want
            ) {
                out[i] = fill
            }
        }
        return out
    }

    /**
     * Legend shares counted from the grid's visible
     * crop (v6.4.0): percentages of exactly the cells
     * on screen, parent identity so fused plateau
     * country counts as its parent like the highlight.
     * Returns counts keyed by biome plus sea count.
     */
    fun distribution(
        grid: Grid,
        viewX0: Double, viewZ0: Double,
        viewX1: Double, viewZ1: Double
    ): Pair<Map<Survival.Biome, Int>, Int> {
        val counts = HashMap<Survival.Biome, Int>()
        var sea = 0
        // Entries, no array clone (v6.388.0).
        val values = Survival.Biome.entries
        for (r in 0 until grid.rows) {
            val wz = grid.worldZ(r)
            if (wz < viewZ0 || wz > viewZ1) continue
            for (c in 0 until grid.cols) {
                val wx = grid.worldX(c)
                if (wx < viewX0 || wx > viewX1) continue
                val id = grid.parentIds[r * grid.cols + c]
                if (id == SEA_ID) {
                    sea++
                } else {
                    val b = values[id.toInt() - 1]
                    counts[b] = (counts[b] ?: 0) + 1
                }
            }
        }
        return counts to sea
    }

    /**
     * Nice scale-bar length (v6.4.0): largest
     * 1/2/5 x 10^n block count whose on-screen width
     * fits [targetPx] at [scale] px per block.
     * Returns (blocks, widthPx).
     */
    fun scaleBar(scale: Float, targetPx: Float): Pair<Int, Float> {
        if (scale <= 0f || targetPx <= 0f) return 0 to 0f
        val maxBlocks = targetPx / scale
        val exp = floor(log10(maxBlocks.toDouble())).toInt()
        var best = 1
        for (e in exp - 1..exp + 1) {
            for (m in intArrayOf(1, 2, 5)) {
                val v = (m * 10.0.pow(e.toDouble())).toInt()
                if ((v >= 1 && v <= maxBlocks.toInt()) && v > best) {
                    best = v
                }
            }
        }
        return best to best * scale
    }

    /**
     * Marker label budget (v6.4.0 declutter): dots all
     * show, names only for the nearest few and only
     * when zoomed in enough to read them; info chips
     * fewer still. Pure, unit tested.
     */
    fun nameBudget(scale: Float): Int = when {
        scale >= 0.55f -> 16
        scale >= 0.25f -> 12
        scale >= 0.10f -> 6
        else -> 0
    }

    fun infoBudget(scale: Float): Int = when {
        scale >= 0.55f -> 8
        scale >= 0.25f -> 6
        else -> 0
    }

    /** Cell size for a scale with the grid budget cap. */
    fun cellFor(
        scale: Float, widthPx: Int, heightPx: Int,
        margin: Float, maxCells: Int
    ): Int {
        var cell = 1
        while (cell * scale < 2f && cell < 65536) cell *= 2
        while ((widthPx / scale * margin / cell) *
            (heightPx / scale * margin / cell) > maxCells &&
            cell < 131072
        ) {
            cell *= 2
        }
        return cell
    }

    /** Contrast span of a colour set (test guard). */
    fun luminanceSpan(colors: IntArray): Float {
        var lo = 1f
        var hi = 0f
        for (c in colors) {
            val l = (0.30f * ((c shr 16) and 0xFF) +
                0.59f * ((c shr 8) and 0xFF) +
                0.11f * (c and 0xFF)) / 255f
            if (l < lo) lo = l
            if (l > hi) hi = l
        }
        return if (colors.isEmpty()) 0f else abs(hi - lo)
    }
}
