package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.17.0 feedback batch: two-block bed, chest priority contract,
 * village houses v2 (generator v6), mode choice, survival no-fly,
 * inventory categories, 64-stacks, long-press drop amounts, fonts.
 */
class V117Test {

    @Test
    fun twoBlockBedHalvesPairUp() {
        for (facing in 0..3) {
            val foot = Blocks.bedFootId(facing)
            val head = Blocks.bedHeadId(facing)
            assertTrue(Blocks.isBed(foot))
            assertTrue(Blocks.isBed(head))
            assertTrue(Blocks.isBedFoot(foot))
            assertTrue(Blocks.isBedHead(head))
            assertEquals(facing, Blocks.bedFacing(foot))
            assertEquals(facing, Blocks.bedFacing(head))
            val footOff = Blocks.bedPartnerOffset(foot)
            val headOff = Blocks.bedPartnerOffset(head)
            // Partner offsets are exact opposites, one cell away.
            assertEquals(-footOff[0], headOff[0])
            assertEquals(-footOff[1], headOff[1])
            assertEquals(1, kotlin.math.abs(footOff[0]) +
                kotlin.math.abs(footOff[1]))
            // Both halves drop one bed item; old one-block bed works.
            assertEquals(Blocks.BED.toInt(), Drops.yieldFor(foot))
            assertEquals(Blocks.BED.toInt(), Drops.yieldFor(head))
            assertEquals(Blocks.BED.toInt(), Drops.yieldFor(Blocks.BED))
            assertTrue(Blocks.isBed(Blocks.BED))
            assertTrue(Blocks.isTransparent(foot))
            assertTrue(Blocks.isShape(head))
            assertEquals("床", Blocks.nameOf(foot))
            assertEquals("床", Blocks.nameOf(head))
        }
        // Bed variants never appear as separate placeable items.
        assertFalse(Blocks.bedFootId(0).toInt() in Blocks.PLACEABLE)
        assertTrue(Blocks.BED.toInt() in Blocks.PLACEABLE)
    }

    @Test
    fun chestLootStillDeterministic() {
        val world = World(7L, generatorVersion = 6)
        val loot = world.lootFor(33, 21, -80)
        assertEquals(loot, world.lootFor(33, 21, -80))
        assertTrue(loot.isNotEmpty())
        assertTrue(loot.all { it.second > 0 })
    }

    @Test
    fun villageHousesV2HaveDetails() {
        val world = World(20261213L, generatorVersion = 6)
        var center: IntArray? = null
        for (rz in -6..6) for (rx in -6..6) {
            if (center == null) center = world.villageCenter(rx, rz)
        }
        assertNotNull("expected a village", center)
        val ccx = world.chunkXOf(center!![0])
        val ccz = world.chunkZOf(center[2])
        for (dz in -3..3) for (dx in -3..3) {
            world.ensureChunk(ccx + dx, ccz + dz)
        }
        var chests = 0
        var bedHalves = 0
        var fences = 0
        var chimneys = 0
        var torches = 0
        var slabs = 0
        for (z in center[2] - 32..center[2] + 32) {
            for (x in center[0] - 32..center[0] + 32) {
                for (y in center[1] - 4..center[1] + 18) {
                    when (world.get(x, y, z)) {
                        Blocks.CHEST -> chests++
                        Blocks.FENCE -> fences++
                        Blocks.STONE_BRICK -> chimneys++
                        Blocks.TORCH -> torches++
                        Blocks.SLAB -> slabs++
                        else -> if (Blocks.isBed(world.get(x, y, z)) &&
                            world.get(x, y, z) != Blocks.BED
                        ) bedHalves++
                    }
                }
            }
        }
        assertTrue("chests $chests", chests >= 1)
        assertTrue("two-block beds $bedHalves", bedHalves >= 2)
        assertTrue("yard fences $fences", fences >= 8)
        assertTrue("chimneys $chimneys", chimneys >= 3)
        assertTrue("lanterns/torches $torches", torches >= 2)
        assertTrue("sills/porch slabs $slabs", slabs >= 4)
    }

