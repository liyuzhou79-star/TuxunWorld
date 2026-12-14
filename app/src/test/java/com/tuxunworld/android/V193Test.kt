package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.random.Random

/**
 * v1.93.0 performance round: pattern-centre thread
 * memo, single-verdict torch filtering, partition
 * scratch reuse and one pattern verdict for far
 * surface blocks. Terrain, mesh bytes, light sets,
 * save bytes and render-distance semantics are
 * untouched; every check below pins the old values.
 */
class V193Test {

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
    fun regionShiftEqualsFloorDiv() {
        val fixed = intArrayOf(
            0, 1, -1, 16383, 16384, -16384, -16385,
            10_000_000, -10_000_000,
            Int.MAX_VALUE, Int.MIN_VALUE,
            Int.MAX_VALUE - 16383, Int.MIN_VALUE + 16383
        )
        for (v in fixed) {
            assertEquals(
                Math.floorDiv(v, GiantPattern.REGION),
                GiantPattern.regionOf(v)
            )
        }
        val random = Random(193)
        repeat(20000) {
            val v = random.nextInt()
            assertEquals(
                Math.floorDiv(v, GiantPattern.REGION),
                GiantPattern.regionOf(v)
            )
        }
    }

    @Test
    fun patternMemoHitsAndValues() {
        val w = World(20261215L, 14, true, 0.3f)
        val first = w.patternCenterRaw(0, 0)
        val before = w.patternMemoStats()
        repeat(100) {
            assertArrayEquals(first, w.patternCenterRaw(0, 0))
        }
        val afterSame = w.patternMemoStats()
        assertEquals(100L, afterSame[0] - before[0])
        assertEquals(0L, afterSame[1] - before[1])
        // Cross-region: one miss, then hits again, and
        // the value matches a fresh world of the seed.
        val other = w.patternCenterRaw(1, -1)
        val fresh = World(20261215L, 14, true, 0.3f)
        assertArrayEquals(other, fresh.patternCenterRaw(1, -1))
        assertArrayEquals(first, fresh.patternCenterRaw(0, 0))
        val afterCross = w.patternMemoStats()
        assertEquals(1L, afterCross[1] - afterSame[1])
        // Ring column: carved height and obsidian both
        // through the memoised centre.
        val bx = first[0] + 2400
        val bz = first[2]
        assertTrue(w.inPatternBand(bx, bz))
        assertEquals(first[1] + w.yOffset, w.terrainHeight(bx, bz))
        assertEquals(Blocks.OBSIDIAN, w.farSurfaceBlock(bx, bz))
    }

