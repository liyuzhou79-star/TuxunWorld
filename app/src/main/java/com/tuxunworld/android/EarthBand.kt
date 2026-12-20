package com.tuxunworld.android

/**
 * Sparse band storage for the whole-Earth 1:1
 * template (v6.507.0, vertical phase 1 foundation;
 * see hidden/EARTH-VERTICAL-AUDIT.md §4.1/§4.6).
 *
 * Earth-only: the main world keeps its flat
 * [ChunkColumn] table untouched, so main-world
 * saves/heights stay bit-identical. This column
 * covers y in [Earth1to1.MIN_Y, Earth1to1.MAX_Y]
 * (-11000..9000, true metres) as 157 lazily
 * allocated 128-high bands of eight 16-high
 * sections. A section is empty, a shared uniform
 * singleton (whole 16^3 one block id, stored as a
 * reference), or dense. That is what makes an
 * Everest column (8849) or a trench column
 * (-10935) resident at reference scale instead of
 * hundreds of packed sections: solid stone/water
 * stretches are uniform references, only surface /
 * seabed / strata interface sections are dense.
 *
 * Scope honesty: storage + generation (v6.507.0),
 * then snapshot / serialisation / exposed-face
 * extraction foundation (v6.510.0, EarthBandMesh.kt).
 * The playable Earth terrain still uses the
 * sqrt-compressed heights (old Earth saves keep
 * their terrain); lighting / vertical streaming /
 * render switch land next phases.
 */
class BandedChunkColumn {
    /** One 128-high band: eight 16-high sections. */
    class Band {
        val sections = arrayOfNulls<Section>(
            SECTIONS_PER_BAND
        )
    }

    /** Section state: shared uniform or dense. */
    sealed class Section {
        /** Whole section is [block]; shared. */
        class Uniform(val block: Int) : Section()

        /** Materialised cells, index as ChunkColumn. */
        class Dense(val cells: ShortArray) : Section()
    }

    private val bands = arrayOfNulls<Band>(BAND_COUNT)

    /** Highest non-air y per (lz, lx); MIN_Y-1 empty. */
    private val columnTops =
        IntArray(16 * 16) { Earth1to1.MIN_Y - 1 }

    @Volatile var editStamp: Int = 0
        private set

    fun bandCount(): Int {
        var n = 0
        for (b in bands) if (b != null) n++
        return n
    }

    fun sectionCount(): Int {
        var n = 0
        for (b in bands) {
            if (b == null) continue
            for (s in b.sections) if (s != null) n++
        }
        return n
    }

    fun uniformSectionCount(): Int {
        var n = 0
        for (b in bands) {
            if (b == null) continue
            for (s in b.sections) {
                if (s is Section.Uniform) n++
            }
        }
        return n
    }

    fun denseSectionCount(): Int =
        sectionCount() - uniformSectionCount()

    /**
     * Resident voxel bytes: dense sections at the
     * flat 8KB, uniform sections as one reference
     * (8B) plus the fixed band table. A solid
     * Everest/trench column stays in single-digit
     * KB, not the ~300KB packed estimate.
     */
    fun residentBytes(): Long {
        var bytes = BAND_COUNT * 8L + 16L * 16L * 4L
        for (b in bands) {
            if (b == null) continue
            bytes += SECTIONS_PER_BAND * 8L
            for (s in b.sections) {
                bytes += when (s) {
                    is Section.Dense ->
                        World.SECTION * 16L * 16L * 2L
                    is Section.Uniform -> 8L
                    null -> 0L
                }
            }
        }
        return bytes
    }

    fun columnTopY(lx: Int, lz: Int): Int =
        columnTops[lz * 16 + lx]

    /** Highest non-air y in the column, MIN_Y-1 empty. */
    fun actualTopY(): Int {
        var top = Earth1to1.MIN_Y - 1
        for (t in columnTops) if (t > top) top = t
        return top
    }

    private fun sectionAt(y: Int): Section? {
        val band = bands[bandSlot(y)] ?: return null
        return band.sections[sectionSlot(y)]
    }

    /** Read one cell; air outside the vertical range. */
    fun getLocal(lx: Int, y: Int, lz: Int): Int {
        if (y < Earth1to1.MIN_Y ||
            y > Earth1to1.MAX_Y
        ) {
            return Blocks.AIR
        }
        return when (val s = sectionAt(y)) {
            null -> Blocks.AIR
            is Section.Uniform -> s.block
            is Section.Dense -> s.cells[
                ((y and 15) shl 8) or (lz shl 4) or lx
            ].toInt()
        }
    }

