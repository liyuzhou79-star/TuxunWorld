package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.44.0 building expansion VI + new ecosystem fauna: yellow /
 * green / purple / white carpet encoding, shape, support,
 * collision, recipes, drops, tiles/labels, LAN EDIT round trip;
 * canyon swift / stone badger biome tables, health, speeds,
 * herds and loot (animal cap and culling unchanged); plus chunk
 * goldens proving terrain formulas froze.
 */
class V144Test {

    @Test
    fun newFaunaBiomesAndTables() {
        assertEquals(
            Animals.CANYON_HYRAX, // hyrax took <0.35 in v1.63.0
            Animals.kindFor(Survival.Biome.CANYON, 0.2f)
        )
        assertEquals(
            Animals.CANYON_SWIFT, Animals.kindFor(Survival.Biome.CANYON, 0.6f)
        )
        assertEquals(
            Animals.LIZARD,
            Animals.kindFor(Survival.Biome.CANYON, 0.9f)
        )
        assertEquals(
            Animals.STONE_PANGOLIN, // v1.61.0 pangolin took <0.35
            Animals.kindFor(Survival.Biome.STONE_FOREST, 0.2f)
        )
        assertEquals(
            Animals.STONE_BADGER, // v1.61.0 badger keeps 0.35..0.70
            Animals.kindFor(Survival.Biome.STONE_FOREST, 0.6f)
        )
        assertEquals(
            Animals.SHEEP,
            Animals.kindFor(Survival.Biome.STONE_FOREST, 0.9f)
        )
        // Neighbours keep their residents; caves stay empty.
        assertEquals(
            Animals.MEADOW_PIKA, Animals.kindFor(Survival.Biome.MEADOW, 0.2f) // pika v1.63.0
        )
        assertEquals(
            Animals.WETLAND_BEAVER, // v1.59.0 beaver took <0.35
            Animals.kindFor(Survival.Biome.WETLAND, 0.2f)
        )
        assertFalse(Animals.canSpawnIn(Survival.Biome.CAVE))
        assertFalse(Animals.canSpawnIn(Survival.Biome.STALACTITE))
        // Every biome roll lands on a real kind.
        for (biome in Survival.Biome.values()) {
            var roll = 0f
            while (roll < 1f) {
                val kind = Animals.kindFor(biome, roll)
                assertTrue(kind in Animals.SHEEP..Animals.LAVA_SALAMANDER)
                roll += 0.01f
            }
        }
        // Frame budget unchanged: same cap, radii and intervals.
        assertEquals(28, Animals.MAX_ANIMALS)
        assertEquals(72f, Animals.DRAW_RADIUS, 0.001f)
        assertEquals(48f, Animals.FAR_TICK_RADIUS, 0.001f)
    }

    @Test
    fun newFaunaStatsHerdsLoot() {
        assertEquals(3, Animals.healthFor(Animals.CANYON_SWIFT))
        assertEquals(8, Animals.healthFor(Animals.STONE_BADGER))
        // The swift is the quickest thing in the canyon.
        assertTrue(
            Animals.fleeSpeed(Animals.CANYON_SWIFT) >
                Animals.fleeSpeed(Animals.BIRD)
        )
        assertTrue(
            Animals.wanderSpeed(Animals.CANYON_SWIFT) >
                Animals.wanderSpeed(Animals.STONE_BADGER)
        )
        assertTrue(
            Animals.fleeSpeed(Animals.STONE_BADGER) >
                Animals.wanderSpeed(Animals.STONE_BADGER)
        )
        assertTrue(Animals.herdSize(Animals.CANYON_SWIFT, 0.1f) in 2..4)
        assertTrue(Animals.herdSize(Animals.CANYON_SWIFT, 0.9f) in 2..4)
        assertTrue(Animals.herdSize(Animals.STONE_BADGER, 0.1f) in 1..3)
        assertTrue(Animals.herdSize(Animals.STONE_BADGER, 0.9f) in 1..3)
        assertEquals(
            Items.BERRY_SEEDS, Animals.lootFor(Animals.CANYON_SWIFT)
        )
        assertEquals(
            Blocks.STONE.toInt(), Animals.lootFor(Animals.STONE_BADGER)
        )
        assertFalse(Animals.isSwimmer(Animals.CANYON_SWIFT))
        assertFalse(Animals.isSwimmer(Animals.STONE_BADGER))
    }

