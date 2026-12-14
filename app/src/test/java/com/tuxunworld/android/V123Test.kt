package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.23.0 star-glow signal contraptions: propagation chains,
 * branches, steps, power-off, cap, drops, recipes and tiles.
 */
class V123Test {

    /** Tiny in-memory world for the pure propagation function. */
    private class Grid {
        val map = HashMap<Triple<Int, Int, Int>, Int>()
        fun set(x: Int, y: Int, z: Int, b: Int) {
            map[Triple(x, y, z)] = b
        }
        fun get(x: Int, y: Int, z: Int): Int =
            map[Triple(x, y, z)] ?: Blocks.AIR
        fun recompute(x: Int, y: Int, z: Int): Int =
            Signal.recomputeAround(::get, x, y, z) { cx, cy, cz, next ->
                set(cx, cy, cz, next)
            }
    }

    @Test
    fun leverLightsWireChainAndLamp() {
        val g = Grid()
        g.set(0, 10, 0, Blocks.SIGNAL_LEVER_ON)
        for (x in 1..5) g.set(x, 10, 0, Blocks.SIGNAL_WIRE)
        g.set(6, 10, 0, Blocks.SIGNAL_LAMP)
        val changes = g.recompute(0, 10, 0)
        assertEquals(6, changes)
        for (x in 1..5) {
            assertEquals(Blocks.SIGNAL_WIRE_ON, g.get(x, 10, 0))
        }
        assertEquals(Blocks.SIGNAL_LAMP_ON, g.get(6, 10, 0))
        // Idempotent: a second recompute changes nothing.
        assertEquals(0, g.recompute(0, 10, 0))
    }

    @Test
    fun switchingOffExtinguishesEverything() {
        val g = Grid()
        g.set(0, 10, 0, Blocks.SIGNAL_LEVER)
        g.set(1, 10, 0, Blocks.SIGNAL_WIRE_ON)
        g.set(2, 10, 0, Blocks.SIGNAL_WIRE_ON)
        g.set(3, 10, 0, Blocks.SIGNAL_LAMP_ON)
        g.recompute(0, 10, 0)
        assertEquals(Blocks.SIGNAL_WIRE, g.get(1, 10, 0))
        assertEquals(Blocks.SIGNAL_WIRE, g.get(2, 10, 0))
        assertEquals(Blocks.SIGNAL_LAMP, g.get(3, 10, 0))
    }

    @Test
    fun diggingMiddleWireSplitsCircuit() {
        val g = Grid()
        g.set(0, 10, 0, Blocks.SIGNAL_LEVER_ON)
        for (x in 1..4) g.set(x, 10, 0, Blocks.SIGNAL_WIRE)
        g.set(5, 10, 0, Blocks.SIGNAL_LAMP)
        g.recompute(0, 10, 0)
        assertEquals(Blocks.SIGNAL_LAMP_ON, g.get(5, 10, 0))
        // Dig out x=2, recompute around the hole.
        g.set(2, 10, 0, Blocks.AIR)
        g.recompute(2, 10, 0)
        assertEquals(Blocks.SIGNAL_WIRE_ON, g.get(1, 10, 0))
        assertEquals(Blocks.SIGNAL_WIRE, g.get(3, 10, 0))
        assertEquals(Blocks.SIGNAL_WIRE, g.get(4, 10, 0))
        assertEquals(Blocks.SIGNAL_LAMP, g.get(5, 10, 0))
    }

    @Test
    fun branchStepAndPlateAndDirectLamp() {
        val g = Grid()
        g.set(0, 10, 0, Blocks.SIGNAL_PLATE_ON)
        g.set(1, 10, 0, Blocks.SIGNAL_WIRE)
        g.set(2, 10, 0, Blocks.SIGNAL_WIRE)
        // Branch north and a one-block step up east.
        g.set(2, 10, 1, Blocks.SIGNAL_WIRE)
        g.set(2, 10, 2, Blocks.SIGNAL_LAMP)
        g.set(3, 11, 0, Blocks.SIGNAL_WIRE)
        g.set(4, 11, 0, Blocks.SIGNAL_LAMP)
        g.recompute(0, 10, 0)
        assertEquals(Blocks.SIGNAL_WIRE_ON, g.get(2, 10, 1))
        assertEquals(Blocks.SIGNAL_LAMP_ON, g.get(2, 10, 2))
        assertEquals(Blocks.SIGNAL_WIRE_ON, g.get(3, 11, 0))
        assertEquals(Blocks.SIGNAL_LAMP_ON, g.get(4, 11, 0))
        // Lamp directly against a lever needs no wire.
        val g2 = Grid()
        g2.set(0, 10, 0, Blocks.SIGNAL_LEVER_ON)
        g2.set(0, 11, 0, Blocks.SIGNAL_LAMP)
        g2.recompute(0, 10, 0)
        assertEquals(Blocks.SIGNAL_LAMP_ON, g2.get(0, 11, 0))
        // Lamp does not conduct: wire beyond a lamp stays dark.
        val g3 = Grid()
        g3.set(0, 10, 0, Blocks.SIGNAL_LEVER_ON)
        g3.set(1, 10, 0, Blocks.SIGNAL_LAMP)
        g3.set(2, 10, 0, Blocks.SIGNAL_WIRE)
        g3.recompute(0, 10, 0)
        assertEquals(Blocks.SIGNAL_LAMP_ON, g3.get(1, 10, 0))
        assertEquals(Blocks.SIGNAL_WIRE, g3.get(2, 10, 0))
    }

