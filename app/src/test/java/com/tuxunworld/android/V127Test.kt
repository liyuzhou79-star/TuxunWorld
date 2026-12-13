package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * v1.27.0 rails + minecarts: variant encoding, auto-orientation
 * (straight/curve/slope/junction), support, cart physics (curve
 * turning, slope gravity, powered boost, unpowered brake, rail
 * end stop), riding state, recipes, drops, tiles, labels, save
 * and LAN round-trips.
 */
class V127Test {

    private class Grid {
        val map = HashMap<Triple<Int, Int, Int>, Byte>()
        fun set(x: Int, y: Int, z: Int, b: Byte) {
            map[Triple(x, y, z)] = b
        }
        fun get(x: Int, y: Int, z: Int): Byte =
            map[Triple(x, y, z)] ?: Blocks.AIR
        fun recompute(x: Int, y: Int, z: Int): Int =
            Signal.recomputeAround(::get, x, y, z) { cx, cy, cz, next ->
                set(cx, cy, cz, next)
            }
        /** Flat east-west track at y=10, x in [x0, x1], z=0. */
        fun ewTrack(x0: Int, x1: Int, powered: Boolean = false) {
            for (x in x0..x1) {
                set(x, 10, 0, Rail.id(powered, false, Rail.SHAPE_EW))
            }
        }
    }

    private fun dy(vararg entries: Pair<Int, Int>): IntArray {
        val out = IntArray(4) { Int.MIN_VALUE }
        for ((d, v) in entries) out[d] = v
        return out
    }

    @Test
    fun encodingRoundTripAllVariants() {
        val seen = HashSet<Byte>()
        for (powered in listOf(false, true)) {
            for (on in listOf(false, true)) {
                if (!powered && on) continue
                for (shape in 0..9) {
                    val id = Rail.id(powered, on, shape)
                    assertTrue("unique $id", seen.add(id))
                    assertTrue(Rail.isRail(id))
                    assertEquals(powered, Rail.isPoweredRail(id))
                    assertEquals(powered && on, Rail.isPoweredOn(id))
                    assertEquals(shape, Rail.shapeOf(id))
                    assertEquals(
                        if (powered) Items.POWERED_RAIL else Items.RAIL,
                        Rail.itemOf(id)
                    )
                    assertTrue(id < 0)
                }
            }
        }
        assertEquals(30, seen.size)
        assertEquals(30, Rail.allIds().toSet().size)
        // No overlap with piston variants.
        assertTrue(Rail.allIds().none { Piston.isAny(it) })
        assertFalse(Rail.isRail(Blocks.STONE))
        assertFalse(Rail.isRail(Blocks.SIGNAL_LAMP_ON))
        // Shape/power edits preserve the other fields.
        val p = Rail.id(true, true, 7)
        assertEquals(Rail.id(true, true, 2), Rail.withShape(p, 2))
        assertEquals(Rail.id(true, false, 7), Rail.withPower(p, false))
        assertEquals(
            Rail.id(false, false, 7),
            Rail.withPower(Rail.id(false, false, 7), true)
        )
    }

