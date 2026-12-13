package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldTest {
    @Test
    fun chunkGenerationIsDeterministic() {
        val a = World(12345L)
        val b = World(12345L)
        val chunkA = a.ensureChunk(3, -2).snapshot()
        val chunkB = b.ensureChunk(3, -2).snapshot()
        assertTrue(chunkA.contentEquals(chunkB))
        // Far away chunks generate too, identically for the same seed.
        val farA = a.ensureChunk(1000, -1000).snapshot()
        val farB = b.ensureChunk(1000, -1000).snapshot()
        assertTrue(farA.contentEquals(farB))
        assertTrue(a.loadedChunkCount() == 2)
    }

    @Test
    fun spawnIsDryLand() {
        for (seed in listOf(1L, 42L, 20261213L, -777L, 999999L)) {
            val w = World(seed)
            val spawn = w.spawnBlock()
            assertTrue(
                "seed $seed spawn height ${spawn[1]}",
                spawn[1] > World.SEA + 1
            )
            assertTrue(w.heightAt(spawn[0], spawn[2]) > World.SEA)
        }
    }

    @Test
    fun terrainHasGrassSeaAndTreesNearSpawn() {
        val w = World(12345L)
        var grass = 0
        var water = 0
        var trees = 0
        for (cz in -4..4) for (cx in -4..4) {
            for (raw in w.ensureChunk(cx, cz).snapshot()) {
                when (raw.toInt() and 0xFF) {
                    Blocks.GRASS -> grass++
                    Blocks.WATER -> water++
                    Blocks.LOG -> trees++
                }
            }
        }
        assertTrue("expected grass, got $grass", grass > 500)
        // Spawn country is flattened dry land; oceans appear further out.
        var seaColumns = 0
        for (z in -400..400 step 8) for (x in -400..400 step 8) {
            if (w.terrainHeight(x, z) < World.SEA) seaColumns++
        }
        assertTrue("expected sea columns, got $seaColumns (water blocks $water)",
            seaColumns > 50)
        assertTrue("expected trees, got $trees", trees > 10)
    }

    @Test
    fun raycastHitsBlockInFront() {
        val w = World(7L)
        val spawn = w.spawnBlock()
        w.ensureChunk(w.chunkXOf(spawn[0]), w.chunkZOf(spawn[2]))
        val y = w.heightAt(spawn[0], spawn[2])
        val hit = w.raycast(
            spawn[0] + 0.5f, y + 3.5f, spawn[2] + 0.5f, 0f, -1f, 0f, 10f
        )
        assertNotNull(hit)
        assertEquals(spawn[0], hit!!.x)
        assertEquals(y, hit.y)
        assertEquals(1, hit.ny)
    }

    @Test
    fun editsSurviveUnloadAndSaveRoundTrip() {
        val w = World(99L)
        // Edit near spawn and very far away (chunk 500, -500).
        w.set(10, 30, 10, Blocks.BRICK)
        w.set(8005, 30, -8005, Blocks.CRYSTAL)
        val hy = w.heightAt(0, 0)
        w.set(0, hy, 0, Blocks.AIR)
        // Unload everything: edits must come back on regeneration.
        w.unloadChunk(0, 0)
        w.unloadChunk(500, -501)
        assertEquals(Blocks.BRICK, w.ensureChunk(0, 0).let { w.get(10, 30, 10) })
        assertEquals(Blocks.CRYSTAL, w.ensureChunk(500, -501).let { w.get(8005, 30, -8005) })

        val bytes = w.encodeEdits()
        assertEquals(99L, World.seedFromEncoded(bytes))
        assertTrue(World.hasMagic(bytes))
        val restored = World(99L)
        assertTrue(restored.applyEncoded(bytes))
        restored.ensureChunk(0, 0)
        restored.ensureChunk(500, -501)
        assertEquals(Blocks.BRICK, restored.get(10, 30, 10))
        assertEquals(Blocks.CRYSTAL, restored.get(8005, 30, -8005))
        assertEquals(Blocks.AIR, restored.get(0, hy, 0))
    }

    @Test
    fun legacySaveMigratesNearOrigin() {
        // Hand-build a v1 save: seed + count + (index, block) in 96x48x96.
        val seed = 4242L
        val edits = listOf(
            Triple(48, 30, 48) to Blocks.BRICK,   // old centre -> origin
            Triple(50, 31, 46) to Blocks.GLASS    // -> (2, 31, -2)
        )
        val bytes = ByteArray(12 + edits.size * 5)
        var p = 0
        var s = seed
        repeat(8) { bytes[p++] = (s and 0xFF).toByte(); s = s shr 8 }
        var c = edits.size
        repeat(4) { bytes[p++] = (c and 0xFF).toByte(); c = c shr 8 }
        for ((pos, block) in edits) {
            val index = (pos.second * 96 + pos.third) * 96 + pos.first
            var v = index
            repeat(4) { bytes[p++] = (v and 0xFF).toByte(); v = v shr 8 }
            bytes[p++] = block.toByte()
        }
        assertEquals(seed, World.seedFromEncoded(bytes))
        val w = World(seed)
        assertTrue(w.isLegacySave(bytes))
        assertTrue(w.applyEncoded(bytes))
        w.ensureChunk(0, 0)
        w.ensureChunk(0, -1)
        assertEquals(Blocks.BRICK, w.get(0, 30, 0))
        assertEquals(Blocks.GLASS, w.get(2, 31, -2))
        // Re-saving writes the new format.
        assertTrue(World.hasMagic(w.encodeEdits()))
    }

    @Test
    fun negativeCoordinatesWork() {
        val w = World(5L)
        w.set(-1, 30, -1, Blocks.BRICK)
        w.set(-17, 30, -33, Blocks.GLASS)
        assertEquals(Blocks.BRICK, w.get(-1, 30, -1))
        assertEquals(Blocks.GLASS, w.get(-17, 30, -33))
        assertEquals(-1, w.chunkXOf(-1))
        assertEquals(-2, w.chunkXOf(-17))
        w.unloadChunk(-1, -1)
        w.ensureChunk(-1, -1)
        assertEquals(Blocks.BRICK, w.get(-1, 30, -1))
    }

    @Test
    fun bedrockCannotBeDug() {
        assertEquals(Float.MAX_VALUE, Blocks.hardness(Blocks.BEDROCK))
        assertTrue(Blocks.HOTBAR.size >= 8)
    }
}
