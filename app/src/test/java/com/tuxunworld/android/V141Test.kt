package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.41.0 performance round: 256-entry rule tables (kind /
 * solid / transparent / shape / collision height / tile),
 * shift-and-mask coordinate math, direct setLocal and far
 * terrain UV reuse — all equivalence transforms, with chunk
 * goldens proving the terrain formulas froze.
 */
class V141Test {

    @Test
    fun ruleTablesMatchFurnitureAndGateRules() {
        val table = Building.placedId(Items.TABLE, 0)
        val chair = Building.placedId(Items.CHAIR, 2)
        val bench = Building.placedId(Items.BENCH, 1)
        for (b in listOf(table, chair, bench)) {
            assertTrue(Blocks.isSolid(b))
            assertTrue(Blocks.isShape(b))
            assertTrue(Blocks.isTransparent(b))
            assertTrue(Building.needsSupport(b))
        }
        assertEquals(0.75f, Blocks.collisionHeight(table), 0f)
        assertEquals(1f, Blocks.collisionHeight(chair), 0f)
        assertEquals(0.5f, Blocks.collisionHeight(bench), 0f)
        assertEquals(Building.TABLE, Building.kindOf(table))
        assertEquals(Building.CHAIR, Building.kindOf(chair))
        assertEquals(Building.BENCH, Building.kindOf(bench))
        // Closed gate blocks like a fence; open gate is walked
        // through and is not solid.
        val gate = Building.placedId(Items.FENCE_GATE, 0)
        assertTrue(Blocks.isSolid(gate))
        assertEquals(1.5f, Blocks.collisionHeight(gate), 0f)
        val open = Building.toggledGate(gate)
        assertFalse(Blocks.isSolid(open))
        assertEquals(0f, Blocks.collisionHeight(open), 0f)
        // Carpet stepped over, coloured glass transparent but
        // not a shape, bookshelf an opaque full cube.
        val carpet = Building.placedId(Items.CARPET_RED, 0)
        assertEquals(0.08f, Blocks.collisionHeight(carpet), 0f)
        val glass = Building.placedId(Items.GLASS_CYAN, 0)
        assertTrue(Blocks.isTransparent(glass))
        assertFalse(Blocks.isShape(glass))
        val shelf = Building.placedId(Items.BOOKSHELF, 0)
        assertFalse(Blocks.isTransparent(shelf))
        assertFalse(Blocks.isShape(shelf))
        assertTrue(Building.isFullCube(shelf))
        // Non-building staples keep their answers.
        assertFalse(Blocks.isSolid(Blocks.AIR))
        assertFalse(Blocks.isSolid(Blocks.WATER))
        assertFalse(Blocks.isSolid(Blocks.TORCH))
        assertTrue(Blocks.isSolid(Blocks.STONE))
        assertFalse(Blocks.isTransparent(Blocks.STONE))
        assertFalse(Blocks.isShape(Blocks.STONE))
        assertEquals(1f, Blocks.collisionHeight(Blocks.STONE), 0f)
        assertEquals(-1, Building.kindOf(Blocks.STONE))
        // Every building variant resolves to a real kind and
        // non-building ids never do.
        for (b in Building.allIds()) {
            assertTrue(Building.kindOf(b) in 0..Building.BALUSTRADE)
        }
        var kinds = 0
        for (id in 0..Blocks.MAX_ID) {
            if (Building.kindOf(id) >= 0) kinds++
        }
        assertEquals(Building.COUNT, kinds)
    }

    @Test
    fun tileTableMatchesFacingRules() {
        // Bookshelf spines only on the facing side (dir 4 at
        // facing 0); other faces are planks.
        val shelf = Building.placedId(Items.BOOKSHELF, 0)
        val front = Textures.tileFor(shelf, 4)
        val side = Textures.tileFor(shelf, 0)
        val top = Textures.tileFor(shelf, 2)
        assertTrue(front != side)
        assertEquals(side, top)
        // Furniture tiles are direction-independent.
        val table = Building.placedId(Items.TABLE, 0)
        for (dir in 0..5) {
            assertEquals(
                Textures.tileFor(table, 0), Textures.tileFor(table, dir)
            )
        }
        // Grass top/side/bottom differ as before.
        assertTrue(
            Textures.tileFor(Blocks.GRASS, 2) !=
                Textures.tileFor(Blocks.GRASS, 4)
        )
        assertTrue(
            Textures.tileFor(Blocks.GRASS, 3) !=
                Textures.tileFor(Blocks.GRASS, 2)
        )
    }

