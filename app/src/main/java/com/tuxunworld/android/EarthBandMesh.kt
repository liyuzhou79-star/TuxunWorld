package com.tuxunworld.android

import java.io.ByteArrayOutputStream

/**
 * Band snapshot serialisation + exposed-face
 * extraction (v6.510.0, vertical phase 2 foundation).
 *
 * Snapshot bytes (TWBS1): magic "TWBS1\n", int32 BE
 * section count, then per section int32 BE baseY,
 * int8 kind (0 uniform / 1 dense); uniform stores
 * int16 BE block, dense stores RLE runs
 * (int16 BE block, int16 BE run) covering 4096
 * cells. Column tops follow as 256 int16 BE
 * (top - MIN_Y + 1, 0 = empty). Any malformation
 * rejects the whole snapshot (null): a half column
 * meshed against air would show a false cliff.
 *
 * Face extraction is windowed and capped so an
 * Everest column costs by the visible y-window,
 * never by total column height. Rendering /
 * streaming switch over in a later phase; nothing
 * here touches the playable sqrt terrain, the main
 * world, or the fragment shader.
 */
object EarthBandMesh {
    /** Face directions: -x +x -y +y -z +z. */
    const val DIR_NX = 0
    const val DIR_PX = 1
    const val DIR_NY = 2
    const val DIR_PY = 3
    const val DIR_NZ = 4
    const val DIR_PZ = 5

    class BandFace(
        val x: Int, val y: Int, val z: Int,
        val dir: Int, val block: Int
    )

    fun serialize(
        snap: BandedChunkColumn.Snapshot
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun i32(v: Int) {
            out.write(v shr 24); out.write(v shr 16)
            out.write(v shr 8); out.write(v)
        }
        fun i16(v: Int) {
            out.write(v shr 8); out.write(v)
        }
        out.write("TWBS1\n".toByteArray())
        i32(snap.sections.size)
        for (s in snap.sections) {
            i32(s.sectionBaseY)
            val cells = s.cells
            if (cells == null) {
                out.write(0); i16(s.uniformBlock)
            } else {
                out.write(1)
                var i = 0
                while (i < cells.size) {
                    val v = cells[i].toInt()
                    var run = 1
                    while (i + run < cells.size &&
                        cells[i + run].toInt() == v &&
                        run < 32767
                    ) run++
                    i16(v); i16(run)
                    i += run
                }
            }
        }
        for (top in snap.columnTops) {
            i16(top - Earth1to1.MIN_Y + 1)
        }
        return out.toByteArray()
    }