    @Test
    fun componentCapBoundsTheScan() {
        val g = Grid()
        g.set(0, 10, 0, Blocks.SIGNAL_LEVER_ON)
        for (x in 1..3000) g.set(x, 10, 0, Blocks.SIGNAL_WIRE)
        val changes = g.recompute(0, 10, 0)
        assertTrue(changes <= Signal.MAX_COMPONENT)
        assertEquals(Blocks.SIGNAL_WIRE_ON, g.get(100, 10, 0))
    }

    @Test
    fun blocksDropsRecipesAndTiles() {
        // State variants drop as the base item and are not bag rows.
        assertEquals(
            Blocks.SIGNAL_WIRE.toInt(),
            Drops.yieldFor(Blocks.SIGNAL_WIRE_ON)
        )
        assertEquals(
            Blocks.SIGNAL_LAMP.toInt(),
            Drops.yieldFor(Blocks.SIGNAL_LAMP_ON)
        )
        assertTrue(Blocks.SIGNAL_WIRE.toInt() in Blocks.PLACEABLE)
        assertTrue(Blocks.SIGNAL_LEVER.toInt() in Blocks.PLACEABLE)
        assertTrue(Blocks.SIGNAL_PLATE.toInt() in Blocks.PLACEABLE)
        assertTrue(Blocks.SIGNAL_LAMP.toInt() in Blocks.PLACEABLE)
        assertFalse(Blocks.SIGNAL_WIRE_ON.toInt() in Blocks.PLACEABLE)
        assertFalse(Blocks.isSolid(Blocks.SIGNAL_WIRE))
        assertFalse(Blocks.isSolid(Blocks.SIGNAL_PLATE_ON))
        assertFalse(Blocks.isSolid(Blocks.SIGNAL_LEVER))
        assertTrue(Blocks.isSolid(Blocks.SIGNAL_LAMP_ON))
        assertTrue(Blocks.isShape(Blocks.SIGNAL_WIRE_ON))
        assertEquals("星辉线", Blocks.NAMES[Blocks.SIGNAL_WIRE_ON])
        assertEquals("星辉灯", Blocks.NAMES[Blocks.SIGNAL_LAMP])
        // Recipes exist for all four base blocks.
        val results = Crafting.RECIPES.map { it.result }.toSet()
        for (id in listOf(94, 96, 98, 100)) {
            assertTrue("recipe for $id", id in results)
        }
        // Tiles 56..63 in the 8x8 atlas, distinct per state.
        assertEquals(18, Textures.ROWS) // rows 8-9 added v1.24.0
        val tiles = listOf(
            Blocks.SIGNAL_WIRE, Blocks.SIGNAL_WIRE_ON,
            Blocks.SIGNAL_LEVER, Blocks.SIGNAL_LEVER_ON,
            Blocks.SIGNAL_PLATE, Blocks.SIGNAL_PLATE_ON,
            Blocks.SIGNAL_LAMP, Blocks.SIGNAL_LAMP_ON
        ).map { Textures.tileFor(it, 2) }
        assertEquals((56..63).toList(), tiles)
        // Labels appended for the native panels.
        assertEquals(202, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0 // v1.42.0
        assertEquals("星辉线", NativeUi.LABELS[141])
        assertEquals("星辉灯", NativeUi.LABELS[144])
    }

    @Test
    fun signalStateSurvivesSaveEncoding() {
        val world = World(777L)
        world.set(2, 40, 2, Blocks.SIGNAL_LEVER_ON)
        world.set(3, 40, 2, Blocks.SIGNAL_WIRE_ON)
        world.set(4, 40, 2, Blocks.SIGNAL_LAMP_ON)
        val bytes = world.encodeEdits()
        val fresh = World(777L)
        assertTrue(fresh.applyEncoded(bytes))
        // Edits ride along; loading the chunk shows the states.
        val chunk = fresh.generateChunkData(0, 0)
        fresh.installChunk(0, 0, chunk)
        assertEquals(Blocks.SIGNAL_LEVER_ON, fresh.get(2, 40, 2))
        assertEquals(Blocks.SIGNAL_WIRE_ON, fresh.get(3, 40, 2))
        assertEquals(Blocks.SIGNAL_LAMP_ON, fresh.get(4, 40, 2))
    }
}
