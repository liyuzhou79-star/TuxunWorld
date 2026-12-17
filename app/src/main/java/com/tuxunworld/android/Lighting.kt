package com.tuxunworld.android

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * True voxel lighting (v4.0.0, roadmap stage 6).
 *
 * Two independent 0..15 channels per cell, computed on the
 * meshing worker over the chunk snapshot region (centre
 * chunk plus the one-cell border, 18 x (topY+3) x 18):
 *
 *  - Sky light is seeded from the top of every column
 *    (air/glass/shapes pass it whole, leaves and water
 *    shave it, opaque blocks cut it off) and then floods
 *    six ways into cave mouths and under roofs, losing
 *    [opacity] per entered cell.
 *  - Block light is seeded by emissive blocks (torch,
 *    campfire, lantern, lava, ember, star gate, signal
 *    lamp) and by the external light sources collected
 *    from the surrounding 3x3 chunks, which enter the
 *    region at the border with their remaining level, so
 *    light crosses chunk borders. It floods the same way
 *    and never passes an opaque cell: no more torch glow
 *    through walls.
 *
 * The field is applied to the finished mesh (both the
 * Kotlin and the C++ mesher paths share this step, so the
 * native golden output is unchanged): every face samples
 * the light of the cell in front of it, every corner
 * averages the four cells around the corner in that
 * plane (smooth lighting), and the result multiplies the
 * existing face shade x AO x leaf tint. The field is
 * discarded after meshing; nothing is stored in saves.
 * Edits remesh the touched chunks (emissive edits the
 * whole 3x3 ring), so adding or removing a light source
 * takes effect through the recompute: incremental at
 * chunk granularity, no resident world light table.
 *
 * Rules concept (dual-channel 0..15 flood fill) follows
 * the general voxel-lighting model also used by Luanti
 * (LGPL-2.1+); this implementation is original, no code
 * was copied. See CREDITS.md.
 */
object Lighting {

    /** Lighting tiers, matching Perf.LIGHTING_LABELS. */
    const val TIER_OFF = 0
    const val TIER_BASIC = 1
    const val TIER_FINE = 2

    /** Region width/depth: chunk plus one border cell. */
    const val REGION = World.CHUNK + 2

    /** Sun shadow map (fine tier): size and world radius. */
    const val SHADOW_MAP_SIZE = 1024
    const val SHADOW_RADIUS = 72f
    const val SHADOW_PCF_TAPS = 9

    /**
     * Light cost of entering a cell of block [b]:
     * 1 = clear (air, glass, ice, shapes, decorations),
     * 2 = leaves and fluids, 15 = opaque (blocks light).
     */
    fun opacity(b: Int): Int = when {
        b == Blocks.LEAVES || b == Blocks.LEAVES_DARK ||
            b == Blocks.LEAVES_LIGHT ||
            b == Blocks.CHERRY_LEAVES ||
            b == Blocks.MAPLE_LEAVES -> 2
        WaterFlow.isWater(b) || Fluid.isLava(b) ||
            b == Blocks.WATERFALL -> 2
        b == Blocks.AIR || Blocks.isTransparent(b) -> 1
        else -> 15
    }

    /** True when light cannot enter a cell of block [b]. */
    inline fun isOpaque(b: Int): Boolean = opacity(b) >= 15

    /** Block-light level emitted by block [b], 0 = none. */
    fun emission(b: Int): Int = when {
        b == Blocks.CAMPFIRE -> 15
        Fluid.isLava(b) -> if (b == Blocks.LAVA) 15 else 13
        b == Blocks.TORCH -> 14
        Building.isLantern(b) -> 14
        Blocks.isStarGate(b) -> 14
        b == Blocks.EMBER_BLOCK -> 13
        b == Blocks.SIGNAL_LAMP_ON -> 13
        b == Blocks.EMBER_ORE -> 9
        // Newer ores glow faintly (v6.64.0).
        b == Blocks.AZURE_ORE -> 5
        b == Blocks.STARLIGHT_ORE -> 8
        b == Blocks.JADE_ORE -> 5
        b == Blocks.YAO_DIAMOND_ORE -> 10
        b == Blocks.CRYSTAL -> 7
        b == Blocks.GLOW_MUSHROOM -> 8
        b == Blocks.GLOW_BLOOM -> 6
        // Template city night (v6.26.0): street lamps
        // and shop signs really glow. Both are model
        // blocks the main world never generates and
        // the bag never offers, so this only lights
        // template cities.
        b == Blocks.LAMP_POST -> 13
        b == Blocks.SIGN_BLOCK -> 9
        else -> 0
    }