    @Test
    fun shiftMaskCoordsMatchFloorDivMod() {
        val w = World(42L, 11, false, 0.3f)
        for (x in -513..513 step 7) {
            assertEquals(Math.floorDiv(x, 16), w.chunkXOf(x))
            assertEquals(Math.floorDiv(x, 16), w.chunkZOf(x))
            assertEquals(Math.floorMod(x, 16), x and 15)
        }
        // Negative-coordinate set/get round trip.
        w.set(-3, 40, -17, Blocks.GOLD)
        assertEquals(Blocks.GOLD, w.get(-3, 40, -17))
        w.set(-16, 41, -16, Blocks.CRYSTAL)
        assertEquals(Blocks.CRYSTAL, w.get(-16, 41, -16))
        assertEquals(Blocks.AIR, w.get(-15, 41, -16))
    }

    @Test
    fun setLocalMatchesIndexWrites() {
        fun viaIndex(): ChunkColumn {
            val c = ChunkColumn()
            for (y in 0..70 step 3) {
                c[(y * 16 + 9) * 16 + 7] = Blocks.STONE
            }
            c[(100 * 16 + 9) * 16 + 7] = Blocks.GOLD
            // Dig the top cell: column top must rescan.
            c[(100 * 16 + 9) * 16 + 7] = Blocks.AIR
            return c
        }
        val a = viaIndex()
        val b = ChunkColumn()
        for (y in 0..70 step 3) b.setLocal(7, y, 9, Blocks.STONE)
        b.setLocal(7, 100, 9, Blocks.GOLD)
        b.setLocal(7, 100, 9, Blocks.AIR)
        assertTrue(a.snapshot().contentEquals(b.snapshot()))
        assertEquals(a.sectionCount(), b.sectionCount())
        assertEquals(a.topY(), b.topY())
        assertEquals(a.columnTopY(7, 9), b.columnTopY(7, 9))
        assertEquals(69, b.columnTopY(7, 9))
        // Writing air into empty space allocates nothing, and
        // emptying a section frees it, via either path.
        val c = ChunkColumn()
        c.setLocal(1, 200, 1, Blocks.AIR)
        assertEquals(0, c.sectionCount())
        c.setLocal(1, 200, 1, Blocks.STONE)
        assertEquals(1, c.sectionCount())
        c.setLocal(1, 200, 1, Blocks.AIR)
        assertEquals(0, c.sectionCount())
        assertEquals(-1, c.columnTopY(1, 1))
        // getLocal / index reads agree everywhere sampled.
        val d = ChunkColumn()
        d.setLocal(0, 0, 0, Blocks.BEDROCK)
        d.setLocal(15, 511, 15, Blocks.CRYSTAL)
        d.setLocal(8, 255, 8, Blocks.LAVA)
        assertEquals(Blocks.BEDROCK, d[0])
        assertEquals(Blocks.CRYSTAL, d[(511 * 16 + 15) * 16 + 15])
        assertEquals(Blocks.LAVA, d.getLocal(8, 255, 8))
        assertEquals(Blocks.AIR, d.getLocal(8, 254, 8))
    }

    @Test
    fun farTerrainRepeatBuildIdentical() {
        val w = World(999L, 11, true, 0.3f)
        for (step in listOf(2, 4)) {
            val a = FarTerrain.build(w, 10, -7, step)
            val b = FarTerrain.build(w, 10, -7, step)
            assertTrue(a.vertices.contentEquals(b.vertices))
            assertEquals(a.minY, b.minY, 0f)
            assertEquals(a.maxY, b.maxY, 0f)
            // UVs stay inside the atlas.
            var i = 3
            while (i < a.vertices.size) {
                assertTrue(a.vertices[i] in 0f..1f)
                assertTrue(a.vertices[i + 1] in 0f..1f)
                i += 6
            }
        }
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
        // Same goldens as V140Test: the performance round must
        // not move a single generated block, old saves frozen.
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