    fun deserialize(
        bytes: ByteArray
    ): BandedChunkColumn.Snapshot? {
        var o = 0
        fun need(n: Int): Boolean = o + n <= bytes.size
        fun i32(): Int {
            val v = ((bytes[o].toInt() and 0xFF) shl 24) or
                ((bytes[o + 1].toInt() and 0xFF) shl 16) or
                ((bytes[o + 2].toInt() and 0xFF) shl 8) or
                (bytes[o + 3].toInt() and 0xFF)
            o += 4; return v
        }
        fun i16(): Int {
            val v = ((bytes[o].toInt() and 0xFF) shl 8) or
                (bytes[o + 1].toInt() and 0xFF)
            o += 2
            return if (v >= 32768) v - 65536 else v
        }
        val magic = "TWBS1\n"
        if (bytes.size < 10) return null
        for (i in magic.indices) {
            if (bytes[i] != magic[i].code.toByte()) {
                return null
            }
        }
        o = 6
        val count = i32()
        if (count !in 0..4096) return null
        val sections = ArrayList<
            BandedChunkColumn.SnapshotSection>(count)
        val seen = HashSet<Int>()
        repeat(count) {
            if (!need(5)) return null
            val base = i32()
            if (base % 16 != 0 ||
                base < Math.floorDiv(
                    Earth1to1.MIN_Y, 16) * 16 ||
                base > Earth1to1.MAX_Y ||
                !seen.add(base)
            ) return null
            when (bytes[o++].toInt()) {
                0 -> {
                    if (!need(2)) return null
                    val block = i16()
                    if (block !in 1..Blocks.MAX_ID) {
                        return null
                    }
                    sections.add(
                        BandedChunkColumn.SnapshotSection(
                            base, block, null))
                }
                1 -> {
                    val cells = ShortArray(4096)
                    var filled = 0
                    while (filled < 4096) {
                        if (!need(4)) return null
                        val block = i16()
                        val run = i16()
                        if (block !in 0..Blocks.MAX_ID ||
                            run < 1 ||
                            filled + run > 4096
                        ) return null
                        for (k in 0 until run) {
                            cells[filled + k] =
                                block.toShort()
                        }
                        filled += run
                    }
                    sections.add(
                        BandedChunkColumn.SnapshotSection(
                            base, -1, cells))
                }
                else -> return null
            }
        }
        if (!need(512)) return null
        val tops = IntArray(256)
        for (i in 0 until 256) {
            val v = i16()
            if (v < 0 ||
                v > Earth1to1.MAX_Y -
                    Earth1to1.MIN_Y + 1
            ) return null
            tops[i] = v + Earth1to1.MIN_Y - 1
        }
        if (o != bytes.size) return null
        return BandedChunkColumn.Snapshot(
            sections, tops, 0)
    }

    /**
     * Exposed faces inside y window [y0, y1], at
     * most [maxFaces]. A face is exposed when the
     * neighbour cell is air; neighbours outside the
     * 16x16 column footprint count as air (chunk
     * border faces belong to this column's mesh
     * until neighbour-aware meshing lands).
     */
    fun exposedFaces(
        snap: BandedChunkColumn.Snapshot,
        y0: Int, y1: Int, maxFaces: Int
    ): List<BandFace> {
        val out = ArrayList<BandFace>()
        val lo = maxOf(y0, Earth1to1.MIN_Y)
        val hi = minOf(y1, Earth1to1.MAX_Y)
        if (lo > hi || maxFaces <= 0) return out
        fun neighbourAir(
            lx: Int, y: Int, lz: Int
        ): Boolean {
            if (lx !in 0..15 || lz !in 0..15) {
                return true
            }
            return snap.getLocal(lx, y, lz) ==
                Blocks.AIR
        }
        for (s in snap.sections) {
            val base = s.sectionBaseY
            if (base + 15 < lo || base > hi) continue
            val yFrom = maxOf(base, lo)
            val yTo = minOf(base + 15, hi)
            var y = yFrom
            while (y <= yTo) {
                for (lz in 0 until 16) {
                    for (lx in 0 until 16) {
                        val block = snap.getLocal(
                            lx, y, lz)
                        if (block == Blocks.AIR) {
                            continue
                        }
                        if (neighbourAir(lx - 1, y, lz)) {
                            out.add(BandFace(
                                lx, y, lz, DIR_NX, block))
                        }
                        if (neighbourAir(lx + 1, y, lz)) {
                            out.add(BandFace(
                                lx, y, lz, DIR_PX, block))
                        }
                        if (neighbourAir(lx, y - 1, lz)) {
                            out.add(BandFace(
                                lx, y, lz, DIR_NY, block))
                        }
                        if (neighbourAir(lx, y + 1, lz)) {
                            out.add(BandFace(
                                lx, y, lz, DIR_PY, block))
                        }
                        if (neighbourAir(lx, y, lz - 1)) {
                            out.add(BandFace(
                                lx, y, lz, DIR_NZ, block))
                        }
                        if (neighbourAir(lx, y, lz + 1)) {
                            out.add(BandFace(
                                lx, y, lz, DIR_PZ, block))
                        }
                        if (out.size >= maxFaces) {
                            return out
                        }
                    }
                }
                y++
            }
        }
        return out
    }
}
