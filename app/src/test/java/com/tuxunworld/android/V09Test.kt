package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.9.0: minimap maths, tool durability, bed recipe and sleeping. */
class V09Test {

    @Test
    fun minimapCellsCentreOnPlayer() {
        assertEquals(Minimap.RADIUS, Minimap.cellX(100, 100))
        assertEquals(Minimap.RADIUS, Minimap.cellZ(-50, -50))
        assertEquals(0, Minimap.cellX(100 - Minimap.RADIUS * Minimap.STEP, 100))
        assertEquals(Minimap.SIZE - 1, Minimap.cellX(100 + Minimap.RADIUS * Minimap.STEP, 100))
        assertTrue(Minimap.inside(0))
        assertFalse(Minimap.inside(Minimap.SIZE))
        assertFalse(Minimap.inside(-1))
    }

    @Test
    fun minimapMarkerClampsToEdge() {
        // Far away home still shows as a flag on the border.
        assertEquals(0, Minimap.markerCell(-1000, 0))
        assertEquals(Minimap.SIZE - 1, Minimap.markerCell(1000, 0))
        assertEquals(Minimap.RADIUS, Minimap.markerCell(0, 0))
        assertTrue(Minimap.markerInside(10, -10, 0, 0))
        assertFalse(Minimap.markerInside(100, 0, 0, 0))
    }

    @Test
    fun minimapModeTogglesAndArrowFollowsYaw() {
        assertEquals(2, Minimap.nextMode(1))
        assertEquals(1, Minimap.nextMode(2))
        assertEquals(0f, Minimap.arrowAngle(0f), 0.001f)
        assertEquals(1.57f, Minimap.arrowAngle(1.57f), 0.001f)
    }

    @Test
    fun durabilityWearsAndBreaks() {
        val d = ToolDurability()
        assertEquals(60, d.remaining(Items.WOOD_PICK))
        assertEquals(1f, d.fraction(Items.WOOD_PICK), 0.001f)
        repeat(59) { assertFalse(d.wear(Items.WOOD_PICK, creative = false)) }
        assertEquals(1, d.remaining(Items.WOOD_PICK))
        assertTrue(d.wear(Items.WOOD_PICK, creative = false)) // breaks
        // Next spare of the same kind starts fresh.
        assertEquals(60, d.remaining(Items.WOOD_PICK))
        assertEquals(140, d.remaining(Items.STONE_AXE))
        assertEquals(-1f, d.fraction(Items.STICK), 0.001f)
    }

    @Test
    fun creativeNeverWearsTools() {
        val d = ToolDurability()
        repeat(200) { assertFalse(d.wear(Items.WOOD_AXE, creative = true)) }
        assertEquals(60, d.remaining(Items.WOOD_AXE))
        assertFalse(d.wear(Items.STICK, creative = false))
    }

    @Test
    fun durabilitySaveRoundTripAndOldSaveDefault() {
        val d = ToolDurability()
        repeat(10) { d.wear(Items.STONE_PICK, creative = false) }
        val encoded = d.encode()
        val loaded = ToolDurability()
        assertTrue(loaded.decode(encoded))
        assertEquals(130, loaded.remaining(Items.STONE_PICK))
        // Old saves: no field -> full durability.
        val fresh = ToolDurability()
        assertFalse(fresh.decode(null))
        assertEquals(140, fresh.remaining(Items.STONE_PICK))
        assertFalse(fresh.decode(""))
        // Garbage is ignored, never crashes.
        fresh.decode("junk,102:99999,103:-5")
        assertEquals(60, fresh.remaining(Items.WOOD_PICK))
    }

    @Test
    fun bedRecipeAndSleepWindow() {
        val recipe = Crafting.RECIPES.first { it.result == Blocks.BED.toInt() }
        assertEquals(3, recipe.cost[Blocks.PLANKS.toInt()])
        assertEquals(3, recipe.cost[Blocks.LEAVES.toInt()])
        val inv = Inventory()
        inv.add(Blocks.PLANKS.toInt(), 3)
        inv.add(Blocks.LEAVES.toInt(), 3)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(1, inv.count(Blocks.BED.toInt()))
        assertEquals(0, inv.count(Blocks.PLANKS.toInt()))
        // Sleeping only at night; waking lands in the morning.
        assertFalse(Survival.canSleep(0.25f))
        assertTrue(Survival.canSleep(0.75f))
        assertTrue(Survival.isDaytime(Survival.WAKE_TIME))
        assertEquals("床", Blocks.NAMES[Blocks.BED])
    }

    @Test
    fun respawnMetaRoundTripAndOldSaveDefault() {
        val meta = SaveMeta(
            durability = "102:37", hasRespawn = true,
            respawnX = 10.5f, respawnY = 20.01f, respawnZ = -3.5f
        )
        val loaded = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals("102:37", loaded.durability)
        assertTrue(loaded.hasRespawn)
        assertEquals(10.5f, loaded.respawnX, 0.001f)
        assertEquals(-3.5f, loaded.respawnZ, 0.001f)
        // Pre-v0.9 meta without the new fields.
        val old = SaveStore.decodeMeta("name=世界\nseed=1\nhealth=15\n")
        assertEquals("", old.durability)
        assertFalse(old.hasRespawn)
        assertEquals(15, old.health)
    }
}
