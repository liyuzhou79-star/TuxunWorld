package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * v1.26.0 pistons: facing/state id encoding, push chains, limits,
 * unpushable blocks, sticky pull, signal linkage, drops, recipes,
 * tiles, save and LAN round-trips for negative-byte ids.
 */
class V126Test {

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
    fun encodingRoundTripAllVariants() {
        val seen = HashSet<Int>()
        for (sticky in listOf(false, true)) {
            for (extended in listOf(false, true)) {
                for (head in listOf(false, true)) {
                    if (head && extended) continue
                    for (facing in 0..5) {
                        val id = Piston.id(sticky, extended, head, facing)
                        assertTrue("unique $id", seen.add(id))
                        assertTrue(Piston.isAny(id))
                        assertEquals(sticky, Piston.isSticky(id))
                        assertEquals(head, Piston.isHead(id))
                        assertEquals(!head, Piston.isPiston(id))
                        assertEquals(
                            extended && !head, Piston.isExtended(id)
                        )
                        assertEquals(facing, Piston.facingOf(id))
                        assertEquals(
                            if (sticky) {
                                Items.STICKY_PISTON
                            } else {
                                Items.PISTON
                            },
                            Piston.itemOf(id)
                        )
                        // Int id in the piston range (v1.46.0).
                        assertTrue(id in 128..163)
                    }
                }
            }
        }
        assertEquals(36, seen.size)
        assertEquals(36, Piston.allIds().toSet().size)
        // Non-piston blocks are not pistons.
        assertFalse(Piston.isAny(Blocks.STONE))
        assertFalse(Piston.isAny(Blocks.SIGNAL_LAMP_ON))
        assertFalse(Piston.isAny(Blocks.BAMBOO))
    }

    @Test
    fun facingFromLookQuadrantsAndSteep() {
        // yaw 0 looks north (-z), PI looks south, PI/2 east.
        assertEquals(2, Piston.facingFromLook(0f, 0f))
        assertEquals(0, Piston.facingFromLook(PI.toFloat(), 0f))
        assertEquals(1, Piston.facingFromLook((PI / 2).toFloat(), 0f))
        assertEquals(3, Piston.facingFromLook((-PI / 2).toFloat(), 0f))
        assertEquals(4, Piston.facingFromLook(0f, 1.2f))
        assertEquals(5, Piston.facingFromLook(0f, -1.2f))
        // Just under the steep threshold stays horizontal.
        assertEquals(2, Piston.facingFromLook(0f, 0.89f))
        assertEquals(2, Piston.facingFromLook(0f, -0.89f))
    }

    @Test
    fun pushChainShiftsWholeLine() {
        val g = Grid()
        // East-facing piston at origin, three blocks ahead.
        g.set(0, 10, 0, Piston.id(false, false, false, 1))
        g.set(1, 10, 0, Blocks.STONE)
        g.set(2, 10, 0, Blocks.PLANKS)
        g.set(3, 10, 0, Blocks.SIGNAL_WIRE_ON)
        val plan = Piston.planPush(g::get, 0, 10, 0)
        assertNotNull(plan)
        assertEquals(3, plan!!.size)
        assertEquals(Blocks.STONE, plan[0].block)
        assertEquals(Blocks.SIGNAL_WIRE_ON, plan[2].block)
        // Empty front: extends into air with an empty chain.
        val g2 = Grid()
        g2.set(0, 10, 0, Piston.id(false, false, false, 0))
        assertEquals(0, Piston.planPush(g2::get, 0, 10, 0)!!.size)
        // Liquid front is displaced by the head.
        val g3 = Grid()
        g3.set(0, 10, 0, Piston.id(false, false, false, 1))
        g3.set(1, 10, 0, Blocks.WATER)
        assertEquals(0, Piston.planPush(g3::get, 0, 10, 0)!!.size)
        // Vertical push up and down.
        val g4 = Grid()
        g4.set(0, 10, 0, Piston.id(false, false, false, 4))
        g4.set(0, 11, 0, Blocks.DIRT)
        assertEquals(1, Piston.planPush(g4::get, 0, 10, 0)!!.size)
        val g5 = Grid()
        g5.set(0, 10, 0, Piston.id(true, false, false, 5))
        g5.set(0, 9, 0, Blocks.DIRT)
        g5.set(0, 8, 0, Blocks.DIRT)
        assertEquals(2, Piston.planPush(g5::get, 0, 10, 0)!!.size)
    }

