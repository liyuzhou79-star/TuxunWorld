package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v1.86.0 forest mansion + giant ground pattern.
 * Mansion: 73x53, main block 34, tower 46, basement +
 * three floors, 40+ rooms, 18..26 tiered chests, guards,
 * torches, seed-deterministic placement, cross-chunk
 * stamping, old saves untouched. Pattern: diameter 4950,
 * line width 165, one per 16384 region, centres at least
 * 5462 apart (never overlap or cross), obsidian carved
 * into the land, recognisable at minimum map zoom.
 */
class V186Test {

    @Test
    fun patternGeometryExact() {
        // Ring band radial width 165 (2310..2475).
        assertFalse(GiantPattern.inBand(2309, 0))
        assertTrue(GiantPattern.inBand(2310, 0))
        assertTrue(GiantPattern.inBand(2475, 0))
        assertFalse(GiantPattern.inBand(2476, 0))
        assertFalse(GiantPattern.inBand(0, 2309))
        assertTrue(GiantPattern.inBand(0, 2475))
        // Bars: width 165 at dz = +/-165, ends at the ring.
        assertTrue(GiantPattern.inBand(0, 165))
        assertTrue(GiantPattern.inBand(0, -165))
        assertTrue(GiantPattern.inBand(0, 83))
        assertTrue(GiantPattern.inBand(0, 247))
        assertFalse(GiantPattern.inBand(0, 82))
        assertFalse(GiantPattern.inBand(0, 248))
        assertFalse(GiantPattern.inBand(0, 0))
        assertTrue(GiantPattern.inBand(2310, 165))
        assertFalse(GiantPattern.inBand(2000, 400))
        // Mirror + centre symmetry over a sampled grid.
        var checked = 0
        for (dx in -2600..2600 step 37) {
            for (dz in -2600..2600 step 41) {
                val b = GiantPattern.inBand(dx, dz)
                assertEquals(b, GiantPattern.inBand(-dx, dz))
                assertEquals(b, GiantPattern.inBand(dx, -dz))
                assertEquals(b, GiantPattern.inBand(-dx, -dz))
                checked++
            }
        }
        assertTrue(checked > 10000)
        // Far-coordinate offsets stay exact (Long math).
        assertTrue(GiantPattern.inBand(2475, 0))
        assertFalse(GiantPattern.inBand(10000000, 10000000))
    }

    @Test
    fun patternCentresNeverOverlap() {
        // 20 seeds x 5x5 regions through the real world
        // hash: margin, pairwise centre distance, and
        // bounding circles disjoint.
        for (seed in 1L..20L) {
            val w = World(
                seed * 7919L, generatorVersion = 14,
                undergroundDepth = 128
            )
            val centres = ArrayList<IntArray>()
            for (rz in -2..2) {
                for (rx in -2..2) {
                    val c = w.patternCenterRaw(rx, rz)
                    val localX = c[0] - rx * GiantPattern.REGION
                    val localZ = c[2] - rz * GiantPattern.REGION
                    assertTrue(
                        localX >= GiantPattern.EDGE_MARGIN
                    )
                    assertTrue(
                        localX <= GiantPattern.REGION -
                            GiantPattern.EDGE_MARGIN
                    )
                    assertTrue(
                        localZ >= GiantPattern.EDGE_MARGIN
                    )
                    assertTrue(
                        localZ <= GiantPattern.REGION -
                            GiantPattern.EDGE_MARGIN
                    )
                    centres.add(c)
                }
            }
            for (i in centres.indices) {
                for (j in i + 1 until centres.size) {
                    val dx = (centres[i][0] -
                        centres[j][0]).toDouble()
                    val dz = (centres[i][2] -
                        centres[j][2]).toDouble()
                    val dist = sqrt(dx * dx + dz * dz)
                    assertTrue(
                        "seed $seed dist $dist",
                        dist >= GiantPattern.MIN_CENTER_DIST
                    )
                }
            }
        }
    }

