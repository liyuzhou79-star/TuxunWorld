package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.69.0 content round: wooden awning (four facing
 * variants 297..300, stepped canopy shape, recipe, drops,
 * tiles/labels, TW3 save and LAN EDIT round trips) plus
 * cherry pheasant / snow reindeer biome tables, stats,
 * herds and loot (animal cap and culling unchanged);
 * chunk goldens prove terrain formulas froze.
 */
class V169Test {

    @Test
    fun awningEncodingAndRules() {
        assertEquals(110, Building.COUNT)
        assertEquals(110, Building.allIds().size)
        assertEquals(
            listOf(297, 298, 299, 300),
            Building.allIds().subList(98, 102)
        )
        assertEquals(296, Building.allIds()[97])
        for (id in 251..255) assertFalse(Building.isAny(id))
        val item = Items.AWNING
        assertEquals(176, item)
        assertTrue(item in Items.ALL)
        assertTrue(Building.isBuildingItem(item))
        assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
        assertEquals("木遮阳篷", Items.name(item))
        assertTrue(Items.describe(item).startsWith("方块"))
        for (f in 0..3) {
            val b = Building.placedId(item, f)
            assertEquals(297 + f, b)
            assertTrue(Building.isAny(b))
            assertTrue(Building.isAwning(b))
            assertFalse(Building.isBuildingStairs(b))
            assertEquals(Building.AWNING, Building.kindOf(b))
            assertEquals(f, Building.awningFacing(b))
            assertEquals(item, Building.itemOf(b))
            assertEquals(item, Blocks.baseItem(b))
            assertEquals(item, Drops.yieldFor(b))
            assertEquals("木遮阳篷", Blocks.NAMES[b])
            assertTrue(Blocks.isSolid(b))
            assertTrue(Blocks.isShape(b))
            assertTrue(Blocks.isTransparent(b))
            assertFalse(Blocks.isStairs(b))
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
                assertEquals(135, Textures.tileFor(b, dir))
            }
            // Five boxes: three canopy bands + two brackets.
            val boxes = Blocks.shapeBoxes(b)
            assertEquals(5, boxes.size)
            for (box in boxes) {
                assertTrue(box[0] >= 0f && box[3] <= 1f)
                assertTrue(box[1] >= 0f && box[4] <= 1f)
                assertTrue(box[2] >= 0f && box[5] <= 1f)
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
        // Facing rotates the slope: facing 0 high band at -z,
        // low front band at +z; facing 2 mirrored.
        val south = Blocks.shapeBoxes(297)
        assertEquals(0.92f, south[0][4], 0.001f)
        assertEquals(0f, south[0][2], 0.001f)
        assertEquals(0.52f, south[2][4], 0.001f)
        assertEquals(1f, south[2][5], 0.001f)
        val north = Blocks.shapeBoxes(299)
        assertEquals(0.92f, north[0][4], 0.001f)
        assertEquals(1f, north[0][5], 0.001f)
        assertEquals(0.52f, north[2][4], 0.001f)
        assertEquals(0f, north[2][2], 0.001f)
        // Facing 1 slopes down toward +x.
        val east = Blocks.shapeBoxes(298)
        assertEquals(0.92f, east[0][4], 0.001f)
        assertEquals(0.52f, east[2][4], 0.001f)
        assertTrue(east[2][3] > east[0][3] - 0.001f)
    }

    @Test
    fun awningRecipeTilesLabelsMesh() {
        val recipe = Crafting.RECIPES.single {
            it.result == Items.AWNING
        }
        assertEquals(2, recipe.resultCount)
        assertEquals(
            mapOf(Blocks.WOOL to 3, Blocks.PLANKS to 3),
            recipe.cost
        )
        assertEquals(107, Crafting.RECIPES.size) // v6.70.0 glass
        val inv = Inventory()
        inv.add(Blocks.WOOL, 3)
        inv.add(Blocks.PLANKS, 3)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(2, inv.count(Items.AWNING))
        assertEquals(0, inv.count(Blocks.WOOL))
        assertEquals(0, inv.count(Blocks.PLANKS))
        assertEquals(24, Textures.ROWS)
        // Label atlas has room: 201 labels, old indices
        // unchanged (basalt stairs still 199).
        assertEquals(203, NativeUi.LABELS.size)
        assertEquals("玄武岩台阶", NativeUi.LABELS[199])
        assertEquals("木遮阳篷", NativeUi.LABELS[200])
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
        // Shape pieces emit box by box into the opaque pass;
        // native tables flag them transparent shapes.
        for (f in 0..3) {
            val b = 297 + f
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
                assertEquals(135, tables.tiles[b * 6 + dir])
            }
        }
    }