    @Test
    fun pushLimitEightOkNineBlocked() {
        val g = Grid()
        g.set(0, 10, 0, Piston.id(false, false, false, 1))
        for (x in 1..8) g.set(x, 10, 0, Blocks.STONE)
        assertEquals(
            Piston.MAX_PUSH, Piston.planPush(g::get, 0, 10, 0)!!.size
        )
        g.set(9, 10, 0, Blocks.STONE)
        assertNull(Piston.planPush(g::get, 0, 10, 0))
        // Planning never mutates: the line is untouched.
        for (x in 1..9) assertEquals(Blocks.STONE, g.get(x, 10, 0))
    }

    @Test
    fun unpushableBlocksRefuseWholePush() {
        val blockers = listOf(
            Blocks.BEDROCK,
            Piston.id(false, false, false, 1),
            Piston.id(true, true, false, 2),
            Piston.id(false, false, true, 1),
            Blocks.STAR_GATE,
            Blocks.DOOR_CLOSED,
            Blocks.bedFootId(0)
        )
        for (blocker in blockers) {
            val g = Grid()
            g.set(0, 10, 0, Piston.id(false, false, false, 1))
            g.set(1, 10, 0, Blocks.STONE)
            g.set(2, 10, 0, blocker)
            assertNull("blocker $blocker", Piston.planPush(g::get, 0, 10, 0))
            assertFalse(Piston.isPushable(blocker))
        }
        // Ordinary and signal blocks are pushable, state included.
        for (b in listOf(
            Blocks.STONE, Blocks.LEAVES, Blocks.CHEST,
            Blocks.SIGNAL_WIRE_ON, Blocks.SIGNAL_LEVER_ON,
            Blocks.SIGNAL_PLATE, Blocks.SIGNAL_LAMP_ON, Blocks.TORCH
        )) {
            assertTrue("pushable $b", Piston.isPushable(b))
        }
        // Pushing out of the world height refuses.
        val g = Grid()
        g.set(0, World.HEIGHT - 1, 0, Piston.id(false, false, false, 4))
        assertNull(Piston.planPush(g::get, 0, World.HEIGHT - 1, 0))
        val g2 = Grid()
        g2.set(0, 0, 0, Piston.id(false, false, false, 5))
        assertNull(Piston.planPush(g2::get, 0, 0, 0))
    }

    @Test
    fun stickyPullsOnePlainDoesNot() {
        val g = Grid()
        g.set(0, 10, 0, Piston.id(true, true, false, 1))
        g.set(1, 10, 0, Piston.id(true, false, true, 1))
        g.set(2, 10, 0, Blocks.STONE)
        assertEquals(Blocks.STONE, Piston.planPull(g::get, 0, 10, 0))
        // Air beyond the head: nothing to pull.
        g.set(2, 10, 0, Blocks.AIR)
        assertNull(Piston.planPull(g::get, 0, 10, 0))
        // Unpushable beyond the head: nothing to pull.
        g.set(2, 10, 0, Blocks.BEDROCK)
        assertNull(Piston.planPull(g::get, 0, 10, 0))
        // Plain piston never pulls.
        val g2 = Grid()
        g2.set(0, 10, 0, Piston.id(false, true, false, 1))
        g2.set(1, 10, 0, Piston.id(false, false, true, 1))
        g2.set(2, 10, 0, Blocks.STONE)
        assertNull(Piston.planPull(g2::get, 0, 10, 0))
        // Retracted sticky pulls nothing.
        val g3 = Grid()
        g3.set(0, 10, 0, Piston.id(true, false, false, 1))
        g3.set(2, 10, 0, Blocks.STONE)
        assertNull(Piston.planPull(g3::get, 0, 10, 0))
    }

