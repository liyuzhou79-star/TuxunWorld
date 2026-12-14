package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.2.0 vertical-section height system (512 tall;
 *  1024 since v1.75.0 deep underground). */
class V12Test {

    @Test
    fun buildHighAboveOldCeiling() {
        val world = World(42L)
        val spawn = world.spawnBlock()
        world.set(spawn[0], 300, spawn[2], Blocks.STONE)
        world.set(spawn[0], 511, spawn[2], Blocks.CRYSTAL)
        assertEquals(Blocks.STONE, world.get(spawn[0], 300, spawn[2]))
        assertEquals(Blocks.CRYSTAL, world.get(spawn[0], 511, spawn[2]))
        assertEquals(511, world.heightAt(spawn[0], spawn[2]))
        assertEquals(1024, World.HEIGHT)
    }

    @Test
    fun emptySectionsNotAllocated() {
        val world = World(42L)
        val cx = world.chunkXOf(0)
        val cz = world.chunkZOf(0)
        world.ensureChunk(cx, cz)
        // Normal terrain (~30 tall) needs only a few of the 32 sections.
        val sections = world.chunkSectionCount(cx, cz)
        assertTrue("sections=$sections", sections in 1..6)
        // Building at y=300 allocates exactly one more section.
        world.set(0, 300, 0, Blocks.STONE)
        assertEquals(sections + 1, world.chunkSectionCount(cx, cz))
    }

    @Test
    fun highEditsSurviveUnloadReloadAndSave() {
        val world = World(7L)
        world.set(5, 260, -5, Blocks.BRICK)
        world.set(5, 40, -5, Blocks.PLANKS)
        val encoded = world.encodeEdits()
        world.unloadChunk(world.chunkXOf(5), world.chunkZOf(-5))
        // Regenerated chunk reapplies edits at any height.
        world.ensureChunk(world.chunkXOf(5), world.chunkZOf(-5))
        assertEquals(Blocks.BRICK, world.get(5, 260, -5))
        // Save round trip into a fresh world.
        val loaded = World(7L)
        assertTrue(loaded.applyEncoded(encoded))
        loaded.ensureChunk(loaded.chunkXOf(5), loaded.chunkZOf(-5))
        assertEquals(Blocks.BRICK, loaded.get(5, 260, -5))
        assertEquals(Blocks.PLANKS, loaded.get(5, 40, -5))
    }

    @Test
    fun oldSaveFormatMigrates() {
        // Hand-build a pre-v1.2 (TW2, 48-tall) save: one edit at y=30.
        val seed = 99L
        val bytes = ArrayList<Byte>()
        bytes.add('T'.code.toByte()); bytes.add('W'.code.toByte())
        bytes.add('2'.code.toByte())
        for (i in 0 until 8) bytes.add(((seed shr (8 * i)) and 0xFF).toByte())
        fun int(v: Int) {
            for (i in 0 until 4) bytes.add(((v shr (8 * i)) and 0xFF).toByte())
        }
        int(1) // chunk count
        int(0); int(0) // cx, cz
        int(1) // edit count
        int((30 * 16 + 3) * 16 + 4) // local index x=4,y=30,z=3
        bytes.add(Blocks.BRICK.toByte())
        val world = World(seed)
        assertTrue(world.applyEncoded(bytes.toByteArray()))
        world.ensureChunk(0, 0)
        assertEquals(Blocks.BRICK, world.get(4, 30, 3))
        // Terrain around it still generates normally.
        assertTrue(world.heightAt(4, 3) >= 30)
    }

    @Test
    fun terrainFormulaUnchangedForNormalWorlds() {
        // Height cap raised, but the normal formula itself is untouched:
        // heights stay in the old gentle range for a known seed.
        val world = World(20261213L)
        var maxH = 0
        for (z in -300..300 step 6) {
            for (x in -300..300 step 6) {
                val h = world.terrainHeight(x, z)
                assertTrue(h in 2 until World.HEIGHT)
                if (h > maxH) maxH = h
            }
        }
        assertTrue("maxH=$maxH", maxH in 20..40)
    }
}
