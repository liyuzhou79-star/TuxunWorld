package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * v2.5.0 performance round: hot small
 * functions inlined, third batch (fbm,
 * ecosystem noises, hash wrappers, block
 * table lookups, face visibility, spawn
 * fade). Same expressions expanded at the
 * call site; terrain, ecosystem, mesh
 * faces, far vertices and render-distance
 * semantics are untouched; chunk hashes are
 * the exact pre-change values carried from
 * v1.97.0's goldens.
 */
class V250Test {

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
    fun fbmMatchesOldFormula() {
        val rnd = Random(250)
        var checked = 0
        for (version in listOf(5, 10, 14)) {
            val w = World(424242L, version, true, 0.3f)
            for (i in 0 until 20000) {
                val x = (rnd.nextFloat() - 0.5f) * 4000f
                val z = (rnd.nextFloat() - 0.5f) * 4000f
                var want = 0f
                want += 0.55f * w.valueNoise(x, z)
                want += 0.275f *
                    w.valueNoise(x * 2.1f, z * 2.1f)
                want += 0.1375f * w.valueNoise(
                    x * (2.1f * 2.1f), z * (2.1f * 2.1f)
                )
                want += 0.06875f * w.valueNoise(
                    x * (2.1f * 2.1f * 2.1f),
                    z * (2.1f * 2.1f * 2.1f)
                )
                assertEquals(
                    want.toRawBits(),
                    w.fbm(x, z).toRawBits()
                )
                checked++
            }
        }
        println("v250 fbm checked=$checked")
        assertEquals(60000, checked)
    }

    @Test
    fun hashWrappersMatchOldFormulas() {
        val rnd = Random(251)
        var checked = 0
        for (version in listOf(5, 14)) {
            val w = World(424242L, version, true, 0.3f)
            for (i in 0 until 20000) {
                val x = rnd.nextInt(-1000000, 1000000)
                val z = rnd.nextInt(-1000000, 1000000)
                val y = rnd.nextInt(0, 512)
                val raw2 = w.hash2RawFromTerms(
                    w.hash2XTerm(x), w.hash2ZTerm(z)
                )
                assertEquals(raw2, w.hash2Raw(x, z))
                assertEquals(
                    w.hashRawToFloat(
                        w.hash3RawFromBase(
                            w.hash3ColumnBase(x, z), y
                        )
                    ).toRawBits(),
                    w.hash3FromBase(
                        w.hash3ColumnBase(x, z), y
                    ).toRawBits()
                )
                checked++
            }
        }
        println("v250 hash wrappers checked=$checked")
        assertEquals(40000, checked)
    }

    @Test
    fun blockTableLookupsCoverAllIds() {
        var solid = 0
        var transparent = 0
        var shape = 0
        var checked = 0
        for (b in 0..Blocks.MAX_ID) {
            if (Blocks.isSolid(b)) solid++
            if (Blocks.isTransparent(b)) transparent++
            if (Blocks.isShape(b)) shape++
            val h = Blocks.collisionHeight(b)
            assertTrue(h >= 0f && h <= 1.5f)
            checked++
        }
        // Air is the canonical empty cell.
        assertTrue(!Blocks.isSolid(Blocks.AIR))
        assertTrue(Blocks.isTransparent(Blocks.AIR))
        assertEquals(
            0f, Blocks.collisionHeight(Blocks.AIR), 0f
        )
        println(
            "v250 tables checked=$checked solid=$solid " +
                "transparent=$transparent shape=$shape"
        )
        assertTrue(solid > 0 && transparent > 0)
        assertTrue(shape > 0)
    }

    @Test
    fun faceVisibleMatchesOldDecision() {
        // Old decision recomputed independently.
        fun old(block: Int, neighbor: Int): Boolean {
            val blockWater = WaterFlow.isWater(block)
            val blockLava = Fluid.isLava(block)
            val blockGlass = block == Blocks.GLASS ||
                Building.isColoredGlass(block)
            if (neighbor == Blocks.AIR) return true
            if (blockWater) {
                return !WaterFlow.isWater(neighbor) &&
                    Blocks.isTransparent(neighbor)
            }
            if (blockLava) {
                return !Fluid.isLava(neighbor) &&
                    Blocks.isTransparent(neighbor)
            }
            if (blockGlass) {
                return neighbor != Blocks.GLASS &&
                    !Building.isColoredGlass(neighbor) &&
                    Blocks.isTransparent(neighbor)
            }
            return Blocks.isTransparent(neighbor)
        }
        var checked = 0
        var visible = 0
        for (block in 0..Blocks.MAX_ID) {
            for (neighbor in 0..Blocks.MAX_ID) {
                val got = ChunkMesher.faceVisible(
                    block, neighbor
                )
                assertEquals(old(block, neighbor), got)
                if (got) visible++
                checked++
            }
        }
        println(
            "v250 faceVisible checked=$checked " +
                "visible=$visible"
        )
        assertTrue(visible > 0 && visible < checked)
    }

    @Test
    fun noiseCallsCountInlinedWrappers() {
        val w = World(20261215L, 14, true, 0.3f, 0, 128)
        val before = w.noiseCacheStats()
        val aboveBefore = w.valueNoiseAboveStats()
        w.generateChunkData(0, 0)
        val after = w.noiseCacheStats()
        val aboveAfter = w.valueNoiseAboveStats()
        val calls = (after[0] - before[0]) +
            (after[1] - before[1]) +
            (aboveAfter[1] - aboveBefore[1])
        println("v250 chunk noise calls=$calls")
        assertTrue(calls > 20000)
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
        assertTrue(
            world.contains("internal inline fun fbm(")
        )
        assertTrue(
            world.contains("internal inline fun ecoNoise(")
        )
        assertTrue(
            world.contains("internal inline fun ecoNoise2(")
        )
        assertTrue(
            world.contains("internal inline fun ecoRare(")
        )
        assertTrue(
            world.contains("private inline fun hash2(")
        )
        assertTrue(
            world.contains("internal inline fun hash2Raw(")
        )
        assertTrue(
            world.contains(
                "internal inline fun hash2RawFromTerms("
            )
        )
        assertTrue(
            world.contains("private inline fun hash3(")
        )
        assertTrue(
            world.contains(
                "internal inline fun hash3FromBase("
            )
        )
        assertTrue(
            world.contains("inline fun isSolid(")
        )
        assertTrue(
            world.contains("inline fun isTransparent(")
        )
        assertTrue(
            world.contains("inline fun isShape(")
        )
        assertTrue(
            world.contains("inline fun collisionHeight(")
        )
        assertTrue(
            world.contains("private inline fun spawnFade(")
        )
        val mesher = source("ChunkMesher.kt")
        assertTrue(
            mesher.contains(
                "@PublishedApi internal inline fun faceVisibleClass("
            )
        )
    }
}