    // Light curves: level 15 -> 1, level 0 -> 0, mid
    // levels pulled down so caves and torch falloff read
    // as real gradients instead of a linear wash.
    private val SKY_CURVE = FloatArray(16) {
        (it / 15f).pow(1.35f)
    }
    private val BLOCK_CURVE = FloatArray(16) {
        (it / 15f).pow(1.2f) * 1.08f
    }

    private fun curve(table: FloatArray, level: Float): Float {
        val l = level.coerceIn(0f, 15f)
        val i = l.toInt()
        if (i >= 15) return table[15]
        val f = l - i
        return table[i] + (table[i + 1] - table[i]) * f
    }

    /** Ambient floor so unlit caves are dark, not void. */
    inline fun ambient(tier: Int): Float =
        if (tier >= TIER_FINE) 0.12f else 0.16f

    /**
     * Shade multiplier for average sky/block levels at
     * [tier]. Off tier is exactly 1 (old look untouched).
     * The brighter channel wins, so a torch at noon does
     * not double-brighten the surface, while a torch in a
     * cave lifts its surroundings to near-surface levels.
     */
    fun factor(skyAvg: Float, blockAvg: Float, tier: Int): Float {
        if (tier <= TIER_OFF) return 1f
        val lit = max(
            curve(SKY_CURVE, skyAvg),
            curve(BLOCK_CURVE, blockAvg)
        )
        val a = ambient(tier)
        return min(1.12f, a + (1f - a) * lit)
    }

    /**
     * Shadow strength for the fine tier from sun height
     * (-1..1) and weather dimming (0..1): full in clear
     * daylight, fading at dawn/dusk, off at night and
     * under heavy overcast.
     */
    fun shadowStrength(sunSin: Float, skyDim: Float): Float {
        val day = ((sunSin - 0.02f) / 0.35f).coerceIn(0f, 1f)
        val clear = ((skyDim - 0.55f) / 0.45f).coerceIn(0f, 1f)
        return 0.55f * day * clear
    }

    /** One chunk region's computed light field. */
    class Field(
        val topY: Int,
        val blocks: ShortArray,
        val sky: ByteArray,
        val block: ByteArray,
        /** Per-cell opacity, precomputed for propagation. */
        val opacities: ByteArray = ByteArray(blocks.size)
    ) {
        /** Index of local cell (lx/lz -1..16, y -1..topY+1). */
        inline fun index(lx: Int, y: Int, lz: Int): Int =
            ((y + 1) * REGION + (lz + 1)) * REGION + (lx + 1)

        fun blockAt(lx: Int, y: Int, lz: Int): Int =
            blocks[index(
                lx.coerceIn(-1, World.CHUNK),
                y.coerceIn(-1, topY + 1),
                lz.coerceIn(-1, World.CHUNK)
            )].toInt()

        fun skyAt(lx: Int, y: Int, lz: Int): Int =
            sky[index(
                lx.coerceIn(-1, World.CHUNK),
                y.coerceIn(-1, topY + 1),
                lz.coerceIn(-1, World.CHUNK)
            )].toInt()

        fun blockLightAt(lx: Int, y: Int, lz: Int): Int =
            block[index(
                lx.coerceIn(-1, World.CHUNK),
                y.coerceIn(-1, topY + 1),
                lz.coerceIn(-1, World.CHUNK)
            )].toInt()

        fun opacityAt(lx: Int, y: Int, lz: Int): Int =
            opacities[index(
                lx.coerceIn(-1, World.CHUNK),
                y.coerceIn(-1, topY + 1),
                lz.coerceIn(-1, World.CHUNK)
            )].toInt()
    }