    @Test
    fun patternSpawnAnnulusGuaranteed() {
        // Every spawn-centre position in its +-6000 range,
        // several hash rolls: the spawn region's centre
        // lands 6800..11200 from the spawn centre (so
        // 6000..12000 from the actual spawn point, which
        // is within 512) and keeps the edge margin.
        val hashes = listOf(
            0f to 0f, 0.5f to 0.5f, 0.99f to 0.01f,
            0.13f to 0.87f, 0.75f to 0.25f
        )
        var sx = -6000
        while (sx <= 6000) {
            var sz = -6000
            while (sz <= 6000) {
                val rx = Math.floorDiv(sx, GiantPattern.REGION)
                val rz = Math.floorDiv(sz, GiantPattern.REGION)
                for ((hx, hz) in hashes) {
                    val c = GiantPattern.center(
                        rx, rz, hx, hz, sx, sz
                    )
                    val dx = (c[0] - sx).toDouble()
                    val dz = (c[1] - sz).toDouble()
                    val dist = sqrt(dx * dx + dz * dz)
                    assertTrue(
                        "spawn $sx,$sz centre ${c[0]},${c[1]}" +
                            " dist $dist",
                        dist >= GiantPattern.SPAWN_MIN_DIST &&
                            dist <= GiantPattern.SPAWN_MAX_DIST
                    )
                    val localX = c[0] - rx * GiantPattern.REGION
                    val localZ = c[1] - rz * GiantPattern.REGION
                    assertTrue(
                        localX >= GiantPattern.EDGE_MARGIN &&
                            localX <= GiantPattern.REGION -
                            GiantPattern.EDGE_MARGIN
                    )
                    assertTrue(
                        localZ >= GiantPattern.EDGE_MARGIN &&
                            localZ <= GiantPattern.EDGE_MARGIN +
                            GiantPattern.REGION -
                            2 * GiantPattern.EDGE_MARGIN
                    )
                }
                sz += 750
            }
            sx += 750
        }
    }

    @Test
    fun patternRecognisableAtMinMapZoom() {
        // Minimum map scale 0.045 -> cell 128. Ring and bar
        // sample points must colour their map cell; the
        // centre and far outside must not.
        val cx = 100000
        val cz = -50000
        for (deg in 0 until 360 step 5) {
            val a = Math.toRadians(deg.toDouble())
            val x = cx + (cos(a) * 2392).toInt()
            val z = cz + (sin(a) * 2392).toInt()
            assertTrue(
                "ring $deg",
                GiantPattern.mapCoverage(x, z, 128, cx, cz)
            )
        }
        for (x in -2000..2000 step 250) {
            assertTrue(
                GiantPattern.mapCoverage(
                    cx + x, cz + 165, 128, cx, cz
                )
            )
            assertTrue(
                GiantPattern.mapCoverage(
                    cx + x, cz - 165, 128, cx, cz
                )
            )
        }
        assertFalse(
            GiantPattern.mapCoverage(cx, cz, 128, cx, cz)
        )
        assertFalse(
            GiantPattern.mapCoverage(
                cx + 4000, cz, 128, cx, cz
            )
        )
    }

    @Test
    fun mansionPlanShape() {
        for (variant in 0..2) {
            val plan = Mansion.plan(variant)
            assertTrue(
                "rooms ${plan.rooms.size}",
                plan.rooms.size >= 40
            )
            assertTrue(
                "chests ${plan.chests.size}",
                plan.chests.size in 18..26
            )
            assertTrue(
                plan.chests.count { it.tier == 3 } >= 5
            )
            assertTrue(
                plan.chests.count { it.tier == 2 } >= 3
            )
            assertTrue(plan.guards.size in 8..14)
            assertTrue(
                "lights ${plan.lights.size}",
                plan.lights.size in 90..130
            )
            // Every planned chest is really stamped, and
            // no extra chests appear.
            var stampedChests = 0
            var maxDy = Int.MIN_VALUE
            var mainMaxDy = Int.MIN_VALUE
            var torches = 0
            for (v in -2..Mansion.D + 6) {
                for (u in -2..Mansion.W + 2) {
                    for (dy in -8..Mansion.TOWER_HEIGHT + 4) {
                        val b = Mansion.blockAt(plan, u, v, dy)
                        if (b == Blocks.CHEST) stampedChests++
                        if (b == Blocks.TORCH) torches++
                        if (b != Mansion.LEAVE &&
                            b != Blocks.AIR
                        ) {
                            if (dy > maxDy) maxDy = dy
                            val tower = u in 57..71 && v in 1..15
                            if (!tower && dy > mainMaxDy) {
                                mainMaxDy = dy
                            }
                        }
                    }
                }
            }
            assertEquals(plan.chests.size, stampedChests)
            assertEquals(Mansion.TOWER_HEIGHT - 1, maxDy)
            // Main roof ridge at 33; only chimneys (37)
            // rise above it outside the tower.
            assertEquals(37, mainMaxDy)
            assertTrue(
                Mansion.blockAt(
                    plan, 36, 26, Mansion.MAIN_HEIGHT - 1
                ) != Blocks.AIR
            )
            assertEquals(
                Blocks.AIR,
                Mansion.blockAt(plan, 36, 26, Mansion.MAIN_HEIGHT)
            )
            assertTrue("torches $torches", torches >= 40)
            // Block budget for the stamp/mesh cost model.
            assertTrue(
                "blocks ${plan.blockCount}",
                plan.blockCount in 20000..90000
            )
            // Floors present: basement + three above ground.
            for (floor in 0..3) {
                assertTrue(
                    plan.rooms.any { it.floor == floor }
                )
            }
            // Deterministic: same variant, same plan counts.
            assertEquals(
                plan.blockCount,
                Mansion.plan(variant).blockCount
            )
        }
    }

