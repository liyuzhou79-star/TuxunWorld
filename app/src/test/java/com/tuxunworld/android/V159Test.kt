package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.59.0 content round: bamboo stairs (four facing
 * variants 277..280, shape, recipe, drops, tiles/labels, TW3
 * save and LAN EDIT round trips) plus maple squirrel /
 * wetland beaver biome tables, stats, herds and loot
 * (animal cap and culling unchanged); chunk goldens prove
 * terrain formulas froze.
 */
class V159Test {

    @Test
    fun bambooStairsEncodingAndRules() {
        assertEquals(110, Building.COUNT)
        assertEquals(110, Building.allIds().size)
        assertEquals(
            listOf(277, 278, 279, 280),
            Building.allIds().subList(78, 82)
        )
        assertEquals(276, Building.allIds()[77])
        for (id in 251..255) assertFalse(Building.isAny(id))
        val item = Items.BAMBOO_STAIRS
        assertEquals(171, item)
        assertTrue(item in Items.ALL)
        assertTrue(Building.isBuildingItem(item))
        assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
        assertEquals("竹木台阶", Items.name(item))
        assertTrue(Items.describe(item).startsWith("方块"))
        for (f in 0..3) {
            val b = Building.placedId(item, f)
            assertEquals(277 + f, b)
            assertTrue(Building.isAny(b))
            assertTrue(Building.isBambooStairs(b))
            assertTrue(Building.isBuildingStairs(b))
            assertEquals(Building.BAMBOO_STAIRS, Building.kindOf(b))
            assertEquals(f, Building.stairsFacing(b))
            assertEquals(item, Building.itemOf(b))
            assertEquals(item, Blocks.baseItem(b))
            assertEquals(item, Drops.yieldFor(b))
            assertEquals("竹木台阶", Blocks.NAMES[b])
            assertTrue(Blocks.isSolid(b))
            assertTrue(Blocks.isShape(b))
            assertTrue(Blocks.isTransparent(b))
            assertTrue(Blocks.isStairs(b))
            assertFalse(Building.isFullCube(b))
            assertFalse(Building.needsSupport(b))
            assertEquals(1f, Blocks.collisionHeight(b), 0.001f)
            assertEquals(1.6f, Blocks.hardness(b), 0.001f)
            // Wood-like: axe matches, pick does not.
            assertTrue(Items.digMultiplier(Items.WOOD_AXE, b) > 1f)
            assertEquals(
                1f, Items.digMultiplier(Items.STONE_PICK, b), 0.001f
            )
            for (dir in 0..5) {
                assertEquals(130, Textures.tileFor(b, dir))
            }
            // Same two-box stairs profile as cherry stairs.
            val boxes = Blocks.shapeBoxes(b)
            assertEquals(2, boxes.size)
            assertEquals(0.5f, boxes[0][4], 0.001f)
            assertEquals(1f, boxes[1][4], 0.001f)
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
        // Facing rotates the high step: facing 0 high at +z,
        // facing 2 high at -z.
        val south = Blocks.shapeBoxes(277)
        val north = Blocks.shapeBoxes(279)
        assertEquals(0.5f, south[1][2], 0.001f)
        assertEquals(0f, north[1][2], 0.001f)
        assertEquals(0.5f, north[1][5], 0.001f)
    }

    @Test
    fun bambooStairsRecipeTilesLabelsMesh() {
        val recipe = Crafting.RECIPES.single {
            it.result == Items.BAMBOO_STAIRS
        }
        assertEquals(4, recipe.resultCount)
        assertEquals(
            mapOf(Blocks.BAMBOO to 6), recipe.cost
        )
        assertEquals(107, Crafting.RECIPES.size) // v6.70.0 glass
        val inv = Inventory()
        inv.add(Blocks.BAMBOO, 6)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(4, inv.count(Items.BAMBOO_STAIRS))
        assertEquals(0, inv.count(Blocks.BAMBOO))
        assertEquals(24, Textures.ROWS)
        assertEquals(203, NativeUi.LABELS.size)
        assertEquals("竹木台阶", NativeUi.LABELS[195])
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
        // Shape pieces emit box by box into the opaque pass;
        // native tables flag them transparent shapes.
        for (f in 0..3) {
            val b = 277 + f
            val mesh = ChunkMesher.build(
                0, 0, 6,
                { x, y, z ->
                    if (x == 3 && y == 4 && z == 3) b else Blocks.AIR
                },
                ChunkMesher.EMPTY_TORCHES, true
            )
            assertTrue(mesh.opaque.isNotEmpty())
            assertEquals(0, mesh.trans.size)
            val tables = ChunkMesher.buildNativeTables()
            val flags = tables.flags[b].toInt()
            assertTrue(flags and 1 != 0) // transparent
            assertTrue(flags and 2 != 0) // shape
            for (dir in 0..5) {
                assertEquals(130, tables.tiles[b * 6 + dir])
            }
        }
    }

    @Test
    fun bambooStairsSaveRoundTrip() {
        // No wide edits: still TW2, old versions read it.
        val plain = World(4242L, 11, true, 0.3f)
        plain.set(1, 20, 2, Blocks.GRASS)
        val plainEnc = plain.encodeEdits()
        assertEquals('2'.code.toByte(), plainEnc[2])
        assertFalse(World.hasWideMagic(plainEnc))
        // Bamboo stairs placed: TW3, every facing survives.
        val w = World(4242L, 11, true, 0.3f)
        for (f in 0..3) {
            w.set(
                2 + f, 300, 4,
                Building.placedId(Items.BAMBOO_STAIRS, f)
            )
        }
        val enc = w.encodeEdits()
        assertEquals('3'.code.toByte(), enc[2])
        assertTrue(World.hasWideMagic(enc))
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(enc))
        restored.ensureChunk(0, 0)
        for (f in 0..3) {
            assertEquals(277 + f, restored.get(2 + f, 300, 4))
        }
        // Digging them away narrows back to TW2.
        for (f in 0..3) w.set(2 + f, 300, 4, Blocks.STONE)
        assertEquals('2'.code.toByte(), w.encodeEdits()[2])
    }

