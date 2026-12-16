package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.67.0 content round: basalt stairs (four facing
 * variants 293..296, shape, recipe, drops, tiles/labels,
 * TW3 save and LAN EDIT round trips) plus rainforest
 * toucan / desert camel biome tables, stats, herds and loot
 * (animal cap and culling unchanged); chunk goldens prove
 * terrain formulas froze.
 */
class V167Test {

    @Test
    fun basaltStairsEncodingAndRules() {
        assertEquals(110, Building.COUNT)
        assertEquals(110, Building.allIds().size)
        assertEquals(
            listOf(293, 294, 295, 296),
            Building.allIds().subList(94, 98)
        )
        assertEquals(292, Building.allIds()[93])
        for (id in 251..255) assertFalse(Building.isAny(id))
        val item = Items.BASALT_STAIRS
        assertEquals(175, item)
        assertTrue(item in Items.ALL)
        assertTrue(Building.isBuildingItem(item))
        assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
        assertEquals("玄武岩台阶", Items.name(item))
        assertTrue(Items.describe(item).startsWith("方块"))
        for (f in 0..3) {
            val b = Building.placedId(item, f)
            assertEquals(293 + f, b)
            assertTrue(Building.isAny(b))
            assertTrue(Building.isBasaltStairs(b))
            assertTrue(Building.isBuildingStairs(b))
            assertEquals(Building.BASALT_STAIRS, Building.kindOf(b))
            assertEquals(f, Building.stairsFacing(b))
            assertEquals(item, Building.itemOf(b))
            assertEquals(item, Blocks.baseItem(b))
            assertEquals(item, Drops.yieldFor(b))
            assertEquals("玄武岩台阶", Blocks.NAMES[b])
            assertTrue(Blocks.isSolid(b))
            assertTrue(Blocks.isShape(b))
            assertTrue(Blocks.isTransparent(b))
            assertTrue(Blocks.isStairs(b))
            assertFalse(Building.isFullCube(b))
            assertFalse(Building.needsSupport(b))
            assertEquals(1f, Blocks.collisionHeight(b), 0.001f)
            assertEquals(2.6f, Blocks.hardness(b), 0.001f)
            // Stone-like: pick matches, axe does not.
            assertTrue(Items.digMultiplier(Items.STONE_PICK, b) > 1f)
            assertEquals(
                1f, Items.digMultiplier(Items.WOOD_AXE, b), 0.001f
            )
            for (dir in 0..5) {
                assertEquals(134, Textures.tileFor(b, dir))
            }
            // Same two-box stairs profile as sandstone.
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
        val south = Blocks.shapeBoxes(293)
        val north = Blocks.shapeBoxes(295)
        assertEquals(0.5f, south[1][2], 0.001f)
        assertEquals(0f, north[1][2], 0.001f)
        assertEquals(0.5f, north[1][5], 0.001f)
    }

    @Test
    fun basaltStairsRecipeTilesLabelsMesh() {
        val recipe = Crafting.RECIPES.single {
            it.result == Items.BASALT_STAIRS
        }
        assertEquals(4, recipe.resultCount)
        assertEquals(
            mapOf(Blocks.STONE to 6, Blocks.COAL to 1), recipe.cost
        )
        assertEquals(101, Crafting.RECIPES.size) // v6.70.0 glass
        val inv = Inventory()
        inv.add(Blocks.STONE, 6)
        inv.add(Blocks.COAL, 1)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(4, inv.count(Items.BASALT_STAIRS))
        assertEquals(0, inv.count(Blocks.STONE))
        assertEquals(0, inv.count(Blocks.COAL))
        assertEquals(24, Textures.ROWS)
        // Label atlas has room: 200 labels, old indices
        // unchanged (sandstone stairs still 198).
        assertEquals(203, NativeUi.LABELS.size)
        assertEquals("沙岩台阶", NativeUi.LABELS[198])
        assertEquals("玄武岩台阶", NativeUi.LABELS[199])
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
        // Shape pieces emit box by box into the opaque pass;
        // native tables flag them transparent shapes.
        for (f in 0..3) {
            val b = 293 + f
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
                assertEquals(134, tables.tiles[b * 6 + dir])
            }
        }
    }