    @Test
    fun signalPowersPistonAndRetracts() {
        // Lever -> wire -> piston: powered, desired extended.
        val g = Grid()
        g.set(0, 10, 0, Blocks.SIGNAL_LEVER_ON)
        g.set(1, 10, 0, Blocks.SIGNAL_WIRE)
        g.set(2, 10, 0, Piston.id(false, false, false, 1))
        g.recompute(0, 10, 0)
        assertEquals(Blocks.SIGNAL_WIRE_ON, g.get(1, 10, 0))
        assertTrue(Piston.isExtended(g.get(2, 10, 0)))
        // Lever off: wire darkens, piston retracts.
        g.set(0, 10, 0, Blocks.SIGNAL_LEVER)
        g.recompute(0, 10, 0)
        assertEquals(Blocks.SIGNAL_WIRE, g.get(1, 10, 0))
        assertFalse(Piston.isExtended(g.get(2, 10, 0)))
        // Direct lever contact and plate contact both power it.
        val g2 = Grid()
        g2.set(0, 10, 0, Blocks.SIGNAL_PLATE_ON)
        g2.set(0, 11, 0, Piston.id(true, false, false, 4))
        g2.recompute(0, 10, 0)
        assertTrue(Piston.isExtended(g2.get(0, 11, 0)))
        assertTrue(Piston.isSticky(g2.get(0, 11, 0)))
        // Step adjacency: wire one step below still powers it.
        val g3 = Grid()
        g3.set(0, 10, 0, Blocks.SIGNAL_LEVER_ON)
        g3.set(1, 10, 0, Blocks.SIGNAL_WIRE)
        g3.set(2, 11, 0, Piston.id(false, false, false, 1))
        g3.recompute(0, 10, 0)
        assertTrue(Piston.isExtended(g3.get(2, 11, 0)))
    }

    @Test
    fun pistonDoesNotConduct() {
        // Lever, piston, wire, lamp: the wire beyond the piston
        // must stay dark because pistons are signal leaves.
        val g = Grid()
        g.set(0, 10, 0, Blocks.SIGNAL_LEVER_ON)
        g.set(1, 10, 0, Piston.id(false, false, false, 1))
        g.set(2, 10, 0, Blocks.SIGNAL_WIRE)
        g.set(3, 10, 0, Blocks.SIGNAL_LAMP)
        g.recompute(0, 10, 0)
        assertTrue(Piston.isExtended(g.get(1, 10, 0)))
        assertEquals(Blocks.SIGNAL_WIRE, g.get(2, 10, 0))
        assertEquals(Blocks.SIGNAL_LAMP, g.get(3, 10, 0))
    }

    @Test
    fun dropsRecipesBagAndTiles() {
        for (id in Piston.allIds()) {
            assertEquals(Piston.itemOf(id), Drops.yieldFor(id))
            assertEquals(Piston.itemOf(id), Blocks.baseItem(id))
            assertTrue(Blocks.isSolid(id))
            assertFalse(Blocks.isTransparent(id))
            assertEquals(Piston.nameOf(id), Blocks.NAMES[id])
            // Variants are not separate bag rows.
            assertFalse(id.toInt() in Blocks.PLACEABLE)
        }
        assertEquals("活塞", Items.name(Items.PISTON))
        assertEquals("黏性活塞", Items.name(Items.STICKY_PISTON))
        assertTrue(Items.PISTON in Items.ALL)
        assertTrue(Items.STICKY_PISTON in Items.ALL)
        assertEquals(
            Items.CAT_BLOCKS, Items.categoryOf(Items.PISTON)
        )
        assertEquals(
            Items.CAT_BLOCKS, Items.categoryOf(Items.STICKY_PISTON)
        )
        val results = Crafting.RECIPES.map { it.result }.toSet()
        assertTrue(Items.PISTON in results)
        assertTrue(Items.STICKY_PISTON in results)
        // Tiles 80..85 in the 8x11 atlas; push face follows facing.
        assertEquals(18, Textures.ROWS)
        val east = Piston.id(false, false, false, 1)
        assertEquals(81, Textures.tileFor(east, 0)) // +x face
        assertEquals(83, Textures.tileFor(east, 1)) // back
        assertEquals(80, Textures.tileFor(east, 2)) // side
        val up = Piston.id(true, false, false, 4)
        assertEquals(82, Textures.tileFor(up, 2)) // sticky top
        val head = Piston.id(false, false, true, 0)
        assertEquals(81, Textures.tileFor(head, 4)) // +z face
        assertEquals(85, Textures.tileFor(head, 0)) // head side
        val extended = Piston.id(false, true, false, 2)
        assertEquals(84, Textures.tileFor(extended, 5)) // rod socket
        // Labels appended for the native panels.
        assertEquals(203, NativeUi.LABELS.size) // v1.53.0 // v1.51.0 // v1.49.0 // v1.42.0
        assertEquals("活塞", NativeUi.LABELS[152])
        assertEquals("黏性活塞", NativeUi.LABELS[153])
    }

