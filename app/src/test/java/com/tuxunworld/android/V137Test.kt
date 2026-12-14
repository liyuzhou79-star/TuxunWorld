package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.37.0 performance round: village/waterfall stamp distance
 * early-outs, village centre/house caches, square lamp lights,
 * static villager trade tables, maintained column tops and
 * generator noise reordering. Everything except the lamp light
 * is an equivalence transform; chunk goldens are the pre-v1.33
 * values, so no generator version may move a single block.
 */
class V137Test {

    private fun findVillage(w: World): IntArray {
        for (rz in -6..6) for (rx in -6..6) {
            w.villageCenter(rx, rz)?.let { return it }
        }
        throw AssertionError("expected a village")
    }

    @Test
    fun stampReachesBoundaries() {
        val w = World(1L, 11)
        // Centre inside the chunk always reaches.
        assertTrue(w.stampReaches(8, 8, 0, 0, 22))
        // 22 blocks past the chunk edge still reaches, 23 not.
        assertTrue(w.stampReaches(-22, 8, 0, 0, 22))
        assertFalse(w.stampReaches(-23, 8, 0, 0, 22))
        assertTrue(w.stampReaches(15 + 22, 8, 0, 0, 22))
        assertFalse(w.stampReaches(15 + 23, 8, 0, 0, 22))
        assertFalse(w.stampReaches(8, -23, 0, 0, 22))
        // Waterfall radius 7.
        assertTrue(w.stampReaches(-7, 8, 0, 0, 7))
        assertFalse(w.stampReaches(-8, 8, 0, 0, 7))
        // Negative chunk bases.
        assertTrue(w.stampReaches(-16, -16, -16, -16, 22))
        assertFalse(w.stampReaches(-16 - 23, -16, -16, -16, 22))
    }

    @Test
    fun villageCenterAndHousesCachedAndStable() {
        val w = World(7919L, 11)
        val center = findVillage(w)
        val rx = Math.floorDiv(center[0], 160)
        val rz = Math.floorDiv(center[2], 160)
        // Same instance back from the cache, same values as a
        // fresh world computes.
        assertSame(center, w.villageCenter(rx, rz))
        val fresh = World(7919L, 11).villageCenter(rx, rz)
        assertNotNull(fresh)
        assertEquals(center.toList(), fresh!!.toList())
        val houses = w.villageHouses(center)
        assertSame(houses, w.villageHouses(center))
        assertTrue(houses.size in 3..5)
        val freshHouses = World(7919L, 11).villageHouses(fresh)
        assertEquals(
            houses.map { it.toList() },
            freshHouses.map { it.toList() }
        )
        // No-village regions stay null through the cache.
        var nulls = 0
        for (z in -6..6) for (x in -6..6) {
            if (w.villageCenter(x, z) == null) {
                nulls++
                assertEquals(null, w.villageCenter(x, z))
            }
        }
        assertTrue(nulls > 0)
    }

    @Test
    fun squareLampsLightThePlaza() {
        val w = World(7919L, 11)
        val center = findVillage(w)
        val lamps = w.villageLampPositions(center)
        assertTrue("lamp posts ${lamps.size}", lamps.isNotEmpty())
        val ccx = w.chunkXOf(center[0])
        val ccz = w.chunkZOf(center[2])
        for (dz in -1..1) for (dx in -1..1) {
            w.ensureChunk(ccx + dx, ccz + dz)
        }
        // Every lamp position holds the stamped lantern, with
        // fence posts below it.
        for (lamp in lamps) {
            assertTrue(
                Building.isLantern(w.get(lamp[0], lamp[1], lamp[2]))
            )
            assertEquals(
                Blocks.FENCE, w.get(lamp[0], lamp[1] - 1, lamp[2])
            )
            assertEquals(
                Blocks.FENCE, w.get(lamp[0], lamp[1] - 2, lamp[2])
            )
        }
        // Structure lights for the village chunk include the
        // lamp cells (they only had an emissive face before).
        val lights = w.structureLights(ccx, ccz)
        for (lamp in lamps) {
            assertTrue(
                "lamp light ${lamp.toList()}",
                lights.any {
                    it[0] == lamp[0] + 0.5f &&
                        it[1] == lamp[1] + 0.5f &&
                        it[2] == lamp[2] + 0.5f
                }
            )
        }
        // Far chunk in the same region: no village lights reach
        // it, so none are reported.
        assertTrue(
            w.structureLights(ccx + 6, ccz + 6).none {
                kotlin.math.abs(it[0] - center[0]) < 40f &&
                    kotlin.math.abs(it[2] - center[2]) < 40f
            }
        )
        // Older generators have no square lamps.
        assertTrue(
            World(7919L, 10).villageLampPositions(center).isEmpty()
        )
    }