    @Test
    fun autoOrientationStraightCurveSlope() {
        // No neighbours: facing axis decides.
        assertEquals(Rail.SHAPE_NS, Rail.desiredShape(dy(), -1, 0))
        assertEquals(Rail.SHAPE_EW, Rail.desiredShape(dy(), -1, 1))
        // Single neighbour: straight toward it.
        assertEquals(Rail.SHAPE_NS, Rail.desiredShape(dy(2 to 0)))
        assertEquals(Rail.SHAPE_EW, Rail.desiredShape(dy(1 to 0)))
        // Opposite pair: straight.
        assertEquals(Rail.SHAPE_NS, Rail.desiredShape(dy(0 to 0, 2 to 0)))
        assertEquals(Rail.SHAPE_EW, Rail.desiredShape(dy(1 to 0, 3 to 0)))
        // Perpendicular pairs: the four curves.
        assertEquals(2, Rail.desiredShape(dy(2 to 0, 1 to 0)))
        assertEquals(3, Rail.desiredShape(dy(1 to 0, 0 to 0)))
        assertEquals(4, Rail.desiredShape(dy(0 to 0, 3 to 0)))
        assertEquals(5, Rail.desiredShape(dy(3 to 0, 2 to 0)))
        // Rail one up to the east with a low rail west: slope east.
        assertEquals(7, Rail.desiredShape(dy(1 to 1, 3 to 0)))
        // Rail one up north, nothing else: slope north.
        assertEquals(6, Rail.desiredShape(dy(2 to 1)))
        // Slope west / south.
        assertEquals(9, Rail.desiredShape(dy(3 to 1, 1 to 0)))
        assertEquals(8, Rail.desiredShape(dy(0 to 1, 2 to -1)))
        // Junctions simplify to straight (no switches).
        assertEquals(
            Rail.SHAPE_EW,
            Rail.desiredShape(dy(1 to 0, 3 to 0, 2 to 0))
        )
        assertEquals(
            Rail.SHAPE_NS,
            Rail.desiredShape(dy(0 to 0, 2 to 0, 1 to 0, 3 to 0), -1, 0)
        )
        // Established curve/slope is kept while it still fits.
        assertEquals(
            2, Rail.desiredShape(dy(2 to 0, 1 to 0, 0 to 0), 2, 0)
        )
        assertEquals(
            7, Rail.desiredShape(dy(1 to 1, 3 to 0, 2 to 0), 7, 0)
        )
    }

    @Test
    fun supportAndBlockProperties() {
        assertTrue(Rail.canSupport(Blocks.STONE))
        assertTrue(Rail.canSupport(Blocks.PLANKS))
        assertTrue(Rail.canSupport(Blocks.SLAB))
        assertFalse(Rail.canSupport(Blocks.AIR))
        assertFalse(Rail.canSupport(Blocks.WATER))
        assertFalse(Rail.canSupport(Rail.id(false, false, 0)))
        assertFalse(Rail.canSupport(Blocks.SIGNAL_WIRE))
        val rail = Rail.id(false, false, 0)
        assertFalse(Blocks.isSolid(rail))
        assertTrue(Blocks.isTransparent(rail))
        assertTrue(Blocks.isShape(rail))
        assertEquals(0f, Blocks.collisionHeight(rail), 0.001f)
        assertTrue(Blocks.hardness(rail) in 0.1f..1f)
        assertEquals(Items.RAIL, Blocks.baseItem(rail))
        assertEquals(
            Items.POWERED_RAIL,
            Blocks.baseItem(Rail.id(true, true, 3))
        )
        assertEquals("轨道", Blocks.NAMES[rail])
        assertEquals("动力轨", Blocks.NAMES[Rail.id(true, false, 0)])
        // Shape boxes stay inside the cell footprint.
        for (shape in 0..9) {
            val boxes = Blocks.shapeBoxes(Rail.id(false, false, shape))
            assertTrue("shape $shape boxes", boxes.isNotEmpty())
            for (b in boxes) {
                assertTrue(b[0] >= -0.35f && b[3] <= 1.35f)
                assertTrue(b[2] >= -0.35f && b[5] <= 1.35f)
                assertTrue(b[1] >= 0f && b[4] <= 1.2f)
            }
        }
        // Pistons refuse to push rails.
        assertFalse(Piston.isPushable(rail))
    }