    @Test
    fun mansionStairsAndDoorsConnect() {
        val plan = Mansion.plan(0)
        // Stair steps exist on every floor below the roof,
        // with slab openings above the runs.
        for (floor in 0..2) {
            val slab = Mansion.FLOOR_SLAB[floor]
            var steps = 0
            for (u in 2..9) {
                for (dy in slab + 1..slab + 7) {
                    val b = Mansion.blockAt(plan, u, 2, dy)
                    if (Blocks.isStairs(b)) steps++
                }
            }
            assertEquals("floor $floor steps", 7, steps)
            assertEquals(
                Blocks.AIR,
                Mansion.blockAt(
                    plan, 5, 2, Mansion.FLOOR_SLAB[floor + 1]
                )
            )
        }
        // Entrance doorway is open, balcony door exists.
        assertEquals(
            Blocks.AIR, Mansion.blockAt(plan, 35, 52, 1)
        )
        assertTrue(
            Blocks.isDoor(Mansion.blockAt(plan, 36, 52, 1))
        )
        // Secret rooms hide behind bookshelves.
        var secretDoors = 0
        for (floor in 0..3) {
            for (cell in plan.doors[floor]) {
                if (cell.toInt() == 3) secretDoors++
            }
        }
        assertTrue(secretDoors >= 2)
    }

    @Test
    fun mansionPlacementSampling() {
        // 20 seeds x 9 regions: count mansions, verify
        // every found centre honours the placement rules.
        var found = 0
        var candidates = 0
        for (seed in 1L..20L) {
            val w = World(
                seed * 104729L, generatorVersion = 14,
                undergroundDepth = 128
            )
            val spawn = w.spawnBlock()
            for (rz in -1..1) {
                for (rx in -1..1) {
                    candidates++
                    val c = w.mansionCenterRaw(rx, rz)
                        ?: continue
                    found++
                    val dx = (c[0] - spawn[0]).toDouble()
                    val dz = (c[2] - spawn[2]).toDouble()
                    assertTrue(sqrt(dx * dx + dz * dz) >= 192)
                    assertTrue(c[1] >= World.SEA + 2)
                    assertTrue(c[1] <= w.snowLine() - 6)
                    assertFalse(w.inPatternBand(c[0], c[2]))
                    assertTrue(c[3] in 0..3)
                    assertTrue(c[4] in 0..2)
                    // Deterministic on re-query.
                    val again = w.mansionCenterRaw(rx, rz)
                    assertNotNull(again)
                    assertEquals(c[0], again!![0])
                    assertEquals(c[2], again[2])
                }
            }
        }
        println(
            "mansion sampling: $found/$candidates regions"
        )
        assertTrue("found $found", found >= 3)
    }