    @Test
    fun awningSaveRoundTrip() {
        // No wide edits: still TW2, old versions read it.
        val plain = World(4242L, 11, true, 0.3f)
        plain.set(1, 20, 2, Blocks.GRASS)
        val plainEnc = plain.encodeEdits()
        assertEquals('2'.code.toByte(), plainEnc[2])
        assertFalse(World.hasWideMagic(plainEnc))
        // Awning placed: TW3, every facing survives.
        val w = World(4242L, 11, true, 0.3f)
        for (f in 0..3) {
            w.set(2 + f, 300, 4, Building.placedId(Items.AWNING, f))
        }
        val enc = w.encodeEdits()
        assertEquals('3'.code.toByte(), enc[2])
        assertTrue(World.hasWideMagic(enc))
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(enc))
        restored.ensureChunk(0, 0)
        for (f in 0..3) {
            assertEquals(297 + f, restored.get(2 + f, 300, 4))
        }
        // Digging them away narrows back to TW2.
        for (f in 0..3) w.set(2 + f, 300, 4, Blocks.STONE)
        assertEquals('2'.code.toByte(), w.encodeEdits()[2])
    }

    @Test
    fun newFaunaBiomesAndTables() {
        assertEquals(
            Animals.CHERRY_PHEASANT,
            Animals.kindFor(Survival.Biome.CHERRY, 0.2f)
        )
        assertEquals(
            Animals.CHERRY_HEDGEHOG,
            Animals.kindFor(Survival.Biome.CHERRY, 0.5f)
        )
        assertEquals(
            Animals.BIRD,
            Animals.kindFor(Survival.Biome.CHERRY, 0.75f)
        )
        assertEquals(
            Animals.CHICKEN,
            Animals.kindFor(Survival.Biome.CHERRY, 0.9f)
        )
        assertEquals(
            Animals.RABBIT,
            Animals.kindFor(Survival.Biome.CHERRY, 0.97f)
        )
        assertEquals(
            Animals.SNOW_REINDEER,
            Animals.kindFor(Survival.Biome.SNOW, 0.2f)
        )
        assertEquals(
            Animals.SNOW_YAK,
            Animals.kindFor(Survival.Biome.SNOW, 0.5f)
        )
        assertEquals(
            Animals.RABBIT,
            Animals.kindFor(Survival.Biome.SNOW, 0.78f)
        )
        assertEquals(
            Animals.FOX,
            Animals.kindFor(Survival.Biome.SNOW, 0.9f)
        )
        assertEquals(
            Animals.GOAT,
            Animals.kindFor(Survival.Biome.SNOW, 0.97f)
        )
        // Neighbours keep their residents; caves stay empty.
        assertEquals(
            Animals.RAINFOREST_TOUCAN,
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.2f)
        )
        assertEquals(
            Animals.DESERT_CAMEL,
            Animals.kindFor(Survival.Biome.DESERT, 0.2f)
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
        assertEquals(39, Animals.CHERRY_PHEASANT)
        assertEquals(40, Animals.SNOW_REINDEER)
        assertEquals(4, Animals.healthFor(Animals.CHERRY_PHEASANT))
        assertEquals(8, Animals.healthFor(Animals.SNOW_REINDEER))
        assertEquals(
            1.3f, Animals.wanderSpeed(Animals.CHERRY_PHEASANT),
            0.001f
        )
        assertEquals(
            1.0f, Animals.wanderSpeed(Animals.SNOW_REINDEER),
            0.001f
        )
        assertTrue(
            Animals.fleeSpeed(Animals.CHERRY_PHEASANT) >
                Animals.wanderSpeed(Animals.CHERRY_PHEASANT)
        )
        assertTrue(
            Animals.fleeSpeed(Animals.SNOW_REINDEER) >
                Animals.wanderSpeed(Animals.SNOW_REINDEER)
        )
        assertTrue(
            Animals.herdSize(Animals.CHERRY_PHEASANT, 0.1f) in 2..3
        )
        assertTrue(
            Animals.herdSize(Animals.CHERRY_PHEASANT, 0.9f) in 2..3
        )
        assertTrue(
            Animals.herdSize(Animals.SNOW_REINDEER, 0.1f) in 2..3
        )
        assertTrue(
            Animals.herdSize(Animals.SNOW_REINDEER, 0.9f) in 2..3
        )
        assertEquals(
            Items.BERRY_SEEDS,
            Animals.lootFor(Animals.CHERRY_PHEASANT)
        )
        assertEquals(
            Blocks.WOOL.toInt(),
            Animals.lootFor(Animals.SNOW_REINDEER)
        )
        assertFalse(Animals.isSwimmer(Animals.CHERRY_PHEASANT))
        assertFalse(Animals.isSwimmer(Animals.SNOW_REINDEER))
        // Pheasant hops; reindeer walks.
        assertEquals(6.2f, Animals.hopVy(Animals.CHERRY_PHEASANT), 0.001f)
        assertEquals(0f, Animals.hopVy(Animals.SNOW_REINDEER), 0.001f)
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
