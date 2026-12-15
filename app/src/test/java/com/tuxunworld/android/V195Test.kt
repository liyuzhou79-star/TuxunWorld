package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v1.95.0 performance round: river gradient-probe
 * early-out, mask fade-zero skip, plateau
 * second-noise bound skip and integer deep-ore
 * thresholds. Terrain, far terrain, deep strata
 * and render-distance semantics are untouched;
 * the mask/chunk hashes below are the exact
 * pre-change (v1.94.0) values.
 */
class V195Test {

    private fun source(name: String): String {
        val candidates = listOf(
            File("src/main/java/com/tuxunworld/android/$name"),
            File("app/src/main/java/com/tuxunworld/android/$name"),
            File(
                "repo/app/src/main/java/com/tuxunworld/" +
                    "android/$name"
            )
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun masksMatchPreChangeGoldens() {
        // (world, river, riverNonZero, plateau,
        //  mountain, valley, denseRiver, densePlateau)
        // sampled x -4000..4000 step 41, z step 37,
        // dense -300..300 step 3, hash h = h*31+bits.
        val cases = listOf(
            Case(
                World(20261215L, 5, false, 0.3f),
                8416420902705627094L, 1007,
                5148482630311970175L, 9125117345450231065L,
                201661452422978440L,
                2678721837954043821L, -4895500117241815354L
            ),
            Case(
                World(20261215L, 10, true, 0.3f),
                1806080661649543853L, 1701,
                -5071581374487234764L, -4466097991369418848L,
                -1304076628774490213L,
                -9108536362558488777L, 6133494570863422263L
            ),
            Case(
                World(424242L, 14, true, 1.0f),
                -7882109096556623057L, 2431,
                825366355213945802L, -8692071773516084858L,
                -5643634889243729450L,
                -8782037441829974992L, 4339311613861636301L
            ),
            Case(
                World(-98765L, 14, false, 0.3f),
                1190846687287423566L, 989,
                2399017323100194328L, -2712826833844705132L,
                1472246019059740836L,
                5800282244771582708L, -2476706558793374244L
            ),
            Case(
                World(777L, 4, true, 0.3f),
                0L, 0,
                -4659680176853908566L, 7542100531390972618L,
                5847429774492416182L,
                0L, 3301336687015463883L
            )
        )
        for (c in cases) {
            val w = c.world
            var river = 0L
            var plat = 0L
            var mount = 0L
            var valley = 0L
            var riverNZ = 0
            var x = -4000
            while (x <= 4000) {
                var z = -4000
                while (z <= 4000) {
                    val r = w.riverMask(x, z)
                    river = river * 31 + r.toRawBits()
                    if (r > 0f) riverNZ++
                    plat = plat * 31 +
                        w.plateauMask(x, z).toRawBits()
                    mount = mount * 31 +
                        w.mountainMask(x, z).toRawBits()
                    valley = valley * 31 +
                        w.valleyMask(x, z).toRawBits()
                    z += 37
                }
                x += 41
            }
            assertEquals(c.river, river)
            assertEquals(c.riverNZ, riverNZ)
            assertEquals(c.plateau, plat)
            assertEquals(c.mountain, mount)
            assertEquals(c.valley, valley)
            var r2 = 0L
            var p2 = 0L
            for (xx in -300..300 step 3) {
                for (zz in -300..300 step 3) {
                    r2 = r2 * 31 +
                        w.riverMask(xx, zz).toRawBits()
                    p2 = p2 * 31 +
                        w.plateauMask(xx, zz).toRawBits()
                }
            }
            assertEquals(c.denseRiver, r2)
            assertEquals(c.densePlateau, p2)
        }
    }

    private class Case(
        val world: World,
        val river: Long,
        val riverNZ: Int,
        val plateau: Long,
        val mountain: Long,
        val valley: Long,
        val denseRiver: Long,
        val densePlateau: Long
    )

    @Test
    fun earlyOutRatesOnGenerationAndFar() {
        val w = World(20261215L, 14, true, 0.3f, 0, 128)
        w.spawnBlock()
        val before = w.genEarlyOutStats()
        w.generateChunkData(5, -7)
        w.generateChunkData(6, -7)
        w.generateChunkData(-60, 44)
        FarTerrain.build(w, 40, -40)
        FarTerrain.build(w, 41, -40)
        val after = w.genEarlyOutStats()
        val riverEarly = after[0] - before[0]
        val riverTotal = after[1] - before[1]
        val platSkip = after[2] - before[2]
        val platTotal = after[3] - before[3]
        println(
            "v195 riverEarly=$riverEarly/$riverTotal " +
                "plateauSkip=$platSkip/$platTotal"
        )
        assertTrue("river counted", riverTotal > 1000)
        // Rivers are narrow channels: most sampled
        // cells sit far from the contour and skip
        // both gradient probes. Pin a floor well
        // under the measured rate.
        assertTrue(
            "river early rate $riverEarly/$riverTotal",
            riverEarly * 2 > riverTotal
        )
        assertTrue("plateau counted", platTotal > 1000)
        assertTrue(
            "plateau skip rate $platSkip/$platTotal",
            platSkip * 5 > platTotal
        )
    }

    @Test
    fun fadeZeroZoneMasksAreZero() {
        // Inside the spawn fade disc the three masks
        // are exactly zero (the skip must not invent
        // a nonzero value, and outside it must not
        // zero real mask country -- goldens above
        // cover the outside).
        val w = World(20261215L, 14, true, 0.3f)
        val s = w.spawnBlock()
        for (dx in -40..40 step 4) {
            for (dz in -40..40 step 4) {
                val x = s[0] + dx
                val z = s[2] + dz
                assertEquals(0f, w.plateauMask(x, z), 0f)
                assertEquals(0f, w.mountainMask(x, z), 0f)
                assertEquals(0f, w.valleyMask(x, z), 0f)
            }
        }
    }

    @Test
    fun rawCutoffsMatchFloatComparesExactly() {
        val w = World(20261215L, 14, true, 0.3f)
        val thresholds = ArrayList<Float>()
        for (depth in intArrayOf(128, 160, 208, 256, 312)) {
            for (layer in Underground.layers(depth)) {
                var cum = 0f
                for (p in floatArrayOf(
                    layer.crystal, layer.ember, layer.gold,
                    layer.iron, layer.coal
                )) {
                    cum += p
                    thresholds.add(cum)
                }
            }
        }
        thresholds.add(0.82f)
        thresholds.add(0.86f)
        thresholds.add(0f)
        thresholds.add(1f)
        thresholds.add(0.5f)
        for (t in thresholds) {
            val below = w.hashRawCutoffBelow(t)
            val above = w.hashRawCutoffAbove(t)
            // Boundary raw values decide identically
            // under the integer and float compares,
            // and the cutoff is the exact edge.
            for (raw in intArrayOf(
                0, 1, below - 1, below, below + 1,
                above - 1, above, above + 1,
                0x7FFFFF, 0xFFFFFF - 1, 0xFFFFFF
            )) {
                if (raw !in 0..0xFFFFFF) continue
                val q = raw.toFloat() / 16777215f
                assertEquals(
                    "below t=$t raw=$raw",
                    q < t, raw <= below
                )
                assertEquals(
                    "above t=$t raw=$raw",
                    q > t, raw > above
                )
            }
            if (below in 0 until 0xFFFFFF) {
                assertTrue(
                    (below + 1).toFloat() / 16777215f >= t
                )
            }
            if (above in 0 until 0xFFFFFF) {
                assertTrue(
                    (above + 1).toFloat() / 16777215f > t
                )
            }
        }
    }

    @Test
    fun deepChunksMatchPreChangeGoldens() {
        // Snapshot hashes from v1.94.0 (h = h*31+cell).
        val cases = listOf(
            ChunkCase(20261215L, 14, true, 128, 0, 0,
                -6084632194954749973L),
            ChunkCase(20261215L, 14, true, 128, 3, -2,
                -2212445433273919057L),
            ChunkCase(20261215L, 14, true, 128, -40, 25,
                -1636343793088492697L),
            ChunkCase(20261215L, 14, true, 312, 0, 0,
                -4675578313714568790L),
            ChunkCase(20261215L, 14, true, 312, 3, -2,
                6337891285908866739L),
            ChunkCase(424242L, 11, true, 0, 0, 0,
                -4966355258677971032L),
            ChunkCase(424242L, 5, false, 0, -40, 25,
                -3189626112210016168L),
            ChunkCase(-98765L, 14, false, 208, 500, -500,
                120740072740047987L)
        )
        for (c in cases) {
            val w = World(
                c.seed, c.version, c.exaggerated, 0.3f,
                0, c.depth
            )
            val snap = w.generateChunkData(c.cx, c.cz)
                .snapshot()
            var h = 0L
            for (v in snap) h = h * 31 + v
            assertEquals(
                "chunk v${c.version} depth${c.depth} " +
                    "${c.cx},${c.cz}",
                c.hash, h
            )
        }
        // Ores and carved caves still present deep.
        val a = World(20261215L, 14, true, 0.3f, 0, 312)
            .generateChunkData(3, -2)
        var ores = 0
        var air = 0
        for (y in 2..296) {
            for (lz in 0 until 16) {
                for (lx in 0 until 16) {
                    when (a.getLocal(lx, y, lz)) {
                        Blocks.CRYSTAL, Blocks.EMBER_ORE,
                        Blocks.GOLD, Blocks.IRON_ORE,
                        Blocks.COAL -> ores++
                        Blocks.AIR -> air++
                    }
                }
            }
        }
        println("v195 depth312 ores=$ores caveAir=$air")
        assertTrue(ores > 0)
        assertTrue(air > 0)
    }

    private class ChunkCase(
        val seed: Long,
        val version: Int,
        val exaggerated: Boolean,
        val depth: Int,
        val cx: Int,
        val cz: Int,
        val hash: Long
    )

    @Test
    fun wiringGuards() {
        val world = source("World.kt")
        assertTrue(world.contains("genEarlyOutStats"))
        assertTrue(
            world.contains("riverHalfWidth * 0.0098f")
        )
        assertTrue(world.contains("stats.riverEarly++"))
        assertTrue(world.contains("stats.plateauSkip++"))
        assertTrue(
            world.contains("(plateauEdge - 0.282f) / 0.72f")
        )
        assertTrue(world.contains("scratch.deepRawCut"))
        assertTrue(world.contains("hashRawCutoffBelow("))
        assertTrue(world.contains("hashRawCutoffAbove("))
        // v2.2.0: coal bound is the segment local.
        assertTrue(world.contains("val cut4 = rawCut[cutAt + 4]"))
        assertTrue(world.contains("if (r <= cut4) {"))
        // The deep ore loop must not divide per cell.
        assertTrue(
            !world.contains("r < cum[at]")
        )
    }
}