    @Test
    fun poweredRailSignalLinkage() {
        val g = Grid()
        g.set(0, 10, 0, Blocks.SIGNAL_LEVER)
        g.set(1, 10, 0, Blocks.SIGNAL_WIRE)
        g.set(2, 10, 0, Rail.id(true, false, Rail.SHAPE_EW))
        g.recompute(0, 10, 0)
        assertFalse(Rail.isPoweredOn(g.get(2, 10, 0)))
        // Lever on: wire lights, powered rail powers.
        g.set(0, 10, 0, Blocks.SIGNAL_LEVER_ON)
        g.recompute(0, 10, 0)
        assertEquals(Blocks.SIGNAL_WIRE_ON, g.get(1, 10, 0))
        assertTrue(Rail.isPoweredOn(g.get(2, 10, 0)))
        assertEquals(Rail.SHAPE_EW, Rail.shapeOf(g.get(2, 10, 0)))
        // Lever off again: rail brakes (unpowered).
        g.set(0, 10, 0, Blocks.SIGNAL_LEVER)
        g.recompute(0, 10, 0)
        assertFalse(Rail.isPoweredOn(g.get(2, 10, 0)))
        // A powered rail does not conduct to the wire beyond it.
        val g2 = Grid()
        g2.set(0, 10, 0, Blocks.SIGNAL_LEVER_ON)
        g2.set(1, 10, 0, Rail.id(true, false, Rail.SHAPE_EW))
        g2.set(2, 10, 0, Blocks.SIGNAL_WIRE)
        g2.set(3, 10, 0, Blocks.SIGNAL_LAMP)
        g2.recompute(0, 10, 0)
        assertTrue(Rail.isPoweredOn(g2.get(1, 10, 0)))
        assertEquals(Blocks.SIGNAL_WIRE, g2.get(2, 10, 0))
        assertEquals(Blocks.SIGNAL_LAMP, g2.get(3, 10, 0))
    }

    private fun runCart(
        g: Grid, cart: Rail.Minecart, seconds: Float,
        pushX: Float = 0f, pushZ: Float = 0f
    ): Rail.StepResult {
        val total = Rail.StepResult()
        var t = 0f
        while (t < seconds) {
            val step = Rail.stepCart(g::get, cart, 1f / 60f, pushX, pushZ)
            if (step.hitEnd) total.hitEnd = true
            if (step.offRail) total.offRail = true
            t += 1f / 60f
        }
        return total
    }

    @Test
    fun cartRollsAndFrictionStops() {
        val g = Grid()
        g.ewTrack(0, 40)
        val cart = Rail.Minecart(1, 0.5f, 10.1f, 0.5f, vx = 4f)
        runCart(g, cart, 2f)
        assertTrue("moved ${cart.x}", cart.x > 5f)
        assertTrue("slowed ${cart.speed()}", cart.speed() < 4f)
        assertEquals(0.5f, cart.z, 0.05f)
        assertEquals(10.1f, cart.y, 0.05f)
        // Long run: friction parks it on the track, not off it.
        runCart(g, cart, 30f)
        assertEquals(0f, cart.speed(), 0.05f)
        assertTrue(cart.x < 41f)
    }

    @Test
    fun cartStopsAtRailEnd() {
        val g = Grid()
        g.ewTrack(0, 5)
        val cart = Rail.Minecart(1, 0.5f, 10.1f, 0.5f, vx = 8f)
        val result = runCart(g, cart, 3f)
        assertTrue(result.hitEnd)
        assertEquals(0f, cart.speed(), 0.01f)
        // Clamped inside the last rail cell, never flew off.
        assertTrue("x=${cart.x}", cart.x in 5f..6f)
        assertEquals(0.5f, cart.z, 0.05f)
    }

    @Test
    fun cartTurnsCurve() {
        val g = Grid()
        // East along z=0, curve west+south at x=5, then south.
        for (x in 0..4) g.set(x, 10, 0, Rail.id(false, false, Rail.SHAPE_EW))
        g.set(5, 10, 0, Rail.id(false, false, 4))
        for (z in 1..6) g.set(5, 10, z, Rail.id(false, false, Rail.SHAPE_NS))
        val cart = Rail.Minecart(1, 0.5f, 10.1f, 0.5f, vx = 5f)
        runCart(g, cart, 1.6f)
        // Heading rotated from east to south, on the south leg.
        assertTrue("x=${cart.x} z=${cart.z}", cart.z > 2f)
        assertEquals(5.5f, cart.x, 0.1f)
        assertTrue("vz=${cart.vz}", cart.vz > 1f)
        assertTrue(abs(cart.vx) < 0.5f)
    }

