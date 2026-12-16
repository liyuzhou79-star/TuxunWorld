package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.30.0 building expansion + mason villager: id encoding,
 * facing/axis placement, shape boxes, hardness and tool match,
 * recipes, drops, tiles/labels, greedy merge on the new full
 * cubes (and no merge on shape boxes), LAN EDIT round trip, and
 * the mason's three trade tiers with affection/stock/restock.
 */
class V130Test {

    @Test
    fun encodingRoundTripsAndDoesNotCollide() {
        val ids = Building.allIds()
        assertEquals(110, ids.size) // v1.53.0 // v1.49.0 // v1.46.0
        assertEquals(110, ids.toSet().size) // v1.53.0 // v1.49.0
        for (b in ids) {
            // v1.47.0: 194..250 plus wide id 256.
            assertTrue(b in 194..250 || b in 256..308) // v1.71.0
            assertTrue(Building.isAny(b))
            assertFalse(Piston.isAny(b))
            assertFalse(Rail.isRail(b))
            // Name and drop tables cover every variant.
            assertTrue(Blocks.NAMES.containsKey(b))
            assertEquals(Building.itemOf(b), Blocks.baseItem(b))
            assertEquals(Building.itemOf(b), Drops.yieldFor(b))
            assertTrue(Building.isBuildingItem(Building.itemOf(b)))
        }
        // Every bag item places to a variant that drops itself.
        for (item in Items.WOOL_RED..Items.LANTERN) {
            for (facing in 0..3) {
                val placed = Building.placedId(item, facing)
                assertTrue(Building.isAny(placed))
                assertEquals(item, Building.itemOf(placed))
            }
            assertTrue(item in Items.ALL)
            assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
        }
    }

    @Test
    fun facingAndAxisFollowPlacement() {
        // Roof stairs keep all four facings.
        for (facing in 0..3) {
            val b = Building.placedId(Items.ROOF_STAIRS, facing)
            assertEquals(facing, Building.stairsFacing(b))
            assertTrue(Blocks.isStairs(b))
            assertTrue(Blocks.isShape(b))
            assertTrue(Blocks.isTransparent(b))
        }
        // Window panel is thin along the look direction.
        assertEquals(0, Building.axisOf(
            Building.placedId(Items.WINDOW, 0)))
        assertEquals(1, Building.axisOf(
            Building.placedId(Items.WINDOW, 1)))
        assertEquals(0, Building.axisOf(
            Building.placedId(Items.WINDOW, 2)))
        assertEquals(1, Building.axisOf(
            Building.placedId(Items.WINDOW, 3)))
        // Beam runs along the look direction.
        assertEquals(0, Building.axisOf(
            Building.placedId(Items.BEAM, 0)))
        assertEquals(1, Building.axisOf(
            Building.placedId(Items.BEAM, 1)))
        // Shape boxes stay inside the cell and differ by axis.
        for (item in listOf(
            Items.ROOF_STAIRS, Items.WINDOW, Items.PILLAR,
            Items.BEAM, Items.LANTERN
        )) {
            for (facing in 0..3) {
                val b = Building.placedId(item, facing)
                val boxes = Blocks.shapeBoxes(b)
                assertTrue(boxes.isNotEmpty())
                for (box in boxes) {
                    assertTrue(box[0] >= 0f && box[3] <= 1f)
                    assertTrue(box[1] >= 0f && box[4] <= 1f)
                    assertTrue(box[2] >= 0f && box[5] <= 1f)
                    assertTrue(box[0] < box[3])
                    assertTrue(box[1] < box[4])
                    assertTrue(box[2] < box[5])
                }
                assertTrue(Blocks.isSolid(b))
            }
        }
        val winNs = Blocks.shapeBoxes(
            Building.placedId(Items.WINDOW, 0))
        val winEw = Blocks.shapeBoxes(
            Building.placedId(Items.WINDOW, 1))
        // Thin dimension swaps between the two axes.
        assertTrue(winNs.all { it[5] - it[2] <= 0.21f })
        assertTrue(winEw.all { it[3] - it[0] <= 0.21f })
        val beamX = Blocks.shapeBoxes(
            Building.placedId(Items.BEAM, 1)).single()
        assertEquals(1f, beamX[3] - beamX[0], 0.001f)
        val beamZ = Blocks.shapeBoxes(
            Building.placedId(Items.BEAM, 0)).single()
        assertEquals(1f, beamZ[5] - beamZ[2], 0.001f)
    }