    /**
     * Write one cell. Same-value writes into a
     * uniform section stay uniform (no
     * materialisation); a real change materialises
     * the section first, mirroring packed-section
     * unpack semantics. Out-of-range writes are
     * rejected, never wrapped.
     */
    fun setLocal(lx: Int, y: Int, lz: Int, block: Int) {
        if (block < 0 || block > Blocks.MAX_ID) return
        if (y < Earth1to1.MIN_Y ||
            y > Earth1to1.MAX_Y
        ) {
            return
        }
        val old = getLocal(lx, y, lz)
        if (old == block) return
        val dense = materialise(y)
        dense.cells[
            ((y and 15) shl 8) or (lz shl 4) or lx
        ] = block.toShort()
        editStamp++
        val col = (lz shl 4) or lx
        if (block != Blocks.AIR) {
            if (y > columnTops[col]) columnTops[col] = y
        } else if (y == columnTops[col]) {
            rescanColumnTop(lx, lz, y - 1)
        }
    }

    private fun rescanColumnTop(
        lx: Int, lz: Int, belowY: Int
    ) {
        var y = belowY
        while (y >= Earth1to1.MIN_Y) {
            if (getLocal(lx, y, lz) != Blocks.AIR) break
            // Skip whole empty/uniform-air stretches.
            val s = sectionAt(y)
            if (s == null ||
                (s is Section.Uniform &&
                    s.block == Blocks.AIR)
            ) {
                y = (Math.floorDiv(y, 16) shl 4) - 1
            } else {
                y--
            }
        }
        columnTops[lz * 16 + lx] =
            maxOf(y, Earth1to1.MIN_Y - 1)
    }

    /** Dense form of y's section, allocating as needed. */
    private fun materialise(y: Int): Section.Dense {
        val slot = bandSlot(y)
        val band = bands[slot]
            ?: Band().also { bands[slot] = it }
        val ss = sectionSlot(y)
        return when (val s = band.sections[ss]) {
            is Section.Dense -> s
            is Section.Uniform -> {
                val cells = ShortArray(
                    World.SECTION * 16 * 16
                )
                if (s.block != Blocks.AIR) {
                    cells.fill(s.block.toShort())
                }
                Section.Dense(cells).also {
                    band.sections[ss] = it
                }
            }
            null -> Section.Dense(
                ShortArray(World.SECTION * 16 * 16)
            ).also { band.sections[ss] = it }
        }
    }

    /**
     * Hang a whole section as shared uniform
     * [block] (generation fast path). Air frees the
     * section instead of storing uniform air.
     * [sectionY] is any y inside the section.
     */
    fun setUniformSection(sectionY: Int, block: Int) {
        if (block < 0 || block > Blocks.MAX_ID) return
        if (sectionY < Earth1to1.MIN_Y ||
            sectionY > Earth1to1.MAX_Y
        ) {
            return
        }
        val slot = bandSlot(sectionY)
        val ss = sectionSlot(sectionY)
        if (block == Blocks.AIR) {
            val band = bands[slot] ?: return
            if (band.sections[ss] != null) {
                band.sections[ss] = null
                editStamp++
                refreshTopsAfterFree(sectionY)
            }
            return
        }
        val band = bands[slot]
            ?: Band().also { bands[slot] = it }
        val old = band.sections[ss]
        if (old is Section.Uniform &&
            old.block == block
        ) {
            return
        }
        band.sections[ss] = uniformOf(block)
        editStamp++
        val top = (Math.floorDiv(sectionY, 16) shl 4) + 15
        val capped = minOf(top, Earth1to1.MAX_Y)
        for (i in columnTops.indices) {
            if (capped > columnTops[i]) {
                columnTops[i] = capped
            }
        }
    }

    private fun refreshTopsAfterFree(sectionY: Int) {
        val base = Math.floorDiv(sectionY, 16) shl 4
        for (lz in 0 until 16) {
            for (lx in 0 until 16) {
                val col = (lz shl 4) or lx
                if (columnTops[col] in base..base + 15) {
                    rescanColumnTop(lx, lz, base - 1)
                }
            }
        }
    }

