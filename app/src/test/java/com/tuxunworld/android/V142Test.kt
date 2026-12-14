package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.42.0 building expansion V + new ecosystem fauna: cabinet /
 * mossy wall / brick wall / log stairs encoding, facing, shape,
 * collision, recipes, drops, tiles/labels, greedy behaviour, LAN
 * EDIT round trip; marmot / reed heron biome tables, health,
 * speeds, herds and loot (animal cap and culling unchanged);
 * plus chunk goldens proving terrain formulas froze.
 */
class V142Test {

    @Test
    fun newFaunaBiomesAndTables() {
        assertEquals(
            Animals.MEADOW_PIKA, // pika took <0.35 in v1.63.0
            Animals.kindFor(Survival.Biome.MEADOW, 0.2f)
        )
        assertEquals(
            Animals.MARMOT, Animals.kindFor(Survival.Biome.MEADOW, 0.5f)
        )
        assertEquals(
            Animals.GOAT, Animals.kindFor(Survival.Biome.MEADOW, 0.75f)
        )
        assertEquals(
            Animals.BIRD, Animals.kindFor(Survival.Biome.MEADOW, 0.95f)
        )
        assertEquals(
            Animals.WETLAND_BEAVER, // v1.59.0 beaver took <0.35
            Animals.kindFor(Survival.Biome.WETLAND, 0.2f)
        )
        assertEquals(
            Animals.REED_HERON, Animals.kindFor(Survival.Biome.WETLAND, 0.6f) // v1.59.0
        )
        assertEquals(
            Animals.FROG, Animals.kindFor(Survival.Biome.WETLAND, 0.9f)
        )
        // Mudskipper arrived v1.61.0; otter keeps 0.35..0.70.
        assertEquals(
            Animals.MANGROVE_OTTER, Animals.kindFor(Survival.Biome.MANGROVE, 0.55f)
        )
        assertEquals(
            Animals.FROG, Animals.kindFor(Survival.Biome.MANGROVE, 0.9f)
        )
        assertFalse(Animals.canSpawnIn(Survival.Biome.CAVE))
        assertFalse(Animals.canSpawnIn(Survival.Biome.STALACTITE))
        assertEquals(
            Animals.MAPLE_SQUIRREL, // v1.59.0 squirrel took <0.35
            Animals.kindFor(Survival.Biome.MAPLE, 0.2f)
        )
        assertEquals(
            Animals.PLAINS_MEERKAT, Animals.kindFor(Survival.Biome.PLAINS, 0.2f) // v1.71.0 meerkat took <0.35
        )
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
        assertEquals(6, Animals.healthFor(Animals.MARMOT))
        assertEquals(5, Animals.healthFor(Animals.REED_HERON))
        assertTrue(
            Animals.fleeSpeed(Animals.MARMOT) >
                Animals.wanderSpeed(Animals.MARMOT)
        )
        // The heron stalks slowly, then bursts away.
        assertTrue(Animals.wanderSpeed(Animals.REED_HERON) < 1f)
        assertTrue(
            Animals.fleeSpeed(Animals.REED_HERON) >
                Animals.fleeSpeed(Animals.MARMOT)
        )
        assertTrue(Animals.herdSize(Animals.MARMOT, 0.1f) in 2..4)
        assertTrue(Animals.herdSize(Animals.MARMOT, 0.9f) in 2..4)
        assertTrue(Animals.herdSize(Animals.REED_HERON, 0.1f) in 1..2)
        assertTrue(Animals.herdSize(Animals.REED_HERON, 0.9f) in 1..2)
        assertEquals(Items.BERRY, Animals.lootFor(Animals.MARMOT))
        assertEquals(Items.RAW_FISH, Animals.lootFor(Animals.REED_HERON))
        assertFalse(Animals.isSwimmer(Animals.MARMOT))
        assertFalse(Animals.isSwimmer(Animals.REED_HERON))
    }

