package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * v2.6.0 performance round: building kind
 * single-read plus hot small functions
 * inlined, fourth batch (water, block
 * predicates, chunk coordinates, face
 * visibility). Same decisions, one kind
 * table read instead of up to twelve;
 * terrain, ecosystem, mesh faces, far
 * vertices and render-distance semantics
 * are untouched; chunk hashes are the
 * exact pre-change values carried from
 * v1.97.0's goldens.
 */
class V260Test {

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
    fun buildingSingleReadMatchesOldDecisions() {
        var checked = 0
        var stairs = 0
        var support = 0
        var full = 0
        var glass = 0
        for (b in 0..Blocks.MAX_ID) {
            val k = Building.kindOf(b)
            // Old multi-read decisions, recomputed.
            val oldGlass = k == Building.GLASS_CYAN ||
                k == Building.GLASS_PINK
            val oldCarpet = k == Building.CARPET_RED ||
                k == Building.CARPET_BLUE ||
                k in Building.CARPET_YELLOW..
                    Building.CARPET_WHITE
            val oldWall = k == Building.MOSSY_WALL ||
                k == Building.BRICK_WALL
            val oldStairs = k == Building.ROOF_STAIRS ||
                k == Building.BRICK_STAIRS ||
                k == Building.LOG_STAIRS ||
                k == Building.MAPLE_STAIRS ||
                k == Building.BLUESTONE_STAIRS ||
                k == Building.CHERRY_STAIRS ||
                k == Building.STONE_BRICK_STAIRS ||
                k == Building.BAMBOO_STAIRS ||
                k == Building.MOSSY_STAIRS ||
                k == Building.BLUE_PATTERN_STAIRS ||
                k == Building.SANDSTONE_STAIRS ||
                k == Building.BASALT_STAIRS
            val oldSupport = oldCarpet ||
                k == Building.FENCE_GATE ||
                k == Building.FRAME ||
                k == Building.FLOWER_POT ||
                k == Building.TABLE ||
                k == Building.CHAIR ||
                k == Building.BENCH
            val oldFull = k in Building.WOOL_RED..
                    Building.WOOL_GREEN ||
                k == Building.ROOF_TILE ||
                k == Building.CHIMNEY_BRICK ||
                k == Building.BOOKSHELF ||
                k == Building.CABINET ||
                k == Building.MOSSY_STONE_BRICK ||
                k == Building.BLUE_PATTERN_BRICK ||
                k == Building.DISPLAY_CABINET
            assertEquals(oldGlass, Building.isColoredGlass(b))
            assertEquals(oldCarpet, Building.isCarpet(b))
            assertEquals(oldWall, Building.isWall(b))
            assertEquals(oldStairs, Building.isBuildingStairs(b))
            assertEquals(oldSupport, Building.needsSupport(b))
            assertEquals(oldFull, Building.isFullCube(b))
            val oldFacing = when {
                k == Building.ROOF_STAIRS -> b - 199
                k == Building.BRICK_STAIRS -> b - 225
                k == Building.LOG_STAIRS -> b - 242
                k == Building.MAPLE_STAIRS -> b - 257
                k == Building.BLUESTONE_STAIRS -> b - 265
                k == Building.CHERRY_STAIRS -> b - 269
                k == Building.STONE_BRICK_STAIRS -> b - 273
                k == Building.BAMBOO_STAIRS -> b - 277
                k == Building.MOSSY_STAIRS -> b - 281
                k == Building.BLUE_PATTERN_STAIRS -> b - 285
                k == Building.SANDSTONE_STAIRS -> b - 289
                k == Building.BASALT_STAIRS -> b - 293
                else -> 0
            }
            assertEquals(oldFacing, Building.stairsFacing(b))
            if (oldStairs) stairs++
            if (oldSupport) support++
            if (oldFull) full++
            if (oldGlass) glass++
            checked++
        }
        println(
            "v260 building checked=$checked stairs=$stairs " +
                "support=$support full=$full glass=$glass"
        )
        assertEquals(Blocks.MAX_ID + 1, checked)
        assertTrue(stairs > 0 && support > 0 && full > 0)
        assertEquals(2, glass)
    }

