package com.tuxunworld.android

import kotlin.math.floor
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * v1.70.0 performance round: fast lattice floor in the
 * noise functions, unrolled fbm plus cached climate
 * stretch factors, underground row-loop hoists (goldens
 * guard that side), and the buried-block mesher
 * early-out (native side guarded by the host golden).
 * All exact equivalents; chunk goldens prove terrain
 * froze.
 */
class V170Test {

    @Test
    fun floorToIntMatchesFloorEverywhere() {
        val w = World(42L, 11, false, 0.3f)
        val values = ArrayList<Float>()
        var i = -2000
        while (i <= 2000) {
            values.add(i * 0.37f)
            values.add(i.toFloat())
            values.add(i + 0.999f)
            values.add(i - 0.001f)
            i += 7
        }
        values.addAll(
            listOf(
                0f, -0f, 0.5f, -0.5f, 1f, -1f,
                16777216f, -16777216f, 16777217f,
                2147483520f, -2147483648f, 2147483648f,
                -2147483904f, 1e9f, -1e9f, 1e18f, -1e18f,
                Float.MAX_VALUE, -Float.MAX_VALUE,
                Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NaN,
                Float.MIN_VALUE, -Float.MIN_VALUE
            )
        )
        for (v in values) {
            assertEquals(
                "floorToInt($v)",
                floor(v).toInt(), w.floorToInt(v)
            )
        }
    }

    @Test
    fun valueNoiseMatchesOldFloorFormula() {
        // Pre-v1.70.0 valueNoise, copied with floor().
        fun oldNoise(w: World, xIn: Float, zIn: Float): Float {
            // Domain offset only shifts the input; the
            // sampled points below already cover shifted
            // magnitudes, and both sides read the same
            // corner hashes through the shared terms.
            val xi = floor(xIn).toInt()
            val zi = floor(zIn).toInt()
            fun smooth(t: Float) = t * t * (3f - 2f * t)
            val xf = smooth(xIn - xi)
            val zf = smooth(zIn - zi)
            val a = w.hash2FromTerms(
                w.hash2XTerm(xi), w.hash2ZTerm(zi)
            )
            val b = w.hash2FromTerms(
                w.hash2XTerm(xi + 1), w.hash2ZTerm(zi)
            )
            val c = w.hash2FromTerms(
                w.hash2XTerm(xi), w.hash2ZTerm(zi + 1)
            )
            val d = w.hash2FromTerms(
                w.hash2XTerm(xi + 1), w.hash2ZTerm(zi + 1)
            )
            return a + (b - a) * xf + (c - a) * zf +
                (a - b - c + d) * xf * zf
        }
        // Generator < 10 has no domain offset, so the old
        // formula above is the whole old function there;
        // v10+ offset is an input shift both sides share
        // and the floor equivalence test covers its range.
        for (ver in intArrayOf(1, 4, 9)) {
            val w = World(12345L, ver, true, 0.3f)
            var ix = -40
            while (ix <= 40) {
                var iz = -40
                while (iz <= 40) {
                    val x = ix * 13.73f - 0.31f
                    val z = iz * 9.17f + 0.47f
                    assertEquals(
                        "v$ver ($x,$z)",
                        oldNoise(w, x, z).toBits(),
                        w.valueNoise(x, z).toBits()
                    )
                    iz += 4
                }
                ix += 4
            }
        }
        // valueNoiseAbove still agrees with valueNoise.
        val w = World(777L, 11, true, 3.0f)
        var ix = -30
        while (ix <= 30) {
            var iz = -30
            while (iz <= 30) {
                val x = ix * 3.7f + 0.31f
                val z = iz * 2.9f - 0.17f
                val value = w.valueNoise(x, z)
                for (t in floatArrayOf(0.5f, 0.86f, 0.98f)) {
                    assertEquals(
                        "above ($x,$z) t=$t",
                        value > t, w.valueNoiseAbove(x, z, t)
                    )
                }
                iz += 3
            }
            ix += 3
        }
    }

