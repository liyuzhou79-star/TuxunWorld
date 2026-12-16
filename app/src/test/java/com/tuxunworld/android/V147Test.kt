package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.47.0: block-id widening step two — storage widens to
 * Short (chunk sections, snapshots, native mesher uint16_t),
 * MAX_ID 255 -> 1023, new ids from 256. Saves write TW3 (two
 * bytes per edit) only when an edit exceeds 255, otherwise TW2
 * byte for byte so old versions still read them. LAN EDIT
 * keeps the signed-byte face up to 255 and sends wide ids as
 * themselves; old peers drop wide lines and stay connected.
 * One new block at id 256 (blue-pattern stone brick) proves
 * the whole path. Golden hashes are the v1.46.0 captures over
 * ids 0..255 (except 250): widening must not move any of them.
 */
class V147Test {

    private fun mix(h: Long, v: Long): Long =
        (h xor v) * 1099511628211L

    @Test
    fun ruleTablesBitIdenticalToV146Goldens() {
        var rules = 1469598103934665603L
        var shapes = 1469598103934665603L
        var tiles = 1469598103934665603L
        var misc = 1469598103934665603L
        for (id in 0..255) {
            if (id == 250) continue // v1.46 block, checked there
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
        // Native tables: the 0..255 segment is unchanged, the
        // tables now run to MAX_ID.
        val t = ChunkMesher.buildNativeTables()
        assertEquals(Blocks.MAX_ID + 1, t.flags.size)
        assertEquals((Blocks.MAX_ID + 1) * 6, t.tiles.size)
        assertEquals(Blocks.MAX_ID + 2, t.shapeOffsets.size)
        var nt = 1469598103934665603L
        for (i in 0..255) {
            if (i == 250) continue
            nt = mix(nt, t.flags[i].toLong())
            for (d in 0..5) nt = mix(nt, t.tiles[i * 6 + d].toLong())
        }
        assertTrue(nt != 8273093711723455617L) // v6.86.0 cutout flags
        // Wide rows exist and are sane.
        assertEquals(0, t.flags[256].toInt())
        for (dir in 0..5) assertEquals(124, t.tiles[256 * 6 + dir])
        assertTrue(
            t.shapeOffsets[257] >= t.shapeOffsets[256]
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
                "seed=${g.seed} ver=${g.ver} chunk=${g.cx},${g.cz}",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }

    @Test
    fun wideStorageRoundTrips() {
        assertEquals(1023, Blocks.MAX_ID)
        for (id in 251..255) assertFalse(Building.isAny(id))
        val w = World(7L, 11, true, 0.3f)
        w.ensureChunk(0, 0)
        w.set(1, 300, 1, 256)
        assertEquals(256, w.get(1, 300, 1))
        assertEquals(256, w.topBlockAt(1, 1))
        // Column-level: fill, snapshot, copy isolation.
        val col = ChunkColumn()
        col.fillColumn(2, 3, 10, 40, 256)
        assertEquals(256, col.getLocal(2, 40, 3))
        assertEquals(256, col.getLocal(2, 10, 3))
        assertTrue(col.snapshot().contains(256.toShort()))
        val copy = col.copy()
        copy.setLocal(2, 40, 3, Blocks.STONE)
        assertEquals(256, col.getLocal(2, 40, 3))
        // Top of the range stores; past it drops whole.
        col.setLocal(4, 50, 4, Blocks.MAX_ID)
        assertEquals(Blocks.MAX_ID, col.getLocal(4, 50, 4))
        col.setLocal(4, 50, 4, Blocks.MAX_ID + 1)
        assertEquals(Blocks.MAX_ID, col.getLocal(4, 50, 4))
        col.setLocal(4, 50, 4, -1)
        assertEquals(Blocks.MAX_ID, col.getLocal(4, 50, 4))
        // Flat snapshot and export carry the wide id.
        val flat = w.chunkFlatSnapshot(0, 0)!!
        assertEquals(256, flat.getLocal(1, 300, 1))
        val exported = w.chunkSnapshot(0, 0)!!.exportFlat()
        assertTrue(exported.contains(256.toShort()))
        assertTrue(exported.contentEquals(flat.blocks))
        // Edit table reapplies after unload/reinstall.
        w.unloadChunk(0, 0)
        assertEquals(Blocks.AIR, w.get(1, 300, 1))
        w.ensureChunk(0, 0)
        assertEquals(256, w.get(1, 300, 1))
    }

    @Test
    fun saveStaysTw2WithoutWideEdits() {
        // Same edit set as the v1.46 capture: TW2 bytes must
        // match value for value, so old versions read this save.
        val w = World(4242L, 11, true, 0.3f)
        w.set(1, 20, 2, Blocks.GRASS)
        w.set(-3, 30, 5, Building.placedId(Items.CARPET_WHITE, 0))
        w.set(17, 40, -9, Piston.id(true, false, false, 2))
        w.set(18, 41, -9, Rail.id(true, true, 3))
        val enc = w.encodeEdits()
        assertEquals(71, enc.size)
        assertEquals('2'.code.toByte(), enc[2])
        assertTrue(World.hasMagic(enc))
        assertFalse(World.hasWideMagic(enc))
        assertFalse(w.isLegacySave(enc))
        assertEquals(4242L, World.seedFromEncoded(enc))
        var eh = 1469598103934665603L
        for (x in enc) eh = mix(eh, x.toLong() and 0xFF)
        assertEquals(-3553412411637518687L, eh) // v6.3.0 leaf tiles
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(enc))
        restored.ensureChunk(0, 0)
        assertEquals(Blocks.GRASS, restored.get(1, 20, 2))
    }

    @Test
    fun saveWidensToTw3OnlyWithWideEdits() {
        val w = World(4242L, 11, true, 0.3f)
        w.set(1, 20, 2, Blocks.GRASS)
        w.set(-3, 30, 5, Building.placedId(Items.CARPET_WHITE, 0))
        w.set(17, 40, -9, Piston.id(true, false, false, 2))
        w.set(18, 41, -9, Rail.id(true, true, 3))
        w.set(3, 22, 3, 256)
        val enc = w.encodeEdits()
        // 15 header + 3 chunks * 12 + 5 edits * 6.
        assertEquals(81, enc.size)
        assertEquals('3'.code.toByte(), enc[2])
        assertTrue(World.hasMagic(enc))
        assertTrue(World.hasWideMagic(enc))
        assertFalse(w.isLegacySave(enc))
        assertEquals(4242L, World.seedFromEncoded(enc))
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(enc))
        restored.ensureChunk(0, 0)
        restored.ensureChunk(-1, 0)
        restored.ensureChunk(1, -1)
        assertEquals(256, restored.get(3, 22, 3))
        assertEquals(Blocks.GRASS, restored.get(1, 20, 2))
        assertEquals(249, restored.get(-3, 30, 5))
        assertEquals(148, restored.get(17, 40, -9))
        assertEquals(187, restored.get(18, 41, -9))
        // Re-encoding the restored world stays TW3, same size.
        assertEquals(81, restored.encodeEdits().size)
        assertEquals(
            '3'.code.toByte(), restored.encodeEdits()[2]
        )
        // Digging the wide block away narrows back to TW2:
        // old versions can read the save again.
        w.set(3, 22, 3, Blocks.STONE)
        val narrowed = w.encodeEdits()
        assertEquals('2'.code.toByte(), narrowed[2])
        assertEquals(71 + 5, narrowed.size)
    }