    @Test
    fun waterMatchesOldFormulas() {
        var checked = 0
        var water = 0
        for (b in 0..Blocks.MAX_ID) {
            val flowing = b in Blocks.FLOW_WATER_1..
                Blocks.FLOW_WATER_7
            assertEquals(flowing, WaterFlow.isFlowing(b))
            assertEquals(
                b == Blocks.WATER ||
                    b == Blocks.WATERFALL || flowing,
                WaterFlow.isWater(b)
            )
            val level = when {
                b == Blocks.WATER ||
                    b == Blocks.WATERFALL -> 8
                flowing -> b - Blocks.FLOW_WATER_1 + 1
                else -> 0
            }
            assertEquals(level, WaterFlow.level(b))
            // v3.7.0: lava ids report lava surface
            // heights through the unified engine.
            val wantHeight = if (Fluid.isLava(b)) {
                Fluid.level(b).coerceAtLeast(1) / 4f * 0.92f
            } else {
                level.coerceAtLeast(1) / 8f * 0.88f
            }
            assertEquals(
                wantHeight.toRawBits(),
                WaterFlow.surfaceHeight(b).toRawBits()
            )
            if (WaterFlow.isWater(b)) water++
            checked++
        }
        for (level in -3..12) {
            val want = when {
                level >= 8 -> Blocks.WATER
                level <= 0 -> Blocks.AIR
                else -> Blocks.FLOW_WATER_1 + level - 1
            }
            assertEquals(want, WaterFlow.blockForLevel(level))
        }
        println("v260 water checked=$checked water=$water")
        assertEquals(9, water)
    }

    @Test
    fun blockPredicatesMatchOldDecisions() {
        var checked = 0
        var doors = 0
        var crops = 0
        for (b in 0..Blocks.MAX_ID) {
            assertEquals(
                b == Blocks.STAR_GATE ||
                    b == Blocks.STAR_GATE_TOP,
                Blocks.isStarGate(b)
            )
            assertEquals(
                b in Blocks.DOOR_CLOSED..Blocks.DOOR_OPEN ||
                    b in Blocks.DOOR_CLOSED_E..
                        Blocks.DOOR_TOP_OPEN_W,
                Blocks.isDoor(b)
            )
            assertEquals(
                b in Blocks.DOOR_TOP_CLOSED..
                    Blocks.DOOR_TOP_OPEN_W,
                Blocks.isDoorTop(b)
            )
            assertEquals(
                b == Blocks.BED ||
                    b in Blocks.BED_FOOT..(Blocks.BED_HEAD + 3),
                Blocks.isBed(b)
            )
            assertEquals(
                b == Blocks.FARMLAND_DRY ||
                    b == Blocks.FARMLAND_WET,
                Blocks.isFarmland(b)
            )
            assertEquals(
                b in Blocks.BERRY_CROP_1..
                        Blocks.BERRY_CROP_3 ||
                    b in Blocks.WHEAT_CROP_1..
                        Blocks.WHEAT_CROP_3,
                Blocks.isCrop(b)
            )
            assertEquals(
                b == Blocks.STAIRS ||
                    b in Blocks.STAIRS_E..Blocks.STAIRS_W ||
                    b in Blocks.STONE_STAIRS..
                        Blocks.STONE_STAIRS_W ||
                    Building.isBuildingStairs(b),
                Blocks.isStairs(b)
            )
            assertTrue(Blocks.facingOf(b) in 0..3)
            assertTrue(Blocks.bedFacing(b) in 0..3)
            if (Blocks.isDoor(b)) doors++
            if (Blocks.isCrop(b)) crops++
            checked++
        }
        for (f in -2..6) {
            assertEquals(
                Blocks.BED_FOOT + f.coerceIn(0, 3),
                Blocks.bedFootId(f)
            )
            assertEquals(
                Blocks.BED_HEAD + f.coerceIn(0, 3),
                Blocks.bedHeadId(f)
            )
        }
        var d = -1f
        while (d < 9f) {
            val want = if (d >= 7f) 0f
                else (1f - d / 7f) * 1.05f
            assertEquals(
                want.toRawBits(),
                Blocks.torchBoost(d).toRawBits()
            )
            d += 0.25f
        }
        println(
            "v260 blocks checked=$checked doors=$doors " +
                "crops=$crops"
        )
        assertTrue(doors > 0 && crops == 6)
    }