    @Test
    fun fbmAndClimateMatchOldRecurrence() {
        // Pre-v1.70.0 fbm loop, copied.
        fun oldFbm(w: World, x: Float, z: Float): Float {
            var sum = 0f
            var amp = 0.55f
            var freq = 1f
            repeat(4) {
                sum += amp * w.valueNoise(x * freq, z * freq)
                amp *= 0.5f
                freq *= 2.1f
            }
            return sum
        }
        for (ver in intArrayOf(1, 4, 9, 10, 11)) {
            for (level in floatArrayOf(0.1f, 0.3f, 1f, 3f, 10f)) {
                val w = World(999L, ver, true, level)
                var ix = -20
                while (ix <= 20) {
                    var iz = -20
                    while (iz <= 20) {
                        val x = ix * 37.3f + 11f
                        val z = iz * 29.7f - 7f
                        assertEquals(
                            "fbm v$ver L$level ($x,$z)",
                            oldFbm(w, x, z).toBits(),
                            w.fbm(x, z).toBits()
                        )
                        // Climate: old stretch expression.
                        val bx = ix * 53
                        val bz = iz * 41
                        val t = oldFbm(
                            w, bx * 0.0028f + 700f,
                            bz * 0.0028f + 700f
                        )
                        val oldTemp = (
                            0.5f + (t - 0.5f) *
                                (1f + 0.55f * w.exK())
                            ).coerceIn(0f, 1f)
                        assertEquals(
                            "temp v$ver L$level ($bx,$bz)",
                            oldTemp.toBits(),
                            w.temperatureAt(bx, bz).toBits()
                        )
                        val h = oldFbm(
                            w, bx * 0.0031f + 1400f,
                            bz * 0.0031f + 1400f
                        )
                        val oldHum = (
                            0.5f + (h - 0.5f) *
                                (1f + 0.45f * w.exK())
                            ).coerceIn(0f, 1f)
                        assertEquals(
                            "hum v$ver L$level ($bx,$bz)",
                            oldHum.toBits(),
                            w.humidityAt(bx, bz).toBits()
                        )
                        iz += 5
                    }
                    ix += 5
                }
            }
        }
    }

    @Test
    fun buriedEarlyOutEmitsExactlyVisibleFaces() {
        // Solid stone block with pockets of every class
        // the early-out must not mishandle: water, glass,
        // ice and leaves buried in stone emit nothing;
        // a shape (torch) still emits its boxes; stone
        // beside glass still shows that face.
        val overrides = HashMap<Long, Int>()
        fun key(x: Int, y: Int, z: Int) =
            (x.toLong() shl 40) or (y.toLong() shl 20) or
                (z.toLong() and 0xFFFFF)
        overrides[key(3, 5, 3)] = Blocks.WATER
        overrides[key(5, 5, 3)] = Blocks.GLASS
        overrides[key(7, 5, 3)] = Blocks.ICE
        overrides[key(9, 5, 3)] = Blocks.LEAVES_DARK
        overrides[key(11, 5, 3)] = Blocks.TORCH
        overrides[key(13, 5, 3)] = Blocks.LAVA
        overrides[key(3, 8, 10)] = Blocks.GLASS
        overrides[key(4, 8, 10)] = Blocks.STONE
        overrides[key(8, 12, 8)] = 297
        val get = { x: Int, y: Int, z: Int ->
            overrides[key(x, y, z)] ?: if (
                y in 0..12 && x in -2..17 && z in -2..17
            ) {
                Blocks.STONE
            } else {
                Blocks.AIR
            }
        }
        val topY = 12
        // Brute-force expected face counts, old rules.
        var wantOpaque = 0
        var wantTrans = 0
        val dirs = arrayOf(
            intArrayOf(1, 0, 0), intArrayOf(-1, 0, 0),
            intArrayOf(0, 1, 0), intArrayOf(0, -1, 0),
            intArrayOf(0, 0, 1), intArrayOf(0, 0, -1)
        )
        for (y in 0..topY) {
            for (z in 0 until World.CHUNK) {
                for (x in 0 until World.CHUNK) {
                    val b = get(x, y, z)
                    if (b == Blocks.AIR) continue
                    val trans = WaterFlow.isWater(b) ||
                        b == Blocks.LAVA || b == Blocks.GLASS ||
                        Building.isColoredGlass(b)
                    if (Blocks.isShape(b)) {
                        val faces = Blocks.shapeBoxes(b).size * 6
                        if (trans) wantTrans += faces
                        else wantOpaque += faces
                        continue
                    }
                    for (d in dirs) {
                        val nb = get(x + d[0], y + d[1], z + d[2])
                        if (ChunkMesher.faceVisible(b, nb)) {
                            if (trans) wantTrans++
                            else wantOpaque++
                        }
                    }
                }
            }
        }
        val mesh = ChunkMesher.build(
            0, 0, topY, get, FloatArray(0), greedy = false
        )
        assertEquals(
            wantOpaque * ChunkMesher.FACE_FLOATS,
            mesh.opaque.size
        )
        assertEquals(
            wantTrans * ChunkMesher.FACE_FLOATS,
            mesh.trans.size
        )
        // Greedy output expands to the same face set size
        // class: merged faces never exceed the reference.
        val greedy = ChunkMesher.build(
            0, 0, topY, get, FloatArray(0), greedy = true
        )
        assertEquals(mesh.trans.size, greedy.trans.size)
        assertEquals(
            true,
            greedy.opaque.size <= mesh.opaque.size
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