    @Test
    fun pistonStateSurvivesSaveEncoding() {
        val world = World(4242L)
        val base = Piston.id(true, true, false, 1)
        val head = Piston.id(true, false, true, 1)
        world.set(2, 40, 2, base)
        world.set(3, 40, 2, head)
        world.set(4, 40, 2, Blocks.STONE)
        val bytes = world.encodeEdits()
        val fresh = World(4242L)
        assertTrue(fresh.applyEncoded(bytes))
        val chunk = fresh.generateChunkData(0, 0)
        fresh.installChunk(0, 0, chunk)
        assertEquals(base, fresh.get(2, 40, 2))
        assertEquals(head, fresh.get(3, 40, 2))
        assertEquals(Blocks.STONE, fresh.get(4, 40, 2))
    }

    @Test
    fun lanEditCarriesNegativePistonIds() {
        val base = Piston.id(false, true, false, 4)
        val msg = LanProtocol.Msg.Edit(0, 5, 40, -7, base.toByte().toInt())
        val decoded = LanProtocol.decode(LanProtocol.encode(msg))
        assertEquals(msg, decoded)
        // Out-of-byte-range values are still refused.
        assertNull(LanProtocol.decode("TW1 EDIT 0 1 2 3 128"))
        assertNull(LanProtocol.decode("TW1 EDIT 0 1 2 3 -129"))
        assertNotNull(LanProtocol.decode("TW1 EDIT 0 1 2 3 -128"))
        assertNotNull(LanProtocol.decode("TW1 EDIT 0 1 2 3 127"))
    }

    @Test
    fun nativeTablesCoverPistonIds() {
        // The 256-entry rule tables index piston ids by their
        // unsigned value, matching the native mesher's uint8_t.
        val tables = ChunkMesher.buildNativeTables()
        val east = Piston.id(false, false, false, 1)
        val unsigned = east.toInt() and 0xFF
        assertEquals(
            Textures.tileFor(east, 0), tables.tiles[unsigned * 6]
        )
        assertEquals(0, tables.flags[unsigned].toInt())
    }

    // ---- altitude performance hotfix (v1.26.0) ----

    @Test
    fun detailRadiusShrinksWithAltitude() {
        // Ground and low flight keep the classic radius.
        assertEquals(4, DetailScale.targetRadius(4, 0f, 80f, true))
        assertEquals(4, DetailScale.targetRadius(4, 24f, 80f, true))
        assertEquals(3, DetailScale.targetRadius(4, 40f, 80f, true))
        assertEquals(2, DetailScale.targetRadius(4, 80f, 80f, true))
        assertEquals(1, DetailScale.targetRadius(4, 200f, 80f, true))
        // Bigger view distances cap the same way.
        assertEquals(8, DetailScale.targetRadius(32, 0f, 80f, true))
        assertEquals(1, DetailScale.targetRadius(32, 300f, 80f, true))
        // Small view distances never grow past the setting.
        assertEquals(3, DetailScale.targetRadius(3, 0f, 80f, true))
        assertEquals(1, DetailScale.targetRadius(3, 300f, 80f, true))
    }