    @Test
    fun buildingFiveEncodingAndFacing() {
        assertEquals(106, Building.COUNT) // v1.53.0 // v1.49.0
        val ids = (236..245).map { it }
        assertTrue(Building.allIds().containsAll(ids)) // v1.44.0
        for (b in ids) {
            assertTrue(Building.isAny(b))
            assertTrue(b in Blocks.NAMES)
        }
        for (f in 0..3) {
            val cabinet = Building.placedId(Items.CABINET, f)
            assertEquals((236 + f), cabinet)
            assertEquals(f, Building.cabinetFacing(cabinet))
            assertEquals(Items.CABINET, Building.itemOf(cabinet))
            assertEquals(Items.CABINET, Blocks.baseItem(cabinet))
            val stairs = Building.placedId(Items.LOG_STAIRS, f)
            assertEquals((242 + f), stairs)
            assertEquals(f, Building.stairsFacing(stairs))
            assertEquals(Items.LOG_STAIRS, Building.itemOf(stairs))
            assertEquals(Items.LOG_STAIRS, Blocks.baseItem(stairs))
        }
        // Walls are symmetric: facing does not change the variant.
        for (f in 0..3) {
            assertEquals(240, Building.placedId(Items.MOSSY_WALL, f))
            assertEquals(241, Building.placedId(Items.BRICK_WALL, f))
        }
        assertEquals(
            Items.MOSSY_WALL, Blocks.baseItem(240)
        )
        assertEquals(
            Items.BRICK_WALL, Blocks.baseItem(241)
        )
        for (item in Items.CABINET..Items.LOG_STAIRS) {
            assertTrue(Building.isBuildingItem(item))
            assertTrue(item in Items.ALL)
            assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
            assertTrue(Items.name(item).isNotEmpty())
            assertTrue(Items.describe(item).startsWith("方块"))
        }
        // LAN EDIT carries every new variant byte.
        for (b in ids) {
            val msg = LanProtocol.Msg.Edit(0, 5, 30, -9, b.toByte().toInt())
            assertEquals(msg, LanProtocol.decode(LanProtocol.encode(msg)))
        }
    }

    @Test
    fun buildingFiveRules() {
        val cabinet = Building.placedId(Items.CABINET, 0)
        assertFalse(Blocks.isShape(cabinet))
        assertFalse(Blocks.isTransparent(cabinet))
        assertTrue(Blocks.isSolid(cabinet))
        assertTrue(Building.isFullCube(cabinet))
        assertFalse(Building.needsSupport(cabinet))
        assertEquals(1f, Blocks.collisionHeight(cabinet), 0.001f)
        assertEquals(1.6f, Blocks.hardness(cabinet), 0.001f)
        assertTrue(Items.digMultiplier(Items.STONE_AXE, cabinet) > 1f)
        assertEquals(1f, Items.digMultiplier(Items.STONE_PICK, cabinet), 0.001f)
        // Doors on the facing side only (south = +z = dir 4).
        assertEquals(115, Textures.tileFor(cabinet, 4))
        assertEquals(8, Textures.tileFor(cabinet, 2))
        assertEquals(8, Textures.tileFor(cabinet, 5))
        val cabinetE = Building.placedId(Items.CABINET, 1)
        assertEquals(115, Textures.tileFor(cabinetE, 0))
        assertEquals(8, Textures.tileFor(cabinetE, 4))

        for ((item, tile) in listOf(
            Items.MOSSY_WALL to 116, Items.BRICK_WALL to 117
        )) {
            val wall = Building.placedId(item, 0)
            assertTrue(Building.isWall(wall))
            assertTrue(Blocks.isShape(wall))
            assertTrue(Blocks.isTransparent(wall))
            assertTrue(Blocks.isSolid(wall))
            assertFalse(Building.needsSupport(wall))
            // Walls block jumps like the stone wall.
            assertEquals(1.5f, Blocks.collisionHeight(wall), 0.001f)
            assertEquals(
                Blocks.collisionHeight(Blocks.STONE_WALL),
                Blocks.collisionHeight(wall), 0.001f
            )
            assertEquals(2.6f, Blocks.hardness(wall), 0.001f)
            assertTrue(Items.digMultiplier(Items.STONE_PICK, wall) > 1f)
            assertEquals(1f, Items.digMultiplier(Items.STONE_AXE, wall), 0.001f)
            assertEquals(tile, Textures.tileFor(wall, 4))
            assertEquals(5, Blocks.shapeBoxes(wall).size)
        }

        val stairs = Building.placedId(Items.LOG_STAIRS, 0)
        assertTrue(Blocks.isStairs(stairs))
        assertTrue(Blocks.isShape(stairs))
        assertFalse(Building.needsSupport(stairs))
        assertEquals(1.6f, Blocks.hardness(stairs), 0.001f)
        assertTrue(Items.digMultiplier(Items.STONE_AXE, stairs) > 1f)
        assertEquals(118, Textures.tileFor(stairs, 2))
    }