    /**
     * Compute the light field for the chunk whose origin
     * is ([x0], [z0]). [get] answers world block
     * coordinates inside the region (centre plus border);
     * [external] holds flat (x, y, z, scale) light sources
     * from the surrounding chunks, as collected for the
     * old torch glow.
     */
    fun compute(
        get: (Int, Int, Int) -> Int,
        x0: Int, z0: Int, topY: Int,
        external: FloatArray
    ): Field {
        val height = topY + 3
        val cells = REGION * height * REGION
        val blocks = ShortArray(cells)
        val sky = ByteArray(cells)
        val block = ByteArray(cells)
        val opacities = ByteArray(cells)
        // Snapshot the region once: propagation and corner
        // sampling then read plain arrays.
        var at = 0
        for (y in -1..topY + 1) {
            for (lz in -1..World.CHUNK) {
                for (lx in -1..World.CHUNK) {
                    val b = get(x0 + lx, y, z0 + lz)
                    blocks[at] = b.toShort()
                    opacities[at] = opacity(b).toByte()
                    at++
                }
            }
        }
        val field = Field(topY, blocks, sky, block, opacities)
        seedSky(field)
        seedBlock(field, x0, z0, external)
        propagate(field, sky)
        propagate(field, block)
        return field
    }

    private fun seedSky(field: Field) {
        val topY = field.topY
        for (lz in -1..World.CHUNK) {
            for (lx in -1..World.CHUNK) {
                var level = 15
                for (y in topY + 1 downTo -1) {
                    val idx = field.index(lx, y, lz)
                    val op = field.opacities[idx].toInt()
                    if (op >= 15) break
                    if (op > 1) level = max(0, level - (op - 1))
                    if (level > 0) {
                        field.sky[idx] = level.toByte()
                    }
                    if (level == 0) break
                }
            }
        }
    }

    private fun seedBlock(
        field: Field, x0: Int, z0: Int, external: FloatArray
    ) {
        // Emissive blocks inside the region.
        // Light seed scan hoist (v6.268.0):
        // count once, no indices range.
        val blockCount = field.blocks.size
        var idx = -1
        while (++idx < blockCount) {
            val e = emission(field.blocks[idx].toInt())
            if (e > field.block[idx].toInt()) {
                field.block[idx] = e.toByte()
            }
        }
        // External sources (3x3 chunk collection): inside
        // sources reinforce their cell, outside sources
        // enter at the border with the level they have
        // left after the outside steps.
        var at = 0
        while (at + 4 <= external.size) {
            val wx = floor(external[at]).toInt()
            val wy = floor(external[at + 1]).toInt()
            val wz = floor(external[at + 2]).toInt()
            val scale = external[at + 3]
            at += 4
            var level = (14f * scale).roundToInt()
                .coerceIn(0, 15)
            if (level <= 0) continue
            val lx = wx - x0
            val lz = wz - z0
            val cx = lx.coerceIn(-1, World.CHUNK)
            val cy = wy.coerceIn(-1, field.topY + 1)
            val cz = lz.coerceIn(-1, World.CHUNK)
            level -= abs(lx - cx) + abs(wy - cy) + abs(lz - cz)
            if (level <= 0) continue
            val idx = field.index(cx, cy, cz)
            if (isOpaque(field.blocks[idx].toInt()) &&
                emission(field.blocks[idx].toInt()) == 0
            ) {
                continue
            }
            if (level > field.block[idx].toInt()) {
                field.block[idx] = level.toByte()
            }
        }
    }

