package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.51.0 content round: display cabinet (four facing variants
 * 261..264, opaque full cube, recipe, drops, tiles/labels, TW3
 * save and LAN EDIT round trips) plus cherry hedgehog / glacier
 * penguin biome tables, stats, herds and loot (animal cap and
 * culling unchanged); chunk goldens prove terrain froze.
 */
class V151Test {

    @Test
    fun displayCabinetEncodingAndRules() {
        assertEquals(110, Building.COUNT) // v1.53.0
        assertEquals(110, Building.allIds().size) // v1.53.0
        assertEquals(
            listOf(261, 262, 263, 264),
            Building.allIds().subList(62, 66)
        )
        assertEquals(260, Building.allIds()[61])
        for (id in 251..255) assertFalse(Building.isAny(id))
        val item = Items.DISPLAY_CABINET
        assertEquals(167, item)
        assertTrue(item in Items.ALL)
        assertTrue(Building.isBuildingItem(item))
        assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
        assertEquals("展示柜", Items.name(item))
        assertTrue(Items.describe(item).startsWith("方块"))
        // Glass doors on the facing side only; planks elsewhere
        // (plank tile 8, same as the cabinet).
        val frontDir = intArrayOf(4, 0, 5, 1)
        for (f in 0..3) {
            val b = Building.placedId(item, f)
            assertEquals(261 + f, b)
            assertTrue(Building.isAny(b))
            assertTrue(Building.isDisplayCabinet(b))
            assertEquals(Building.DISPLAY_CABINET, Building.kindOf(b))
            assertEquals(f, Building.displayCabinetFacing(b))
            assertEquals(item, Building.itemOf(b))
            assertEquals(item, Blocks.baseItem(b))
            assertEquals(item, Drops.yieldFor(b))
            assertEquals("展示柜", Blocks.NAMES[b])
            assertTrue(Blocks.isSolid(b))
            assertFalse(Blocks.isShape(b))
            assertFalse(Blocks.isTransparent(b))
            assertTrue(Building.isFullCube(b))
            assertFalse(Building.needsSupport(b))
            assertEquals(1f, Blocks.collisionHeight(b), 0.001f)
            assertEquals(1.6f, Blocks.hardness(b), 0.001f)
            // Wood-like: axe matches, pick does not.
            assertTrue(Items.digMultiplier(Items.WOOD_AXE, b) > 1f)
            assertEquals(
                1f, Items.digMultiplier(Items.STONE_PICK, b), 0.001f
            )
            for (dir in 0..5) {
                assertEquals(
                    if (dir == frontDir[f]) 126 else 8,
                    Textures.tileFor(b, dir)
                )
            }
            // LAN EDIT carries the wide id as itself.
            assertEquals(b, LanProtocol.wireBlock(b))
            val msg = LanProtocol.Msg.Edit(0, 5, 30, -9, b)
            val decoded = LanProtocol.decode(LanProtocol.encode(msg))
            assertEquals(msg, decoded)
            assertEquals(
                b,
                LanProtocol.normalizedBlock(
                    (decoded as LanProtocol.Msg.Edit).block
                )
            )
        }
    }

    @Test
    fun displayCabinetRecipeTilesLabelsMesh() {
        val recipe = Crafting.RECIPES.single {
            it.result == Items.DISPLAY_CABINET
        }
        assertEquals(1, recipe.resultCount)
        assertEquals(
            mapOf(
                Blocks.PLANKS.toInt() to 4,
                Blocks.GLASS.toInt() to 2
            ),
            recipe.cost
        )
        assertEquals(100, Crafting.RECIPES.size) // v6.70.0 glass // v1.53.0
        val inv = Inventory()
        inv.add(Blocks.PLANKS.toInt(), 4)
        inv.add(Blocks.GLASS.toInt(), 2)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(1, inv.count(Items.DISPLAY_CABINET))
        assertEquals(0, inv.count(Blocks.PLANKS.toInt()))
        assertEquals(0, inv.count(Blocks.GLASS.toInt()))
        assertEquals(24, Textures.ROWS)
        assertEquals(203, NativeUi.LABELS.size) // v1.53.0
        assertEquals("展示柜", NativeUi.LABELS[191])
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
        // Opaque full cube: a row of three merges into fewer
        // faces than three lone cubes, all in the opaque pass;
        // native tables flag it neither transparent nor shape.
        fun meshOf(cells: Set<Int>): ChunkMesher.MeshData =
            ChunkMesher.build(
                0, 0, 6,
                { x, y, z ->
                    if (y == 4 && z == 3 && x in cells) 261
                    else Blocks.AIR
                },
                ChunkMesher.EMPTY_TORCHES, true
            )
        val row = meshOf(setOf(3, 4, 5))
        val lone = meshOf(setOf(3))
        assertTrue(row.opaque.isNotEmpty())
        assertEquals(0, row.trans.size)
        assertTrue(row.opaque.size < lone.opaque.size * 3)
        val tables = ChunkMesher.buildNativeTables()
        for (f in 0..3) {
            val b = 261 + f
            val flags = tables.flags[b].toInt()
            assertEquals(0, flags and 1) // not transparent
            assertEquals(0, flags and 2) // not shape
            for (dir in 0..5) {
                assertEquals(
                    Textures.tileFor(b, dir), tables.tiles[b * 6 + dir]
                )
            }
        }
    }