    @Test
    fun tradeTablesStaticAndUnchanged() {
        for (profession in 0..3) {
            assertSame(
                Villagers.tradesFor(profession),
                Villagers.tradesFor(profession)
            )
            assertEquals(4, Villagers.tradesFor(profession).size)
            for (tier in 0 until Villagers.TIERS) {
                assertSame(
                    Villagers.costFor(profession, tier, 9),
                    Villagers.costFor(profession, tier, 9)
                )
                val base = Villagers.tradesFor(profession)[tier].cost
                assertEquals(
                    base, Villagers.costFor(profession, tier, 0)
                )
                val discounted =
                    Villagers.costFor(profession, tier, 9)
                if (tier < 2) {
                    assertEquals(
                        base.mapValues { maxOf(1, it.value - 1) },
                        discounted
                    )
                } else {
                    assertEquals(base, discounted)
                }
            }
        }
        // Unknown profession keeps the old fisher fallback.
        assertSame(
            Villagers.tradesFor(Villagers.FISHER),
            Villagers.tradesFor(99)
        )
        // Four-tier values spot-checked against v1.36.0.
        assertEquals(
            mapOf(Items.WHEAT to 4, Items.BERRY to 2),
            Villagers.tradesFor(Villagers.FARMER)[3].cost
        )
        assertEquals(
            Items.FENCE_GATE,
            Villagers.tradesFor(Villagers.WOODCUTTER)[3].getItem
        )
        assertEquals(
            3, Villagers.tradesFor(Villagers.FISHER)[3].getCount
        )
        assertEquals(
            Items.CHIMNEY_BRICK,
            Villagers.tradesFor(Villagers.MASON)[3].getItem
        )
    }

    @Test
    fun columnTopsMaintainedThroughEdits() {
        val c = ChunkColumn()
        fun idx(lx: Int, y: Int, lz: Int) =
            (y * World.CHUNK + lz) * World.CHUNK + lx
        assertEquals(-1, c.columnTopY(3, 4))
        assertEquals(-1, c.topY())
        c[idx(3, 10, 4)] = Blocks.STONE
        c[idx(3, 40, 4)] = Blocks.DIRT
        c[idx(3, 25, 4)] = Blocks.GRASS
        assertEquals(40, c.columnTopY(3, 4))
        assertEquals(47, c.topY())
        // Digging below the top does not move it.
        c[idx(3, 25, 4)] = Blocks.AIR
        assertEquals(40, c.columnTopY(3, 4))
        // Digging the top rescans to the next block down.
        c[idx(3, 40, 4)] = Blocks.AIR
        assertEquals(10, c.columnTopY(3, 4))
        assertEquals(15, c.topY())
        // Writing air into empty space allocates nothing.
        val sectionsBefore = c.sectionCount()
        c[idx(9, 300, 9)] = Blocks.AIR
        assertEquals(sectionsBefore, c.sectionCount())
        assertEquals(-1, c.columnTopY(9, 9))
        // Copy carries tops and highest section.
        val copy = c.copy()
        assertEquals(10, copy.columnTopY(3, 4))
        assertEquals(c.topY(), copy.topY())
        copy[idx(3, 10, 4)] = Blocks.AIR
        assertEquals(-1, copy.columnTopY(3, 4))
        assertEquals(-1, copy.topY())
        assertEquals(10, c.columnTopY(3, 4))
    }