    @Test
    fun cartSlopeGravityAndRollback() {
        val g = Grid()
        // Low flat, slope ascending east, high flat.
        for (x in 0..2) g.set(x, 10, 0, Rail.id(false, false, Rail.SHAPE_EW))
        g.set(3, 10, 0, Rail.id(false, false, 7))
        for (x in 4..8) g.set(x, 11, 0, Rail.id(false, false, Rail.SHAPE_EW))
        // Fast cart climbs to the top level.
        val fast = Rail.Minecart(1, 0.5f, 10.1f, 0.5f, vx = 7f)
        runCart(g, fast, 2.5f)
        assertTrue("x=${fast.x} y=${fast.y}", fast.x > 4.5f)
        assertEquals(11.1f, fast.y, 0.1f)
        // Slow cart stalls on the slope and rolls back down.
        val slow = Rail.Minecart(2, 2.5f, 10.1f, 0.5f, vx = 1.2f)
        runCart(g, slow, 2f)
        assertTrue("rolled back x=${slow.x}", slow.x < 3f)
        assertTrue("vx=${slow.vx}", slow.vx < 0f)
        // Downhill from the top gains speed.
        val down = Rail.Minecart(3, 4.5f, 11.1f, 0.5f, vx = -1.5f)
        runCart(g, down, 1.2f)
        assertTrue("down x=${down.x} vx=${down.vx}", down.vx < -2.5f)
        assertTrue(down.y < 11.1f)
    }

    @Test
    fun poweredRailBoostAndBrake() {
        val g = Grid()
        g.ewTrack(0, 30, powered = true)
        for (x in 0..30) {
            g.set(x, 10, 0, Rail.id(true, true, Rail.SHAPE_EW))
        }
        // Parked cart on a powered rail starts rolling by heading.
        val cart = Rail.Minecart(1, 0.5f, 10.1f, 0.5f)
        cart.headingX = 1f
        cart.headingZ = 0f
        runCart(g, cart, 2f)
        assertTrue("boosted vx=${cart.vx}", cart.vx > 6f)
        assertTrue(cart.vx <= Rail.MAX_SPEED + 0.5f)
        // Unpowered powered rail brakes hard and parks.
        val g2 = Grid()
        g2.ewTrack(0, 30, powered = true)
        val braking = Rail.Minecart(2, 0.5f, 10.1f, 0.5f, vx = 8f)
        runCart(g2, braking, 2f)
        assertEquals(0f, braking.speed(), 0.05f)
        assertTrue("stopped early x=${braking.x}", braking.x < 8f)
        // Rider push cannot move a parked cart off a brake rail.
        runCart(g2, braking, 1f, pushX = 1f)
        assertEquals(0f, braking.speed(), 0.05f)
    }

    @Test
    fun cartOffRailStops() {
        val g = Grid()
        val cart = Rail.Minecart(1, 0.5f, 10.1f, 0.5f, vx = 5f)
        val result = Rail.stepCart(g::get, cart, 1f / 60f)
        assertTrue(result.offRail)
        assertEquals(0f, cart.speed(), 0.01f)
    }

    @Test
    fun rideSessionStateMachine() {
        val ride = Rail.RideSession()
        assertFalse(ride.riding)
        assertFalse(ride.dismount())
        assertTrue(ride.mount(7))
        assertTrue(ride.riding)
        assertEquals(7, ride.cartId)
        // Cannot mount a second cart while riding.
        assertFalse(ride.mount(8))
        assertTrue(ride.dismount())
        assertFalse(ride.riding)
        assertTrue(ride.mount(8))
        ride.forceDismount()
        assertFalse(ride.riding)
        assertEquals(-1, ride.cartId)
    }

