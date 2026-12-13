package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.18.0: waterfalls (generator v7, new saves only) and deeper
 * villagers (three trade tiers, affection, stock, going indoors).
 */
class V118Test {

    private fun findSite(w: World): IntArray? {
        for (rz in -6..6) {
            for (rx in -6..6) {
                w.waterfallSite(rx, rz)?.let { return it }
            }
        }
        return null
    }

    @Test
    fun waterfallsExistAndAreRare() {
        var found = 0
        var regions = 0
        for (seed in longArrayOf(20261213L, 42L, 777L)) {
            val w = World(seed, generatorVersion = 7)
            for (rz in -4..4) {
                for (rx in -4..4) {
                    regions++
                    if (w.waterfallSite(rx, rz) != null) found++
                }
            }
        }
        assertTrue("waterfalls found $found", found >= 3)
        // At most one per region and about half the regions never
        // look: falls must stay a discovery, not wallpaper.
        assertTrue(
            "waterfalls $found of $regions regions",
            found <= regions * 3 / 5
        )
    }

    @Test
    fun waterfallStampMaterials() {
        val w = World(20261213L, generatorVersion = 7)
        val site = findSite(w)
        assertNotNull("a waterfall site within 6 regions", site)
        site!!
        val top = site[1]
        val bottom = site[5]
        assertTrue("drop ${top - bottom}", top - bottom >= 8)
        // Generate every chunk the fall touches and count materials.
        var curtain = 0
        var sourceWater = 0
        var poolWater = 0
        var gravel = 0
        val cx0 = w.chunkXOf(site[0] - 4)
        val cx1 = w.chunkXOf(site[0] + 6)
        val cz0 = w.chunkZOf(site[2] - 4)
        val cz1 = w.chunkZOf(site[2] + 6)
        for (cz in cz0..cz1) {
            for (cx in cx0..cx1) {
                val data = w.generateChunkData(cx, cz)
                for (raw in data.snapshot()) {
                    when (raw.toInt() and 0xFF) {
                        Blocks.WATERFALL -> curtain++
                        Blocks.WATER -> sourceWater++
                        Blocks.GRAVEL -> gravel++
                    }
                }
            }
        }
        assertTrue("curtain blocks $curtain", curtain >= 6)
        assertTrue("water blocks $sourceWater", sourceWater >= 1)
        if (bottom >= World.SEA) {
            assertTrue("pool gravel $gravel", gravel >= 1)
        }
        poolWater = sourceWater
        assertTrue(poolWater >= 1)
        // Curtain properties: translucent sheet, not solid, no drop,
        // not a bag item, named, own tile in the new atlas row.
        assertFalse(Blocks.isSolid(Blocks.WATERFALL))
        assertTrue(Blocks.isTransparent(Blocks.WATERFALL))
        assertNull(Drops.yieldFor(Blocks.WATERFALL))
        assertFalse(Blocks.WATERFALL.toInt() in Blocks.PLACEABLE)
        assertEquals("瀑布水帘", Blocks.NAMES[Blocks.WATERFALL])
        assertEquals(48, Textures.tileFor(Blocks.WATERFALL, 4))
        assertEquals(16, Textures.ROWS) // rows 8-9 added v1.24.0
    }