    @Test
    fun displayCabinetSaveRoundTrip() {
        // No wide edits: still TW2, old versions read it.
        val plain = World(4242L, 11, true, 0.3f)
        plain.set(1, 20, 2, Blocks.GRASS)
        val plainEnc = plain.encodeEdits()
        assertEquals('2'.code.toByte(), plainEnc[2])
        assertFalse(World.hasWideMagic(plainEnc))
        // Display cabinets placed: TW3, every facing survives.
        val w = World(4242L, 11, true, 0.3f)
        for (f in 0..3) {
            w.set(
                2 + f, 300, 4,
                Building.placedId(Items.DISPLAY_CABINET, f)
            )
        }
        val enc = w.encodeEdits()
        assertEquals('3'.code.toByte(), enc[2])
        assertTrue(World.hasWideMagic(enc))
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(enc))
        restored.ensureChunk(0, 0)
        for (f in 0..3) {
            assertEquals(261 + f, restored.get(2 + f, 300, 4))
        }
        // Digging them away narrows back to TW2.
        for (f in 0..3) w.set(2 + f, 300, 4, Blocks.STONE)
        assertEquals('2'.code.toByte(), w.encodeEdits()[2])
    }

    @Test
    fun newFaunaBiomesAndTables() {
        assertEquals(
            Animals.CHERRY_PHEASANT, // v1.69.0
            Animals.kindFor(Survival.Biome.CHERRY, 0.2f)
        )
        assertEquals(
            Animals.CHERRY_HEDGEHOG, // v1.69.0 pheasant share
            Animals.kindFor(Survival.Biome.CHERRY, 0.55f)
        )
        assertEquals(
            Animals.BIRD, // v1.69.0 pheasant share
            Animals.kindFor(Survival.Biome.CHERRY, 0.82f)
        )
        assertEquals(
            Animals.RABBIT,
            Animals.kindFor(Survival.Biome.CHERRY, 0.95f)
        )
        assertEquals(
            Animals.GLACIER_SEAL, // seal v1.65.0
            Animals.kindFor(Survival.Biome.GLACIER, 0.2f)
        )
        assertEquals(
            Animals.FOX,
            Animals.kindFor(Survival.Biome.GLACIER, 0.8f)
        )
        assertEquals(
            Animals.GOAT,
            Animals.kindFor(Survival.Biome.GLACIER, 0.9f)
        )
        // Neighbours keep their residents; caves stay empty.
        assertEquals(
            Animals.MAPLE_SQUIRREL, // v1.59.0 squirrel took <0.35
            Animals.kindFor(Survival.Biome.MAPLE, 0.2f)
        )
        assertEquals(
            Animals.SNOW_YAK, // v1.69.0 reindeer share
            Animals.kindFor(Survival.Biome.SNOW, 0.6f)
        )
        assertFalse(Animals.canSpawnIn(Survival.Biome.CAVE))
        assertFalse(Animals.canSpawnIn(Survival.Biome.STALACTITE))
        for (biome in Survival.Biome.values()) {
            var roll = 0f
            while (roll < 1f) {
                val kind = Animals.kindFor(biome, roll)
                assertTrue(
                    kind in Animals.SHEEP..Animals.JUNGLE_TAPIR
                )
                roll += 0.01f
            }
        }
        // Frame budget unchanged: cap, radii, intervals.
        assertEquals(28, Animals.MAX_ANIMALS)
        assertEquals(72f, Animals.DRAW_RADIUS, 0.001f)
        assertEquals(48f, Animals.FAR_TICK_RADIUS, 0.001f)
        assertEquals(80f, Animals.DESPAWN_RADIUS, 0.001f)
        assertEquals(10, Animals.SPAWN_CANDIDATES)
    }

    @Test
    fun newFaunaStatsHerdsLoot() {
        assertEquals(21, Animals.CHERRY_HEDGEHOG)
        assertEquals(22, Animals.GLACIER_PENGUIN)
        assertEquals(5, Animals.healthFor(Animals.CHERRY_HEDGEHOG))
        assertEquals(6, Animals.healthFor(Animals.GLACIER_PENGUIN))
        assertEquals(
            0.9f, Animals.wanderSpeed(Animals.CHERRY_HEDGEHOG),
            0.001f
        )
        assertEquals(
            1.0f, Animals.wanderSpeed(Animals.GLACIER_PENGUIN),
            0.001f
        )
        assertTrue(
            Animals.fleeSpeed(Animals.CHERRY_HEDGEHOG) >
                Animals.wanderSpeed(Animals.CHERRY_HEDGEHOG)
        )
        assertTrue(
            Animals.fleeSpeed(Animals.GLACIER_PENGUIN) >
                Animals.wanderSpeed(Animals.GLACIER_PENGUIN)
        )
        assertTrue(
            Animals.herdSize(Animals.CHERRY_HEDGEHOG, 0.1f) in 1..2
        )
        assertTrue(
            Animals.herdSize(Animals.CHERRY_HEDGEHOG, 0.9f) in 1..2
        )
        assertTrue(
            Animals.herdSize(Animals.GLACIER_PENGUIN, 0.1f) in 2..4
        )
        assertTrue(
            Animals.herdSize(Animals.GLACIER_PENGUIN, 0.9f) in 2..4
        )
        assertEquals(
            Items.BERRY, Animals.lootFor(Animals.CHERRY_HEDGEHOG)
        )
        assertEquals(
            Items.RAW_FISH, Animals.lootFor(Animals.GLACIER_PENGUIN)
        )
        assertFalse(Animals.isSwimmer(Animals.CHERRY_HEDGEHOG))
        assertFalse(Animals.isSwimmer(Animals.GLACIER_PENGUIN))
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
}