    /**
     * Six-way flood fill of one channel: a neighbour
     * takes the current level minus its own opacity,
     * only ever rising, so the queue drains. Only
     * boundary seeds enter the queue: a lit cell whose
     * neighbours would all stay as they are (open sky
     * interior, most of the region) never propagates,
     * which keeps the per-chunk cost near the cave
     * mouths, roof edges and light sources instead of
     * the whole air volume.
     */
    private fun propagate(field: Field, channel: ByteArray) {
        val topY = field.topY
        val opacities = field.opacities
        var queue = IntArray(4096)
        var head = 0
        var tail = 0
        // Seed queue: lit cells that can improve a
        // neighbour. Coordinates pack as
        // (lx+1) | (y+1)<<5 | (lz+1)<<15.
        for (y in -1..topY + 1) {
            for (lz in -1..World.CHUNK) {
                var idx = field.index(-1, y, lz)
                for (lx in -1..World.CHUNK) {
                    val cur = channel[idx].toInt()
                    if (cur > 1) {
                        val improves =
                            (lx > -1 && cur - opacities[idx - 1] >
                                channel[idx - 1]) ||
                            (lx < World.CHUNK &&
                                cur - opacities[idx + 1] >
                                channel[idx + 1]) ||
                            (lz > -1 &&
                                cur - opacities[idx - REGION] >
                                channel[idx - REGION]) ||
                            (lz < World.CHUNK &&
                                cur - opacities[idx + REGION] >
                                channel[idx + REGION]) ||
                            (y > -1 &&
                                cur - opacities[
                                    idx - REGION * REGION] >
                                channel[idx - REGION * REGION]) ||
                            (y < topY + 1 &&
                                cur - opacities[
                                    idx + REGION * REGION] >
                                channel[idx + REGION * REGION])
                        if (improves) {
                            if (tail == queue.size) {
                                queue = queue.copyOf(queue.size * 2)
                            }
                            queue[tail++] = (lx + 1) or
                                ((y + 1) shl 5) or
                                ((lz + 1) shl 15)
                        }
                    }
                    idx++
                }
            }
        }
        while (head < tail) {
            val packed = queue[head++]
            val lx = (packed and 31) - 1
            val y = ((packed shr 5) and 1023) - 1
            val lz = (packed shr 15) - 1
            val idx = field.index(lx, y, lz)
            val cur = channel[idx].toInt()
            if (cur <= 1) continue
            if (tail + 6 > queue.size) {
                val grown = IntArray(queue.size * 2)
                queue.copyInto(grown, 0, head, tail)
                tail -= head
                head = 0
                queue = grown
            }
            if (lx > -1) {
                val n = idx - 1
                val want = cur - opacities[n]
                if (want > channel[n]) {
                    channel[n] = want.toByte()
                    queue[tail++] = packed - 1
                }
            }
            if (lx < World.CHUNK) {
                val n = idx + 1
                val want = cur - opacities[n]
                if (want > channel[n]) {
                    channel[n] = want.toByte()
                    queue[tail++] = packed + 1
                }
            }
            if (lz > -1) {
                val n = idx - REGION
                val want = cur - opacities[n]
                if (want > channel[n]) {
                    channel[n] = want.toByte()
                    queue[tail++] = packed - (1 shl 15)
                }
            }
            if (lz < World.CHUNK) {
                val n = idx + REGION
                val want = cur - opacities[n]
                if (want > channel[n]) {
                    channel[n] = want.toByte()
                    queue[tail++] = packed + (1 shl 15)
                }
            }
            if (y > -1) {
                val n = idx - REGION * REGION
                val want = cur - opacities[n]
                if (want > channel[n]) {
                    channel[n] = want.toByte()
                    queue[tail++] = packed - (1 shl 5)
                }
            }
            if (y < topY + 1) {
                val n = idx + REGION * REGION
                val want = cur - opacities[n]
                if (want > channel[n]) {
                    channel[n] = want.toByte()
                    queue[tail++] = packed + (1 shl 5)
                }
            }
        }
    }

    /**
     * Apply [field] to a finished mesh at [tier]: each
     * vertex shade is multiplied by the smooth light
     * factor at its corner. Vertex positions are
     * chunk-local (0..16), matching the field region.
     */
    fun apply(mesh: ChunkMesher.MeshData, field: Field, tier: Int) {
        if (tier <= TIER_OFF) return
        applyPass(mesh.opaque, field, tier)
        applyPass(mesh.trans, field, tier)
    }

