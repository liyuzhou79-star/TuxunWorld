package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.36.0 villager trade expansion + village square + building
 * expansion II: fourth trade tier per profession (affection 7
 * unlock, stock/restock, old three-tier save encoding), village
 * square stamped only by generator v11 with v10 terrain identical,
 * and carpet / fence gate / chimney brick / coloured glass
 * encoding, facing, open state, shape, collision, support,
 * recipes, drops, tiles/labels, greedy merge and transparent
 * pass, LAN EDIT round trip.
 */
class V136Test {

    @Test
    fun fourthTierUnlocksAtAffection7() {
        for (profession in 0..3) {
            assertEquals(4, Villagers.tradesFor(profession).size)
        }
        assertFalse(Villagers.tierUnlocked(3, 6))
        assertTrue(Villagers.tierUnlocked(3, 7))
        assertTrue(Villagers.tierUnlocked(2, 3))
        assertEquals(3, Villagers.affectionToNextTier(0))
        assertEquals(4, Villagers.affectionToNextTier(3))
        assertEquals(1, Villagers.affectionToNextTier(6))
        assertEquals(0, Villagers.affectionToNextTier(7))
        // Tier 3 is never discounted; first tiers still are.
        assertEquals(
            mapOf(Blocks.BRICK.toInt() to 3),
            Villagers.costFor(Villagers.MASON, 3, 10)
        )
        assertEquals(
            mapOf(Blocks.STONE.toInt() to 3),
            Villagers.costFor(Villagers.MASON, 0, 10)
        )
    }

    @Test
    fun fourthTierSettlesAndStocks() {
        // Farmer tier 3: wheat x4 + berry x2 -> berry bread x2.
        val inv = Inventory()
        inv.add(Items.WHEAT, 10)
        inv.add(Items.BERRY, 4)
        val state = Villagers.VillagerState(affection = 7)
        assertEquals(3, Villagers.applyTrade(inv, Villagers.FARMER, state))
        assertEquals(6, inv.count(Items.WHEAT))
        assertEquals(2, inv.count(Items.BERRY))
        assertEquals(2, inv.count(Items.BERRY_BREAD))
        assertEquals(8, state.affection)
        assertEquals(Villagers.STOCK_PER_TIER - 1, state.stock[3])
        // Below affection 7 the same bag settles tier 2 instead.
        val inv2 = Inventory()
        inv2.add(Items.WHEAT, 10)
        inv2.add(Items.BERRY, 4)
        val state2 = Villagers.VillagerState(affection = 6)
        assertEquals(2, Villagers.applyTrade(inv2, Villagers.FARMER, state2))
        // Woodcutter tier 3 sells fence gates, mason chimney brick,
        // fisher three cooked fish.
        val wood = Inventory()
        wood.add(Blocks.LOG.toInt(), 3)
        assertEquals(
            3,
            Villagers.applyTrade(
                wood, Villagers.WOODCUTTER,
                Villagers.VillagerState(affection = 9)
            )
        )
        assertEquals(2, wood.count(Items.FENCE_GATE))
        val mason = Inventory()
        mason.add(Blocks.BRICK.toInt(), 3)
        assertEquals(
            3,
            Villagers.applyTrade(
                mason, Villagers.MASON,
                Villagers.VillagerState(affection = 9)
            )
        )
        assertEquals(4, mason.count(Items.CHIMNEY_BRICK))
        val fisher = Inventory()
        fisher.add(Items.RAW_FISH, 3)
        fisher.add(Blocks.COAL.toInt(), 1)
        assertEquals(
            3,
            Villagers.applyTrade(
                fisher, Villagers.FISHER,
                Villagers.VillagerState(affection = 9)
            )
        )
        assertEquals(3, fisher.count(Items.COOKED_FISH))
        // Tier 3 out of stock falls back to tier 2, restock refills.
        val dry = Villagers.VillagerState(
            affection = 10, stock = intArrayOf(4, 4, 4, 0)
        )
        val inv3 = Inventory()
        inv3.add(Blocks.BRICK.toInt(), 3)
        assertEquals(2, Villagers.applyTrade(inv3, Villagers.MASON, dry))
        dry.restock()
        assertTrue(dry.stock.all { it == Villagers.STOCK_PER_TIER })
    }

    @Test
    fun villagerBookOldThreeTierEncodingStillDecodes() {
        val book = VillagerBook()
        // Old save: three stock numbers (v1.18.0-v1.35.0).
        book.decode("160:-320:1:8:2-3-1")
        val state = book.stateFor(160, -320, 1)
        assertEquals(8, state.affection)
        assertEquals(2, state.stock[0])
        assertEquals(1, state.stock[2])
        // New fourth tier starts full, then round-trips as four.
        assertEquals(Villagers.STOCK_PER_TIER, state.stock[3])
        state.stock[3] = 1
        val again = VillagerBook()
        again.decode(book.encode())
        assertEquals(1, again.stateFor(160, -320, 1).stock[3])
        assertEquals(8, again.stateFor(160, -320, 1).affection)
        // Garbage still never crashes.
        again.decode("garbage;;1:2:3:4:5-6")
        again.decode(null)
    }

