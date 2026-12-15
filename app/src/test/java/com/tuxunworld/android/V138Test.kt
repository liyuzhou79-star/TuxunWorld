package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.38.0 new ecosystem fauna + building expansion III: bamboo
 * bear / reef fish / lava beast biome tables, health, speeds,
 * herds, loot and the fish water-spawn rule (animal cap and
 * culling unchanged), and bookshelf / picture frame / flower pot /
 * brick stairs encoding, facing, shape, support, collision,
 * recipes, drops, tiles/labels, greedy merge, LAN EDIT round
 * trip, plus chunk goldens proving the terrain formulas froze.
 */
class V138Test {

    @Test
    fun newFaunaBiomesAndTables() {
        assertEquals(
            Animals.BAMBOO_PANDA, // v1.57.0 panda took <0.35
            Animals.kindFor(Survival.Biome.BAMBOO, 0.2f)
        )
        assertEquals(
            Animals.CHICKEN,
            Animals.kindFor(Survival.Biome.BAMBOO, 0.7f)
        )
        assertEquals(
            Animals.RABBIT,
            Animals.kindFor(Survival.Biome.BAMBOO, 0.9f)
        )
        // v1.78.0: reef turtle took the <0.35 share.
        assertEquals(
            Animals.REEF_TURTLE,
            Animals.kindFor(Survival.Biome.REEF, 0f)
        )
        for (roll in listOf(0.5f, 0.99f)) {
            assertEquals(
                Animals.REEF_FISH,
                Animals.kindFor(Survival.Biome.REEF, roll)
            )
        }
        // v1.71.0: lava salamander took the <0.35 share.
        assertEquals(
            Animals.LAVA_SALAMANDER,
            Animals.kindFor(Survival.Biome.VOLCANO, 0.2f)
        )
        assertEquals(
            Animals.LAVA_BEAST,
            Animals.kindFor(Survival.Biome.VOLCANO, 0.5f)
        )
        // Volcano and reef open up; unlit caves stay empty.
        assertTrue(Animals.canSpawnIn(Survival.Biome.VOLCANO))
        assertTrue(Animals.canSpawnIn(Survival.Biome.REEF))
        assertTrue(Animals.canSpawnIn(Survival.Biome.BAMBOO))
        assertFalse(Animals.canSpawnIn(Survival.Biome.CAVE))
        assertFalse(Animals.canSpawnIn(Survival.Biome.STALACTITE))
        // Old fauna keep their homes.
        assertEquals(
            Animals.CHERRY_PHEASANT, // v1.69.0 pheasant took <0.35
            Animals.kindFor(Survival.Biome.CHERRY, 0.2f)
        )
        assertEquals(
            Animals.SNOW_YAK, Animals.kindFor(Survival.Biome.SNOW, 0.6f) // v1.69.0 reindeer share
        )
        // Frame budget unchanged: same cap, radii and intervals.
        assertEquals(28, Animals.MAX_ANIMALS)
        assertEquals(72f, Animals.DRAW_RADIUS, 0.001f)
        assertEquals(48f, Animals.FAR_TICK_RADIUS, 0.001f)
    }

    @Test
    fun newFaunaStatsHerdsLoot() {
        assertEquals(12, Animals.healthFor(Animals.BAMBOO_BEAR))
        assertEquals(3, Animals.healthFor(Animals.REEF_FISH))
        assertEquals(14, Animals.healthFor(Animals.LAVA_BEAST))
        assertEquals(8, Animals.healthFor(Animals.SHEEP))
        assertTrue(
            Animals.wanderSpeed(Animals.BAMBOO_BEAR) <
                Animals.wanderSpeed(Animals.SHEEP)
        )
        assertTrue(
            Animals.fleeSpeed(Animals.REEF_FISH) >
                Animals.fleeSpeed(Animals.LAVA_BEAST)
        )
        assertTrue(
            Animals.fleeSpeed(Animals.LAVA_BEAST) >
                Animals.wanderSpeed(Animals.LAVA_BEAST)
        )
        // Fish school, bears and beasts go in ones and twos.
        assertEquals(5, Animals.herdSize(Animals.REEF_FISH, 0.1f))
        assertEquals(3, Animals.herdSize(Animals.REEF_FISH, 0.7f))
        assertEquals(2, Animals.herdSize(Animals.BAMBOO_BEAR, 0.1f))
        assertEquals(1, Animals.herdSize(Animals.BAMBOO_BEAR, 0.9f))
        assertEquals(2, Animals.herdSize(Animals.LAVA_BEAST, 0.1f))
        assertEquals(1, Animals.herdSize(Animals.LAVA_BEAST, 0.9f))
        assertEquals(
            Blocks.BAMBOO.toInt(), Animals.lootFor(Animals.BAMBOO_BEAR)
        )
        assertEquals(
            Items.RAW_FISH, Animals.lootFor(Animals.REEF_FISH)
        )
        assertEquals(
            Items.EMBER_CRYSTAL, Animals.lootFor(Animals.LAVA_BEAST)
        )
        assertTrue(Animals.isSwimmer(Animals.REEF_FISH))
        assertFalse(Animals.isSwimmer(Animals.BAMBOO_BEAR))
        assertFalse(Animals.isSwimmer(Animals.LAVA_BEAST))
    }

