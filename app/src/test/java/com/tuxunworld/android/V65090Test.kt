package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

class V65090Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    private fun mainFile(name: String): String = repoFile(
        "app/src/main/java/com/tuxunworld/android/$name"
    ).readText()

    private fun tileGz(fill: (Int, Int) -> Int): ByteArray {
        val raw = ByteArray(
            EarthTiles.TILE_PX * EarthTiles.TILE_PX * 2
        )
        var i = 0
        for (y in 0 until EarthTiles.TILE_PX) {
            for (x in 0 until EarthTiles.TILE_PX) {
                val v = fill(x, y)
                raw[i++] = (v shr 8).toByte()
                raw[i++] = v.toByte()
            }
        }
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(raw) }
        return out.toByteArray()
    }

    private fun regionPack(
        tiles: List<Triple<Int, Int, ByteArray>>
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("TWET1\n".toByteArray())
        fun i32(v: Int) {
            out.write(v shr 24); out.write(v shr 16)
            out.write(v shr 8); out.write(v)
        }
        i32(tiles.size)
        for ((tx, tz, gz) in tiles) {
            out.write(7); i32(tx); i32(tz); i32(gz.size)
            out.write(gz)
        }
        return out.toByteArray()
    }

    @Test
    fun regionPackRoundTripAndRejectsBad() {
        val pack = regionPack(listOf(
            Triple(-1, -1, tileGz { _, _ -> 100 }),
            Triple(0, -1, tileGz { x, _ -> 200 + x })
        ))
        val parsed = EarthTiles.TilePack
            .parseRegionPack(pack)
        assertEquals(2, parsed.size)
        assertEquals(7, parsed[0].level)
        assertEquals(-1, parsed[0].tx)
        assertEquals(100f, parsed[0].tile.elevAt(3, 3))
        assertEquals(210f, parsed[1].tile.elevAt(10, 0))
        // Bad magic / truncated / trailing junk reject.
        assertTrue(EarthTiles.TilePack.parseRegionPack(
            byteArrayOf(1, 2, 3)).isEmpty())
        assertTrue(EarthTiles.TilePack.parseRegionPack(
            pack.copyOf(pack.size - 5)).isEmpty())
        assertTrue(EarthTiles.TilePack.parseRegionPack(
            pack + byteArrayOf(0)).isEmpty())
    }

    @Test
    fun fineSamplingPriorityAndFallback() {
        EarthTiles.TilePack.clearForTest()
        try {
            // No pack: null, caller falls back to L0.
            assertNull(
                EarthTiles.TilePack.elevAtLocal(0, 0))
            val parsed = EarthTiles.TilePack
                .parseRegionPack(regionPack(listOf(
                    Triple(-1, -1, tileGz { _, _ -> 100 }),
                    Triple(0, 0, tileGz { _, _ -> 300 })
                )))
            for (t in parsed) {
                EarthTiles.TilePack.register(
                    t.level, t.tx, t.tz, t.tile)
            }
            // Spawn tile (0,0) and NW tile (-1,-1).
            assertEquals(300f, EarthTiles.TilePack
                .elevAtLocal(1000, 1000)!!, 0.01f)
            assertEquals(100f, EarthTiles.TilePack
                .elevAtLocal(-1000, -1000)!!, 0.01f)
            // Outside coverage: null (L0 fallback).
            assertNull(EarthTiles.TilePack
                .elevAtLocal(500_000, 0))
            // Earth1to1 hook: fine wins, else coarse.
            Earth1to1.fineElev = { x, z ->
                EarthTiles.TilePack.elevAtLocal(x, z)
            }
            assertEquals(300f,
                Earth1to1.elevAtLocal(1000, 1000), 0.01f)
            assertEquals(
                Earth1to1.coarseElevAtLocal(500_000, 0),
                Earth1to1.elevAtLocal(500_000, 0), 0.01f)
        } finally {
            Earth1to1.fineElev = null
            EarthTiles.TilePack.clearForTest()
        }
    }

    @Test
    fun packCatalogAndWiring() {
        val pack = EarthPacks.MEIZHOU_ELEV
        assertTrue(EarthPacks.CATALOG.contains(pack))
        assertTrue(pack.url.endsWith(
            "v6.509.0/earth_meizhou_elev"))
        assertEquals(64, pack.sha256.length)
        assertTrue(pack.sha256.all {
            it in '0'..'9' || it in 'a'..'f'
        })
        // Level 7 is the ~38 m/px fine level.
        assertTrue(EarthTiles.metresPerPixel(7)
            in 37.0..39.0)
        val main = mainFile("MainActivity.kt")
        assertTrue(main.contains("loadEarthElevPack"))
        assertTrue(main.contains("下载梅州细高程包"))
        assertTrue(main.contains("installFineElevHook"))
        val tiles = mainFile("EarthTiles.kt")
        assertTrue(tiles.contains("parseRegionPack"))
        assertTrue(tiles.contains("useFine"))
        // Isolation: main world never touches fine hook.
        val world = mainFile("World.kt")
        assertTrue(!world.contains("fineElev"))
        assertNotNull(pack.detail)
    }

    @Test
    fun versionPin() {
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 660"))
        assertTrue(
            gradle.contains("versionName = \"6.509.0\"")
        )
    }
}