    @Test
    fun newFaunaBiomesAndTables() {
        assertEquals(
            Animals.MAPLE_SQUIRREL,
            Animals.kindFor(Survival.Biome.MAPLE, 0.2f)
        )
        assertEquals(
            Animals.MAPLE_DEER,
            Animals.kindFor(Survival.Biome.MAPLE, 0.5f)
        )
        assertEquals(
            Animals.BIRD,
            Animals.kindFor(Survival.Biome.MAPLE, 0.78f)
        )
        assertEquals(
            Animals.SHEEP,
            Animals.kindFor(Survival.Biome.MAPLE, 0.9f)
        )
        assertEquals(
            Animals.CHICKEN,
            Animals.kindFor(Survival.Biome.MAPLE, 0.97f)
        )
        assertEquals(
            Animals.WETLAND_BEAVER,
            Animals.kindFor(Survival.Biome.WETLAND, 0.2f)
        )
        assertEquals(
            Animals.REED_HERON,
            Animals.kindFor(Survival.Biome.WETLAND, 0.5f)
        )
        assertEquals(
            Animals.CRAB,
            Animals.kindFor(Survival.Biome.WETLAND, 0.78f)
        )
        assertEquals(
            Animals.FROG,
            Animals.kindFor(Survival.Biome.WETLAND, 0.92f)
        )
        // Neighbours keep their residents; caves stay empty.
        assertEquals(
            Animals.CHERRY_PHEASANT, // v1.69.0
            Animals.kindFor(Survival.Biome.CHERRY, 0.2f)
        )
        assertEquals(
            Animals.MANGROVE_MUDSKIPPER, // v1.61.0
            Animals.kindFor(Survival.Biome.MANGROVE, 0.2f)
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
        assertEquals(29, Animals.MAPLE_SQUIRREL)
        assertEquals(30, Animals.WETLAND_BEAVER)
        assertEquals(4, Animals.healthFor(Animals.MAPLE_SQUIRREL))
        assertEquals(7, Animals.healthFor(Animals.WETLAND_BEAVER))
        assertEquals(
            1.5f, Animals.wanderSpeed(Animals.MAPLE_SQUIRREL),
            0.001f
        )
        assertEquals(
            0.9f, Animals.wanderSpeed(Animals.WETLAND_BEAVER),
            0.001f
        )
        assertTrue(
            Animals.fleeSpeed(Animals.MAPLE_SQUIRREL) >
                Animals.wanderSpeed(Animals.MAPLE_SQUIRREL)
        )
        assertTrue(
            Animals.fleeSpeed(Animals.WETLAND_BEAVER) >
                Animals.wanderSpeed(Animals.WETLAND_BEAVER)
        )
        assertTrue(
            Animals.herdSize(Animals.MAPLE_SQUIRREL, 0.1f) in 1..2
        )
        assertTrue(
            Animals.herdSize(Animals.MAPLE_SQUIRREL, 0.9f) in 1..2
        )
        assertTrue(
            Animals.herdSize(Animals.WETLAND_BEAVER, 0.1f) in 1..2
        )
        assertTrue(
            Animals.herdSize(Animals.WETLAND_BEAVER, 0.9f) in 1..2
        )
        assertEquals(
            Items.BERRY_SEEDS,
            Animals.lootFor(Animals.MAPLE_SQUIRREL)
        )
        assertEquals(
            Blocks.LOG.toInt(),
            Animals.lootFor(Animals.WETLAND_BEAVER)
        )
        assertFalse(Animals.isSwimmer(Animals.MAPLE_SQUIRREL))
        assertFalse(Animals.isSwimmer(Animals.WETLAND_BEAVER))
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
