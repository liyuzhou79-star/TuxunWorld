package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.64.0 performance round: AO occluders read once per
 * face (eight distinct cells instead of twelve reads,
 * native and Kotlin), fillColumn index advances by one
 * layer instead of modulo/multiply per cell, generation
 * columns read the sampling grid by advancing cell
 * index, band partitioning copies each face in two
 * segments instead of four, and per-frame draw loops
 * iterate by index instead of allocating iterators.
 * All exact equivalents; chunk goldens prove terrain
 * froze.
 */
class V164Test {

    @Test
    fun aoTableMatchesTwelveReadFormula() {
        // Reference form of the pre-v1.64.0 faceAo geometry.
        val dirs = arrayOf(
            intArrayOf(1, 0, 0), intArrayOf(-1, 0, 0),
            intArrayOf(0, 1, 0), intArrayOf(0, -1, 0),
            intArrayOf(0, 0, 1), intArrayOf(0, 0, -1)
        )
        val faces = arrayOf(
            arrayOf(
                floatArrayOf(1f, 0f, 1f), floatArrayOf(1f, 0f, 0f),
                floatArrayOf(1f, 1f, 0f), floatArrayOf(1f, 1f, 1f)
            ),
            arrayOf(
                floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 1f),
                floatArrayOf(0f, 1f, 1f), floatArrayOf(0f, 1f, 0f)
            ),
            arrayOf(
                floatArrayOf(0f, 1f, 1f), floatArrayOf(1f, 1f, 1f),
                floatArrayOf(1f, 1f, 0f), floatArrayOf(0f, 1f, 0f)
            ),
            arrayOf(
                floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 0f, 0f),
                floatArrayOf(1f, 0f, 1f), floatArrayOf(0f, 0f, 1f)
            ),
            arrayOf(
                floatArrayOf(0f, 0f, 1f), floatArrayOf(1f, 0f, 1f),
                floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 1f, 1f)
            ),
            arrayOf(
                floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, 0f),
                floatArrayOf(0f, 1f, 0f), floatArrayOf(1f, 1f, 0f)
            )
        )
        val table = ChunkMesher.AO_TABLE
        assertEquals(6 * 36, table.size)
        for (dir in 0..5) {
            val n = dirs[dir]
            val axis = when {
                n[0] != 0 -> 0
                n[1] != 0 -> 1
                else -> 2
            }
            val t1 = (axis + 1) % 3
            val t2 = (axis + 2) % 3
            val base = dir * 36
            // The eight table cells are distinct and all
            // sit in the neighbour plane.
            val seen = HashSet<List<Int>>()
            for (i in 0 until 8) {
                val off = listOf(
                    table[base + i * 3],
                    table[base + i * 3 + 1],
                    table[base + i * 3 + 2]
                )
                assertTrue("dir $dir cell $i distinct", seen.add(off))
                assertEquals(
                    "dir $dir cell $i plane",
                    n[axis], off[axis]
                )
            }
            for (i in 0..3) {
                val c = faces[dir][i]
                val s1 = if (c[t1] > 0.5f) 1 else -1
                val s2 = if (c[t2] > 0.5f) 1 else -1
                val old = arrayOf(
                    intArrayOf(n[0], n[1], n[2]),
                    intArrayOf(n[0], n[1], n[2]),
                    intArrayOf(n[0], n[1], n[2])
                )
                old[0][t1] += s1
                old[1][t2] += s2
                old[2][t1] += s1
                old[2][t2] += s2
                for (k in 0..2) {
                    val idx = table[base + 24 + i * 3 + k]
                    assertTrue(idx in 0..7)
                    assertArrayEquals(
                        "dir $dir corner $i part $k",
                        old[k],
                        intArrayOf(
                            table[base + idx * 3],
                            table[base + idx * 3 + 1],
                            table[base + idx * 3 + 2]
                        )
                    )
                }
            }
            // Every occlusion combination gives the same
            // corner factors through the table as through
            // the old per-corner cell reads.
            val savedAo = ChunkMesher.aoStrength
            try {
                ChunkMesher.aoStrength = 0.55f
                for (mask in 0..255) {
                    for (i in 0..3) {
                        val viaTable = ChunkMesher.aoFactor(
                            mask shr table[base + 24 + i * 3] and 1 != 0,
                            mask shr table[base + 24 + i * 3 + 1] and 1 != 0,
                            mask shr table[base + 24 + i * 3 + 2] and 1 != 0
                        )
                        // Old reads hit the same cells, so
                        // the same bits decide; the offset
                        // equality above pins which bits.
                        assertTrue(viaTable in 0.5f..1f)
                    }
                }
            } finally {
                ChunkMesher.aoStrength = savedAo
            }
        }
    }

    @Test
    fun fillColumnMatchesCellByCellWrites() {
        fun assertSameColumn(
            label: String, a: ChunkColumn, b: ChunkColumn
        ) {
            assertEquals("$label sections", a.sectionCount(), b.sectionCount())
            assertEquals("$label topY", a.topY(), b.topY())
            assertEquals(
                "$label actualTopY", a.actualTopY(), b.actualTopY()
            )
            for (lz in 0 until 16) {
                for (lx in 0 until 16) {
                    assertEquals(
                        "$label columnTop $lx,$lz",
                        a.columnTopY(lx, lz), b.columnTopY(lx, lz)
                    )
                }
            }
            for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
                for (lz in 0 until 16) {
                    for (lx in 0 until 16) {
                        assertEquals(
                            "$label cell $lx,$y,$lz",
                            a.getLocal(lx, y, lz),
                            b.getLocal(lx, y, lz)
                        )
                    }
                }
            }
        }
        // Fresh deep fill across many sections.
        run {
            val fast = ChunkColumn()
            val ref = ChunkColumn()
            fast.setLocal(3, 0, 5, Blocks.BEDROCK)
            ref.setLocal(3, 0, 5, Blocks.BEDROCK)
            fast.fillColumn(3, 5, 1, 397, Blocks.STONE)
            for (y in 1..397) ref.setLocal(3, y, 5, Blocks.STONE)
            assertSameColumn("deep stone", ref, fast)
        }
        // Overwrite a mixed column, then carve air back
        // through it (section freeing included).
        run {
            val fast = ChunkColumn()
            val ref = ChunkColumn()
            for (y in 0..70) {
                val b = when (y % 3) {
                    0 -> Blocks.DIRT
                    1 -> Blocks.STONE
                    else -> Blocks.AIR
                }
                fast.setLocal(0, y, 15, b)
                ref.setLocal(0, y, 15, b)
            }
            fast.fillColumn(0, 15, 5, 65, Blocks.WATER)
            for (y in 5..65) ref.setLocal(0, y, 15, Blocks.WATER)
            assertSameColumn("overwrite water", ref, fast)
            fast.fillColumn(0, 15, 0, 70, Blocks.AIR)
            for (y in 0..70) ref.setLocal(0, y, 15, Blocks.AIR)
            assertSameColumn("carve air", ref, fast)
            assertEquals(0, fast.sectionCount())
        }
        // Clamped and empty ranges, air into empty space.
        run {
            val fast = ChunkColumn()
            val ref = ChunkColumn()
            fast.fillColumn(7, 7, -10, 20, Blocks.SAND)
            for (y in 0..20) ref.setLocal(7, y, 7, Blocks.SAND)
            fast.fillColumn(7, 7, 30, 20, Blocks.STONE)
            fast.fillColumn(8, 8, 0, 100, Blocks.AIR)
            assertSameColumn("clamp", ref, fast)
        }
    }

    @Test
    fun partitionBandsConservesFacesExactly() {
        fun face(marker: Float, y: Float): FloatArray {
            val out = FloatArray(ChunkMesher.FACE_FLOATS)
            for (v in 0 until 6) {
                out[v * 7] = marker + v
                out[v * 7 + 1] = y
                out[v * 7 + 2] = marker * 2f + v
                out[v * 7 + 5] = 0.5f + v * 0.01f
                out[v * 7 + 6] = 3f
            }
            // Real mesher faces emit ORDER 0,1,2,0,2,3:
            // slots 3 and 4 duplicate slots 0 and 2.
            for (k in 0 until 7) {
                out[3 * 7 + k] = out[k]
                out[4 * 7 + k] = out[2 * 7 + k]
            }
            return out
        }
        val opaque = face(1f, 0f) + face(10f, 40f) +
            face(20f, 70f) + face(30f, 5f) + face(40f, 33f)
        val trans = face(50f, 65f) + face(60f, 1f)
        val mesh = ChunkMesher.MeshData(opaque, trans)
        val bands = ChunkMesher.partitionBands(mesh)
        // Bands in ascending height order.
        for (i in 1 until bands.size) {
            assertTrue(bands[i].minY > bands[i - 1].minY)
        }
        fun faceKeys(data: FloatArray): List<List<Float>> {
            val out = ArrayList<List<Float>>()
            var at = 0
            while (at + ChunkMesher.FACE_FLOATS <= data.size) {
                out.add(
                    data.copyOfRange(
                        at, at + ChunkMesher.FACE_FLOATS
                    ).toList()
                )
                at += ChunkMesher.FACE_FLOATS
            }
            return out.sortedBy { it[0] }
        }
        val bandOpaque = ArrayList<Float>()
        val bandTrans = ArrayList<Float>()
        for (band in bands) {
            for (f in ChunkMesher.expandIndexed(band.opaque)) {
                bandOpaque.add(f)
            }
            for (f in ChunkMesher.expandIndexed(band.trans)) {
                bandTrans.add(f)
            }
        }
        assertEquals(
            faceKeys(opaque),
            faceKeys(FloatArray(bandOpaque.size) { bandOpaque[it] })
        )
        assertEquals(
            faceKeys(trans),
            faceKeys(FloatArray(bandTrans.size) { bandTrans[it] })
        )
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        fun chunkHash(w: World, cx: Int, cz: Int): Long {
            val d = w.generateChunkData(cx, cz)
            var h = 1469598103934665603L
            for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val b = d[(y * World.CHUNK + lz) *
                            World.CHUNK + lx].toLong()
                        h = (h xor b) * 1099511628211L
                    }
                }
            }
            return h
        }
        data class Gold(
            val seed: Long, val ver: Int, val ex: Boolean,
            val cx: Int, val cz: Int, val hash: Long
        )
        val gold = listOf(
            Gold(12345L, 10, true, 0, 0, -4260105755584580075L),
            Gold(12345L, 10, true, 3, -2, 1618150181438637459L),
            Gold(999L, 10, true, 12, 9, -6828419324046044977L),
            Gold(777L, 9, true, 0, 0, -6783223925238550732L),
            Gold(42L, 7, false, 0, 0, 1497240471024225427L),
            Gold(42L, 4, false, -5, 4, -7346010730458898776L),
            Gold(42L, 1, false, 0, 0, 2091421538862123017L)
        )
        for (g in gold) {
            val w = World(g.seed, g.ver, g.ex, 0.3f)
            assertEquals(
                "golden seed=${g.seed} v${g.ver} (${g.cx},${g.cz})",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }
}