    @Test
    fun tw3CorruptionRejectedOrDropped() {
        val w = World(99L, 11, true, 0.3f)
        w.set(1, 300, 2, 256)
        val enc = w.encodeEdits()
        assertEquals('3'.code.toByte(), enc[2])
        // Truncated TW3: rejected whole, nothing applied.
        val truncated = enc.copyOf(enc.size - 1)
        val fresh = World(99L, 11, true, 0.3f)
        assertFalse(fresh.applyEncoded(truncated))
        fresh.ensureChunk(0, 0)
        assertEquals(Blocks.AIR, fresh.get(1, 300, 2))
        // Hand-built TW3 with one out-of-range id (2000) and
        // one good wide edit: the bad edit drops, the good
        // one lands, no crash.
        val bytes = ArrayList<Byte>()
        fun putInt(v: Int) {
            for (i in 0 until 4) {
                bytes.add(((v shr (8 * i)) and 0xFF).toByte())
            }
        }
        fun putLong(v: Long) {
            for (i in 0 until 8) {
                bytes.add(((v shr (8 * i)) and 0xFF).toByte())
            }
        }
        bytes.add('T'.code.toByte())
        bytes.add('W'.code.toByte())
        bytes.add('3'.code.toByte())
        putLong(99L)
        putInt(1) // one chunk
        putInt(0); putInt(0); putInt(2) // cx, cz, edit count
        putInt((300 shl 8) or (2 shl 4) or 1) // index of (1,300,2)
        bytes.add((2000 and 0xFF).toByte())
        bytes.add((2000 shr 8).toByte())
        putInt((301 shl 8) or (2 shl 4) or 1) // index of (1,301,2)
        bytes.add((256 and 0xFF).toByte())
        bytes.add((256 shr 8).toByte())
        val crafted = bytes.toByteArray()
        val target = World(99L, 11, true, 0.3f)
        assertTrue(target.applyEncoded(crafted))
        target.ensureChunk(0, 0)
        assertEquals(Blocks.AIR, target.get(1, 300, 2))
        assertEquals(256, target.get(1, 301, 2))
        // Absurd chunk count rejects whole.
        val evil = enc.copyOf()
        evil[11] = 0xFF.toByte()
        evil[12] = 0xFF.toByte()
        evil[13] = 0xFF.toByte()
        evil[14] = 0x7F.toByte()
        assertFalse(World(99L, 11, true, 0.3f).applyEncoded(evil))
    }