    @Test
    fun mansionAndPatternStampIntoChunks() {
        val w = World(
            424242L, generatorVersion = 14,
            undergroundDepth = 128
        )
        // Find a mansion by scanning regions (bounded).
        var mansion: IntArray? = null
        outer@ for (rz in -6..6) {
            for (rx in -6..6) {
                mansion = w.mansionCenterRaw(rx, rz)
                if (mansion != null) break@outer
            }
        }
        assertNotNull("no mansion in scan", mansion)
        val m = mansion!!
        val plan = Mansion.plan(m[4])
        // Generate every chunk the footprint touches and
        // count stamped chests across chunk borders.
        var chests = 0
        var torches = 0
        val cx0 = w.chunkXOf(m[0] - 52)
        val cx1 = w.chunkXOf(m[0] + 52)
        val cz0 = w.chunkZOf(m[2] - 52)
        val cz1 = w.chunkZOf(m[2] + 52)
        for (cz in cz0..cz1) {
            for (cx in cx0..cx1) {
                val data = w.generateChunkData(cx, cz)
                for (y in 0 until World.HEIGHT) {
                    for (lz in 0 until World.CHUNK) {
                        for (lx in 0 until World.CHUNK) {
                            val b = data.getLocal(lx, y, lz)
                            if (b == Blocks.CHEST) chests++
                            if (b == Blocks.TORCH) torches++
                        }
                    }
                }
            }
        }
        assertEquals(plan.chests.size, chests)
        assertTrue("torches $torches", torches >= 40)
        // Chest tier lookup agrees with the plan.
        for (chest in plan.chests) {
            val off = Mansion.localToOffset(
                chest.u, chest.v, m[3]
            )
            val tier = w.mansionChestTier(
                m[0] + off[0],
                m[1] + w.yOffset + chest.dy,
                m[2] + off[1]
            )
            assertEquals(chest.tier, tier)
        }
        // Pattern chunk: obsidian floor, air above, height
        // and far-terrain material agree.
        val pc = w.patternCenter(0, 0)
        val bx = pc[0] + 2392
        val bz = pc[2]
        assertTrue(w.inPatternBand(bx, bz))
        assertEquals(pc[1], w.terrainHeight(bx, bz))
        assertEquals(
            Blocks.OBSIDIAN,
            w.surfaceBlockAt(bx, bz, pc[1])
        )
        val data = w.generateChunkData(
            w.chunkXOf(bx), w.chunkZOf(bz)
        )
        val lx = bx and 15
        val lz = bz and 15
        assertEquals(
            Blocks.OBSIDIAN,
            data.getLocal(lx, pc[1], lz)
        )
        assertEquals(
            Blocks.AIR,
            data.getLocal(lx, pc[1] + 1, lz)
        )
        assertEquals(
            Blocks.AIR,
            data.getLocal(lx, pc[1] + 20, lz)
        )
    }

    @Test
    fun oldSavesUntouched() {
        val old = World(
            424242L, generatorVersion = 13,
            undergroundDepth = 128
        )
        assertNull(old.mansionCenterRaw(0, 0))
        assertFalse(old.inPatternBand(2392, 0))
        // Loot tiers: generous and deterministic.
        val w = World(
            99L, generatorVersion = 14, undergroundDepth = 128
        )
        for (tier in 1..3) {
            val loot = w.mansionLoot(100, 140, -200, tier)
            assertTrue(loot.size >= 5)
            assertTrue(loot.sumOf { it.second } >= 15)
            assertEquals(
                loot, w.mansionLoot(100, 140, -200, tier)
            )
        }
        val grand = w.mansionLoot(100, 140, -200, 3)
        assertTrue(
            grand.any { it.first == Blocks.CRYSTAL.toInt() }
        )
        assertTrue(
            grand.any { it.first == Blocks.OBSIDIAN.toInt() }
        )
    }

    @Test
    fun mansionStateRoundTrip() {
        val entries = LinkedHashMap<Long, Int>()
        entries[MansionState.key(123, -456)] = 0b101
        entries[MansionState.key(-100000, 200000)] = 4095
        val decoded = MansionState.decode(
            MansionState.encode(entries)
        )
        assertEquals(entries, decoded)
        assertTrue(MansionState.decode("").isEmpty())
        assertTrue(
            MansionState.decode("garbage;;1,2").isEmpty()
        )
        // Bounded: oldest entries drop past the cap.
        val many = StringBuilder()
        for (i in 0 until MansionState.MAX_ENTRIES + 10) {
            if (i > 0) many.append(';')
            many.append(i).append(",0:1")
        }
        assertEquals(
            MansionState.MAX_ENTRIES,
            MansionState.decode(many.toString()).size
        )
    }