    @Test
    fun patternMemoConcurrentRegions() {
        val w = World(777L, 14, false, 0.3f)
        val expected = HashMap<Long, IntArray>()
        for (rx in -2..2) for (rz in -2..2) {
            expected[(rx.toLong() shl 32) or
                (rz.toLong() and 0xFFFFFFFFL)] =
                w.patternCenterRaw(rx, rz).copyOf()
        }
        val failures = ConcurrentLinkedQueue<String>()
        val threads = (0 until 8).map { t ->
            Thread {
                repeat(200) { i ->
                    val rx = (i + t) % 5 - 2
                    val rz = (i * 3 + t) % 5 - 2
                    val got = w.patternCenterRaw(rx, rz)
                    val want = expected[
                        (rx.toLong() shl 32) or
                            (rz.toLong() and 0xFFFFFFFFL)
                    ]!!
                    if (!got.contentEquals(want)) {
                        failures.add("$rx,$rz")
                    }
                    w.terrainHeight(rx * 16384 + i, rz * 16384 - i)
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertTrue(failures.isEmpty())
    }

    @Test
    fun farSurfaceBlockEquivalence() {
        val worlds = listOf(
            World(42L, 11, true, 0.3f),
            World(42L, 13, true, 0.3f),
            World(42L, 14, true, 0.3f),
            World(42L, 14, false, 0.3f),
            World(42L, 14, true, 0.3f, 1)
        )
        for (w in worlds) {
            var x = -4000
            while (x <= 4000) {
                var z = -4000
                while (z <= 4000) {
                    assertEquals(
                        w.surfaceBlockAt(
                            x, z, w.terrainHeight(x, z)
                        ),
                        w.farSurfaceBlock(x, z)
                    )
                    z += 137
                }
                x += 149
            }
        }
        // Dense sweep across the carved ring itself.
        val w = World(20261215L, 14, true, 0.3f)
        val c = w.patternCenterRaw(0, 0)
        var dx = -2600
        while (dx <= 2600) {
            var dz = -2600
            while (dz <= 2600) {
                val x = c[0] + dx
                val z = c[2] + dz
                assertEquals(
                    w.surfaceBlockAt(
                        x, z, w.terrainHeight(x, z)
                    ),
                    w.farSurfaceBlock(x, z)
                )
                dz += 53
            }
            dx += 47
        }
    }

    /** Old double-verdict nearTorches, as reference. */
    private fun oldNearTorches(
        cx: Int, cz: Int, topY: Int, torches: FloatArray
    ): FloatArray {
        fun near(at: Int): Boolean {
            val reach = 7f * torches[at + 3] + 1f
            val x0 = cx * World.CHUNK
            val z0 = cz * World.CHUNK
            return torches[at] >= x0 - reach &&
                torches[at] <= x0 + World.CHUNK + reach &&
                torches[at + 2] >= z0 - reach &&
                torches[at + 2] <= z0 + World.CHUNK + reach &&
                torches[at + 1] >= -reach &&
                torches[at + 1] <= topY + 1 + reach
        }
        var kept = 0
        var at = 0
        while (at + 4 <= torches.size) {
            if (near(at)) kept++
            at += 4
        }
        if (kept * 4 == torches.size) return torches
        val out = FloatArray(kept * 4)
        var dst = 0
        at = 0
        while (at + 4 <= torches.size) {
            if (near(at)) {
                torches.copyInto(out, dst, at, at + 4)
                dst += 4
            }
            at += 4
        }
        return out
    }

    @Test
    fun nearTorchesSingleVerdictEquivalence() {
        val random = Random(1930)
        // Big, small, big again: verdict scratch reuse
        // must not leak verdicts between sizes.
        for (lights in intArrayOf(300, 3, 300, 0, 1, 129)) {
            val torches = FloatArray(lights * 4) { i ->
                when (i % 4) {
                    0 -> random.nextInt(-80, 112).toFloat()
                    1 -> random.nextInt(-20, 160).toFloat()
                    2 -> random.nextInt(-80, 112).toFloat()
                    else -> if (random.nextBoolean()) 1.3f else 1f
                }
            }
            val untouched = torches.copyOf()
            assertArrayEquals(
                oldNearTorches(1, -1, 90, torches),
                ChunkMesher.nearTorches(1, -1, 90, torches),
                0f
            )
            assertArrayEquals(untouched, torches, 0f)
        }
    }

    private fun faces(count: Int, seed: Int): FloatArray {
        val random = Random(seed)
        val out = FloatArray(count * ChunkMesher.FACE_FLOATS)
        for (f in 0 until count) {
            val baseY = random.nextInt(-10, 420).toFloat()
            for (v in 0 until 6) {
                val at = f * ChunkMesher.FACE_FLOATS +
                    v * ChunkMesher.VERTEX_FLOATS
                out[at] = f.toFloat()
                out[at + 1] = baseY +
                    if (v < 2) 0f else random.nextInt(0, 3).toFloat()
                out[at + 2] = v.toFloat()
                out[at + 3] = 0f
                out[at + 4] = 1f
                out[at + 5] = 0.9f
                out[at + 6] = 7f
            }
        }
        return out
    }

    @Test
    fun partitionScratchReuseAlternating() {
        val bigMesh = ChunkMesher.MeshData(
            faces(5000, 1), faces(400, 2)
        )
        val smallMesh = ChunkMesher.MeshData(
            faces(7, 3), FloatArray(0)
        )
        val first = ChunkMesher.partitionBands(bigMesh, 64)
        val firstCopy = first.map {
            Triple(
                it.minY to it.deep,
                it.opaque.copyOf(), it.trans.copyOf()
            )
        }
        val small = ChunkMesher.partitionBands(smallMesh, 64)
        assertEquals(
            7, small.sumOf { it.opaqueFaces + it.transFaces }
        )
        val second = ChunkMesher.partitionBands(bigMesh, 64)
        assertEquals(firstCopy.size, second.size)
        for (i in second.indices) {
            assertEquals(firstCopy[i].first, second[i].minY to second[i].deep)
            assertArrayEquals(firstCopy[i].second, second[i].opaque, 0f)
            assertArrayEquals(firstCopy[i].third, second[i].trans, 0f)
        }
        assertEquals(
            5400,
            second.sumOf { it.opaqueFaces + it.transFaces }
        )
        // No surface minimum after a deep partition:
        // stale counts must not resurrect deep bands.
        val flat = ChunkMesher.partitionBands(bigMesh)
        assertTrue(flat.none { it.deep })
        assertEquals(
            5400, flat.sumOf { it.opaqueFaces + it.transFaces }
        )
    }

    @Test
    fun wiringGuards() {
        val world = source("World.kt")
        assertTrue(world.contains("patternLast"))
        assertTrue(world.contains("fun farSurfaceBlock("))
        assertTrue(world.contains("GiantPattern.regionOf(x)"))
        val far = source("FarTerrain.kt")
        assertTrue(far.contains("world.farSurfaceBlock(cx, cz)"))
        val mesher = source("ChunkMesher.kt")
        assertTrue(mesher.contains("torchKept"))
        assertTrue(mesher.contains("scratch.opaqueCounts"))
        assertTrue(mesher.contains("opaqueBands.fill(null, 0, slots)"))
        val renderer = source("Renderer.kt")
        assertTrue(renderer.contains("structureKeptScratch"))
        // Exactly one kept-verdict call site remains.
        assertEquals(
            1,
            renderer.split("structureLightKept(w,").size - 1
        )
    }
}