    @Test
    fun logStairsRotateByFacing() {
        // High step sits toward +z at facing 0 and rotates with
        // the variant, matching the other building stairs.
        fun highStepCenter(b: Int): Pair<Float, Float> {
            val high = Blocks.shapeBoxes(b).maxByOrNull { it[4] }!!
            return (high[0] + high[3]) / 2f to (high[2] + high[5]) / 2f
        }
        val log = (0..3).map {
            highStepCenter(Building.placedId(Items.LOG_STAIRS, it))
        }
        assertEquals(4, log.toSet().size)
        assertTrue(log[0].second > 0.5f)
        assertTrue(log[2].second < 0.5f)
        val brick = (0..3).map {
            highStepCenter(Building.placedId(Items.BRICK_STAIRS, it))
        }
        assertEquals(brick, log)
    }

    @Test
    fun buildingFiveRecipes() {
        fun recipeOf(item: Int) =
            Crafting.RECIPES.single { it.result == item }
        assertEquals(
            mapOf(Blocks.PLANKS.toInt() to 6),
            recipeOf(Items.CABINET).cost
        )
        assertEquals(1, recipeOf(Items.CABINET).resultCount)
        assertEquals(
            mapOf(Blocks.STONE.toInt() to 6, Blocks.LEAVES.toInt() to 2),
            recipeOf(Items.MOSSY_WALL).cost
        )
        assertEquals(6, recipeOf(Items.MOSSY_WALL).resultCount)
        assertEquals(
            mapOf(Blocks.BRICK.toInt() to 6),
            recipeOf(Items.BRICK_WALL).cost
        )
        assertEquals(6, recipeOf(Items.BRICK_WALL).resultCount)
        assertEquals(
            mapOf(Blocks.LOG.toInt() to 6),
            recipeOf(Items.LOG_STAIRS).cost
        )
        assertEquals(4, recipeOf(Items.LOG_STAIRS).resultCount)
        // Crafting actually settles materials.
        val inv = Inventory()
        inv.add(Blocks.LOG.toInt(), 6)
        assertTrue(Crafting.craft(inv, recipeOf(Items.LOG_STAIRS)))
        assertEquals(4, inv.count(Items.LOG_STAIRS))
        assertEquals(0, inv.count(Blocks.LOG.toInt()))
    }

    @Test
    fun tilesLabelsAndGreedy() {
        assertEquals(18, Textures.ROWS)
        assertEquals(202, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0
        for (name in listOf("柜子", "苔石墙", "砖墙", "原木台阶")) {
            assertTrue(name in NativeUi.LABELS)
        }
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
        // Cabinet is an opaque full cube: greedy merges it.
        val cabinet = Building.placedId(Items.CABINET, 0)
        val get = { x: Int, y: Int, z: Int ->
            if (x in 0..15 && z in 0..15 && y == 4) cabinet
            else Blocks.AIR
        }
        val merged = ChunkMesher.build(0, 0, 6, get, ChunkMesher.EMPTY_TORCHES, true)
        val reference =
            ChunkMesher.build(0, 0, 6, get, ChunkMesher.EMPTY_TORCHES, false)
        assertTrue(
            "merged ${merged.opaque.size} vs ${reference.opaque.size}",
            merged.opaque.size < reference.opaque.size / 4
        )
        assertEquals(0, merged.trans.size)
        // Shape pieces never merge; like other shapes they emit
        // into the opaque pass box by box.
        for (item in listOf(
            Items.MOSSY_WALL, Items.BRICK_WALL, Items.LOG_STAIRS
        )) {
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
        val tables = ChunkMesher.buildNativeTables()
        val cabinetFlags = tables.flags[cabinet.toInt() and 0xFF].toInt()
        assertEquals(0, cabinetFlags and 1)
        assertEquals(0, cabinetFlags and 2)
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
        // Same goldens as V140Test: new fauna and building
        // pieces must not move a single generated block.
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
