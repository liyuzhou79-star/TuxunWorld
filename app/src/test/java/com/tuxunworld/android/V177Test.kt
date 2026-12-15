package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.77.0 stone forest too dense like bamboo: generator
 * v13 spaced spires (11x11 layout cells, cluster mask
 * with open ground, chunky tapered pillars, three
 * height bands). Old generators keep their exact
 * formulas; goldens prove it.
 */
class V177Test {

    /** Deterministic uniform hash for layout sampling. */
    private fun h(a: Int, b: Int, salt: Int): Float {
        var x = (a.toLong() * -7046029254386353131L) xor
            (b.toLong() * -4658895280553007687L) xor
            (salt.toLong() * -7723592293110705685L)
        x = (x xor (x ushr 29)) * -7723592293110705685L
        x = x xor (x ushr 32)
        return (x and 0xFFFFFFL).toFloat() / 0xFFFFFFL.toFloat()
    }

    private class Sample(
        val density: Double,
        val cover: Double,
        val minSpacing: Double,
        val activeShare: Double,
        val heights: List<Int>,
        val shapes: IntArray,
        val boulders: Int
    )

    private fun sample(ex: Float): Sample {
        val cell = StoneForest.CELL
        val n = 240
        val origins = ArrayList<Pair<Int, Int>>()
        val heights = ArrayList<Int>()
        val shapes = IntArray(4)
        var coverCells = 0
        var blocks = 0
        var activeBlocks = 0
        var boulders = 0
        for (cz in 0 until n) for (cx in 0 until n) {
            val bx = Math.floorDiv(cx, StoneForest.CLUSTER_CELLS)
            val bz = Math.floorDiv(cz, StoneForest.CLUSTER_CELLS)
            val active = StoneForest.clusterActive(h(bx, bz, 11))
            if (cx % 3 == 0 && cz % 3 == 0) {
                blocks++
                if (active) activeBlocks++
            }
            if (!active) {
                if (StoneForest.boulderAt(h(cx, cz, 23))) {
                    boulders++
                }
                continue
            }
            if (h(cx, cz, 12) > StoneForest.existProb(ex)) {
                continue
            }
            val ox = cx * cell + StoneForest.jitter(h(cx, cz, 13))
            val oz = cz * cell + StoneForest.jitter(h(cx, cz, 14))
            origins.add(ox to oz)
            heights.add(
                StoneForest.height(
                    h(cx, cz, 15), h(cx, cz, 16), ex
                )
            )
            val shape = StoneForest.shape(h(cx, cz, 17))
            shapes[shape]++
            coverCells += StoneForest.baseCells(shape).size
        }
        // Minimum centre spacing via layout-cell buckets.
        var minD = Double.MAX_VALUE
        val buckets = HashMap<Pair<Int, Int>,
            MutableList<Pair<Int, Int>>>()
        for (o in origins) {
            buckets.getOrPut(
                Math.floorDiv(o.first, cell) to
                    Math.floorDiv(o.second, cell)
            ) { ArrayList() }.add(o)
        }
        for ((key, pts) in buckets) {
            for (dx in -1..1) for (dz in -1..1) {
                val other = buckets[key.first + dx to
                    key.second + dz] ?: continue
                for (a in pts) for (b in other) {
                    if (a == b) continue
                    val d = kotlin.math.hypot(
                        (a.first - b.first).toDouble(),
                        (a.second - b.second).toDouble()
                    )
                    if (d < minD) minD = d
                }
            }
        }
        val area = n.toDouble() * n * cell * cell
        return Sample(
            origins.size / area,
            coverCells / area,
            minD,
            activeBlocks.toDouble() / blocks,
            heights.sorted(),
            shapes,
            boulders
        )
    }

    @Test
    fun layoutDensitySpacingAndOpenGround() {
        // Old per-cell dice: 3.41% / 4.71% / 7.68% of
        // ground at ex 0 / 1 / 3.5, no minimum spacing.
        val oldDensity = doubleArrayOf(0.0341, 0.0471, 0.0768)
        for ((i, ex) in floatArrayOf(0f, 1f, 3.5f).withIndex()) {
            val s = sample(ex)
            // At least 8x fewer pillar origins than old.
            assertTrue(
                "ex=$ex density=${s.density}",
                s.density < oldDensity[i] / 8.0
            )
            assertTrue(s.density > 0.0015)
            // Base cover stays a small share of ground.
            assertTrue("cover=${s.cover}", s.cover < 0.04)
            // Centres never closer than 7: no bamboo rows.
            assertTrue(
                "minSpacing=${s.minSpacing}",
                s.minSpacing >= 7.0
            )
            // Cluster mask leaves a real share of whole
            // 33x33 blocks open.
            assertTrue(
                "active=${s.activeShare}",
                s.activeShare in 0.45..0.72
            )
            // Open ground still gets occasional boulders,
            // far rarer than pillars.
            assertTrue(s.boulders > 0)
            assertTrue(s.boulders < s.heights.size / 4)
        }
        // More exaggeration, somewhat more pillars.
        assertTrue(sample(3.5f).density > sample(0f).density)
    }