    @Test
    fun carpetColoursEncodingAndRules() {
        assertEquals(106, Building.COUNT) // v1.53.0 // v1.49.0 // v1.46.0
        val ids = (246..249).map { it }
        assertEquals(ids, Building.allIds().subList(52, 56)) // v1.46.0: 250 appended after
        val items = listOf(
            Items.CARPET_YELLOW, Items.CARPET_GREEN,
            Items.CARPET_PURPLE, Items.CARPET_WHITE
        )
        for ((i, item) in items.withIndex()) {
            val b = ids[i]
            assertTrue(Building.isAny(b))
            assertTrue(Building.isCarpet(b))
            assertTrue(b in Blocks.NAMES)
            // Symmetric: facing does not change the variant.
            for (f in 0..3) {
                assertEquals(b, Building.placedId(item, f))
            }
            assertEquals(item, Building.itemOf(b))
            assertEquals(item, Blocks.baseItem(b))
            assertTrue(Building.isBuildingItem(item))
            assertTrue(item in Items.ALL)
            assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
            assertTrue(Items.name(item).isNotEmpty())
            assertTrue(Items.describe(item).startsWith("方块"))
            // Same thin profile as red/blue carpet.
            assertTrue(Blocks.isShape(b))
            assertTrue(Blocks.isTransparent(b))
            assertTrue(Blocks.isSolid(b))
            assertFalse(Building.isFullCube(b))
            assertTrue(Building.needsSupport(b))
            assertEquals(0.08f, Blocks.collisionHeight(b), 0.001f)
            assertEquals(0.12f, Blocks.hardness(b), 0.001f)
            assertEquals(
                Blocks.collisionHeight(
                    Building.placedId(Items.CARPET_RED, 0)
                ),
                Blocks.collisionHeight(b), 0.001f
            )
            val boxes = Blocks.shapeBoxes(b)
            assertEquals(1, boxes.size)
            assertEquals(0.08f, boxes[0][4], 0.001f)
            // LAN EDIT carries every new variant byte.
            val msg = LanProtocol.Msg.Edit(0, 5, 30, -9, b.toByte().toInt())
            assertEquals(msg, LanProtocol.decode(LanProtocol.encode(msg)))
        }
        // Tiles 119..122, distinct per colour.
        val tiles = ids.map { Textures.tileFor(it, 2) }
        assertEquals(listOf(119, 120, 121, 122), tiles)
    }

    @Test
    fun carpetColourRecipes() {
        fun recipeOf(item: Int) =
            Crafting.RECIPES.single { it.result == item }
        assertEquals(
            mapOf(
                Blocks.WOOL.toInt() to 1,
                Blocks.FLOWER_YELLOW.toInt() to 1
            ),
            recipeOf(Items.CARPET_YELLOW).cost
        )
        assertEquals(
            mapOf(Blocks.WOOL.toInt() to 1, Blocks.LEAVES.toInt() to 1),
            recipeOf(Items.CARPET_GREEN).cost
        )
        assertEquals(
            mapOf(
                Blocks.WOOL.toInt() to 1, Items.BERRY to 1,
                Blocks.FLOWER_BLUE.toInt() to 1
            ),
            recipeOf(Items.CARPET_PURPLE).cost
        )
        assertEquals(
            mapOf(Blocks.WOOL.toInt() to 1, Blocks.SNOW.toInt() to 1),
            recipeOf(Items.CARPET_WHITE).cost
        )
        for (item in Items.CARPET_YELLOW..Items.CARPET_WHITE) {
            assertEquals(2, recipeOf(item).resultCount)
        }
        // Crafting actually settles materials.
        val inv = Inventory()
        inv.add(Blocks.WOOL.toInt(), 1)
        inv.add(Blocks.SNOW.toInt(), 1)
        assertTrue(Crafting.craft(inv, recipeOf(Items.CARPET_WHITE)))
        assertEquals(2, inv.count(Items.CARPET_WHITE))
        assertEquals(0, inv.count(Blocks.WOOL.toInt()))
        assertEquals(0, inv.count(Blocks.SNOW.toInt()))
    }

    @Test
    fun tilesLabelsAndMesh() {
        assertEquals(18, Textures.ROWS)
        assertEquals(202, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0 // v1.46.0
        for (name in listOf("黄地毯", "绿地毯", "紫地毯", "白地毯")) {
            assertTrue(name in NativeUi.LABELS)
        }
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
        // Shape pieces never merge; like other shapes they emit
        // into the opaque pass box by box.
        for (item in Items.CARPET_YELLOW..Items.CARPET_WHITE) {
            val b = Building.placedId(item, 0)
            val mesh = ChunkMesher.build(
                0, 0, 6,
                { x, y, z ->
                    if (x == 3 && y == 4 && z == 3) b else Blocks.AIR
                },
                ChunkMesher.EMPTY_TORCHES, true
            )
            assertTrue(mesh.opaque.isNotEmpty())
            assertEquals(0, mesh.trans.size)
            // Native tables flag shapes as transparent shapes.
            val tables = ChunkMesher.buildNativeTables()
            val flags = tables.flags[b.toInt() and 0xFF].toInt()
            assertTrue(flags and 1 != 0) // transparent
            assertTrue(flags and 2 != 0) // shape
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
        // Same goldens as V142Test: new fauna and carpet
        // colours must not move a single generated block.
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