    @Test
    fun recipesDropsAndBag() {
        val byResult = Crafting.RECIPES.associateBy { it.result }
        val rail = byResult[Items.RAIL]
        assertNotNull(rail)
        assertEquals(8, rail!!.resultCount)
        assertEquals(2, rail.cost[Items.IRON_INGOT])
        val powered = byResult[Items.POWERED_RAIL]
        assertNotNull(powered)
        assertEquals(4, powered!!.resultCount)
        val cart = byResult[Items.MINECART]
        assertNotNull(cart)
        assertEquals(1, cart!!.resultCount)
        assertEquals(3, cart.cost[Items.IRON_INGOT])
        // Drops collapse variants to the bag item.
        assertEquals(
            Items.RAIL, Drops.yieldFor(Rail.id(false, false, 5))
        )
        assertEquals(
            Items.POWERED_RAIL, Drops.yieldFor(Rail.id(true, true, 9))
        )
        // Bag: names, category, description.
        assertEquals("轨道", Items.name(Items.RAIL))
        assertEquals("动力轨", Items.name(Items.POWERED_RAIL))
        assertEquals("矿车", Items.name(Items.MINECART))
        for (item in listOf(Items.RAIL, Items.POWERED_RAIL, Items.MINECART)) {
            assertTrue(item in Items.ALL)
            assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
            assertTrue(Items.describe(item).isNotBlank())
        }
        // Crafting actually pays and yields.
        val inv = Inventory()
        inv.add(Items.IRON_INGOT, 3)
        inv.add(Blocks.PLANKS.toInt(), 2)
        assertTrue(Crafting.craft(inv, cart))
        assertEquals(1, inv.count(Items.MINECART))
        assertEquals(0, inv.count(Items.IRON_INGOT))
    }

    @Test
    fun tilesLabelsAndAtlas() {
        assertEquals(12, Textures.ROWS)
        assertEquals(157, NativeUi.LABELS.size)
        assertEquals("轨道", NativeUi.LABELS[154])
        assertEquals("动力轨", NativeUi.LABELS[155])
        assertEquals("矿车", NativeUi.LABELS[156])
        val straight = Textures.tileFor(Rail.id(false, false, 0), 2)
        val curve = Textures.tileFor(Rail.id(false, false, 3), 2)
        val slope = Textures.tileFor(Rail.id(false, false, 7), 2)
        val off = Textures.tileFor(Rail.id(true, false, 0), 2)
        val on = Textures.tileFor(Rail.id(true, true, 0), 2)
        assertEquals(86, straight)
        assertEquals(87, curve)
        assertEquals(88, slope)
        assertEquals(89, off)
        assertEquals(90, on)
        for (tile in listOf(straight, curve, slope, off, on, 91)) {
            assertTrue(tile in 0 until Textures.COLS * Textures.ROWS)
        }
    }

    @Test
    fun cartSaveRoundTripAndBadData() {
        val carts = listOf(
            Rail.Minecart(1, 10.5f, 20.1f, -3.5f, 2f, 0f, 0),
            Rail.Minecart(2, -100f, 11.1f, 55f, 0f, -4f, 1)
        )
        val text = Rail.encodeCarts(carts)
        val back = Rail.decodeCarts(text)
        assertEquals(2, back.size)
        assertEquals(10.5f, back[0].x, 0.01f)
        assertEquals(20.1f, back[0].y, 0.01f)
        assertEquals(0, back[0].dimension)
        assertEquals(1, back[1].dimension)
        assertEquals(-4f, back[1].vz, 0.01f)
        // Old saves / garbage decode to no carts, never crash.
        assertTrue(Rail.decodeCarts(null).isEmpty())
        assertTrue(Rail.decodeCarts("").isEmpty())
        assertTrue(Rail.decodeCarts("garbage;;1,2,3").isEmpty())
        assertTrue(
            Rail.decodeCarts("0,NaN,1,2,0,0").isEmpty()
        )
        // Cap holds even for a stuffed save field.
        val many = (1..40).joinToString(";") { "0,$it,10,0,0,0" }
        assertEquals(Rail.MAX_CARTS, Rail.decodeCarts(many).size)
        // Meta field round-trips; old meta defaults empty.
        val meta = SaveMeta(carts = text)
        assertEquals(text, SaveStore.decodeMeta(
            SaveStore.encodeMeta(meta)
        ).carts)
        assertEquals("", SaveStore.decodeMeta("name=x").carts)
    }

    @Test
    fun lanEditRoundTripNegativeRailIds() {
        for (shape in 0..9) {
            val block = Rail.id(true, true, shape)
            val msg = LanProtocol.Msg.Edit(0, 5, 10, -7, block.toInt())
            val line = LanProtocol.encode(msg)
            val back = LanProtocol.decode(line)
            assertTrue(back is LanProtocol.Msg.Edit)
            assertEquals(block.toInt(), (back as LanProtocol.Msg.Edit).block)
        }
    }
}
