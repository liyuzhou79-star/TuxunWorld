package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldTest {
    @Test
    fun generationIsDeterministicAndHasTerrain() {
        val a = World(12345L).apply { generate() }
        val b = World(12345L).apply { generate() }
        assertTrue(a.data.contentEquals(b.data))
        var grass = 0
        var water = 0
        var trees = 0
        for (block in a.data) {
            when (block) {
                Blocks.GRASS -> grass++
                Blocks.WATER -> water++
                Blocks.LOG -> trees++
            }
        }
        assertTrue("expected grass, got $grass", grass > 500)
        assertTrue("expected sea, got $water", water > 100)
        assertTrue("expected trees, got $trees", trees > 10)
        assertTrue(a.heightAt(World.SX / 2, World.SZ / 2) > World.SEA)
    }

    @Test
    fun raycastHitsBlockInFront() {
        val w = World(7L).apply { generate() }
        val y = w.heightAt(48, 48)
        val hit = w.raycast(48.5f, y + 3.5f, 48.5f, 0f, -1f, 0f, 10f)
        assertNotNull(hit)
        assertEquals(48, hit!!.x)
        assertEquals(y, hit.y)
        assertEquals(1, hit.ny)
    }

    @Test
    fun editsRoundTripThroughSaveEncoding() {
        val w = World(99L).apply { generate() }
        w.set(10, 30, 10, Blocks.BRICK)
        w.set(11, 30, 10, Blocks.GLASS)
        val hy = w.heightAt(48, 48)
        w.set(48, hy, 48, Blocks.AIR)
        val bytes = w.encodeEdits()
        assertEquals(99L, World.seedFromEncoded(bytes))
        val restored = World(99L).apply { generate() }
        assertTrue(restored.applyEncoded(bytes))
        assertEquals(Blocks.BRICK, restored.get(10, 30, 10))
        assertEquals(Blocks.GLASS, restored.get(11, 30, 10))
        assertEquals(Blocks.AIR, restored.get(48, hy, 48))
        assertEquals(3, restored.edits.size)
    }

    @Test
    fun bedrockCannotBeDug() {
        assertEquals(Float.MAX_VALUE, Blocks.hardness(Blocks.BEDROCK))
        assertTrue(Blocks.HOTBAR.size >= 8)
    }
}