    @Test
    fun topQueriesMatchBruteForceScan() {
        val w = World(1234567L, 11, true, 0.3f)
        val center = findVillage(w)
        val ccx = w.chunkXOf(center[0])
        val ccz = w.chunkZOf(center[2])
        for (dz in -1..1) for (dx in -1..1) {
            w.ensureChunk(ccx + dx, ccz + dz)
        }
        // A tall player build above one column.
        w.set(center[0], center[1] + 60, center[2], Blocks.PLANKS)
        for (z in center[2] - 20..center[2] + 20 step 2) {
            for (x in center[0] - 20..center[0] + 20 step 2) {
                var bruteY = -1
                var bruteSolid = -1
                for (y in World.HEIGHT - 1 downTo 0) {
                    val b = w.get(x, y, z)
                    if (bruteY < 0 && b != Blocks.AIR) bruteY = y
                    if (bruteSolid < 0 && Blocks.isSolid(b)) {
                        bruteSolid = y
                    }
                    if (bruteY >= 0 && bruteSolid >= 0) break
                }
                assertEquals(bruteY, w.topYAt(x, z))
                assertEquals(
                    if (bruteY < 0) Blocks.AIR
                    else w.get(x, bruteY, z),
                    w.topBlockAt(x, z)
                )
                if (bruteSolid >= 0) {
                    assertEquals(bruteSolid, w.heightAt(x, z))
                }
            }
        }
        // Digging the tall build back down restores the top.
        val before = w.topYAt(center[0], center[2])
        w.set(center[0], center[1] + 60, center[2], Blocks.AIR)
        assertTrue(w.topYAt(center[0], center[2]) < before)
    }

    private fun chunkHash(w: World, cx: Int, cz: Int): Long {
        val d = w.generateChunkData(cx, cz)
        var h = 1469598103934665603L
        for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
            for (lz in 0 until World.CHUNK) {
                for (lx in 0 until World.CHUNK) {
                    val b = d[(y * World.CHUNK + lz) *
                        World.CHUNK + lx].toLong() and 0xFF
                    h = (h xor b) * 1099511628211L
                }
            }
        }
        return h
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        // Same goldens as V133Test/V135Test (recorded pre-v1.33):
        // stamp early-outs, caches and noise reordering must not
        // move a single block in any generator version.
        data class Gold(
            val seed: Long, val ver: Int, val ex: Boolean,
            val cx: Int, val cz: Int, val hash: Long
        )
        val gold = listOf(
            Gold(12345L, 10, true, 0, 0, -4260105755584580075L),
            Gold(12345L, 10, true, 3, -2, 1618150181438637459L),
            Gold(12345L, 10, true, -5, 4, -5716837681636954594L),
            Gold(999L, 10, true, 12, 9, -6828419324046044977L),
            Gold(777L, 9, true, 0, 0, -6783223925238550732L),
            Gold(777L, 9, true, -5, 4, -365864003633944295L),
            Gold(42L, 7, false, 0, 0, 1497240471024225427L),
            Gold(42L, 7, false, 12, 9, -8360387587218797046L),
            Gold(42L, 4, false, -5, 4, -7346010730458898776L),
            Gold(42L, 1, false, 0, 0, 2091421538862123017L),
            Gold(42L, 1, false, 12, 9, 4783473577431765102L)
        )
        for (g in gold) {
            val w = World(g.seed, g.ver, g.ex, 0.3f)
            assertEquals(
                "seed=${g.seed} ver=${g.ver} chunk=${g.cx},${g.cz}",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
        // Village chunks (near and far in the region) generate
        // identically on repeat: early-out is deterministic.
        val w = World(7919L, 11)
        val center = findVillage(w)
        val ccx = w.chunkXOf(center[0])
        val ccz = w.chunkZOf(center[2])
        for (dx in listOf(0, 1, 3, 6)) {
            assertEquals(
                chunkHash(w, ccx + dx, ccz),
                chunkHash(World(7919L, 11), ccx + dx, ccz)
            )
        }
    }
}