    /**
     * Fill one local column range with [block],
     * section by section. Ranges clamp to the
     * vertical range; uniform sections the fill
     * fully covers stay/turn uniform via
     * [compact] afterwards (generation uses the
     * section-level path, this is the edit path).
     */
    fun fillColumn(
        lx: Int, lz: Int,
        fromY: Int, toY: Int, block: Int
    ) {
        if (block < 0 || block > Blocks.MAX_ID) return
        val lo = maxOf(Earth1to1.MIN_Y, fromY)
        val hi = minOf(Earth1to1.MAX_Y, toY)
        if (lo > hi) return
        var y = lo
        while (y <= hi) {
            val sectionEnd = minOf(
                hi, (Math.floorDiv(y, 16) shl 4) + 15
            )
            val s = sectionAt(y)
            if (s is Section.Uniform &&
                s.block == block
            ) {
                y = sectionEnd + 1
                continue
            }
            val dense = materialise(y)
            var yy = y
            while (yy <= sectionEnd) {
                dense.cells[
                    ((yy and 15) shl 8) or (lz shl 4) or lx
                ] = block.toShort()
                yy++
            }
            editStamp++
            y = sectionEnd + 1
        }
        val col = (lz shl 4) or lx
        if (block != Blocks.AIR) {
            if (hi > columnTops[col]) columnTops[col] = hi
        } else if (columnTops[col] in lo..hi) {
            rescanColumnTop(lx, lz, lo - 1)
        }
    }

    /**
     * Collapse dense sections that are one block
     * throughout back to the shared uniform
     * singleton; free all-air sections and empty
     * bands. Representation only: cell values,
     * tops and editStamp are untouched.
     */
    fun compact() {
        for (bi in bands.indices) {
            val band = bands[bi] ?: continue
            var any = false
            for (ss in band.sections.indices) {
                val s = band.sections[ss] ?: continue
                if (s is Section.Dense) {
                    val first = s.cells[0].toInt()
                    var uniform = true
                    for (v in s.cells) {
                        if (v.toInt() != first) {
                            uniform = false
                            break
                        }
                    }
                    band.sections[ss] = when {
                        !uniform -> s
                        first == Blocks.AIR -> null
                        else -> uniformOf(first)
                    }
                }
                if (band.sections[ss] != null) any = true
            }
            if (!any) bands[bi] = null
        }
    }

    /** One section of an immutable snapshot. */
    class SnapshotSection(
        val sectionBaseY: Int,
        val uniformBlock: Int,
        val cells: ShortArray?
    )

    /**
     * Immutable snapshot (v6.510.0): dense sections
     * deep-copied, uniform sections by block id, so
     * later edits to this column never leak into a
     * snapshot being meshed/serialised off-thread.
     */
    class Snapshot(
        val sections: List<SnapshotSection>,
        val columnTops: IntArray,
        val editStamp: Int
    ) {
        private val byBase: Map<Int, SnapshotSection> =
            sections.associateBy { it.sectionBaseY }

        fun getLocal(lx: Int, y: Int, lz: Int): Int {
            if (y < Earth1to1.MIN_Y ||
                y > Earth1to1.MAX_Y
            ) return Blocks.AIR
            val base = Math.floorDiv(y, 16) shl 4
            val s = byBase[base] ?: return Blocks.AIR
            val cells = s.cells
                ?: return s.uniformBlock
            return cells[
                ((y and 15) shl 8) or (lz shl 4) or lx
            ].toInt()
        }

        fun columnTopY(lx: Int, lz: Int): Int =
            columnTops[lz * 16 + lx]
    }

    fun snapshot(): Snapshot {
        val out = ArrayList<SnapshotSection>()
        for (bi in bands.indices) {
            val band = bands[bi] ?: continue
            val bandBase = bandBaseY(bi + MIN_BAND)
            for (ss in band.sections.indices) {
                val s = band.sections[ss] ?: continue
                val base = bandBase + ss * 16
                when (s) {
                    is Section.Uniform -> out.add(
                        SnapshotSection(base, s.block, null)
                    )
                    is Section.Dense -> out.add(
                        SnapshotSection(
                            base, -1, s.cells.copyOf()
                        )
                    )
                }
            }
        }
        return Snapshot(
            out, columnTops.copyOf(), editStamp
        )
    }