    @Test
    fun detailRadiusSettingOffAndLowFps() {
        // Setting off: classic radius at any altitude.
        assertEquals(4, DetailScale.targetRadius(4, 300f, 3f, false))
        // Sustained low fps airborne squeezes one more ring.
        assertEquals(2, DetailScale.targetRadius(4, 40f, 15f, true))
        assertEquals(1, DetailScale.targetRadius(4, 80f, 15f, true))
        // On the ground low fps never loses close-up detail.
        assertEquals(4, DetailScale.targetRadius(4, 4f, 15f, true))
        // No fps sample yet (0) does not squeeze.
        assertEquals(3, DetailScale.targetRadius(4, 40f, 0f, true))
    }

    @Test
    fun detailRadiusGrowHysteresis() {
        val c = DetailRadiusController()
        assertEquals(4, c.update(4, 0f, 80f, true, 0L))
        // Shrink steps one ring per 200ms (v1.74.0).
        assertEquals(3, c.update(4, 200f, 80f, true, 100L))
        assertEquals(2, c.update(4, 200f, 80f, true, 300L))
        assertEquals(1, c.update(4, 200f, 80f, true, 500L))
        // Descent: radius waits out the hysteresis delay.
        assertEquals(1, c.update(4, 0f, 80f, true, 1000L))
        assertEquals(1, c.update(4, 0f, 80f, true, 3999L))
        assertEquals(4, c.update(4, 0f, 80f, true, 4000L))
        // Bouncing at a threshold restarts the wait.
        assertEquals(3, c.update(4, 200f, 80f, true, 5000L))
        assertEquals(2, c.update(4, 200f, 80f, true, 5200L))
        assertEquals(1, c.update(4, 200f, 80f, true, 5400L))
        assertEquals(1, c.update(4, 0f, 80f, true, 6000L))
        assertEquals(1, c.update(4, 200f, 80f, true, 7000L))
        assertEquals(1, c.update(4, 0f, 80f, true, 8000L))
        assertEquals(1, c.update(4, 0f, 80f, true, 10999L))
        assertEquals(4, c.update(4, 0f, 80f, true, 11000L))
    }

    @Test
    fun bandPartitionConservesFaces() {
        // Two opaque faces (y 5 and y 100) + one trans face (y 40).
        fun face(y: Float): FloatArray {
            val out = FloatArray(ChunkMesher.FACE_FLOATS)
            for (v in 0 until 6) {
                out[v * ChunkMesher.VERTEX_FLOATS + 1] = y
            }
            return out
        }
        val mesh = ChunkMesher.MeshData(
            face(5f) + face(100f), face(40f)
        )
        val bands = ChunkMesher.partitionBands(mesh)
        assertEquals(3, bands.size)
        // Indexed bands: 28 floats/face (v1.29.0), faces kept.
        assertEquals(
            mesh.totalFloats / ChunkMesher.FACE_FLOATS *
                ChunkMesher.INDEXED_FACE_FLOATS,
            bands.sumOf { it.totalFloats }
        )
        assertEquals(0f, bands[0].minY, 0.001f)
        assertEquals(32f, bands[0].maxY, 0.001f)
        assertEquals(28, bands[0].opaque.size)
        assertEquals(32f, bands[1].minY, 0.001f)
        assertEquals(28, bands[1].trans.size)
        assertEquals(96f, bands[2].minY, 0.001f)
        assertEquals(128f, bands[2].maxY, 0.001f)
        assertTrue(
            ChunkMesher.partitionBands(
                ChunkMesher.MeshData(FloatArray(0), FloatArray(0))
            ).isEmpty()
        )
    }

    @Test
    fun farTerrainStepMergesQuads() {
        val world = World(
            7L, generatorVersion = 9, exaggerated = true,
            exaggeratedLevel = 0.3f
        )
        val fine = FarTerrain.build(world, 3, -2, 2)
        val coarse = FarTerrain.build(world, 3, -2, 4)
        // 8x8 quads vs 4x4: quarter the vertices.
        assertEquals(fine.vertices.size, coarse.vertices.size * 4)
        assertEquals(2, DetailScale.farStep(false))
        assertEquals(4, DetailScale.farStep(true))
    }
}