    private fun applyPass(
        data: FloatArray, field: Field, tier: Int
    ) {
        val vf = ChunkMesher.VERTEX_FLOATS
        val ff = ChunkMesher.FACE_FLOATS
        var face = 0
        while (face + ff <= data.size) {
            // Face normal from corners 0,1,2.
            val ax = data[face]
            val ay = data[face + 1]
            val az = data[face + 2]
            val e1x = data[face + vf] - ax
            val e1y = data[face + vf + 1] - ay
            val e1z = data[face + vf + 2] - az
            val e2x = data[face + 2 * vf] - ax
            val e2y = data[face + 2 * vf + 1] - ay
            val e2z = data[face + 2 * vf + 2] - az
            var nx = e1y * e2z - e1z * e2y
            var ny = e1z * e2x - e1x * e2z
            var nz = e1x * e2y - e1y * e2x
            val anx = abs(nx)
            val any = abs(ny)
            val anz = abs(nz)
            // Snap to the dominant axis: every emitted
            // face is axis-aligned.
            when {
                anx >= any && anx >= anz -> {
                    nx = if (nx < 0f) -1f else 1f
                    ny = 0f; nz = 0f
                }
                any >= anz -> {
                    ny = if (ny < 0f) -1f else 1f
                    nx = 0f; nz = 0f
                }
                else -> {
                    nz = if (nz < 0f) -1f else 1f
                    nx = 0f; ny = 0f
                }
            }
            // Unique corners are vertex slots 0,1,2,5
            // (emission order 0,1,2,0,2,3); duplicates
            // copy the same factor.
            val f0 = cornerFactor(data, face, nx, ny, nz, field, tier)
            val f1 = cornerFactor(
                data, face + vf, nx, ny, nz, field, tier
            )
            val f2 = cornerFactor(
                data, face + 2 * vf, nx, ny, nz, field, tier
            )
            val f3 = cornerFactor(
                data, face + 5 * vf, nx, ny, nz, field, tier
            )
            data[face + 5] *= f0
            data[face + vf + 5] *= f1
            data[face + 2 * vf + 5] *= f2
            data[face + 3 * vf + 5] *= f0
            data[face + 4 * vf + 5] *= f2
            data[face + 5 * vf + 5] *= f3
            face += ff
        }
    }

    /**
     * Smooth light factor at one face corner: average
     * sky/block over the non-opaque cells touching the
     * corner in the plane in front of the face.
     */
    private fun cornerFactor(
        data: FloatArray, at: Int,
        nx: Float, ny: Float, nz: Float,
        field: Field, tier: Int
    ): Float {
        val px = data[at]
        val py = data[at + 1]
        val pz = data[at + 2]
        // Sample point a quarter cell in front of the
        // face: cube faces land in the neighbour cell,
        // shape-box faces in their own cell's air.
        val sx = px + nx * 0.25f
        val sy = py + ny * 0.25f
        val sz = pz + nz * 0.25f
        val cx = floor(sx).toInt()
        val cy = floor(sy).toInt()
        val cz = floor(sz).toInt()
        // Tangent cell pairs around the corner; on the
        // normal axis both entries collapse to the sample
        // cell, so the four combos stay in-plane.
        val x0 = if (nx != 0f) cx else floor(px - 0.25f).toInt()
        val x1 = if (nx != 0f) cx else floor(px + 0.25f).toInt()
        val y0 = if (ny != 0f) cy else floor(py - 0.25f).toInt()
        val y1 = if (ny != 0f) cy else floor(py + 0.25f).toInt()
        val z0 = if (nz != 0f) cz else floor(pz - 0.25f).toInt()
        val z1 = if (nz != 0f) cz else floor(pz + 0.25f).toInt()
        var skySum = 0
        var blockSum = 0
        var count = 0
        for (iy in 0..1) {
            val yy = if (iy == 0) y0 else y1
            for (iz in 0..1) {
                val zz = if (iz == 0) z0 else z1
                for (ix in 0..1) {
                    val xx = if (ix == 0) x0 else x1
                    if (field.opacityAt(xx, yy, zz) >= 15) {
                        continue
                    }
                    skySum += field.skyAt(xx, yy, zz)
                    blockSum += field.blockLightAt(xx, yy, zz)
                    count++
                }
            }
        }
        if (count == 0) {
            return factor(
                field.skyAt(cx, cy, cz).toFloat(),
                field.blockLightAt(cx, cy, cz).toFloat(),
                tier
            )
        }
        // Duplicate tangent entries (fractional shape
        // corners) weight their cell twice; that is the
        // intended smooth falloff, not a bug.
        return factor(
            skySum.toFloat() / count,
            blockSum.toFloat() / count,
            tier
        )
    }
}
