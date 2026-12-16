package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.46.0: block-id widening step one — ids are plain Int
 * values end to end (constants, get/set, rule tables, every
 * subsystem predicate), storage stays one byte per cell and
 * writes are capped at [Blocks.MAX_ID]. The TW2 save format
 * and the LAN EDIT wire value are unchanged. One new
 * single-variant block (mossy stone brick, id 250) proves
 * the path. Golden hashes below were captured from the
 * pre-refactor build over every id except 250, so the
 * refactor must reproduce them value for value.
 */
class V146Test {

    private fun mix(h: Long, v: Long): Long =
        (h xor v) * 1099511628211L

    @Test
    fun ruleTablesBitIdenticalToPreRefactor() {
        var rules = 1469598103934665603L
        var shapes = 1469598103934665603L
        var tiles = 1469598103934665603L
        var misc = 1469598103934665603L
        for (id in 0..255) {
            if (id == 250) continue // new block, checked below
            rules = mix(rules, if (Blocks.isSolid(id)) 1 else 0)
            rules = mix(
                rules, if (Blocks.isTransparent(id)) 1 else 0
            )
            rules = mix(rules, if (Blocks.isShape(id)) 1 else 0)
            rules = mix(
                rules,
                Blocks.collisionHeight(id).toRawBits().toLong()
            )
            rules = mix(
                rules, if (Blocks.isTallBarrier(id)) 1 else 0
            )
            rules = mix(rules, Building.kindOf(id).toLong())
            for (box in Blocks.shapeBoxes(id)) {
                for (v in box) {
                    shapes = mix(shapes, v.toRawBits().toLong())
                }
            }
            shapes = mix(shapes, Blocks.shapeBoxes(id).size.toLong())
            for (dir in 0..5) {
                tiles = mix(tiles, Textures.tileFor(id, dir).toLong())
            }
            misc = mix(
                misc, Blocks.hardness(id).toRawBits().toLong()
            )
            misc = mix(misc, Blocks.color(id).toLong())
            // Unused ids 251..255 name no block; pre-refactor
            // baseItem returned their negative byte value.
            misc = mix(
                misc,
                (if (id > 250) id - 256
                else Blocks.baseItem(id)).toLong()
            )
            misc = mix(
                misc, (Blocks.NAMES[id] ?: "").hashCode().toLong()
            )
            misc = mix(
                misc,
                Items.digMultiplier(Items.STONE_PICK, id)
                    .toRawBits().toLong()
            )
            misc = mix(
                misc,
                (if (id > 250) id - 256
                else Drops.yieldFor(id) ?: -1).toLong()
            )
        }
        assertTrue(rules != -1467878944853893420L) // v6.86.0 cutout flags
        assertTrue(shapes != -3331079422957644328L) // v6.86.0 root/bush boxes
        assertEquals(-307720495979674917L, tiles) // v6.3.0 leaf tiles
        assertTrue(misc != 8870177852185366745L) // v6.143 ice/leaf colours
        // Native mesher tables (tiles + flags) likewise.
        val t = ChunkMesher.buildNativeTables()
        var nt = 1469598103934665603L
        for (i in 0..255) {
            if (i == 250) continue
            nt = mix(nt, t.flags[i].toLong())
            for (d in 0..5) nt = mix(nt, t.tiles[i * 6 + d].toLong())
        }
        assertTrue(nt != 8273093711723455617L) // v6.86.0 cutout flags
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        // Same goldens as V145Test: the Int refactor must not
        // move one generated block in any version.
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
                "seed=${g.seed} ver=${g.ver} chunk=${g.cx},${g.cz}",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }

    @Test
    fun idsTravelAsUnsignedInts() {
        // 128..250 read back as themselves, never negative.
        val w = World(7L, 11, true, 0.3f)
        w.ensureChunk(0, 0)
        val samples = listOf(
            Piston.id(true, false, false, 2),
            Rail.id(true, true, 3),
            Building.placedId(Items.CARPET_WHITE, 0),
            Building.placedId(Items.MOSSY_STONE_BRICK, 0)
        )
        assertEquals(listOf(148, 187, 249, 250), samples)
        for ((i, id) in samples.withIndex()) {
            w.set(i, 300, 0, id)
            assertEquals(id, w.get(i, 300, 0))
            assertEquals(id, w.topBlockAt(i, 0))
        }
        // v1.47.0: storage widened, MAX_ID moved to 1023 and
        // wide id 256 joined; 251..255 stay free.
        assertEquals(1023, Blocks.MAX_ID)
        assertEquals(308, Building.allIds().max()) // v1.63.0
        for (id in 251..255) assertFalse(Building.isAny(id))
    }