    @Test
    fun newBuildingEncodingFacingAndGateState() {
        val ids = Building.allIds()
        assertEquals(106, ids.size) // v1.53.0 // v1.49.0 // v1.42.0
        assertEquals(106, ids.toSet().size) // v1.53.0 // v1.49.0
        for (item in Items.CARPET_RED..Items.GLASS_PINK) {
            for (facing in 0..3) {
                val placed = Building.placedId(item, facing)
                assertTrue(Building.isAny(placed))
                assertEquals(item, Building.itemOf(placed))
                assertEquals(item, Drops.yieldFor(placed))
                assertTrue(Blocks.NAMES.containsKey(placed))
            }
            assertTrue(item in Items.ALL)
            assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
            assertTrue(
                Crafting.RECIPES.any { it.result == item }
            )
            assertTrue(Items.name(item) in NativeUi.LABELS)
        }
        // Gate axis follows look direction, starts closed, toggles
        // open and back keeping its axis.
        for (facing in 0..3) {
            val gate = Building.placedId(Items.FENCE_GATE, facing)
            assertEquals(
                if (facing == 1 || facing == 3) 1 else 0,
                Building.axisOf(gate)
            )
            assertFalse(Building.isGateOpen(gate))
            val open = Building.toggledGate(gate)
            assertTrue(Building.isGateOpen(open))
            assertEquals(Building.axisOf(gate), Building.axisOf(open))
            assertEquals(gate, Building.toggledGate(open))
            assertEquals(Items.FENCE_GATE, Building.itemOf(open))
        }
        // LAN EDIT carries every new variant byte.
        for (b in ids) {
            val msg = LanProtocol.Msg.Edit(0, 3, 40, -7, b.toByte().toInt())
            assertEquals(msg, LanProtocol.decode(LanProtocol.encode(msg)))
        }
    }

    @Test
    fun carpetGateGlassRules() {
        val carpet = Building.placedId(Items.CARPET_RED, 0)
        assertTrue(Blocks.isShape(carpet))
        assertTrue(Blocks.isTransparent(carpet))
        assertTrue(Blocks.isSolid(carpet))
        assertEquals(0.08f, Blocks.collisionHeight(carpet), 0.001f)
        assertEquals(0.12f, Blocks.hardness(carpet), 0.001f)
        assertTrue(Building.needsSupport(carpet))
        val carpetBox = Blocks.shapeBoxes(carpet).single()
        assertEquals(0.08f, carpetBox[4], 0.001f)

        val gate = Building.placedId(Items.FENCE_GATE, 0)
        val openGate = Building.toggledGate(gate)
        assertTrue(Blocks.isSolid(gate))
        assertFalse(Blocks.isSolid(openGate))
        assertEquals(1.5f, Blocks.collisionHeight(gate), 0.001f)
        assertEquals(0f, Blocks.collisionHeight(openGate), 0.001f)
        assertTrue(Building.needsSupport(gate))
        assertTrue(
            Items.digMultiplier(Items.STONE_AXE, gate) > 1f
        )
        // Closed gate boxes span the cell; open leaf hugs a side.
        val closedBoxes = Blocks.shapeBoxes(gate)
        assertTrue(closedBoxes.all { it[5] - it[2] <= 0.25f })
        val gateX = Building.placedId(Items.FENCE_GATE, 1)
        assertTrue(
            Blocks.shapeBoxes(gateX).all { it[3] - it[0] <= 0.25f }
        )

        val chimney = Building.placedId(Items.CHIMNEY_BRICK, 0)
        assertTrue(Building.isFullCube(chimney))
        assertFalse(Blocks.isTransparent(chimney))
        assertFalse(Blocks.isShape(chimney))
        assertEquals(2.6f, Blocks.hardness(chimney), 0.001f)
        assertTrue(
            Items.digMultiplier(Items.STONE_PICK, chimney) > 1f
        )
        assertFalse(Building.needsSupport(chimney))

        for (item in listOf(Items.GLASS_CYAN, Items.GLASS_PINK)) {
            val glass = Building.placedId(item, 0)
            assertTrue(Building.isColoredGlass(glass))
            assertTrue(Blocks.isTransparent(glass))
            assertFalse(Blocks.isShape(glass))
            assertTrue(Blocks.isSolid(glass))
            assertEquals(0.25f, Blocks.hardness(glass), 0.001f)
        }
    }