    @Test
    fun basaltStairsSaveRoundTrip() {
        // No wide edits: still TW2, old versions read it.
        val plain = World(4242L, 11, true, 0.3f)
        plain.set(1, 20, 2, Blocks.GRASS)
        val plainEnc = plain.encodeEdits()
        assertEquals('2'.code.toByte(), plainEnc[2])
        assertFalse(World.hasWideMagic(plainEnc))
        // Basalt stairs placed: TW3, every facing survives.
        val w = World(4242L, 11, true, 0.3f)
        for (f in 0..3) {
            w.set(
                2 + f, 300, 4,
                Building.placedId(Items.BASALT_STAIRS, f)
            )
        }
        val enc = w.encodeEdits()
        assertEquals('3'.code.toByte(), enc[2])
        assertTrue(World.hasWideMagic(enc))
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(enc))
        restored.ensureChunk(0, 0)
        for (f in 0..3) {
            assertEquals(293 + f, restored.get(2 + f, 300, 4))
        }
        // Digging them away narrows back to TW2.
        for (f in 0..3) w.set(2 + f, 300, 4, Blocks.STONE)
        assertEquals('2'.code.toByte(), w.encodeEdits()[2])
    }

    @Test
    fun newFaunaBiomesAndTables() {
        assertEquals(
            Animals.RAINFOREST_TOUCAN,
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.2f)
        )
        assertEquals(
            Animals.JUNGLE_TAPIR, // v1.78.0 tapir took jungle <0.35
            Animals.kindFor(Survival.Biome.JUNGLE, 0.2f)
        )
        assertEquals(
            Animals.MOSS_SLOTH,
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.5f)
        )
        assertEquals(
            Animals.PARROT,
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.8f)
        )
        assertEquals(
            Animals.FROG,
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.95f)
        )
        assertEquals(
            Animals.DESERT_CAMEL,
            Animals.kindFor(Survival.Biome.DESERT, 0.2f)
        )
        assertEquals(
            Animals.DUNE_FENNEC,
            Animals.kindFor(Survival.Biome.DESERT, 0.5f)
        )
        assertEquals(
            Animals.RABBIT,
            Animals.kindFor(Survival.Biome.DESERT, 0.78f)
        )
        assertEquals(
            Animals.LIZARD,
            Animals.kindFor(Survival.Biome.DESERT, 0.9f)
        )
        assertEquals(
            Animals.CHICKEN,
            Animals.kindFor(Survival.Biome.DESERT, 0.97f)
        )
        // Neighbours keep their residents; caves stay empty.
        assertEquals(
            Animals.GLACIER_SEAL,
            Animals.kindFor(Survival.Biome.GLACIER, 0.2f)
        )
        assertEquals(
            Animals.OASIS_GERBIL,
            Animals.kindFor(Survival.Biome.OASIS, 0.2f)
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
        assertEquals(37, Animals.RAINFOREST_TOUCAN)
        assertEquals(38, Animals.DESERT_CAMEL)
        assertEquals(4, Animals.healthFor(Animals.RAINFOREST_TOUCAN))
        assertEquals(9, Animals.healthFor(Animals.DESERT_CAMEL))
        assertEquals(
            1.4f, Animals.wanderSpeed(Animals.RAINFOREST_TOUCAN),
            0.001f
        )
        assertEquals(
            0.9f, Animals.wanderSpeed(Animals.DESERT_CAMEL),
            0.001f
        )
        assertTrue(
            Animals.fleeSpeed(Animals.RAINFOREST_TOUCAN) >
                Animals.wanderSpeed(Animals.RAINFOREST_TOUCAN)
        )
        assertTrue(
            Animals.fleeSpeed(Animals.DESERT_CAMEL) >
                Animals.wanderSpeed(Animals.DESERT_CAMEL)
        )
        assertTrue(
            Animals.herdSize(Animals.RAINFOREST_TOUCAN, 0.1f) in 2..3
        )
        assertTrue(
            Animals.herdSize(Animals.RAINFOREST_TOUCAN, 0.9f) in 2..3
        )
        assertTrue(
            Animals.herdSize(Animals.DESERT_CAMEL, 0.1f) in 1..2
        )
        assertTrue(
            Animals.herdSize(Animals.DESERT_CAMEL, 0.9f) in 1..2
        )
        assertEquals(
            Items.BERRY_SEEDS,
            Animals.lootFor(Animals.RAINFOREST_TOUCAN)
        )
        assertEquals(
            Blocks.WOOL.toInt(),
            Animals.lootFor(Animals.DESERT_CAMEL)
        )
        assertFalse(Animals.isSwimmer(Animals.RAINFOREST_TOUCAN))
        assertFalse(Animals.isSwimmer(Animals.DESERT_CAMEL))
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
