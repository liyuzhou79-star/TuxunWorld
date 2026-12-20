package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

class V65080Test {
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

    @Test
    fun levelPickingNeverStretches() {
        // Level 0 = 8192 px across the planet (8K class).
        assertEquals(8192, EarthTiles.GLOBAL_PX)
        assertEquals(16, EarthTiles.tilesAcross(0))
        assertTrue(
            EarthTiles.metresPerPixel(0) in 4800.0..5000.0
        )
        // Every scale global..street: draw ratio (0.5,1]
        // (tile pixel never larger than screen pixel),
        // except past finest level where it caps.
        var scale = 1080f / 45000000f
        while (scale <= 3.2f) {
            val level = EarthTiles.levelForScale(scale)
            val ratio = EarthTiles.drawRatio(level, scale)
            assertTrue(
                "scale=$scale level=$level ratio=$ratio",
                ratio <= 1.0 && ratio > 0.45
            )
            scale *= 1.37f
        }
        // Street level reaches the finest level.
        assertEquals(
            EarthTiles.MAX_LEVEL,
            EarthTiles.levelForScale(3.2f)
        )
        // Beyond-planet span uses a coarse level,
        // planet-filling width is finer, both native.
        assertTrue(
            EarthTiles.levelForScale(1080f / 45000000f) < 0
        )
        assertEquals(
            -2,
            EarthTiles.levelForScale(1080f / 40075017f)
        )
        // Halving each level.
        assertEquals(
            EarthTiles.metresPerPixel(3) / 2,
            EarthTiles.metresPerPixel(4), 1e-9
        )
    }

    @Test
    fun tileWrapAndVisibleRangeBounded() {
        assertEquals(
            EarthTiles.wrapTx(0, 5),
            EarthTiles.wrapTx(0, 5 + 16)
        )
        assertEquals(
            EarthTiles.wrapTx(2, -1),
            EarthTiles.tilesAcross(2) - 1
        )
        // Visible tiles bounded at global and street.
        for (scale in floatArrayOf(
            1080f / 45000000f, 0.001f, 0.05f, 3.2f
        )) {
            val level = EarthTiles.levelForScale(scale)
            val r = EarthTiles.visibleRange(
                level, 0.0, 0.0, scale, 1080, 2400
            )
            val count = (r[2] - r[0] + 1) *
                (r[3] - r[1] + 1)
            assertTrue("scale=$scale count=$count",
                count in 1..200)
        }
        // Key roundtrip for in-range indices.
        val k = EarthTiles.key(7, 123, 45)
        assertEquals(7, EarthTiles.keyLevel(k))
        assertEquals(123, EarthTiles.keyTx(k))
        assertEquals(45, EarthTiles.keyTz(k))
    }

    @Test
    fun lruEvictsEldest() {
        val cache = EarthTiles.TileCache<Int>(4)
        for (i in 0 until 6) cache.put(i.toLong(), i)
        assertEquals(4, cache.size())
        assertNull(cache.get(0L))
        assertNull(cache.get(1L))
        assertEquals(5, cache.get(5L))
        // Access refreshes recency.
        cache.get(2L)
        cache.put(9L, 9)
        assertEquals(2, cache.get(2L))
        assertNull(cache.get(3L))
    }

    @Test
    fun bordersParseAndBbox() {
        val raw = "1161200,242900 1170000,250000 " +
            "1180000,260000\n" +
            "bad line here\n" +
            "-100000,500000 0,510000\n"
        val bytes = ByteArrayOutputStream().also { bos ->
            GZIPOutputStream(bos).use {
                it.write(raw.toByteArray(Charsets.UTF_8))
            }
        }.toByteArray()
        val lines = EarthTiles.parseBorders(
            ByteArrayInputStream(bytes)
        )
        assertEquals(2, lines.size)
        assertTrue(lines[0].intersects(
            116.0, 24.0, 117.0, 25.0
        ))
        assertTrue(!lines[0].intersects(
            0.0, 0.0, 10.0, 10.0
        ))
        // Width grows with zoom level.
        assertTrue(
            EarthTiles.borderWidthDp(12) >
                EarthTiles.borderWidthDp(0)
        )
        // Baked asset ships and is non-trivial.
        val asset = repoFile(
            "app/src/main/assets/earth/earth_borders"
        )
        assertTrue(asset.exists() && asset.length() > 10000)
        val real = asset.inputStream().use {
            EarthTiles.parseBorders(it)
        }
        assertTrue("border lines=${real.size}",
            real.size > 300)
    }

