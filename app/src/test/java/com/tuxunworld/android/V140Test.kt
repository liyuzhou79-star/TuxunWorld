package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.40.0 building expansion IV + new ecosystem fauna: table /
 * chair / bench encoding, facing, axis, shape, support,
 * collision, recipes, drops, tiles/labels, greedy behaviour, LAN
 * EDIT round trip; maple deer / mushroom beast biome tables,
 * health, speeds, herds and loot (animal cap and culling
 * unchanged); plus chunk goldens proving terrain formulas froze.
 */
class V140Test {

    @Test
    fun newFaunaBiomesAndTables() {
        assertEquals(
            Animals.MAPLE_SQUIRREL, // v1.59.0 squirrel took <0.35
            Animals.kindFor(Survival.Biome.MAPLE, 0.2f)
        )
        assertEquals(
            Animals.MAPLE_DEER, Animals.kindFor(Survival.Biome.MAPLE, 0.6f) // v1.59.0
        )
        assertEquals(
            Animals.BIRD, Animals.kindFor(Survival.Biome.MAPLE, 0.8f) // v1.59.0
        )
        assertEquals(
            Animals.CHICKEN,
            Animals.kindFor(Survival.Biome.MAPLE, 0.95f)
        )
        assertEquals(
            Animals.MUSHROOM_SNAIL, // v1.57.0 snail took <0.35
            Animals.kindFor(Survival.Biome.MUSHROOM_ISLE, 0.3f)
        )
        assertEquals(
            Animals.MUSHROOM_BEAST, // v1.57.0 beast share
            Animals.kindFor(Survival.Biome.MUSHROOM_ISLE, 0.7f)
        )
        assertEquals(
            Animals.FROG,
            Animals.kindFor(Survival.Biome.MUSHROOM_ISLE, 0.95f)
        )
        // Unlit caves stay empty; old fauna keep their homes.
        assertFalse(Animals.canSpawnIn(Survival.Biome.CAVE))
        assertFalse(Animals.canSpawnIn(Survival.Biome.STALACTITE))
        assertEquals(
            Animals.BAMBOO_PANDA, // v1.57.0 panda took <0.35
            Animals.kindFor(Survival.Biome.BAMBOO, 0.2f)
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
        assertEquals(9, Animals.healthFor(Animals.MAPLE_DEER))
        assertEquals(10, Animals.healthFor(Animals.MUSHROOM_BEAST))
        assertTrue(
            Animals.fleeSpeed(Animals.MAPLE_DEER) >
                Animals.wanderSpeed(Animals.MAPLE_DEER)
        )
        assertTrue(
            Animals.wanderSpeed(Animals.MUSHROOM_BEAST) <
                Animals.wanderSpeed(Animals.MAPLE_DEER)
        )
        // Deer graze in groups, mushroom beasts in ones to threes.
        assertEquals(4, Animals.herdSize(Animals.MAPLE_DEER, 0.1f))
        assertEquals(2, Animals.herdSize(Animals.MAPLE_DEER, 0.9f))
        assertEquals(3, Animals.herdSize(Animals.MUSHROOM_BEAST, 0.1f))
        assertEquals(1, Animals.herdSize(Animals.MUSHROOM_BEAST, 0.9f))
        assertEquals(
            Blocks.WOOL.toInt(), Animals.lootFor(Animals.MAPLE_DEER)
        )
        assertEquals(
            Blocks.MUSHROOM_RED.toInt(),
            Animals.lootFor(Animals.MUSHROOM_BEAST)
        )
        assertFalse(Animals.isSwimmer(Animals.MAPLE_DEER))
        assertFalse(Animals.isSwimmer(Animals.MUSHROOM_BEAST))
    }

    @Test
    fun furnitureEncodingAndFacing() {
        assertEquals(106, Building.COUNT) // v1.53.0 // v1.49.0 // v1.42.0
        val ids = (229..235).map { it }
        assertEquals(ids, Building.allIds().subList(35, 42))
        for (b in ids) {
            assertTrue(Building.isAny(b))
            assertTrue(b in Blocks.NAMES)
        }
        assertEquals(229, Building.placedId(Items.TABLE, 2))
        for (f in 0..3) {
            val chair = Building.placedId(Items.CHAIR, f)
            assertEquals((230 + f), chair)
            assertEquals(f, Building.chairFacing(chair))
            assertEquals(Items.CHAIR, Building.itemOf(chair))
            assertEquals(Items.CHAIR, Blocks.baseItem(chair))
        }
        // Bench seat runs along the look direction.
        assertEquals(234, Building.placedId(Items.BENCH, 0))
        assertEquals(235, Building.placedId(Items.BENCH, 1))
        assertEquals(234, Building.placedId(Items.BENCH, 2))
        assertEquals(235, Building.placedId(Items.BENCH, 3))
        assertEquals(0, Building.axisOf(234))
        assertEquals(1, Building.axisOf(235))
        for (item in Items.TABLE..Items.BENCH) {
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
    fun furnitureRules() {
        val table = Building.placedId(Items.TABLE, 0)
        assertTrue(Blocks.isShape(table))
        assertTrue(Blocks.isTransparent(table))
        assertTrue(Blocks.isSolid(table))
        assertTrue(Building.needsSupport(table))
        assertEquals(0.75f, Blocks.collisionHeight(table), 0.001f)
        assertEquals(1.6f, Blocks.hardness(table), 0.001f)
        assertTrue(Items.digMultiplier(Items.STONE_AXE, table) > 1f)
        assertEquals(1f, Items.digMultiplier(Items.STONE_PICK, table), 0.001f)
        assertEquals(112, Textures.tileFor(table, 2))
        // Table top is the highest box and spans nearly the cell.
        val top = Blocks.shapeBoxes(table).maxByOrNull { it[4] }!!
        assertEquals(0.75f, top[4], 0.001f)
        assertTrue(top[3] - top[0] > 0.9f)

        val chair = Building.placedId(Items.CHAIR, 0)
        assertTrue(Blocks.isShape(chair))
        assertTrue(Building.needsSupport(chair))
        assertEquals(1f, Blocks.collisionHeight(chair), 0.001f)
        assertEquals(113, Textures.tileFor(chair, 4))

        val bench = Building.placedId(Items.BENCH, 0)
        val benchX = Building.placedId(Items.BENCH, 1)
        assertTrue(Blocks.isShape(bench))
        assertTrue(Building.needsSupport(bench))
        assertEquals(0.5f, Blocks.collisionHeight(bench), 0.001f)
        assertEquals(114, Textures.tileFor(bench, 2))
        // Seat runs along z on axis 0, along x on axis 1.
        val seat = Blocks.shapeBoxes(bench).maxByOrNull { it[4] }!!
        assertTrue(seat[5] - seat[2] > seat[3] - seat[0])
        val seatX = Blocks.shapeBoxes(benchX).maxByOrNull { it[4] }!!
        assertTrue(seatX[3] - seatX[0] > seatX[5] - seatX[2])
    }

    @Test
    fun chairBackRotatesByFacing() {
        // Backrest (tallest box) sits at -z at facing 0 and
        // rotates with the variant, four distinct sides.
        fun backCenter(b: Int): Pair<Float, Float> {
            val back = Blocks.shapeBoxes(b).maxByOrNull { it[4] }!!
            return (back[0] + back[3]) / 2f to (back[2] + back[5]) / 2f
        }
        val centers = (0..3).map {
            backCenter(Building.placedId(Items.CHAIR, it))
        }
        assertEquals(4, centers.toSet().size)
        assertTrue(centers[0].second < 0.5f)
        assertTrue(centers[2].second > 0.5f)
    }

    @Test
    fun furnitureRecipes() {
        fun recipeOf(item: Int) =
            Crafting.RECIPES.single { it.result == item }
        assertEquals(
            mapOf(Blocks.PLANKS.toInt() to 4, Items.STICK to 2),
            recipeOf(Items.TABLE).cost
        )
        assertEquals(1, recipeOf(Items.TABLE).resultCount)
        assertEquals(
            mapOf(Blocks.PLANKS.toInt() to 2, Items.STICK to 2),
            recipeOf(Items.CHAIR).cost
        )
        assertEquals(2, recipeOf(Items.CHAIR).resultCount)
        assertEquals(
            mapOf(Blocks.PLANKS.toInt() to 3, Items.STICK to 2),
            recipeOf(Items.BENCH).cost
        )
        assertEquals(1, recipeOf(Items.BENCH).resultCount)
        // Crafting actually settles materials.
        val inv = Inventory()
        inv.add(Blocks.PLANKS.toInt(), 2)
        inv.add(Items.STICK, 2)
        assertTrue(Crafting.craft(inv, recipeOf(Items.CHAIR)))
        assertEquals(2, inv.count(Items.CHAIR))
        assertEquals(0, inv.count(Blocks.PLANKS.toInt()))
    }

    @Test
    fun tilesLabelsAndGreedy() {
        assertEquals(18, Textures.ROWS)
        assertEquals(202, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0 // v1.42.0
        for (name in listOf("木桌", "木椅", "长凳")) {
            assertTrue(name in NativeUi.LABELS)
        }
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
        // Shape furniture never merges; like other shapes it
        // emits into the opaque pass box by box.
        for (item in listOf(Items.TABLE, Items.CHAIR, Items.BENCH)) {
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
            // Native tables flag furniture as transparent shapes.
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
        // Same goldens as V138Test: new fauna and furniture must
        // not move a single generated block.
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