    @Test
    fun waterfallAvoidsSpawnAndVillages() {
        for (seed in longArrayOf(20261213L, 42L, 777L, 1L)) {
            val w = World(seed, generatorVersion = 7)
            val spawn = w.spawnBlock()
            for (rz in -5..5) {
                for (rx in -5..5) {
                    val site = w.waterfallSite(rx, rz) ?: continue
                    val dx = site[0] - spawn[0]
                    val dz = site[2] - spawn[2]
                    assertTrue(
                        "seed $seed fall near spawn",
                        dx * dx + dz * dz > 48 * 48
                    )
                    // No village centre within 28 blocks.
                    for (vrz in -2..2) {
                        for (vrx in -2..2) {
                            val center = w.villageCenter(
                                Math.floorDiv(site[0], 160) + vrx,
                                Math.floorDiv(site[2], 160) + vrz
                            ) ?: continue
                            val vx = center[0] - site[0]
                            val vz = center[2] - site[2]
                            assertTrue(
                                "seed $seed fall near village",
                                vx * vx + vz * vz > 28 * 28
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun oldGeneratorsHaveNoWaterfallsAndKeepTerrain() {
        for (gen in 1..6) {
            val w = World(20261213L, generatorVersion = gen)
            assertNull(w.waterfallSite(2, -3))
            assertTrue(w.waterfallSitesNear(300f, -300f, 200f).isEmpty())
        }
        // v7 terrain heights equal v6 everywhere sampled: the fall is
        // stamped on top, the formula itself never moved.
        val v6 = World(20261213L, generatorVersion = 6)
        val v7 = World(20261213L, generatorVersion = 7)
        for (z in -240..240 step 7) {
            for (x in -240..240 step 7) {
                assertEquals(
                    v6.terrainHeight(x, z), v7.terrainHeight(x, z)
                )
            }
        }
        // A v6 chunk never contains curtain blocks.
        val site = findSite(v7)
        if (site != null) {
            val data = v6.generateChunkData(
                v6.chunkXOf(site[0]), v6.chunkZOf(site[2])
            )
            assertFalse(data.snapshot().contains(Blocks.WATERFALL.toShort()))
        }
    }

    @Test
    fun waterfallSoundFalloff() {
        assertEquals(1f, WaterfallFx.levelForDistance(0f), 0.001f)
        assertTrue(WaterfallFx.levelForDistance(24f) in 0.2f..0.3f)
        assertEquals(0f, WaterfallFx.levelForDistance(48f), 0.001f)
        assertEquals(0f, WaterfallFx.levelForDistance(200f), 0.001f)
    }

    @Test
    fun villagerRouteStateMachine() {
        val r = Villagers.Route::class.java
        assertNotNull(r)
        // Evening: wander -> door outside -> enter -> inside.
        var route = Villagers.Route.WANDER
        route = Villagers.nextRoute(
            route, Villagers.Phase.HEAD_HOME, reached = false
        )
        assertEquals(Villagers.Route.TO_DOOR_OUT, route)
        route = Villagers.nextRoute(
            route, Villagers.Phase.HEAD_HOME, reached = false
        )
        assertEquals(Villagers.Route.TO_DOOR_OUT, route)
        route = Villagers.nextRoute(
            route, Villagers.Phase.AT_HOME, reached = true
        )
        assertEquals(Villagers.Route.ENTER, route)
        route = Villagers.nextRoute(
            route, Villagers.Phase.AT_HOME, reached = true
        )
        assertEquals(Villagers.Route.INSIDE, route)
        route = Villagers.nextRoute(
            route, Villagers.Phase.AT_HOME, reached = true
        )
        assertEquals(Villagers.Route.INSIDE, route)
        // Morning: inside -> door inside -> exit -> wander.
        route = Villagers.nextRoute(
            route, Villagers.Phase.WANDER, reached = false
        )
        assertEquals(Villagers.Route.TO_DOOR_IN, route)
        route = Villagers.nextRoute(
            route, Villagers.Phase.WANDER, reached = true
        )
        assertEquals(Villagers.Route.EXIT, route)
        route = Villagers.nextRoute(
            route, Villagers.Phase.WANDER, reached = true
        )
        assertEquals(Villagers.Route.WANDER, route)
    }

    @Test
    fun houseDoorInfoMatchesStampedDoor() {
        // The door hole the villager walks through is the stamped
        // two-high door, in v6 house types and old houses alike.
        for (gen in listOf(5, 6, 7)) {
            val w = World(20261213L, generatorVersion = gen)
            var checked = 0
            for (rz in -3..3) {
                for (rx in -3..3) {
                    val center = w.villageCenter(rx, rz) ?: continue
                    for (house in w.villageHouses(center)) {
                        if (house[1] <= World.SEA + 1) continue
                        val door = w.houseDoorInfo(center, house)
                        // Generate the door chunk and read the door.
                        val data = w.generateChunkData(
                            w.chunkXOf(door[0]), w.chunkZOf(door[2])
                        )
                        val lx = Math.floorMod(door[0], World.CHUNK)
                        val lz = Math.floorMod(door[2], World.CHUNK)
                        val lower = data[
                            ((door[1] + 1) * World.CHUNK + lz) *
                                World.CHUNK + lx
                        ]
                        val upper = data[
                            ((door[1] + 2) * World.CHUNK + lz) *
                                World.CHUNK + lx
                        ]
                        assertTrue(
                            "gen $gen lower door $lower",
                            Blocks.isDoor(lower) && !Blocks.isDoorTop(lower)
                        )
                        assertTrue(
                            "gen $gen upper door $upper",
                            Blocks.isDoor(upper) && Blocks.isDoorTop(upper)
                        )
                        assertEquals(
                            door[3], Blocks.facingOf(lower)
                        )
                        checked++
                    }
                }
            }
            assertTrue("gen $gen houses checked $checked", checked > 0)
        }
    }

    @Test
    fun tradeTiersDeductAndAffection() {
        val inv = Inventory()
        val state = Villagers.VillagerState()
        // Farmer tier 0: 3 wheat -> bread; affection and stock move.
        inv.add(Items.WHEAT, 3)
        assertEquals(
            0, Villagers.applyTrade(inv, Villagers.FARMER, state)
        )
        assertEquals(0, inv.count(Items.WHEAT))
        assertEquals(1, inv.count(Items.BREAD))
        assertEquals(1, state.affection)
        assertEquals(
            Villagers.STOCK_PER_TIER - 1, state.stock[0]
        )
        // Tier 1 wins when its payment is what the player carries.
        inv.add(Items.BERRY, 2)
        assertEquals(
            1, Villagers.applyTrade(inv, Villagers.FARMER, state)
        )
        assertEquals(1, inv.count(Items.BERRY_BREAD))
        // Tier 2 locked below affection 3 even when affordable.
        inv.add(Items.WHEAT, 6)
        assertEquals(
            0, Villagers.applyTrade(inv, Villagers.FARMER, state)
        )
        assertEquals(3, inv.count(Items.WHEAT))
        // Now affection is 3: tier 2 unlocked, needs 6 wheat.
        assertEquals(3, state.affection)
        inv.add(Items.WHEAT, 3)
        assertEquals(
            2, Villagers.applyTrade(inv, Villagers.FARMER, state)
        )
        assertEquals(0, inv.count(Items.WHEAT))
        // Woodcutter and fisher tiers exist with existing items.
        assertEquals(4, Villagers.tradesFor(Villagers.WOODCUTTER).size)
        assertEquals(4, Villagers.tradesFor(Villagers.FISHER).size)
        val fisherState = Villagers.VillagerState(affection = 5)
        inv.add(Items.RAW_FISH, 2)
        inv.add(Blocks.COAL.toInt(), 1)
        assertEquals(
            2, Villagers.applyTrade(inv, Villagers.FISHER, fisherState)
        )
        assertEquals(2, inv.count(Items.COOKED_FISH))
        assertEquals(0, inv.count(Blocks.COAL.toInt()))
    }

    @Test
    fun affectionDiscountAndStockRestock() {
        // Discount from affection 6: first tiers cost one less.
        assertEquals(
            mapOf(Items.WHEAT to 2),
            Villagers.costFor(Villagers.FARMER, 0, 6)
        )
        assertEquals(
            mapOf(Items.WHEAT to 3),
            Villagers.costFor(Villagers.FARMER, 0, 5)
        )
        assertEquals(
            mapOf(Items.WHEAT to 6),
            Villagers.costFor(Villagers.FARMER, 2, 10)
        )
        // Stock exhaustion falls to the next tier, then nothing.
        val inv = Inventory()
        inv.add(Items.WHEAT, 64)
        val state = Villagers.VillagerState(
            affection = 0, stock = intArrayOf(1, 0, 0)
        )
        assertEquals(
            0, Villagers.applyTrade(inv, Villagers.FARMER, state)
        )
        assertEquals(
            -1, Villagers.applyTrade(inv, Villagers.FARMER, state)
        )
        assertEquals(61, inv.count(Items.WHEAT))
        // Dawn restock refills.
        state.restock()
        assertTrue(state.stock.all { it == Villagers.STOCK_PER_TIER })
        assertEquals(
            0, Villagers.applyTrade(inv, Villagers.FARMER, state)
        )
        // Creative trades free but still consume stock/affection.
        val creative = Inventory()
        creative.creative = true
        val cState = Villagers.VillagerState()
        val tier = Villagers.applyTrade(
            creative, Villagers.WOODCUTTER, cState
        )
        assertTrue(tier >= 0)
        assertEquals(1, cState.affection)
        assertEquals(
            Villagers.STOCK_PER_TIER - 1, cState.stock[tier]
        )
    }

    @Test
    fun villagerBookSaveRoundTrip() {
        val book = VillagerBook()
        val a = book.stateFor(320, -160, 1)
        a.affection = 7
        a.stock[0] = 2
        a.stock[2] = 0
        val b = book.stateFor(-480, 160, 0)
        b.affection = 3
        val encoded = book.encode()
        val restored = VillagerBook()
        restored.decode(encoded)
        val ra = restored.stateFor(320, -160, 1)
        assertEquals(7, ra.affection)
        assertEquals(2, ra.stock[0])
        assertEquals(0, ra.stock[2])
        assertEquals(3, restored.stateFor(-480, 160, 0).affection)
        // Unknown villager defaults: no affection, full stock.
        val fresh = restored.stateFor(0, 0, 2)
        assertEquals(0, fresh.affection)
        assertTrue(fresh.stock.all { it == Villagers.STOCK_PER_TIER })
        // Garbage and old-save emptiness never crash.
        restored.decode("garbage;;1:2:3")
        restored.decode(null)
        restored.decode("")
        // Save meta carries the book; old meta defaults empty.
        val meta = SaveMeta(villagers = encoded, generatorVersion = 7)
        val decoded = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals(encoded, decoded.villagers)
        assertEquals(7, decoded.generatorVersion)
        val old = SaveStore.decodeMeta("name=x\n")
        assertEquals("", old.villagers)
        assertEquals(1, old.generatorVersion)
    }
}
