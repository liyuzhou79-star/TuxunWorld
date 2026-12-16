package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryTest {
    @Test
    fun addAndConsumeCounts() {
        val inv = Inventory()
        assertEquals(0, inv.count(Blocks.DIRT.toInt()))
        inv.add(Blocks.DIRT.toInt(), 3)
        assertEquals(3, inv.count(Blocks.DIRT.toInt()))
        assertTrue(inv.consumeForPlace(Blocks.DIRT.toInt()))
        assertEquals(2, inv.count(Blocks.DIRT.toInt()))
        assertTrue(inv.remove(Blocks.DIRT.toInt(), 2))
        assertEquals(0, inv.count(Blocks.DIRT.toInt()))
        // Placing with an empty bag is refused and changes nothing.
        assertFalse(inv.canPlace(Blocks.DIRT.toInt()))
        assertFalse(inv.consumeForPlace(Blocks.DIRT.toInt()))
        assertEquals(0, inv.count(Blocks.DIRT.toInt()))
    }

    @Test
    fun creativeModeNeverConsumes() {
        val inv = Inventory()
        inv.creative = true
        assertTrue(inv.canPlace(Blocks.BRICK.toInt()))
        repeat(50) { assertTrue(inv.consumeForPlace(Blocks.BRICK.toInt())) }
        assertEquals(0, inv.count(Blocks.BRICK.toInt()))
    }

    @Test
    fun starterKitAndEncodingRoundTrip() {
        val inv = Inventory().apply { resetStarter() }
        for (block in Blocks.HOTBAR) {
            assertEquals(Inventory.STARTER_COUNT, inv.count(block.toInt()))
        }
        inv.add(Blocks.CRYSTAL.toInt(), 5)
        inv.remove(Blocks.DIRT.toInt(), 16)
        val encoded = inv.encode()
        val restored = Inventory()
        assertTrue(restored.decode(encoded))
        assertEquals(inv.snapshot(), restored.snapshot())
        assertEquals(0, restored.count(Blocks.DIRT.toInt()))
        assertEquals(5, restored.count(Blocks.CRYSTAL.toInt()))
    }

    @Test
    fun oldSaveWithoutInventoryKeepsStarterDefaults() {
        // v0.2.0 saves have no inventory string at all.
        val inv = Inventory().apply { resetStarter() }
        assertFalse(inv.decode(null))
        assertFalse(inv.decode(""))
        assertFalse(inv.decode("garbage"))
        assertFalse(inv.decode("1:notanumber"))
        assertEquals(Inventory.STARTER_COUNT, inv.count(Blocks.GRASS.toInt()))
    }

    @Test
    fun payIsAtomic() {
        val inv = Inventory()
        inv.add(Blocks.LOG.toInt(), 1)
        val cost = mapOf(Blocks.LOG.toInt() to 1, Blocks.STONE.toInt() to 2)
        assertFalse(inv.canAfford(cost))
        assertFalse(inv.pay(cost))
        assertEquals(1, inv.count(Blocks.LOG.toInt()))
        inv.add(Blocks.STONE.toInt(), 2)
        assertTrue(inv.pay(cost))
        assertEquals(0, inv.count(Blocks.LOG.toInt()))
        assertEquals(0, inv.count(Blocks.STONE.toInt()))
    }

    @Test
    fun hotbarEncodingFallsBackOnOldSave() {
        val fallback = Blocks.HOTBAR.map { it.toInt() }
        assertEquals(fallback, Inventory.decodeHotbar(null, fallback))
        // Short old lists pad with empty slots (v6.82.0).
        assertEquals(
            listOf(1, 2, 3) + List(fallback.size - 3) { 0 },
            Inventory.decodeHotbar("1,2,3", fallback)
        )
        val custom = fallback.toMutableList().also { it[0] = Blocks.CRYSTAL.toInt() }
        assertEquals(
            custom,
            Inventory.decodeHotbar(Inventory.encodeHotbar(custom), fallback)
        )
    }

    @Test
    fun dropYields() {
        assertEquals(Blocks.DIRT.toInt(), Drops.yieldFor(Blocks.GRASS))
        assertEquals(Blocks.STONE.toInt(), Drops.yieldFor(Blocks.STONE))
        assertEquals(Blocks.CRYSTAL.toInt(), Drops.yieldFor(Blocks.CRYSTAL))
        assertNull(Drops.yieldFor(Blocks.BEDROCK))
        assertNull(Drops.yieldFor(Blocks.WATER))
        assertNull(Drops.yieldFor(Blocks.AIR))
    }
}