    @Test
    fun fullCubesAreOpaqueAndShapeKindsAreNot() {
        for (item in listOf(
            Items.WOOL_RED, Items.WOOL_BLUE, Items.WOOL_YELLOW,
            Items.WOOL_GREEN, Items.ROOF_TILE
        )) {
            val b = Building.placedId(item, 0)
            assertTrue(Building.isFullCube(b))
            assertFalse(Blocks.isTransparent(b))
            assertFalse(Blocks.isShape(b))
            assertTrue(Blocks.isSolid(b))
        }
        for (item in listOf(
            Items.ROOF_STAIRS, Items.WINDOW, Items.PILLAR,
            Items.BEAM, Items.LANTERN
        )) {
            val b = Building.placedId(item, 0)
            assertFalse(Building.isFullCube(b))
            assertTrue(Blocks.isTransparent(b))
            assertTrue(Blocks.isShape(b))
        }
    }

    @Test
    fun hardnessAndToolMatch() {
        val wool = Building.placedId(Items.WOOL_RED, 0)
        assertEquals(0.25f, Blocks.hardness(wool), 0.001f)
        val roof = Building.placedId(Items.ROOF_TILE, 0)
        assertEquals(2.6f, Blocks.hardness(roof), 0.001f)
        assertTrue(
            Items.digMultiplier(Items.STONE_PICK, roof) > 1f)
        assertEquals(
            1f, Items.digMultiplier(Items.STONE_AXE, roof), 0.001f)
        val pillar = Building.placedId(Items.PILLAR, 0)
        assertTrue(
            Items.digMultiplier(Items.IRON_PICK, pillar) > 1f)
        val beam = Building.placedId(Items.BEAM, 0)
        assertEquals(1.6f, Blocks.hardness(beam), 0.001f)
        assertTrue(
            Items.digMultiplier(Items.STONE_AXE, beam) > 1f)
        assertEquals(
            1f, Items.digMultiplier(Items.STONE_PICK, beam), 0.001f)
        val window = Building.placedId(Items.WINDOW, 0)
        assertTrue(
            Items.digMultiplier(Items.WOOD_AXE, window) > 1f)
        val lantern = Building.placedId(Items.LANTERN, 0)
        assertEquals(0.8f, Blocks.hardness(lantern), 0.001f)
    }

    @Test
    fun recipesExistAndCraft() {
        for (item in Items.WOOL_RED..Items.LANTERN) {
            val recipe = Crafting.RECIPES.firstOrNull {
                it.result == item
            }
            assertTrue("recipe for $item", recipe != null)
        }
        val inv = Inventory()
        inv.add(Blocks.WOOL.toInt(), 1)
        inv.add(Items.BERRY, 1)
        val dye = Crafting.RECIPES.first {
            it.result == Items.WOOL_RED
        }
        assertTrue(Crafting.craft(inv, dye))
        assertEquals(1, inv.count(Items.WOOL_RED))
        assertEquals(0, inv.count(Blocks.WOOL.toInt()))
        // Short on materials: nothing changes.
        val lantern = Crafting.RECIPES.first {
            it.result == Items.LANTERN
        }
        assertFalse(Crafting.craft(inv, lantern))
        assertEquals(0, inv.count(Items.LANTERN))
    }

