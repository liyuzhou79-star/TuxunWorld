package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * v2.7.0 performance round: world cell reads,
 * climate constants, building/signal/rail/
 * piston predicates and mesh banding inlined,
 * fifth batch. Same decisions and values,
 * expanded at the call site instead of one
 * more small call; terrain, ecosystem, mesh
 * faces, far vertices and render-distance
 * semantics are untouched; chunk hashes are
 * the exact pre-change values carried from
 * v1.97.0's goldens.
 */
class V270Test {

    private fun source(name: String): String {
        val candidates = listOf(
            File("src/main/java/com/tuxunworld/android/$name"),
            File("app/src/main/java/com/tuxunworld/android/$name"),
            File(
                "repo/app/src/main/java/com/tuxunworld/" +
                    "android/$name"
            )
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun worldReadsMatchOldFormulas() {
        val w = World(424242L, 14, true, 0.3f, 0, 128)
        // Unloaded reads are air / -1 / not loaded.
        assertEquals(Blocks.AIR, w.get(0, 64, 0))
        assertEquals(-1, w.loadedTopBlock(0, 0))
        assertEquals(-1, w.topYAt(0, 0))
        assertEquals(Blocks.AIR, w.topBlockAt(0, 0))
        assertEquals(-1, w.chunkTopY(0, 0))
        assertEquals(0, w.chunkSectionCount(0, 0))
        assertTrue(!w.isChunkLoaded(0, 0))
        // Out-of-range y: air above, solid below.
        assertEquals(Blocks.AIR, w.get(0, -1, 0))
        assertEquals(
            Blocks.AIR, w.get(0, World.HEIGHT, 0)
        )
        assertTrue(w.solidAt(0, -1, 0))
        assertTrue(!w.solidAt(0, World.HEIGHT, 0))
        val data = w.generateChunkData(0, 0)
        w.installChunk(0, 0, data)
        val data2 = w.generateChunkData(-3, 2)
        w.installChunk(-3, 2, data2)
        assertTrue(w.isChunkLoaded(0, 0))
        assertTrue(w.isChunkLoaded(-3, 2))
        assertTrue(!w.isChunkLoaded(1, 0))
        assertEquals(data.topY(), w.chunkTopY(0, 0))
        assertEquals(
            data.sectionCount(), w.chunkSectionCount(0, 0)
        )
        var checked = 0
        var solid = 0
        val rnd = Random(270)
        for (i in 0 until 20000) {
            val inFirst = i % 2 == 0
            val x = if (inFirst) rnd.nextInt(0, 16)
                else rnd.nextInt(-48, -32)
            val z = if (inFirst) rnd.nextInt(0, 16)
                else rnd.nextInt(32, 48)
            val y = rnd.nextInt(0, World.HEIGHT)
            val col = if (inFirst) data else data2
            val want = col.getLocal(x and 15, y, z and 15)
            assertEquals(want, w.get(x, y, z))
            assertEquals(
                Blocks.isSolid(want), w.solidAt(x, y, z)
            )
            if (Blocks.isSolid(want)) solid++
            checked++
        }
        for (x in 0 until 16) {
            for (z in 0 until 16) {
                val topY = data.columnTopY(x, z)
                assertEquals(topY, w.topYAt(x, z))
                val wantTop = if (topY < 0) Blocks.AIR
                    else data.getLocal(x, topY, z)
                assertEquals(wantTop, w.topBlockAt(x, z))
                assertEquals(wantTop, w.loadedTopBlock(x, z))
                checked++
            }
        }
        println(
            "v270 reads checked=$checked solid=$solid"
        )
        assertTrue(checked > 20000 && solid > 0)
    }

    @Test
    fun climateMatchesOldFormulas() {
        var checked = 0
        for (version in listOf(1, 5, 8, 9, 11, 14)) {
            for (level in listOf(0.1f, 0.3f, 1f, 3f, 10f)) {
                val w = World(
                    777L, version, true, level, 0, 128
                )
                val wantK = when {
                    version >= 9 ->
                        TerrainScale.factorV9(level)
                    version >= 8 ->
                        TerrainScale.factor(level)
                    else -> 1f
                }
                assertEquals(
                    wantK.toRawBits(), w.exK().toRawBits()
                )
                val wantSnow = if (version < 2) 30 else
                    (42f + 46f * wantK).toInt()
                        .coerceAtMost(190)
                assertEquals(wantSnow, w.snowLine())
                val tempStretch = 1f + 0.55f * wantK
                val humStretch = 1f + 0.45f * wantK
                val rnd = Random(version * 100 + 7)
                for (i in 0 until 2000) {
                    val x = rnd.nextInt(-100000, 100000)
                    val z = rnd.nextInt(-100000, 100000)
                    val t = w.fbm(
                        x * 0.0028f + 700f,
                        z * 0.0028f + 700f
                    )
                    val wantT = (0.5f + (t - 0.5f) *
                        tempStretch).coerceIn(0f, 1f)
                    assertEquals(
                        wantT.toRawBits(),
                        w.temperatureAt(x, z).toRawBits()
                    )
                    val h = w.fbm(
                        x * 0.0031f + 1400f,
                        z * 0.0031f + 1400f
                    )
                    val wantH = (0.5f + (h - 0.5f) *
                        humStretch).coerceIn(0f, 1f)
                    assertEquals(
                        wantH.toRawBits(),
                        w.humidityAt(x, z).toRawBits()
                    )
                    checked++
                }
            }
        }
        val plain = World(777L, 14, false, 0.3f)
        assertEquals(0f.toRawBits(), plain.exK().toRawBits())
        println("v270 climate checked=$checked")
        assertEquals(60000, checked)
    }

    @Test
    fun buildingPredicatesMatchOldDecisions() {
        var checked = 0
        var any = 0
        var shape = 0
        for (b in 0..Blocks.MAX_ID) {
            val k = Building.kindOf(b)
            assertEquals(
                b in 194..250 || b in 256..308,
                Building.isAny(b)
            )
            assertEquals(
                k in Building.WOOL_RED..Building.WOOL_GREEN,
                Building.isWool(b)
            )
            assertEquals(
                k == Building.ROOF_STAIRS,
                Building.isRoofStairs(b)
            )
            assertEquals(
                k == Building.WINDOW, Building.isWindow(b)
            )
            assertEquals(
                k == Building.TABLE, Building.isTable(b)
            )
            assertEquals(
                k == Building.CHAIR, Building.isChair(b)
            )
            assertEquals(
                k == Building.AWNING, Building.isAwning(b)
            )
            assertEquals(
                k == Building.ARCH_DECK,
                Building.isArchDeck(b)
            )
            assertEquals(b in 213..214, Building.isGateOpen(b))
            val wantGate = if (b in 211..214) {
                if (b < 213) b + 2 else b - 2
            } else b
            assertEquals(wantGate, Building.toggledGate(b))
            assertEquals(
                if (k == Building.AWNING) b - 297 else 0,
                Building.awningFacing(b)
            )
            assertEquals(
                if (k == Building.CHAIR) b - 230 else 0,
                Building.chairFacing(b)
            )
            assertEquals(
                if (b in listOf(204, 206, 212, 214, 223, 235))
                    1 else 0,
                Building.axisOf(b)
            )
            if (Building.isAny(b)) any++
            if (Building.isShape(b)) shape++
            checked++
        }
        println(
            "v270 building checked=$checked any=$any " +
                "shape=$shape"
        )
        assertEquals(110, any)
        assertTrue(shape > 0)
    }

    @Test
    fun signalRailPistonMatchOldDecisions() {
        var checked = 0
        var rails = 0
        var pistons = 0
        var signals = 0
        for (b in 0..Blocks.MAX_ID) {
            assertEquals(
                b == Blocks.SIGNAL_WIRE ||
                    b == Blocks.SIGNAL_WIRE_ON,
                Signal.isWire(b)
            )
            assertEquals(
                b == Blocks.SIGNAL_LEVER ||
                    b == Blocks.SIGNAL_LEVER_ON,
                Signal.isLever(b)
            )
            assertEquals(
                b == Blocks.SIGNAL_PLATE ||
                    b == Blocks.SIGNAL_PLATE_ON,
                Signal.isPlate(b)
            )
            assertEquals(
                b == Blocks.SIGNAL_LAMP ||
                    b == Blocks.SIGNAL_LAMP_ON,
                Signal.isLamp(b)
            )
            assertEquals(
                b == Blocks.SIGNAL_LEVER_ON ||
                    b == Blocks.SIGNAL_PLATE_ON,
                Signal.isSourceOn(b)
            )
            val rail = b in 164 until 194
            assertEquals(rail, Rail.isRail(b))
            assertEquals(b in 174 until 194, Rail.isPoweredRail(b))
            assertEquals(b in 184 until 194, Rail.isPoweredOn(b))
            assertEquals(
                if (rail) (b - 164) % 10 else 0,
                Rail.shapeOf(b)
            )
            assertEquals(
                if (b in 174 until 194) Items.POWERED_RAIL
                    else Items.RAIL,
                Rail.itemOf(b)
            )
            assertEquals(
                Blocks.isSolid(b) && !rail, Rail.canSupport(b)
            )
            val group = if (b in 128 until 164) (b - 128) / 6
                else -1
            assertEquals(group >= 0, Piston.isAny(b))
            assertEquals(
                group == 0 || group == 1 ||
                    group == 3 || group == 4,
                Piston.isPiston(b)
            )
            assertEquals(
                group == 2 || group == 5, Piston.isHead(b)
            )
            assertEquals(group >= 3, Piston.isSticky(b))
            assertEquals(
                group == 1 || group == 4,
                Piston.isExtended(b)
            )
            assertEquals(
                if (group < 0) 0 else (b - 128) % 6,
                Piston.facingOf(b)
            )
            assertEquals(
                if (group >= 3) Items.STICKY_PISTON
                    else Items.PISTON,
                Piston.itemOf(b)
            )
            if (rail) rails++
            if (group >= 0) pistons++
            if (Signal.isSignalBlock(b)) signals++
            checked++
        }
        for (shape in -2..12) {
            assertEquals(shape in 2..5, Rail.isCurve(shape))
            assertEquals(shape in 6..9, Rail.isSlope(shape))
        }
        for (dir in -4..8) {
            assertEquals((dir + 2) % 4, Rail.opposite(dir))
        }
        println(
            "v270 srp checked=$checked rails=$rails " +
                "pistons=$pistons signals=$signals"
        )
        assertEquals(30, rails)
        assertEquals(36, pistons)
        assertTrue(signals > 0)
    }

    @Test
    fun bandingMatchesOldFormulas() {
        val rnd = Random(271)
        var checked = 0
        var deep = 0
        for (i in 0 until 20000) {
            val data = FloatArray(ChunkMesher.FACE_FLOATS)
            val baseY = rnd.nextInt(-20, 700).toFloat()
            for (v in 0..5) {
                data[v * ChunkMesher.VERTEX_FLOATS + 1] =
                    baseY + rnd.nextInt(0, 3)
            }
            val y0 = data[1]
            val y1 = data[ChunkMesher.VERTEX_FLOATS + 1]
            val minY = if (y0 < y1) y0 else y1
            val wantBand = (minY * (1f / 128)).toInt()
                .coerceAtLeast(0)
            assertEquals(
                wantBand, ChunkMesher.bandIndex(data, 0)
            )
            var mx = y0
            for (v in 1..5) {
                val y = data[v * ChunkMesher.VERTEX_FLOATS + 1]
                if (y > mx) mx = y
            }
            assertEquals(
                mx.toRawBits(),
                ChunkMesher.faceTopY(data, 0).toRawBits()
            )
            val limit = baseY + 1f
            assertEquals(
                mx > limit,
                ChunkMesher.faceTopAboveLimit(data, 0, limit)
            )
            val maxBands = 8
            val surfaceMinY = baseY.toInt() + 2
            val band = wantBand.coerceAtMost(maxBands - 1)
            val wantSlot = band * 2 +
                if (mx <= surfaceMinY - 2f) 0 else 1
            assertEquals(
                wantSlot,
                ChunkMesher.slotIndex(
                    data, 0, maxBands, surfaceMinY
                )
            )
            assertEquals(
                band * 2 + 1,
                ChunkMesher.slotIndex(
                    data, 0, maxBands, Int.MIN_VALUE
                )
            )
            if (wantSlot % 2 == 0) deep++
            checked++
        }
        println(
            "v270 banding checked=$checked deep=$deep"
        )
        assertTrue(checked == 20000 && deep > 0)
    }

    @Test
    fun chunksMatchPreChangeGoldens() {
        val cases = listOf(
            ChunkCase(20261215L, 14, true, 128, 0, 0,
                -6084632194954749973L),
            ChunkCase(20261215L, 14, true, 128, 3, -2,
                -2212445433273919057L),
            ChunkCase(20261215L, 14, true, 128, -40, 25,
                -1636343793088492697L),
            ChunkCase(20261215L, 14, true, 312, 0, 0,
                -4675578313714568790L),
            ChunkCase(20261215L, 14, true, 312, 3, -2,
                6337891285908866739L),
            ChunkCase(424242L, 11, true, 0, 0, 0,
                -4966355258677971032L),
            ChunkCase(424242L, 5, false, 0, -40, 25,
                -3189626112210016168L),
            ChunkCase(-98765L, 14, false, 208, 500, -500,
                120740072740047987L)
        )
        for (c in cases) {
            val w = World(
                c.seed, c.version, c.exaggerated, 0.3f,
                0, c.depth
            )
            val snap = w.generateChunkData(c.cx, c.cz)
                .snapshot()
            var h = 0L
            for (v in snap) h = h * 31 + v
            assertEquals(
                "chunk v${c.version} depth${c.depth} " +
                    "${c.cx},${c.cz}",
                c.hash, h
            )
        }
    }

    private class ChunkCase(
        val seed: Long,
        val version: Int,
        val exaggerated: Boolean,
        val depth: Int,
        val cx: Int,
        val cz: Int,
        val hash: Long
    )

    @Test
    fun wiringGuards() {
        val world = source("World.kt")
        for (needle in listOf(
            "inline fun get(",
            "inline fun solidAt(",
            "inline fun isChunkLoaded(",
            "inline fun chunkTopY(",
            "inline fun topBlockAt(",
            "inline fun topYAt(",
            "inline fun loadedTopBlock(",
            "inline fun exK()",
            "inline fun snowLine()",
            "inline fun temperatureAt(",
            "inline fun humidityAt(",
            "@PublishedApi internal inline fun columnAt(",
            "@PublishedApi internal inline fun fbm(",
            "@PublishedApi internal val exKCached",
            "@PublishedApi internal val snowLineCached",
            "@PublishedApi internal class CachedColumn("
        )) {
            assertTrue(needle, world.contains(needle))
        }
        val building = source("Building.kt")
        for (needle in listOf(
            "inline fun isAny(",
            "inline fun isShape(",
            "inline fun isTable(",
            "inline fun toggledGate(",
            "inline fun axisOf("
        )) {
            assertTrue(needle, building.contains(needle))
        }
        val signal = source("Signal.kt")
        for (needle in listOf(
            "inline fun isWire(",
            "inline fun isSignalBlock(",
            "inline fun baseItem("
        )) {
            assertTrue(needle, signal.contains(needle))
        }
        val rail = source("Rail.kt")
        for (needle in listOf(
            "inline fun isRail(",
            "inline fun shapeOf(",
            "inline fun canSupport("
        )) {
            assertTrue(needle, rail.contains(needle))
        }
        val piston = source("Piston.kt")
        for (needle in listOf(
            "inline fun isAny(",
            "inline fun facingOf(",
            "@PublishedApi internal inline fun groupOf("
        )) {
            assertTrue(needle, piston.contains(needle))
        }
        val mesher = source("ChunkMesher.kt")
        for (needle in listOf(
            "internal inline fun bandIndex(",
            "internal inline fun faceTopY(",
            "internal inline fun faceTopAboveLimit(",
            "internal inline fun slotIndex("
        )) {
            assertTrue(needle, mesher.contains(needle))
        }
    }
}