    @Test
    fun fishSpawnNeedsWater() {
        assertTrue(
            Animals.fishWaterOk(Blocks.WATER, Blocks.WATER)
        )
        assertTrue(
            Animals.fishWaterOk(Blocks.WATER, Blocks.FLOW_WATER_1)
        )
        // Beach, coral rock and air columns never spawn fish.
        assertFalse(
            Animals.fishWaterOk(Blocks.WATER, Blocks.SAND)
        )
        assertFalse(
            Animals.fishWaterOk(Blocks.CORAL_PINK, Blocks.WATER)
        )
        assertFalse(Animals.fishWaterOk(Blocks.AIR, Blocks.WATER))
        assertFalse(Animals.fishWaterOk(Blocks.WATER, Blocks.AIR))
    }

    @Test
    fun buildingThreeEncodingAndFacing() {
        assertEquals(110, Building.COUNT) // v1.53.0 // v1.49.0 // v1.42.0
        val ids = (218..228).map { it }
        assertEquals(ids, Building.allIds().subList(24, 35))
        for (b in ids) {
            assertTrue(Building.isAny(b))
            assertTrue(b in Blocks.NAMES)
        }
        // Bookshelf keeps all four facings, front tile follows.
        val frontDir = listOf(4, 0, 5, 1)
        for (f in 0..3) {
            val shelf = Building.placedId(Items.BOOKSHELF, f)
            assertEquals((218 + f), shelf)
            assertEquals(f, Building.bookshelfFacing(shelf))
            assertEquals(109, Textures.tileFor(shelf, frontDir[f]))
            assertEquals(8, Textures.tileFor(shelf, 2))
            assertEquals(Items.BOOKSHELF, Building.itemOf(shelf))
            assertEquals(Items.BOOKSHELF, Blocks.baseItem(shelf))
        }
        // Frame axis follows look direction like the window.
        assertEquals(222, Building.placedId(Items.FRAME, 0))
        assertEquals(223, Building.placedId(Items.FRAME, 1))
        assertEquals(222, Building.placedId(Items.FRAME, 2))
        assertEquals(223, Building.placedId(Items.FRAME, 3))
        assertEquals(0, Building.axisOf(222))
        assertEquals(1, Building.axisOf(223))
        assertEquals(
            224, Building.placedId(Items.FLOWER_POT, 2)
        )
        for (f in 0..3) {
            val stairs = Building.placedId(Items.BRICK_STAIRS, f)
            assertEquals((225 + f), stairs)
            assertEquals(f, Building.stairsFacing(stairs))
            assertTrue(Blocks.isStairs(stairs))
            assertEquals(106, Textures.tileFor(stairs, 2))
        }
        for (item in Items.BOOKSHELF..Items.BRICK_STAIRS) {
            assertTrue(Building.isBuildingItem(item))
            assertTrue(item in Items.ALL)
            assertEquals(
                Items.CAT_BLOCKS, Items.categoryOf(item)
            )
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
    fun buildingThreeRules() {
        val shelf = Building.placedId(Items.BOOKSHELF, 0)
        assertTrue(Building.isFullCube(shelf))
        assertFalse(Blocks.isShape(shelf))
        assertFalse(Blocks.isTransparent(shelf))
        assertTrue(Blocks.isSolid(shelf))
        assertFalse(Building.needsSupport(shelf))
        assertEquals(1.6f, Blocks.hardness(shelf), 0.001f)
        assertTrue(Items.digMultiplier(Items.STONE_AXE, shelf) > 1f)
        assertEquals(1f, Items.digMultiplier(Items.STONE_PICK, shelf), 0.001f)

        val frame = Building.placedId(Items.FRAME, 0)
        val frameX = Building.placedId(Items.FRAME, 1)
        assertTrue(Blocks.isShape(frame))
        assertTrue(Blocks.isTransparent(frame))
        assertTrue(Blocks.isSolid(frame))
        assertTrue(Building.needsSupport(frame))
        assertEquals(1f, Blocks.collisionHeight(frame), 0.001f)
        // Thin across z on axis 0, thin across x on axis 1.
        assertTrue(
            Blocks.shapeBoxes(frame).all { it[5] - it[2] <= 0.2f }
        )
        assertTrue(
            Blocks.shapeBoxes(frameX).all { it[3] - it[0] <= 0.2f }
        )
        assertEquals(110, Textures.tileFor(frame, 4))

        val pot = Building.placedId(Items.FLOWER_POT, 0)
        assertTrue(Blocks.isShape(pot))
        assertTrue(Building.needsSupport(pot))
        assertEquals(0.45f, Blocks.collisionHeight(pot), 0.001f)
        assertEquals(0.5f, Blocks.hardness(pot), 0.001f)
        assertTrue(Blocks.shapeBoxes(pot).size >= 8)
        assertTrue(
            Blocks.shapeBoxes(pot).maxOf { it[4] } > 0.9f
        )
        assertEquals(111, Textures.tileFor(pot, 4))

        val stairs = Building.placedId(Items.BRICK_STAIRS, 0)
        assertTrue(Blocks.isShape(stairs))
        assertFalse(Building.needsSupport(stairs))
        assertEquals(2.6f, Blocks.hardness(stairs), 0.001f)
        assertTrue(Items.digMultiplier(Items.STONE_PICK, stairs) > 1f)
    }

    @Test
    fun stairsRotateByFacing() {
        // High step sits toward +z at facing 0 and rotates with
        // the variant; roof stairs share the fixed rotation.
        fun highStepCenter(b: Int): Pair<Float, Float> {
            val high = Blocks.shapeBoxes(b).maxByOrNull { it[4] }!!
            return (high[0] + high[3]) / 2f to (high[2] + high[5]) / 2f
        }
        val brick = (0..3).map {
            highStepCenter(Building.placedId(Items.BRICK_STAIRS, it))
        }
        assertEquals(4, brick.toSet().size)
        assertTrue(brick[0].second > 0.5f)
        assertTrue(brick[2].second < 0.5f)
        val roof = (0..3).map {
            highStepCenter(Building.placedId(Items.ROOF_STAIRS, it))
        }
        assertEquals(brick, roof)
    }

    @Test
    fun buildingThreeRecipes() {
        fun recipeOf(item: Int) =
            Crafting.RECIPES.single { it.result == item }
        assertEquals(
            mapOf(Blocks.PLANKS.toInt() to 4, Items.BERRY to 2),
            recipeOf(Items.BOOKSHELF).cost
        )
        assertEquals(1, recipeOf(Items.BOOKSHELF).resultCount)
        assertEquals(
            mapOf(Items.STICK to 4, Blocks.WOOL.toInt() to 1),
            recipeOf(Items.FRAME).cost
        )
        assertEquals(2, recipeOf(Items.FRAME).resultCount)
        assertEquals(
            mapOf(
                Blocks.BRICK.toInt() to 2,
                Blocks.FLOWER_YELLOW.toInt() to 1
            ),
            recipeOf(Items.FLOWER_POT).cost
        )
        assertEquals(
            mapOf(Items.CHIMNEY_BRICK to 6),
            recipeOf(Items.BRICK_STAIRS).cost
        )
        assertEquals(4, recipeOf(Items.BRICK_STAIRS).resultCount)
        // Crafting actually settles materials.
        val inv = Inventory()
        inv.add(Blocks.PLANKS.toInt(), 4)
        inv.add(Items.BERRY, 2)
        assertTrue(Crafting.craft(inv, recipeOf(Items.BOOKSHELF)))
        assertEquals(1, inv.count(Items.BOOKSHELF))
        assertEquals(0, inv.count(Blocks.PLANKS.toInt()))
    }

    @Test
    fun tilesLabelsAndGreedy() {
        assertEquals(19, Textures.ROWS)
        assertEquals(203, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0 // v1.42.0
        for (name in listOf("书架", "画框", "花盆", "砖楼梯")) {
            assertTrue(name in NativeUi.LABELS)
        }
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
        // Bookshelf is an opaque full cube: greedy merges it.
        val shelf = Building.placedId(Items.BOOKSHELF, 0)
        val get = { x: Int, y: Int, z: Int ->
            if (x in 0..15 && z in 0..15 && y == 4) shelf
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
        for (item in listOf(Items.FRAME, Items.FLOWER_POT)) {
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
        }
        // Native tables flag the frame as a transparent shape.
        val tables = ChunkMesher.buildNativeTables()
        val frame = Building.placedId(Items.FRAME, 0)
        val flags = tables.flags[frame.toInt() and 0xFF].toInt()
        assertTrue(flags and 1 != 0) // transparent
        assertTrue(flags and 2 != 0) // shape
        val shelfFlags = tables.flags[shelf.toInt() and 0xFF].toInt()
        assertEquals(0, shelfFlags and 1)
        assertEquals(0, shelfFlags and 2)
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
        // Same goldens as V133Test/V135Test/V137Test: new fauna
        // and furniture must not move a single generated block.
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