    @Test
    fun oldGeneratorVillageUnchangedShape() {
        // Generator v5 villages keep the old one-block bed houses:
        // no two-block bed halves are stamped.
        val world = World(20261213L, generatorVersion = 5)
        var center: IntArray? = null
        for (rz in -6..6) for (rx in -6..6) {
            if (center == null) center = world.villageCenter(rx, rz)
        }
        assertNotNull(center)
        val ccx = world.chunkXOf(center!![0])
        val ccz = world.chunkZOf(center[2])
        for (dz in -2..2) for (dx in -2..2) {
            world.ensureChunk(ccx + dx, ccz + dz)
        }
        var halves = 0
        for (z in center[2] - 24..center[2] + 24) {
            for (x in center[0] - 24..center[0] + 24) {
                for (y in center[1] - 4..center[1] + 16) {
                    val b = world.get(x, y, z)
                    if (Blocks.isBed(b) && b != Blocks.BED) halves++
                }
            }
        }
        assertEquals(0, halves)
    }

    @Test
    fun survivalStartsEmptyCreativeStarter() {
        val inv = Inventory()
        inv.resetEmpty()
        assertEquals(0, inv.count(Blocks.GRASS.toInt()))
        assertTrue(inv.snapshot().isEmpty())
        inv.resetStarter()
        assertTrue(inv.count(Blocks.GRASS.toInt()) > 0)
    }

    @Test
    fun stacksOf64AndDropAmounts() {
        assertEquals(64, Inventory.MAX_STACK)
        assertEquals(0, Inventory.stacksFor(0))
        assertEquals(1, Inventory.stacksFor(1))
        assertEquals(1, Inventory.stacksFor(64))
        assertEquals(2, Inventory.stacksFor(65))
        assertEquals(3, Inventory.stacksFor(130))
        assertEquals("×64", Inventory.countLabel(64, false))
        assertEquals("×130（3组）", Inventory.countLabel(130, false))
        assertEquals("∞", Inventory.countLabel(0, true))
        val inv = Inventory()
        inv.add(Blocks.DIRT.toInt(), 200)
        // Old-save totals survive: encode/decode keeps 200.
        val back = Inventory()
        assertTrue(back.decode(inv.encode()))
        assertEquals(200, back.count(Blocks.DIRT.toInt()))
        // Long-press drops one stack; creative drops without consuming.
        assertEquals(64, inv.dropAmount(Blocks.DIRT.toInt()))
        inv.remove(Blocks.DIRT.toInt(), 64)
        assertEquals(136, inv.count(Blocks.DIRT.toInt()))
        inv.creative = true
        assertEquals(64, inv.dropAmount(Blocks.DIRT.toInt()))
        val empty = Inventory()
        assertEquals(0, empty.dropAmount(Blocks.DIRT.toInt()))
        empty.add(Blocks.DIRT.toInt(), 5)
        assertEquals(5, empty.dropAmount(Blocks.DIRT.toInt()))
    }

    @Test
    fun inventoryCategoriesCoverEverything() {
        val all = Blocks.PLACEABLE + Items.ALL
        for (item in all) {
            assertTrue(Items.inCategory(item, Items.CAT_ALL))
            val cat = Items.categoryOf(item)
            assertTrue(cat in Items.CAT_BLOCKS..Items.CAT_FOOD)
            assertTrue(Items.inCategory(item, cat))
        }
        assertEquals(
            Items.CAT_BLOCKS, Items.categoryOf(Blocks.GRASS.toInt())
        )
        assertEquals(4, Items.CATEGORY_NAMES.size)
        assertEquals("全部", Items.CATEGORY_NAMES[0])
    }

    @Test
    fun fontScaleChoices() {
        assertEquals(3, Perf.FONT_SCALES.size)
        assertEquals(1, Perf.DEFAULT_FONT_SCALE_INDEX)
        assertTrue(Perf.fontScale(1) > 1f)
        assertTrue(Perf.fontScale(2) > Perf.fontScale(1))
        assertEquals(1f, Perf.fontScale(0), 0.001f)
        assertEquals(2, Perf.nextFontScaleIndex(1))
        assertEquals(0, Perf.nextFontScaleIndex(2))
        assertEquals("大", Perf.FONT_SCALE_LABELS[1])
    }
}