    @Test
    fun tilePackFormatRoundtrip() {
        EarthTiles.TilePack.clearForTest()
        val elev = ShortArray(
            EarthTiles.TILE_PX * EarthTiles.TILE_PX
        ) { (it % 2000 - 500).toShort() }
        val raw = ByteArray(elev.size * 2)
        for (i in elev.indices) {
            raw[i * 2] = (elev[i].toInt() shr 8).toByte()
            raw[i * 2 + 1] = elev[i].toByte()
        }
        val bytes = ByteArrayOutputStream().also { bos ->
            GZIPOutputStream(bos).use { it.write(raw) }
        }.toByteArray()
        val tile = EarthTiles.TilePack.parse(
            ByteArrayInputStream(bytes)
        )
        assertNotNull(tile)
        assertEquals(-500f, tile!!.elevAt(0, 0), 0f)
        assertEquals(
            elev[12345].toFloat(),
            tile.elevAt(12345 % 512, 12345 / 512), 0f
        )
        // Malformed pack rejected, never registered.
        assertNull(
            EarthTiles.TilePack.parse(
                ByteArrayInputStream(byteArrayOf(1, 2, 3))
            )
        )
        EarthTiles.TilePack.register(9, 3, 4, tile)
        assertEquals(
            1, EarthTiles.TilePack.count()
        )
        assertNotNull(EarthTiles.TilePack.tile(9, 3, 4))
        assertEquals(
            "t9_3_4",
            EarthTiles.TilePack.fileName(9, 3, 4)
        )
        EarthTiles.TilePack.clearForTest()
    }

    @Test
    fun tileSamplingSeaLandAndShade() {
        // Synthetic L0: west half sea, east half land.
        val grid = ShortArray(
            Earth1to1.L0_W * Earth1to1.L0_H
        ) { i ->
            if (i % Earth1to1.L0_W < Earth1to1.L0_W / 2) {
                (-2000).toShort()
            } else {
                800.toShort()
            }
        }
        Earth1to1.injectL0ForTest(grid)
        try {
            val out = IntArray(
                EarthTiles.TILE_PX * EarthTiles.TILE_PX
            )
            // Tile covering spawn lon area at level 2:
            // sample and require both sea-blue and
            // land-green families appear somewhere in
            // the planet row, alpha always opaque.
            var sawSea = false
            var sawLand = false
            for (tx in 0 until EarthTiles.tilesAcross(2)) {
                EarthTiles.renderTile(2, tx, 0, out)
                for (c in out) {
                    assertEquals(0xFF, c ushr 24)
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    if (b > g && b > r) sawSea = true
                    if (g > b && g >= r) sawLand = true
                }
            }
            assertTrue(sawSea && sawLand)
            // LOD supersampling only at far-out levels.
            assertEquals(2, EarthTiles.supersample(0))
            assertEquals(1, EarthTiles.supersample(5))
        } finally {
            Earth1to1.clearL0ForTest()
        }
    }

    @Test
    fun wiringAndIsolation() {
        val map = mainFile("MapView.kt")
        assertTrue(map.contains("drawEarthTiles"))
        assertTrue(map.contains("drawEarthBorders"))
        assertTrue(map.contains("drawEarthCityOverlay"))
        assertTrue(map.contains("labelStrokePaint"))
        // Tiles only for Earth 1:1; other maps keep
        // the single-bitmap sampler.
        assertTrue(map.contains("if (w.isEarth1to1) {"))
        assertTrue(map.contains("MapEngine.sample"))
        val main = mainFile("MainActivity.kt")
        assertTrue(main.contains("earth/earth_borders"))
        assertTrue(main.contains("loadEarthTilePackCache"))
        val globe = mainFile("EarthGlobeView.kt")
        assertTrue(globe.contains("r > 700f"))
        val tiles = mainFile("EarthTiles.kt")
        // Honest bound stated in code, no fake 8K data.
        assertTrue(tiles.contains("no fine pack is hosted"))
    }

    @Test
    fun versionPin() {
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 659"))
        assertTrue(
            gradle.contains("versionName = \"6.508.0\"")
        )
    }
}