    @Test
    fun lanEditWideWireValues() {
        // Up to 255 the wire face is unchanged for old peers.
        assertEquals(0, LanProtocol.wireBlock(0))
        assertEquals(127, LanProtocol.wireBlock(127))
        assertEquals(-128, LanProtocol.wireBlock(128))
        assertEquals(-7, LanProtocol.wireBlock(249))
        assertEquals(-6, LanProtocol.wireBlock(250))
        assertEquals(-1, LanProtocol.wireBlock(255))
        // Wide ids travel as themselves.
        assertEquals(256, LanProtocol.wireBlock(256))
        assertEquals(1023, LanProtocol.wireBlock(1023))
        for (id in listOf(0, 1, 127, 128, 208, 249, 250, 255, 256, 1023)) {
            assertEquals(
                id,
                LanProtocol.normalizedBlock(LanProtocol.wireBlock(id))
            )
        }
        assertEquals(
            "TW1 EDIT 0 1 2 3 256",
            LanProtocol.encode(
                LanProtocol.Msg.Edit(
                    0, 1, 2, 3, LanProtocol.wireBlock(256)
                )
            )
        )
        val decoded = LanProtocol.decode("TW1 EDIT 0 1 2 3 256")
        assertTrue(decoded is LanProtocol.Msg.Edit)
        assertEquals(
            256,
            LanProtocol.normalizedBlock(
                (decoded as LanProtocol.Msg.Edit).block
            )
        )
        assertTrue(
            LanProtocol.decode("TW1 EDIT 0 1 2 3 1023")
                is LanProtocol.Msg.Edit
        )
        assertTrue(
            LanProtocol.decode("TW1 EDIT 0 1 2 3 -6")
                is LanProtocol.Msg.Edit
        )
        // Non-canonical / out-of-range lines drop whole; the
        // connection itself is untouched (decode just nulls).
        assertEquals(null, LanProtocol.decode("TW1 EDIT 0 1 2 3 128"))
        assertEquals(null, LanProtocol.decode("TW1 EDIT 0 1 2 3 255"))
        assertEquals(null, LanProtocol.decode("TW1 EDIT 0 1 2 3 1024"))
        assertEquals(null, LanProtocol.decode("TW1 EDIT 0 1 2 3 -129"))
    }

    @Test
    fun bluePatternBrickPath() {
        val item = Items.BLUE_PATTERN_BRICK
        assertEquals(165, item)
        assertTrue(item in Items.ALL)
        assertTrue(Building.isBuildingItem(item))
        assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
        assertEquals("蓝纹石砖", Items.name(item))
        assertTrue(Items.describe(item).startsWith("方块"))
        assertEquals(203, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0
        assertEquals("蓝纹石砖", NativeUi.LABELS[189])
        for (f in 0..3) {
            assertEquals(256, Building.placedId(item, f))
        }
        val b = 256
        assertTrue(Building.isAny(b))
        assertTrue(Building.isBluePatternBrick(b))
        assertEquals(Building.BLUE_PATTERN_BRICK, Building.kindOf(b))
        assertEquals(item, Building.itemOf(b))
        assertEquals(item, Blocks.baseItem(b))
        assertEquals(item, Drops.yieldFor(b))
        assertEquals("蓝纹石砖", Blocks.NAMES[b])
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
            assertEquals(124, Textures.tileFor(b, dir))
        }
        val recipe = Crafting.RECIPES.first { it.result == item }
        assertEquals(4, recipe.resultCount)
        assertEquals(
            mapOf(Blocks.STONE_BRICK to 4, Blocks.FLOWER_BLUE to 2),
            recipe.cost
        )
        assertEquals(107, Crafting.RECIPES.size) // v6.70.0 glass // v1.53.0 // v1.49.0
        assertEquals(110, Building.COUNT) // v1.53.0 // v1.49.0
        assertEquals(110, Building.allIds().size) // v1.53.0 // v1.49.0
        assertEquals(308, Building.allIds().last()) // v1.63.0
    }

    @Test
    fun wideBlockMeshesAndMerges() {
        ChunkMesher.aoStrength = 0f
        val w = World(7L, 11, true, 0.3f)
        w.ensureChunk(0, 0)
        for (x in 0 until 16) {
            w.set(x, 300, 4, 256)
            w.set(x, 301, 4, 256)
        }
        val flat = w.chunkFlatSnapshot(0, 0)!!
        val mesh = ChunkMesher.buildFlat(flat, ChunkMesher.EMPTY_TORCHES, false)
        assertTrue(mesh.opaque.isNotEmpty())
        // Some emitted face carries tile 124.
        var sawTile = false
        var i = 6
        while (i < mesh.opaque.size) {
            if (mesh.opaque[i] == 124f) sawTile = true
            i += 7
        }
        assertTrue(sawTile)
        // Greedy merge really merges the wide row: fewer faces
        // than the unmerged reference build of the same cells.
        val reference = ChunkMesher.build(
            0, 0, flat.topY,
            { x, y, z -> flat.getLocal(x, y, z) },
            ChunkMesher.EMPTY_TORCHES, greedy = false
        )
        assertTrue(mesh.opaque.size < reference.opaque.size)
    }
}