    @Test
    fun wiringGuards() {
        fun src(name: String): String {
            val candidates = listOf(
                File(
                    "src/main/java/com/tuxunworld/android/$name"
                ),
                File(
                    "app/src/main/java/com/tuxunworld/" +
                        "android/$name"
                ),
                File(
                    "repo/app/src/main/java/com/tuxunworld/" +
                        "android/$name"
                )
            )
            return candidates.firstOrNull { it.isFile }
                ?.readText() ?: ""
        }
        val world = src("World.kt")
        if (world.isNotEmpty()) {
            assertTrue(world.contains("stampMansions"))
            assertTrue(world.contains("stampGiantPattern"))
            assertTrue(world.contains("generatorVersion >= 14"))
            assertTrue(world.contains("Blocks.OBSIDIAN"))
        }
        val main = src("MainActivity.kt")
        if (main.isNotEmpty()) {
            assertTrue(main.contains("generatorVersion = 43"))
            assertTrue(main.contains("mansionState"))
        }
        val map = src("MapView.kt")
        if (map.isNotEmpty()) {
            assertFalse(map.contains("drawMansionMarkers"))
            assertTrue(src("MapEngine.kt").contains("mapCoverage"))
            assertTrue(map.contains("林间大宅")) // legend filter v6.85.0
        }
        val hud = src("HudView.kt")
        if (hud.isNotEmpty()) {
            assertTrue(hud.contains("林间大宅"))
        }
        val renderer = src("Renderer.kt")
        if (renderer.isNotEmpty()) {
            assertTrue(renderer.contains("tickMansionGuards"))
        }
        assertTrue(Survival.MAX_MONSTERS >= 14)
        // Wood stair facing ids (regression: east used to
        // map onto the slab id).
        assertEquals(Blocks.STAIRS, Blocks.stairsId(false, 0))
        assertEquals(Blocks.STAIRS_E, Blocks.stairsId(false, 1))
        assertEquals(Blocks.STAIRS_N, Blocks.stairsId(false, 2))
        assertEquals(Blocks.STAIRS_W, Blocks.stairsId(false, 3))
        assertEquals(
            Blocks.STONE_STAIRS_W, Blocks.stairsId(true, 3)
        )
        assertEquals(309, Blocks.OBSIDIAN)
        assertEquals("黑曜石", Blocks.NAMES[Blocks.OBSIDIAN])
        assertTrue(Blocks.isSolid(Blocks.OBSIDIAN))
        assertFalse(Blocks.isTransparent(Blocks.OBSIDIAN))
        assertEquals(
            138, Textures.tileFor(Blocks.OBSIDIAN, 2)
        )
    }

    @Test
    fun heapGuardTricklesAndStreamingFixesWired() {
        // v1.85 log: heap pinned 242-255/256, guard
        // blocked all generation past dist 1, detail
        // stuck 64/293 under far placeholders. The
        // guard is now a rate limit: nearest missing
        // chunks always progress.
        assertFalse(
            ChunkPipeline.heapGuardBlocks(0.99f, 5, 0)
        )
        assertTrue(
            ChunkPipeline.heapGuardBlocks(
                0.99f, 5,
                ChunkPipeline.HEAP_GUARD_GEN_PER_FRAME
            )
        )
        assertFalse(
            ChunkPipeline.heapGuardBlocks(0.99f, 1, 99)
        )
        assertFalse(
            ChunkPipeline.heapGuardBlocks(0.50f, 5, 99)
        )
        fun src(name: String): String {
            val roots = listOf(
                "app/src/main/java/com/tuxunworld/android/",
                "repo/app/src/main/java/com/tuxunworld/android/"
            )
            for (root in roots) {
                val f = java.io.File(root + name)
                if (f.exists()) return f.readText()
            }
            return ""
        }
        val renderer = src("Renderer.kt")
        if (renderer.isNotEmpty()) {
            // CME root fix: due keys snapshot before
            // submitting (submitMesh writes back into
            // neighbourRemeshDue).
            assertTrue(renderer.contains("neighbourDueScratch"))
            // Neighbour remesh only for stale snapshots.
            assertTrue(renderer.contains("snapshotAtMs < nowMs"))
            // Heap composition + GC hint diagnostics.
            assertTrue(renderer.contains("heapParts"))
            assertTrue(renderer.contains("gcHints"))
            // VAO bind cache in the band pass.
            assertTrue(renderer.contains("boundVao"))
        }
        val world = src("World.kt")
        if (world.isNotEmpty()) {
            assertTrue(world.contains("residentVoxelBytes"))
            assertTrue(world.contains("editEntryCount"))
        }
    }
}