    @Test
    fun heightBandsAndShapesVary() {
        val s = sample(1f)
        val hs = s.heights
        val low = hs.count { it in 4..7 }.toDouble() / hs.size
        val tall = hs.count { it >= 16 }.toDouble() / hs.size
        assertTrue("low=$low", low in 0.18..0.45)
        assertTrue("tall=$tall", tall in 0.12..0.40)
        assertTrue(hs.first() >= 4)
        assertTrue(hs.last() <= 38)
        assertTrue(hs[hs.size / 2] in 7..16)
        // All four base shapes appear, none dominates.
        for (count in s.shapes) {
            val share = count.toDouble() / hs.size
            assertTrue("shape share=$share", share in 0.05..0.55)
        }
        assertEquals(5, StoneForest.baseCells(0).size)
        assertEquals(4, StoneForest.baseCells(1).size)
        assertEquals(13, StoneForest.baseCells(2).size)
        assertEquals(9, StoneForest.baseCells(3).size)
        // Taper: full base low, single centre near top.
        for (shape in 0..3) {
            assertEquals(
                StoneForest.baseCells(shape).size,
                StoneForest.cellsAt(shape, 0, 20).size
            )
            assertEquals(
                1, StoneForest.cellsAt(shape, 19, 20).size
            )
            assertTrue(
                StoneForest.cellsAt(shape, 14, 20).size <=
                    StoneForest.baseCells(shape).size
            )
        }
        // Jitter and probabilities stay in range.
        for (i in 0..100) {
            assertTrue(StoneForest.jitter(i / 100f) in 3..7)
        }
        assertEquals(0.55f, StoneForest.existProb(0f), 0.001f)
        assertEquals(0.90f, StoneForest.existProb(3.5f), 0.001f)
    }

    @Test
    fun v13SaveLanAndDepth() {
        val meta = SaveMeta(
            generatorVersion = 13, undergroundDepth = 256
        )
        val decoded = SaveStore.decodeMeta(
            SaveStore.encodeMeta(meta)
        )
        assertEquals(13, decoded.generatorVersion)
        assertEquals(256, decoded.undergroundDepth)
        // A v12 save keeps version and depth untouched.
        val v12 = SaveStore.decodeMeta(
            "generatorVersion=12\nundergroundDepth=208\n"
        )
        assertEquals(12, v12.generatorVersion)
        assertEquals(208, v12.undergroundDepth)
        val msg = LanProtocol.Msg.WorldMsg(
            seed = 5L, generatorVersion = 13,
            exaggerated = true, dimension = 0,
            px = 1f, py = 200f, pz = 2f,
            editsB64 = "", dimEditsB64 = "",
            exaggeratedLevel = 8f, undergroundDepth = 312
        )
        val back = LanProtocol.decode(
            LanProtocol.encode(msg)
        ) as LanProtocol.Msg.WorldMsg
        assertEquals(13, back.generatorVersion)
        assertEquals(312, back.undergroundDepth)
        // V13 keeps the v12 sea/depth behaviour exactly.
        val w13 = World(
            42L, generatorVersion = 13, exaggerated = true,
            exaggeratedLevel = 0.3f, undergroundDepth = 128
        )
        val w12 = World(
            42L, generatorVersion = 12, exaggerated = true,
            exaggeratedLevel = 0.3f, undergroundDepth = 128
        )
        assertEquals(w12.seaLevel, w13.seaLevel)
        // V13 chunks generate without error.
        w13.generateChunkData(0, 0)
        w13.generateChunkData(7, -3)
    }

    @Test
    fun wiringGuards() {
        fun src(name: String): String {
            val candidates = listOf(
                java.io.File(
                    "src/main/java/com/tuxunworld/android/$name"
                ),
                java.io.File(
                    "app/src/main/java/com/tuxunworld/android/$name"
                ),
                java.io.File(
                    "repo/app/src/main/java/com/tuxunworld/android/$name"
                )
            )
            return candidates.firstOrNull { it.isFile }
                ?.readText() ?: ""
        }
        val world = src("World.kt")
        if (world.isNotEmpty()) {
            assertTrue(world.contains("stampStoneForest"))
            assertTrue(world.contains("generatorVersion >= 13"))
            // Old per-cell formula retained for v9-v12.
            assertTrue(world.contains("generatorVersion < 13"))
            assertTrue(world.contains("0.965f - 0.012f * ex"))
        }
        val main = src("MainActivity.kt")
        if (main.isNotEmpty()) {
            assertTrue(main.contains("generatorVersion = 25"))
        }
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        fun chunkHash(w: World, cx: Int, cz: Int): Long {
            val d = w.generateChunkData(cx, cz)
            var hash = 1469598103934665603L
            for (y in 0 until 512) {
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val b = d[(y * World.CHUNK + lz) *
                            World.CHUNK + lx].toLong()
                        hash = (hash xor b) * 1099511628211L
                    }
                }
            }
            return hash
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
                "seed=${g.seed} ver=${g.ver} chunk=${g.cx},${g.cz}",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }
}