    @Test
    fun tilesAndLabels() {
        assertEquals(25, Textures.ROWS)
        assertEquals(203, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0 // v1.46.0
        val tiles = HashSet<Int>()
        for (item in Items.WOOL_RED..Items.LANTERN) {
            val b = Building.iconBlock(item)
            for (dir in 0..5) {
                val tile = Textures.tileFor(b, dir)
                assertTrue(tile in 92..102)
                tiles.add(tile)
            }
        }
        // All eleven new tiles are reachable.
        assertEquals((92..102).toSet(), tiles)
        // Beam end grain faces the axis, pillar top on +/-y.
        val beamX = Building.placedId(Items.BEAM, 1)
        assertEquals(101, Textures.tileFor(beamX, 0))
        assertEquals(101, Textures.tileFor(beamX, 1))
        assertEquals(100, Textures.tileFor(beamX, 4))
        val beamZ = Building.placedId(Items.BEAM, 0)
        assertEquals(101, Textures.tileFor(beamZ, 4))
        assertEquals(100, Textures.tileFor(beamZ, 0))
        val pillar = Building.placedId(Items.PILLAR, 0)
        assertEquals(99, Textures.tileFor(pillar, 2))
        assertEquals(98, Textures.tileFor(pillar, 4))
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
    }

    @Test
    fun greedyMergeCoversNewFullCubesNotShapes() {
        val wool = Building.placedId(Items.WOOL_BLUE, 0)
        val get = { x: Int, y: Int, z: Int ->
            if (x in 0..15 && z in 0..15 && y == 4) wool
            else Blocks.AIR
        }
        val merged = ChunkMesher.build(0, 0, 6, get, ChunkMesher.EMPTY_TORCHES, true)
        val reference =
            ChunkMesher.build(0, 0, 6, get, ChunkMesher.EMPTY_TORCHES, false)
        assertTrue(
            "merged ${merged.opaque.size} vs ${reference.opaque.size}",
            merged.opaque.size < reference.opaque.size / 4
        )
        // Shape boxes pass through unmerged, byte for byte.
        val window = Building.placedId(Items.WINDOW, 0)
        val getWin = { x: Int, y: Int, z: Int ->
            if (x in 0..7 && z == 3 && y == 4) window
            else Blocks.AIR
        }
        val winMerged =
            ChunkMesher.build(0, 0, 6, getWin, ChunkMesher.EMPTY_TORCHES, true)
        val winRef =
            ChunkMesher.build(0, 0, 6, getWin, ChunkMesher.EMPTY_TORCHES, false)
        assertEquals(winRef.opaque.size, winMerged.opaque.size)
        assertEquals(winRef.trans.size, winMerged.trans.size)
        assertTrue(winMerged.opaque.isNotEmpty() ||
            winMerged.trans.isNotEmpty())
    }

    @Test
    fun lanEditRoundTrip() {
        for (b in Building.allIds()) {
            val msg = LanProtocol.Msg.Edit(0, 3, 40, -7, b.toByte().toInt())
            val decoded = LanProtocol.decode(LanProtocol.encode(msg))
            assertEquals(msg, decoded)
        }
    }

    @Test
    fun masonJoinsTheVillage() {
        assertEquals(4, Villagers.PER_VILLAGE)
        assertEquals("石匠", Villagers.PROFESSION_NAMES[Villagers.MASON])
        for ((cx, cz) in listOf(0 to 0, 320 to -160, -480 to 160)) {
            val professions = (0 until Villagers.PER_VILLAGE).map {
                Villagers.professionFor(cx, cz, it)
            }
            // One of each profession per village.
            assertEquals(setOf(0, 1, 2, 3), professions.toSet())
        }
        // Mason has dialogue that rotates.
        val lines = (0..2).map {
            Villagers.lineFor(Villagers.MASON, 0.25f, it)
        }
        assertEquals(3, lines.toSet().size)
    }

    @Test
    fun masonTradesWithAffectionStockAndRestock() {
        val trades = Villagers.tradesFor(Villagers.MASON)
        assertEquals(4, trades.size)
        assertEquals(Blocks.STONE_BRICK.toInt(), trades[0].getItem)
        assertEquals(Items.PILLAR, trades[1].getItem)
        assertEquals(Items.ROOF_TILE, trades[2].getItem)

        val inv = Inventory()
        inv.add(Blocks.STONE.toInt(), 8)
        val state = Villagers.VillagerState()
        // Tier 2 locked at affection 0: settles tier 0.
        assertEquals(0, Villagers.applyTrade(inv, Villagers.MASON, state))
        assertEquals(4, inv.count(Blocks.STONE.toInt()))
        assertEquals(2, inv.count(Blocks.STONE_BRICK.toInt()))
        assertEquals(1, state.affection)
        assertEquals(
            Villagers.STOCK_PER_TIER - 1, state.stock[0])

        // Unlocked + stocked + affordable: highest tier wins.
        val rich = Inventory()
        rich.add(Blocks.BRICK.toInt(), 3)
        rich.add(Blocks.STONE_BRICK.toInt(), 2)
        rich.add(Blocks.PLANKS.toInt(), 1)
        val liked = Villagers.VillagerState(
            affection = Villagers.AFFECTION_UNLOCK)
        assertEquals(
            2, Villagers.applyTrade(rich, Villagers.MASON, liked))
        assertEquals(4, rich.count(Items.ROOF_TILE))

        // Discount at high affection applies to the first tiers.
        val cost = Villagers.costFor(
            Villagers.MASON, 0, Villagers.AFFECTION_DISCOUNT)
        assertEquals(3, cost.getValue(Blocks.STONE.toInt()))

        // Out of stock everywhere: nothing settles, restock refills.
        val empty = Villagers.VillagerState(
            affection = 10, stock = intArrayOf(0, 0, 0))
        assertEquals(
            -1, Villagers.applyTrade(rich, Villagers.MASON, empty))
        empty.restock()
        assertTrue(empty.stock.all {
            it == Villagers.STOCK_PER_TIER
        })
    }

    @Test
    fun villagerBookOldSaveAndNewIndex() {
        // Old save encoding (indices 0..2) still decodes.
        val book = VillagerBook()
        book.decode("160:-320:0:5:4-3-2;160:-320:2:1:4-4-4")
        assertEquals(5, book.stateFor(160, -320, 0).affection)
        assertEquals(3, book.stateFor(160, -320, 0).stock[1])
        // The new fourth villager is a fresh key, then persists.
        val mason = book.stateFor(160, -320, 3)
        assertEquals(0, mason.affection)
        mason.affection = 4
        val again = VillagerBook()
        again.decode(book.encode())
        assertEquals(4, again.stateFor(160, -320, 3).affection)
        assertEquals(5, again.stateFor(160, -320, 0).affection)
    }
}