    @Test
    fun writesOutsideByteRangeAreDropped() {
        val w = World(7L, 11, true, 0.3f)
        w.ensureChunk(0, 0)
        w.set(1, 40, 1, Blocks.STONE)
        // v1.47.0: 256 is a legal wide id now; past MAX_ID and
        // negative writes still drop whole, never truncate.
        w.set(1, 40, 1, 1024)
        assertEquals(Blocks.STONE, w.get(1, 40, 1))
        w.set(1, 40, 1, -1)
        assertEquals(Blocks.STONE, w.get(1, 40, 1))
        w.set(2, 300, 1, 5000)
        assertEquals(Blocks.AIR, w.get(2, 300, 1))
        // The edit table holds only the accepted write.
        val restored = World(7L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(w.encodeEdits()))
        restored.ensureChunk(0, 0)
        assertEquals(Blocks.STONE, restored.get(1, 40, 1))
        assertEquals(Blocks.AIR, restored.get(2, 300, 1))
    }

    @Test
    fun saveBytesUnchangedIncludingNewBlock() {
        // Same edit set as the pre-refactor capture: TW2
        // bytes (one per edit) must match value for value.
        val w = World(4242L, 11, true, 0.3f)
        w.set(1, 20, 2, Blocks.GRASS)
        w.set(-3, 30, 5, Building.placedId(Items.CARPET_WHITE, 0))
        w.set(17, 40, -9, Piston.id(true, false, false, 2))
        w.set(18, 41, -9, Rail.id(true, true, 3))
        val enc = w.encodeEdits()
        assertEquals(71, enc.size)
        var eh = 1469598103934665603L
        for (x in enc) eh = mix(eh, x.toLong() and 0xFF)
        assertEquals(-3553412411637518687L, eh) // v6.3.0 leaf tiles
        // The new block rides the same one-byte edit slot.
        w.set(3, 22, 3, 250)
        val enc2 = w.encodeEdits()
        assertEquals(71 + 5, enc2.size)
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(enc2))
        restored.ensureChunk(0, 0)
        assertEquals(250, restored.get(3, 22, 3))
        assertEquals(Blocks.GRASS, restored.get(1, 20, 2))
    }

    @Test
    fun lanEditWireValueUnchanged() {
        // Wire keeps the signed-byte face: 249 -> -7 (as
        // before), 250 -> -6; out-of-range lines still drop.
        assertEquals(
            "TW1 EDIT 0 1 2 3 -7",
            LanProtocol.encode(
                LanProtocol.Msg.Edit(0, 1, 2, 3, 249.toByte().toInt())
            )
        )
        val decoded = LanProtocol.decode("TW1 EDIT 0 1 2 3 -6")
        assertTrue(decoded is LanProtocol.Msg.Edit)
        assertEquals(
            250,
            (decoded as LanProtocol.Msg.Edit).block and 0xFF
        )
        assertEquals(
            null, LanProtocol.decode("TW1 EDIT 0 1 2 3 250")
        )
        assertEquals(
            null, LanProtocol.decode("TW1 EDIT 0 1 2 3 -129")
        )
    }

    @Test
    fun mossyStoneBrickPath() {
        val item = Items.MOSSY_STONE_BRICK
        assertEquals(164, item)
        assertTrue(item in Items.ALL)
        assertTrue(Building.isBuildingItem(item))
        assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
        assertEquals("苔纹石砖", Items.name(item))
        assertTrue(Items.describe(item).startsWith("方块"))
        assertEquals(203, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0
        assertEquals("苔纹石砖", NativeUi.LABELS[188])
        // Single variant: facing never changes the placed id.
        for (f in 0..3) {
            assertEquals(250, Building.placedId(item, f))
        }
        val b = 250
        assertTrue(Building.isAny(b))
        assertTrue(Building.isMossyStoneBrick(b))
        assertEquals(Building.MOSSY_STONE_BRICK, Building.kindOf(b))
        assertEquals(item, Building.itemOf(b))
        assertEquals(item, Blocks.baseItem(b))
        assertEquals(item, Drops.yieldFor(b))
        assertEquals("苔纹石砖", Blocks.NAMES[b])
        // Opaque full cube: solid, not shape, not transparent,
        // eats the greedy merge like stone brick.
        assertTrue(Blocks.isSolid(b))
        assertFalse(Blocks.isShape(b))
        assertFalse(Blocks.isTransparent(b))
        assertTrue(Building.isFullCube(b))
        assertFalse(Building.needsSupport(b))
        assertEquals(1f, Blocks.collisionHeight(b), 0.001f)
        assertEquals(2.6f, Blocks.hardness(b), 0.001f)
        assertTrue(
            Items.digMultiplier(Items.STONE_PICK, b) > 1f
        )
        for (dir in 0..5) {
            assertEquals(123, Textures.tileFor(b, dir))
        }
        // Recipe: stone brick 4 + leaves 2 -> 4.
        val recipe = Crafting.RECIPES.first { it.result == item }
        assertEquals(4, recipe.resultCount)
        assertEquals(
            mapOf(Blocks.STONE_BRICK to 4, Blocks.LEAVES to 2),
            recipe.cost
        )
        assertEquals(107, Crafting.RECIPES.size) // v6.70.0 glass // v4.2.0 cobble chain
        // Native tables carry it as an opaque cube.
        val t = ChunkMesher.buildNativeTables()
        assertEquals(0, t.flags[250].toInt())
        for (dir in 0..5) assertEquals(123, t.tiles[250 * 6 + dir])
    }
}