    @Test
    fun tilesAndLabels() {
        assertEquals(18, Textures.ROWS)
        assertEquals(202, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0 // v1.42.0
        val tiles = HashSet<Int>()
        for (item in Items.CARPET_RED..Items.GLASS_PINK) {
            val b = Building.iconBlock(item)
            for (dir in 0..5) {
                val tile = Textures.tileFor(b, dir)
                assertTrue(tile in 103..108)
                tiles.add(tile)
            }
        }
        assertEquals((103..108).toSet(), tiles)
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
    }

    @Test
    fun greedyChimneyAndTransparentGlass() {
        // Chimney brick is an opaque full cube: greedy merges it.
        val chimney = Building.placedId(Items.CHIMNEY_BRICK, 0)
        val get = { x: Int, y: Int, z: Int ->
            if (x in 0..15 && z in 0..15 && y == 4) chimney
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
        // Coloured glass goes to the transparent pass unmerged,
        // and glass-to-glass inner faces are culled like plain
        // glass (a 2-block bar shows fewer faces than two singles).
        val glass = Building.placedId(Items.GLASS_CYAN, 0)
        val getGlass = { x: Int, y: Int, z: Int ->
            if (y == 4 && z == 3 && x in 3..4) glass else Blocks.AIR
        }
        val glassMesh =
            ChunkMesher.build(0, 0, 6, getGlass, ChunkMesher.EMPTY_TORCHES, true)
        val glassRef =
            ChunkMesher.build(0, 0, 6, getGlass, ChunkMesher.EMPTY_TORCHES, false)
        assertEquals(0, glassMesh.opaque.size)
        assertTrue(glassMesh.trans.isNotEmpty())
        assertEquals(glassRef.trans.size, glassMesh.trans.size)
        assertFalse(ChunkMesher.faceVisible(glass, glass))
        assertFalse(
            ChunkMesher.faceVisible(
                glass, Building.placedId(Items.GLASS_PINK, 0)
            )
        )
        assertFalse(ChunkMesher.faceVisible(Blocks.GLASS, glass))
        assertTrue(ChunkMesher.faceVisible(glass, Blocks.AIR))
        assertTrue(ChunkMesher.faceVisible(Blocks.STONE, glass))
        // Native tables flag coloured glass as glass + transparent.
        val tables = ChunkMesher.buildNativeTables()
        val flags = tables.flags[glass.toInt() and 0xFF].toInt()
        assertTrue(flags and 1 != 0) // transparent
        assertTrue(flags and 8 != 0) // glass
        assertEquals(0, flags and 2) // not a shape
    }

    @Test
    fun villageSquareOnlyInGeneratorV11() {
        // Same seed, v10 vs v11: terrain heights identical, the
        // square (plaza/stall/well/lamps) appears only in v11.
        val seed = 7919L
        val w11 = World(seed, generatorVersion = 11)
        val w10 = World(seed, generatorVersion = 10)
        var center: IntArray? = null
        for (rz in -4..4) for (rx in -4..4) {
            if (center == null) center = w11.villageCenter(rx, rz)
        }
        assertNotNull("expected a village", center)
        val c = center!!
        assertEquals(
            c.toList(),
            w10.villageCenter(
                Math.floorDiv(c[0], 160), Math.floorDiv(c[2], 160)
            )!!.toList()
        )
        for (dx in -24..24 step 3) for (dz in -24..24 step 3) {
            assertEquals(
                w10.terrainHeight(c[0] + dx, c[2] + dz),
                w11.terrainHeight(c[0] + dx, c[2] + dz)
            )
        }
        for (w in listOf(w10, w11)) {
            val ccx = w.chunkXOf(c[0])
            val ccz = w.chunkZOf(c[2])
            for (dz in -1..1) for (dx in -1..1) {
                w.ensureChunk(ccx + dx, ccz + dz)
            }
        }
        var diff = 0
        var lanterns11 = 0
        var lanterns10 = 0
        var carpet11 = 0
        var carpet10 = 0
        for (z in c[2] - 10..c[2] + 10) {
            for (x in c[0] - 10..c[0] + 10) {
                for (y in c[1] - 4..c[1] + 12) {
                    val a = w10.get(x, y, z)
                    val b = w11.get(x, y, z)
                    if (a != b) diff++
                    if (Building.isLantern(b)) lanterns11++
                    if (Building.isLantern(a)) lanterns10++
                    if (Building.isCarpet(b)) carpet11++
                    if (Building.isCarpet(a)) carpet10++
                }
            }
        }
        assertTrue("square diff $diff", diff > 40)
        assertTrue("lamp posts $lanterns11", lanterns11 >= 1)
        assertEquals(0, lanterns10)
        assertTrue("stall canopy $carpet11", carpet11 >= 1)
        assertEquals(0, carpet10)
        // Well water at the (-5,-5) diagonal in v11.
        var wellWater = false
        for (y in c[1] - 4..c[1] + 4) {
            if (w11.get(c[0] - 5, y, c[2] - 5) == Blocks.WATER) {
                wellWater = true
            }
        }
        assertTrue("well water", wellWater)
    }

    @Test
    fun generatorVersionClampsAcceptV11() {
        val meta = SaveMeta(generatorVersion = 11)
        val decoded = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals(11, decoded.generatorVersion)
        val msg = LanProtocol.Msg.WorldMsg(
            42L, 11, false, 0, 1f, 2f, 3f, "", "", 0.3f
        )
        val round = LanProtocol.decode(LanProtocol.encode(msg))
        assertEquals(msg, round)
    }
}
