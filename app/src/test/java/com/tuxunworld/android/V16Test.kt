package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class V16Test {
    @Test
    fun facingFromYawQuadrants() {
        // forward = (sin yaw, -cos yaw): yaw 0 looks north (-z) = turn 2
        assertEquals(2, Blocks.facingFromYaw(0f))
        assertEquals(1, Blocks.facingFromYaw((PI / 2).toFloat()))
        assertEquals(0, Blocks.facingFromYaw(PI.toFloat()))
        assertEquals(3, Blocks.facingFromYaw((-PI / 2).toFloat()))
    }

    @Test
    fun stairsHighStepRotates() {
        fun highBox(b: Byte) = Blocks.shapeBoxes(b).maxByOrNull { it[4] }!!
        // South: high step at +z half
        assertEquals(0.5f, highBox(Blocks.STAIRS)[2], 0.001f)
        // East: high step at +x half
        assertEquals(0.5f, highBox(Blocks.STAIRS_E)[0], 0.001f)
        // North: high step at -z half
        assertEquals(0.5f, highBox(Blocks.STAIRS_N)[5], 0.001f)
        // West: high step at -x half
        assertEquals(0.5f, highBox(Blocks.STAIRS_W)[3], 0.001f)
        // Stone stairs rotate the same way
        assertEquals(0.5f, highBox(Blocks.STONE_STAIRS_E)[0], 0.001f)
    }

    @Test
    fun doorVariantsToggleAndMap() {
        for (f in 0..3) {
            val lower = Blocks.doorId(false, false, f)
            val top = Blocks.doorId(false, true, f)
            assertEquals(f, Blocks.facingOf(lower))
            assertEquals(f, Blocks.facingOf(top))
            assertTrue(Blocks.isDoor(lower))
            assertTrue(Blocks.isDoorTop(top))
            assertFalse(Blocks.isDoorOpen(lower))
            val opened = Blocks.toggledDoor(lower)
            assertTrue(Blocks.isDoorOpen(opened))
            assertEquals(lower, Blocks.toggledDoor(opened))
            assertEquals(
                Blocks.DOOR_CLOSED.toInt(), Blocks.baseItem(top)
            )
        }
        // Old single-height door ids still work as south facing.
        assertEquals(0, Blocks.facingOf(Blocks.DOOR_CLOSED))
        assertEquals(Blocks.DOOR_OPEN, Blocks.toggledDoor(Blocks.DOOR_CLOSED))
    }

    @Test
    fun variantsDropBaseItemAndStayOutOfBag() {
        assertEquals(Blocks.STAIRS.toInt(), Drops.yieldFor(Blocks.STAIRS_N))
        assertEquals(
            Blocks.STONE_STAIRS.toInt(), Drops.yieldFor(Blocks.STONE_STAIRS_W)
        )
        assertEquals(Blocks.DOOR_CLOSED.toInt(), Drops.yieldFor(Blocks.DOOR_OPEN_E))
        assertTrue(Blocks.STONE_STAIRS.toInt() in Blocks.PLACEABLE)
        assertTrue(Blocks.STONE_SLAB.toInt() in Blocks.PLACEABLE)
        assertTrue(Blocks.STONE_WALL.toInt() in Blocks.PLACEABLE)
        assertFalse(Blocks.STAIRS_E.toInt() in Blocks.PLACEABLE)
        assertFalse(Blocks.DOOR_TOP_CLOSED.toInt() in Blocks.PLACEABLE)
    }

    @Test
    fun stoneVariantsShapeAndRecipes() {
        assertEquals(0.5f, Blocks.collisionHeight(Blocks.STONE_SLAB), 0.001f)
        assertEquals(1.5f, Blocks.collisionHeight(Blocks.STONE_WALL), 0.001f)
        assertTrue(Blocks.isShape(Blocks.STONE_WALL))
        val results = Crafting.RECIPES.map { it.result }
        assertTrue(Blocks.STONE_STAIRS.toInt() in results)
        assertTrue(Blocks.STONE_SLAB.toInt() in results)
        assertTrue(Blocks.STONE_WALL.toInt() in results)
        // Pick digs stone stairs fast, axe does not.
        assertTrue(
            Items.digMultiplier(Items.STONE_PICK, Blocks.STONE_STAIRS_E) > 1f
        )
        assertEquals(
            1f, Items.digMultiplier(Items.STONE_AXE, Blocks.STONE_STAIRS_E),
            0.001f
        )
    }
}
