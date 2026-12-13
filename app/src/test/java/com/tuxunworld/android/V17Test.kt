package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V17Test {
    private fun findVillage(world: World): IntArray? {
        for (rz in -6..6) for (rx in -6..6) {
            world.villageCenter(rx, rz)?.let { return it }
        }
        return null
    }

    @Test
    fun villagesExistAndAreDeterministic() {
        val a = World(20261213L, generatorVersion = 2)
        val b = World(20261213L, generatorVersion = 2)
        val center = findVillage(a)
        assertNotNull("expected a village within 13x13 regions", center)
        val rx = Math.floorDiv(center!![0], 160)
        val rz = Math.floorDiv(center[2], 160)
        assertTrue(b.villageCenter(rx, rz)!!.contentEquals(center))
        // Not every region has one (rare structures).
        var count = 0
        for (rz2 in -6..6) for (rx2 in -6..6) {
            if (a.villageCenter(rx2, rz2) != null) count++
        }
        assertTrue("villages should be sparse, got $count/169", count in 1..120)
    }

    @Test
    fun villageStampsHousesChestAndCampfire() {
        val world = World(20261213L, generatorVersion = 2)
        val center = findVillage(world)!!
        // Load chunks around the centre and look for structure blocks.
        val ccx = world.chunkXOf(center[0])
        val ccz = world.chunkZOf(center[2])
        for (dz in -2..2) for (dx in -2..2) {
            world.ensureChunk(ccx + dx, ccz + dz)
        }
        assertEquals(
            Blocks.CAMPFIRE,
            world.get(center[0], center[1] + 1, center[2])
        )
        var chests = 0
        var doors = 0
        var roofs = 0
        for (z in center[2] - 24..center[2] + 24) {
            for (x in center[0] - 24..center[0] + 24) {
                for (y in center[1] - 4..center[1] + 16) {
                    when (world.get(x, y, z)) {
                        Blocks.CHEST -> chests++
                        Blocks.BRICK, Blocks.SANDSTONE, Blocks.SNOW,
                        Blocks.LEAVES -> roofs++
                        else -> if (Blocks.isDoor(world.get(x, y, z))) doors++
                    }
                }
            }
        }
        assertTrue("expected house chests, got $chests", chests >= 1)
        assertTrue("expected two-high doors, got $doors", doors >= 2)
        assertTrue("expected roofs, got $roofs", roofs > 10)
        // Structure lights include the campfire.
        val lights = world.structureLights(ccx, ccz)
        assertTrue(lights.any { it[3] > 1f })
    }

    @Test
    fun chestLootDeterministicAndSensible() {
        val world = World(42L, generatorVersion = 2)
        val loot1 = world.lootFor(100, 20, -50)
        val loot2 = world.lootFor(100, 20, -50)
        assertEquals(loot1, loot2)
        assertTrue(loot1.isNotEmpty())
        assertTrue(loot1.all { it.second > 0 })
        assertEquals(Blocks.CHEST.toInt(), Drops.yieldFor(Blocks.CHEST_EMPTY))
        assertEquals(Blocks.LOG.toInt(), Drops.yieldFor(Blocks.CAMPFIRE))
        assertTrue(Blocks.CHEST.toInt() in Blocks.PLACEABLE)
        assertTrue(Blocks.CAMPFIRE.toInt() !in Blocks.PLACEABLE)
    }
}
