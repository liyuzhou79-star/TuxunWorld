package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v5.5.0 stage 9 loop, natural harmony part ten
 * (generator v27, new saves only): gobi stone
 * pavement, salt-flat damp mud and mushroom
 * humus. Biome identity stays the v17-v26
 * field. Plus the snow-cover gate audit (value
 * skipped where no branch can read it).
 */
class V550Test {

    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path),
            File("../$path"),
            File("repo/$path"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" + path
            )
        )
        return candidates.first { it.exists() }
    }

    private fun src(name: String): String = repoFile(
        "app/src/main/java/com/tuxunworld/android/$name"
    ).readText()

    @Test
    fun gobiStoneFlatDryOnly() {
        assertEquals(
            0f, Nature27.gobiStoneChance(2, 0f), 0f
        )
        assertEquals(
            0f, Nature27.gobiStoneChance(0, 0.50f), 0f
        )
        assertTrue(
            Nature27.gobiStoneChance(0, 0f) >
                Nature27.gobiStoneChance(0, 0.4f)
        )
        assertTrue(
            Nature27.gobiStoneChance(0, 0f) <= 0.24f
        )
    }

    @Test
    fun saltMudLowFlatWet() {
        assertEquals(
            0f,
            Nature27.saltMudChance(66, 64, 2, 1f),
            0f
        )
        assertEquals(
            0f,
            Nature27.saltMudChance(68, 64, 0, 1f),
            0f
        )
        assertEquals(
            0f,
            Nature27.saltMudChance(64, 64, 0, 0.30f),
            0f
        )
        assertTrue(
            Nature27.saltMudChance(64, 64, 0, 1f) >
                Nature27.saltMudChance(67, 64, 0, 1f)
        )
        assertTrue(
            Nature27.saltMudChance(64, 64, 0, 1f) <=
                0.30f
        )
    }

    @Test
    fun mushroomHumusFlatMoistShade() {
        assertEquals(
            0f,
            Nature27.mushroomHumusChance(2, 1f, 0f),
            0f
        )
        assertEquals(
            0f,
            Nature27.mushroomHumusChance(0, 0.25f, 0f),
            0f
        )
        assertTrue(
            Nature27.mushroomHumusChance(0, 1f, 0f) >
                Nature27.mushroomHumusChance(0, 1f, 1f)
        )
        assertTrue(
            Nature27.mushroomHumusChance(0, 1f, 0f) >
                Nature27.mushroomHumusChance(0, 0.5f, 0f)
        )
        assertTrue(
            Nature27.mushroomHumusChance(0, 1f, 0f) <=
                0.28f
        )
    }

    @Test
    fun samplingBiomeFieldUnchangedSurfaceGraded() {
        var land = 0
        var surfaceDiff = 0
        var target = 0
        val step = 32
        val n = 256
        for (seed in longArrayOf(
            550550L, 540540L, 12345L, 777L,
            20261215L, 31415926L, 42L, 987654L,
            2026L, 555L, 8888L, 271828L
        )) {
            val old = World(
                seed, generatorVersion = 26,
                exaggerated = true
            )
            val fresh = World(
                seed, generatorVersion = 27,
                exaggerated = true
            )
            for (gz in 0 until n) {
                for (gx in 0 until n) {
                    val x = gx * step - 4096
                    val z = gz * step - 4096
                    val h = fresh.terrainHeight(x, z)
                    if (h < fresh.seaLevel) continue
                    assertEquals(
                        old.displayBiomeAt(x, z),
                        fresh.displayBiomeAt(x, z)
                    )
                    land++
                    if (fresh.surfaceBlockAt(x, z, h) !=
                        old.surfaceBlockAt(x, z, h)
                    ) {
                        surfaceDiff++
                    }
                }
            }
            var fx = Int.MIN_VALUE
            var fz = 0
            var sx = -16384
            while (sx <= 16384 && fx == Int.MIN_VALUE) {
                var sz = -16384
                while (sz <= 16384) {
                    val b = fresh.displayBiomeAt(sx, sz)
                    if (b == Survival.Biome.GOBI ||
                        b == Survival.Biome.SALT_FLAT ||
                        b == Survival.Biome.MUSHROOM_ISLE
                    ) {
                        fx = sx
                        fz = sz
                        break
                    }
                    sz += 64
                }
                sx += 64
            }
            if (fx != Int.MIN_VALUE) {
                target++
                for (dz in -128..128 step 4) {
                    for (dx in -128..128 step 4) {
                        val x = fx + dx
                        val z = fz + dz
                        val h = fresh.terrainHeight(x, z)
                        if (h < fresh.seaLevel) continue
                        if (fresh.surfaceBlockAt(x, z, h) !=
                            old.surfaceBlockAt(x, z, h)
                        ) {
                            surfaceDiff++
                        }
                    }
                }
            }
            if (surfaceDiff > 20) break
        }
        println(
            "V550 land=$land surfaceDiff=$surfaceDiff " +
                "target=$target"
        )
        assertTrue("land=$land", land > 4000)
        assertTrue("target=$target", target > 0)
        assertTrue("surfaceDiff=$surfaceDiff", surfaceDiff > 5)
        assertTrue(surfaceDiff < land / 3)
    }

    @Test
    fun chunkDeterministicAndWiring() {
        val a = World(550550L, generatorVersion = 27)
        val b = World(550550L, generatorVersion = 27)
        val spawn = a.spawnBlock()
        val cx = a.chunkXOf(spawn[0])
        val cz = a.chunkZOf(spawn[2])
        a.ensureChunk(cx, cz)
        b.ensureChunk(cx, cz)
        var checked = 0
        for (lx in 0 until 16 step 3) {
            for (lz in 0 until 16 step 3) {
                val x = cx * 16 + lx
                val z = cz * 16 + lz
                val h = a.terrainHeight(x, z)
                for (y in listOf(h - 2, h, h + 1, h + 4)) {
                    if (y in 0 until World.HEIGHT) {
                        assertEquals(
                            a.get(x, y, z), b.get(x, y, z)
                        )
                        checked++
                    }
                }
            }
        }
        assertTrue(checked > 50)
        assertTrue(
            src("MainActivity.kt")
                .contains("generatorVersion = 38")
        )
        assertTrue(
            src("SaveStore.kt").contains("coerceIn(1, 38)")
        )
        assertTrue(src("Lan.kt").contains("coerceIn(1, 38)"))
        assertTrue(src("World.kt").contains("Nature27."))
        // Chest hotfix wiring: detach-first attach
        // and in-place overlay rebuild on open.
        assertTrue(
            src("MainActivity.kt").contains("attachView(")
        )
        assertTrue(
            src("MainActivity.kt")
                .contains("箱子界面重建失败已兜底")
        )
        assertTrue(
            src("Survival.kt").contains("object Nature27")
        )
        assertEquals(
            26,
            SaveStore.decodeMeta("generatorVersion=26\n")
                .generatorVersion
        )
        assertEquals(
            37,
            SaveStore.decodeMeta("generatorVersion=99\n")
                .generatorVersion
        )
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 289"))
        assertTrue(gradle.contains("versionName = \"6.138.0\""))
    }
}