    @Test
    fun chunkCoordinatesMatchOldFormulas() {
        val w = World(424242L, 14, true, 0.3f)
        val rnd = Random(260)
        var checked = 0
        val fixed = listOf(
            0, 1, 15, 16, -1, -15, -16, -17,
            9999984, -9999984, Int.MAX_VALUE,
            Int.MIN_VALUE
        )
        for (x in fixed) {
            assertEquals(x shr 4, w.chunkXOf(x))
            assertEquals(x shr 4, w.chunkZOf(x))
            checked++
        }
        for (i in 0 until 50000) {
            val cx = rnd.nextInt(-1000000, 1000000)
            val cz = rnd.nextInt(-1000000, 1000000)
            assertEquals(
                (cx.toLong() shl 32) or
                    (cz.toLong() and 0xFFFFFFFFL),
                w.chunkKey(cx, cz)
            )
            val x = rnd.nextInt()
            assertEquals(
                Math.floorDiv(x, 16), w.chunkXOf(x)
            )
            checked++
        }
        println("v260 coords checked=$checked")
        assertTrue(checked > 50000)
    }

    @Test
    fun faceVisibleMatchesOldDecision() {
        var checked = 0
        var visible = 0
        for (block in 0..Blocks.MAX_ID) {
            for (neighbor in 0..Blocks.MAX_ID) {
                val blockWater = WaterFlow.isWater(block)
                val blockLava = Fluid.isLava(block)
                val blockGlass = block == Blocks.GLASS ||
                    Building.isColoredGlass(block)
                val want = when {
                    neighbor == Blocks.AIR -> true
                    blockWater ->
                        !WaterFlow.isWater(neighbor) &&
                            Blocks.isTransparent(neighbor)
                    blockLava ->
                        !Fluid.isLava(neighbor) &&
                            Blocks.isTransparent(neighbor)
                    blockGlass ->
                        neighbor != Blocks.GLASS &&
                            !Building.isColoredGlass(
                                neighbor
                            ) &&
                            Blocks.isTransparent(neighbor)
                    else -> Blocks.isTransparent(neighbor)
                }
                assertEquals(
                    want,
                    ChunkMesher.faceVisible(block, neighbor)
                )
                if (want) visible++
                checked++
            }
        }
        println(
            "v260 faceVisible checked=$checked " +
                "visible=$visible"
        )
        // v5.6.0: four new plant blocks join the
        // exhaustive pair table.
        assertEquals(215958 + 2 * (Blocks.MAX_ID + 1), visible) // v6.86.0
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
        val building = source("Building.kt")
        for (needle in listOf(
            "inline fun kindOf(",
            "inline fun isCarpet(",
            "inline fun isColoredGlass(",
            "inline fun isWall(",
            "inline fun isBuildingStairs(",
            "inline fun needsSupport(",
            "inline fun isFullCube(",
            "inline fun stairsFacing(",
            "@PublishedApi internal val KIND_TABLE"
        )) {
            assertTrue(needle, building.contains(needle))
        }
        val water = source("Water.kt")
        for (needle in listOf(
            "inline fun isWater(",
            "inline fun isFlowing(",
            "inline fun level(",
            "inline fun blockForLevel(",
            "inline fun surfaceHeight("
        )) {
            assertTrue(needle, water.contains(needle))
        }
        val world = source("World.kt")
        for (needle in listOf(
            "inline fun isStairs(",
            "inline fun isDoor(",
            "inline fun isCrop(",
            "inline fun facingOf(",
            "inline fun isTallBarrier(",
            "inline fun torchBoost(",
            "inline fun columnTopY(",
            "inline fun getLocal(",
            "inline fun chunkKey(",
            "inline fun chunkXOf(",
            "private inline fun localIndex("
        )) {
            assertTrue(needle, world.contains(needle))
        }
        val mesher = source("ChunkMesher.kt")
        assertTrue(
            mesher.contains("inline fun faceVisible(")
        )
        assertTrue(
            mesher.contains(
                "@PublishedApi internal inline fun faceVisibleClass("
            )
        )
    }
}
