package com.tuxunworld.android

import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Global trunk road / railway skeleton shipped in
 * the APK (v6.513.0, layer 1 of the real-roads
 * architecture). Source: Natural Earth 10m roads +
 * railroads (public domain), baked by
 * tools/bake_earth_roads.py into gzipped TSV:
 * kind \t lonE5,latE5;...  kind 0 trunk road,
 * 1 secondary road, 2 railway.
 *
 * Map draws these as pure-black lines (trunk at
 * global zoom, more when closer); terrain stamps a
 * pure-black corridor deck (bridge over water)
 * wherever a skeleton line passes and no real city
 * pack / building already covers the column.
 * Street-level detail is NOT this layer: that is
 * the on-demand OSM city packs (EarthOsmFetch).
 * Earth template only; main world never reads it.
 */
object EarthRoads {
    const val KIND_TRUNK = 0
    const val KIND_SECONDARY = 1
    const val KIND_RAIL = 2

    class Line(val kind: Int, val pts: IntArray) {
        // pts: local metres x,z,x,z...
        var minX = Int.MAX_VALUE; var maxX = Int.MIN_VALUE
        var minZ = Int.MAX_VALUE; var maxZ = Int.MIN_VALUE
        init {
            var i = 0
            while (i < pts.size) {
                if (pts[i] < minX) minX = pts[i]
                if (pts[i] > maxX) maxX = pts[i]
                if (pts[i + 1] < minZ) minZ = pts[i + 1]
                if (pts[i + 1] > maxZ) maxZ = pts[i + 1]
                i += 2
            }
        }
    }

    @Volatile var lines: List<Line> = emptyList()
        private set

    // 1-degree cell index over segment bboxes.
    // Segment = intArray(ax,az,bx,bz,kind,lineId).
    private val cells = HashMap<Long, IntArray>()
    @Volatile var segments: List<IntArray> =
        emptyList()
        private set

    val loaded: Boolean get() = lines.isNotEmpty()

    fun widthM(kind: Int): Int = when (kind) {
        KIND_TRUNK -> 20
        KIND_RAIL -> 8
        else -> 12
    }

    private fun cellKey(cx: Int, cz: Int): Long =
        (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)

    @Synchronized
    fun load(gz: InputStream) {
        if (loaded) return
        val out = ArrayList<Line>(8192)
        GZIPInputStream(gz).bufferedReader(
            Charsets.UTF_8
        ).useLines { seq ->
            for (line in seq) {
                if (line.isEmpty() || line[0] == '#') {
                    continue
                }
                val f = line.split('\t')
                // Baked format: K \t kind \t pts
                val kindIdx = if (f[0] == "K") 1 else 0
                if (f.size < kindIdx + 2) continue
                val kind = f[kindIdx].toIntOrNull()
                    ?: continue
                val parts = f[kindIdx + 1].split(';')
                if (parts.size < 2) continue
                val pts = IntArray(parts.size * 2)
                var ok = true
                for ((i, p) in parts.withIndex()) {
                    val c = p.indexOf(',')
                    if (c <= 0) { ok = false; break }
                    val lon = p.substring(0, c)
                        .toIntOrNull()
                    val lat = p.substring(c + 1)
                        .toIntOrNull()
                    if (lon == null || lat == null) {
                        ok = false; break
                    }
                    pts[i * 2] = Earth1to1.localXOfLon(
                        lon / 100000.0
                    ).toInt()
                    pts[i * 2 + 1] = Earth1to1
                        .localZOfLat(lat / 100000.0)
                        .toInt()
                }
                if (ok) out.add(Line(kind, pts))
            }
        }
        lines = out
        cells.clear()
        val segs = ArrayList<IntArray>(400_000)
        val tmp = HashMap<Long, ArrayList<Int>>()
        val deg = Earth1to1.M_PER_DEG_LON.toInt()
        for ((li, l) in out.withIndex()) {
            var i = 0
            while (i + 3 < l.pts.size) {
                val ax = l.pts[i]; val az = l.pts[i + 1]
                val bx = l.pts[i + 2]
                val bz = l.pts[i + 3]
                val id = segs.size
                segs.add(
                    intArrayOf(ax, az, bx, bz, l.kind, li)
                )
                var cx = Math.floorDiv(minOf(ax, bx), deg)
                while (cx <= Math.floorDiv(
                        maxOf(ax, bx), deg
                    )
                ) {
                    var cz = Math.floorDiv(
                        minOf(az, bz), deg
                    )
                    while (cz <= Math.floorDiv(
                            maxOf(az, bz), deg
                        )
                    ) {
                        tmp.getOrPut(cellKey(cx, cz)) {
                            ArrayList()
                        }.add(id)
                        cz++
                    }
                    cx++
                }
                i += 2
            }
        }
        segments = segs
        for ((k, v) in tmp) cells[k] = v.toIntArray()
    }