    companion object {
        const val BAND_HEIGHT = 128
        const val SECTIONS_PER_BAND = BAND_HEIGHT / 16

        /** floorDiv(MIN_Y, 128) = -86. */
        val MIN_BAND: Int =
            Math.floorDiv(Earth1to1.MIN_Y, BAND_HEIGHT)

        /** floorDiv(MAX_Y, 128) = 70. */
        val MAX_BAND: Int =
            Math.floorDiv(Earth1to1.MAX_Y, BAND_HEIGHT)

        /** 157 band slots for -11000..9000. */
        val BAND_COUNT: Int = MAX_BAND - MIN_BAND + 1

        fun bandOf(y: Int): Int =
            Math.floorDiv(y, BAND_HEIGHT)

        fun bandBaseY(band: Int): Int =
            band * BAND_HEIGHT

        private fun bandSlot(y: Int): Int =
            bandOf(y) - MIN_BAND

        private fun sectionSlot(y: Int): Int =
            Math.floorDiv(y, 16) -
                bandOf(y) * SECTIONS_PER_BAND

        // Shared uniform singletons, one per block
        // id, allocated on first use: a thousand
        // stone sections are one object.
        private val uniforms =
            arrayOfNulls<Section.Uniform>(
                Blocks.MAX_ID + 1
            )

        fun uniformOf(block: Int): Section.Uniform {
            uniforms[block]?.let { return it }
            synchronized(uniforms) {
                uniforms[block]?.let { return it }
                val u = Section.Uniform(block)
                uniforms[block] = u
                return u
            }
        }
    }
}

/**
 * Generate one Earth chunk column at true 1:1
 * heights into sparse band storage (v6.507.0).
 * Section-level decisions only: sections wholly
 * inside the stone body hang as shared uniform
 * STONE, wholly-underwater sections as uniform
 * WATER, air sections are never allocated, and
 * only sections containing a surface / seabed /
 * strata interface are filled cell by cell.
 * Cost and residency therefore do not grow with
 * column height (Everest and trench columns cost
 * the same order as a plain).
 *
 * [heightAt] returns the true surface y (metres,
 * sea = 0) per local column and [surfaceAt] the
 * surface block; both are injected so tests can
 * pin Everest/trench columns without L0 data and
 * the next phase can feed finer elevation packs.
 * Bedrock lines MIN_Y. No main-world structures,
 * villages or trees here (isolation A; trees and
 * the city overlay join when rendering switches).
 */
fun generateEarthBandColumn(
    heightAt: (lx: Int, lz: Int) -> Int,
    surfaceAt: (lx: Int, lz: Int, hi: Int) -> Int
): BandedChunkColumn {
    val data = BandedChunkColumn()
    val his = IntArray(16 * 16)
    var minHi = Int.MAX_VALUE
    var maxHi = Int.MIN_VALUE
    for (lz in 0 until 16) {
        for (lx in 0 until 16) {
            val hi = heightAt(lx, lz).coerceIn(
                Earth1to1.MIN_Y + 1, Earth1to1.MAX_Y
            )
            his[lz * 16 + lx] = hi
            if (hi < minHi) minHi = hi
            if (hi > maxHi) maxHi = hi
        }
    }
    val topNeeded = maxOf(maxHi, 0)
    var sectionBase =
        Math.floorDiv(Earth1to1.MIN_Y, 16) shl 4
    while (sectionBase <= topNeeded) {
        val sectionTop = sectionBase + 15
        when {
            // Wholly below every column's dirt band:
            // solid stone (bedrock row handled dense
            // in the bottom section below).
            sectionTop < minHi - 3 &&
                sectionBase > Earth1to1.MIN_Y ->
                data.setUniformSection(
                    sectionBase, Blocks.STONE
                )
            // Wholly underwater and above every
            // seabed: solid water.
            sectionBase > maxHi && sectionTop <= 0 ->
                data.setUniformSection(
                    sectionBase, Blocks.WATER
                )
            // Interface section: fill cell by cell.
            else -> {
                for (lz in 0 until 16) {
                    for (lx in 0 until 16) {
                        val hi = his[lz * 16 + lx]
                        var y = maxOf(
                            sectionBase, Earth1to1.MIN_Y
                        )
                        val yEnd = minOf(
                            sectionTop, Earth1to1.MAX_Y
                        )
                        while (y <= yEnd) {
                            val block = when {
                                y == Earth1to1.MIN_Y ->
                                    Blocks.BEDROCK
                                y < hi - 3 -> Blocks.STONE
                                y < hi -> Blocks.DIRT
                                y == hi -> surfaceAt(
                                    lx, lz, hi
                                )
                                y <= 0 -> Blocks.WATER
                                else -> Blocks.AIR
                            }
                            if (block != Blocks.AIR) {
                                data.setLocal(
                                    lx, y, lz, block
                                )
                            }
                            y++
                        }
                    }
                }
            }
        }
        sectionBase += 16
    }
    data.compact()
    return data
}