    internal fun clearForTest() {
        synchronized(this) {
            lines = emptyList()
            segments = emptyList()
            cells.clear()
        }
    }

    /** Lines whose bbox touches the local-metre box. */
    fun linesNearBox(
        x0: Int, z0: Int, x1: Int, z1: Int,
        maxKind: Int = KIND_RAIL
    ): List<Line> {
        if (!loaded) return emptyList()
        // Huge boxes (global zoom): scan all lines,
        // count is bounded by the bake.
        val deg = Earth1to1.M_PER_DEG_LON.toInt()
        val spanCells = (x1 - x0) / deg + (z1 - z0) / deg
        val ids: Collection<Int> = if (spanCells > 40) {
            lines.indices.toList()
        } else {
            val seen = HashSet<Int>()
            var cx = Math.floorDiv(x0, deg)
            while (cx <= Math.floorDiv(x1, deg)) {
                var cz = Math.floorDiv(z0, deg)
                while (cz <= Math.floorDiv(z1, deg)) {
                    cells[cellKey(cx, cz)]?.let {
                        for (sid in it) {
                            seen.add(segments[sid][5])
                        }
                    }
                    cz++
                }
                cx++
            }
            seen
        }
        val out = ArrayList<Line>()
        for (i in ids) {
            val l = lines[i]
            if (l.kind > maxKind) continue
            if (l.maxX < x0 || l.minX > x1 ||
                l.maxZ < z0 || l.minZ > z1
            ) continue
            out.add(l)
        }
        return out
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
     * Stamp skeleton corridors into a chunk box:
     * out[i] = kind+1 when a corridor covers the
     * column, else 0. Candidates resolved once.
     */
    fun stampChunk(
        baseX: Int, baseZ: Int, size: Int,
        out: IntArray
    ) {
        out.fill(0)
        if (!loaded) return
        val deg = Earth1to1.M_PER_DEG_LON.toInt()
        val seenSeg = HashSet<Int>()
        val segs = ArrayList<IntArray>()
        var cx = Math.floorDiv(baseX - 32, deg)
        while (cx <= Math.floorDiv(baseX + size + 32, deg)) {
            var cz = Math.floorDiv(baseZ - 32, deg)
            while (cz <= Math.floorDiv(
                    baseZ + size + 32, deg
                )
            ) {
                cells[cellKey(cx, cz)]?.let { ids ->
                    for (sid in ids) {
                        if (!seenSeg.add(sid)) continue
                        val sg = segments[sid]
                        val half = widthM(sg[4]) / 2
                        if (maxOf(sg[0], sg[2]) >=
                            baseX - half &&
                            minOf(sg[0], sg[2]) <
                            baseX + size + half &&
                            maxOf(sg[1], sg[3]) >=
                            baseZ - half &&
                            minOf(sg[1], sg[3]) <
                            baseZ + size + half
                        ) {
                            segs.add(
                                intArrayOf(
                                    sg[0], sg[1], sg[2],
                                    sg[3], half, sg[4] + 1
                                )
                            )
                        }
                    }
                }
                cz++
            }
            cx++
        }
        if (segs.isEmpty()) return
        for (lz in 0 until size) {
            for (lx in 0 until size) {
                val x = baseX + lx
                val z = baseZ + lz
                for (s in segs) {
                    if (segDist(
                            x, z, s[0], s[1], s[2], s[3]
                        ) <= s[4]
                    ) {
                        out[lz * size + lx] = s[5]
                        break
                    }
                }
            }
        }
    }

    /** Floor helper kept for tests. */
    internal fun cellOf(v: Double): Int =
        floor(v / Earth1to1.M_PER_DEG_LON).toInt()
}
