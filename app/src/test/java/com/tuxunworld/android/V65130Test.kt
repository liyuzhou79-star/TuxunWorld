package com.tuxunworld.android

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs

/**
 * v6.513.0: real roads three layers -- shipped
 * skeleton + expanded places, pre-baked real city
 * packs, on-demand OSM fetch; net-grid retired.
 */
class V65130Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    @Before
    fun loadEarthData() {
        val places = repoFile(
            "app/src/main/assets/earth/earth_places"
        )
        Earth1to1.packPlaces = places.inputStream().use {
            EarthPacks.parsePlaces(it)
        }
        EarthUrban.clearForTest()
        EarthCity.clearForTest()
        EarthRoads.clearForTest()
    }

    @After
    fun clearEarthData() {
        Earth1to1.packPlaces = emptyList()
        EarthUrban.clearForTest()
        EarthCity.clearForTest()
        EarthRoads.clearForTest()
    }

    @Test
    fun placesExpandedBeyond512() {
        val places = Earth1to1.packPlaces
        assertTrue(
            "places ${places.size}",
            places.size > 60_000
        )
        assertTrue(places.any { it.name == "巴黎" })
        assertTrue(places.any { it.name == "梅州" })
        // Small towns/villages exist in the set:
        // many entries under 5000 pop, both in
        // China and abroad (France box).
        val smallCn = places.count {
            it.pop in 1..5000 &&
                it.lon in 73.0..135.0 &&
                it.lat in 18.0..54.0
        }
        val smallFr = places.count {
            it.pop in 0..5000 &&
                it.lon in -5.0..10.0 &&
                it.lat in 41.0..51.5
        }
        assertTrue("smallCn $smallCn", smallCn > 100)
        assertTrue("smallFr $smallFr", smallFr > 100)
    }

    @Test
    fun skeletonRoadsShipAndCover() {
        val f = repoFile(
            "app/src/main/assets/earth/earth_roads"
        )
        assertTrue("earth_roads exists", f.exists())
        val head = f.inputStream().use {
            byteArrayOf(it.read().toByte(),
                it.read().toByte())
        }
        assertEquals(0x1f, head[0].toInt() and 0xFF)
        assertEquals(0x8b, head[1].toInt() and 0xFF)
        f.inputStream().use { EarthRoads.load(it) }
        assertTrue(
            "lines ${EarthRoads.lines.size}",
            EarthRoads.lines.size > 3000
        )
        val trunk = EarthRoads.lines.count {
            it.kind == EarthRoads.KIND_TRUNK
        }
        val rail = EarthRoads.lines.count {
            it.kind == EarthRoads.KIND_RAIL
        }
        assertTrue("trunk $trunk", trunk > 300)
        assertTrue("rail $rail", rail > 300)
        // Paris-Lyon corridor box has skeleton lines.
        val x0 = Earth1to1.localXOfLon(2.0).toInt()
        val x1 = Earth1to1.localXOfLon(6.0).toInt()
        val z0 = Earth1to1.localZOfLat(49.0).toInt()
        val z1 = Earth1to1.localZOfLat(45.5).toInt()
        assertTrue(
            EarthRoads.linesNearBox(x0, z0, x1, z1)
                .isNotEmpty()
        )
        // Meizhou vicinity has skeleton lines.
        val mx = Earth1to1.localXOfLon(116.12).toInt()
        val mz = Earth1to1.localZOfLat(24.29).toInt()
        assertTrue(
            EarthRoads.linesNearBox(
                mx - 100_000, mz - 100_000,
                mx + 100_000, mz + 100_000
            ).isNotEmpty()
        )
        // Stamp: some column on a line near Paris
        // gets a corridor stamp.
        val out = IntArray(256 * 256)
        // Stamp the chunk holding a real trunk
        // segment midpoint in the Paris-Lyon box.
        val seg = EarthRoads.linesNearBox(x0, z0, x1, z1)
            .first { it.pts.size >= 4 }
        val mxp = (seg.pts[0] + seg.pts[2]) / 2
        val mzp = (seg.pts[1] + seg.pts[3]) / 2
        EarthRoads.stampChunk(
            mxp - 128, mzp - 128, 256, out
        )
        assertTrue(
            "skeleton stamp", out.count { it != 0 } > 0
        )
    }

    @Test
    fun osmFetchQueryCacheAndParse() {
        val q = EarthOsmFetch.buildQuery(
            2.3522, 48.8566, 11_000_000
        )
        assertTrue(q.contains("highway"))
        assertTrue(q.contains("building"))
        assertTrue(q.contains("out geom"))
        assertEquals(
            EarthOsmFetch.cacheFileName(2.3522, 48.8566),
            EarthOsmFetch.cacheFileName(2.36, 48.86)
        )
        assertTrue(
            EarthOsmFetch.halfWidthM(11_000_000) >
                EarthOsmFetch.halfWidthM(500)
        )
        // Real Paris Overpass sample fixture.
        val fixture = repoFile(
            "app/src/test/resources/" +
                "earth_paris_sample.json"
        )
        assertTrue("fixture exists", fixture.exists())
        val data = EarthOsmFetch.parseOverpass(
            fixture.readText(), 2.3522, 48.8566,
            "paris_sample"
        )
        assertNotNull(data)
        assertTrue(
            "roads ${data!!.roads.size}",
            data.roads.isNotEmpty()
        )
        assertTrue(
            "buildings ${data.buildings.size}",
            data.buildings.isNotEmpty()
        )
        // Round-trip through v2 pack format.
        val bytes = EarthOsmFetch.writePack(data)
        val back = EarthCity.parse(bytes.inputStream())
        assertEquals(data.roads.size, back.roads.size)
        assertEquals(
            data.buildings.size, back.buildings.size
        )
        // Malformed / empty responses keep fallback.
        assertNull(
            EarthOsmFetch.parseOverpass(
                "not json", 0.0, 0.0, "x"
            )
        )
        assertNull(
            EarthOsmFetch.parseOverpass(
                "{\"elements\":[]}", 0.0, 0.0, "x"
            )
        )
    }

    @Test
    fun cityPackV2GlobalOrigin() {
        // Synthetic v2 pack at Paris origin parses
        // into global local metres near Paris, and
        // v1 (no header) stays spawn-relative.
        val text = "#TWEC2\t235220\t4885660\tparis\n" +
            "# (c) OpenStreetMap contributors, ODbL\n" +
            "R\t2\t4\t0\t-1000,0;1000,0\n" +
            "B\t123\t200\t-1\t1\t" +
            "0,0;40,0;40,30;0,30\n"
        val bos = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(bos).use {
            it.write(text.toByteArray())
        }
        val d = EarthCity.parse(
            bos.toByteArray().inputStream()
        )
        assertEquals(1, d.roads.size)
        assertEquals(1, d.buildings.size)
        val px = Earth1to1.localXOfLon(2.3522).toInt()
        val pz = Earth1to1.localZOfLat(48.8566).toInt()
        assertTrue(abs(d.roads[0].minX - (px - 1000)) <= 2)
        assertTrue(abs(d.buildings[0].centreZ - pz) < 100)
        EarthCity.register(d)
        assertTrue(EarthCity.covers(px, pz))
        assertTrue(
            EarthCity.packsNear(px, pz, px, pz)
                .isNotEmpty()
        )
    }

    @Test
    fun fallbackFabricNotOrthogonalNet() {
        // Spoke directions are not all multiples of
        // 90 degrees for a spread of city seeds.
        var nonOrtho = 0
        var total = 0
        for (seed in 1..40) {
            for (ang in EarthUrban.spokeAngles(seed)) {
                total++
                val q = ang / (PI / 2)
                if (abs(q - Math.round(q)) > 0.05) {
                    nonOrtho++
                }
            }
        }
        assertTrue(
            "nonOrtho $nonOrtho/$total",
            nonOrtho > total / 2
        )
        // Fabric still stamps buildings+roads in a
        // city and nothing in the ocean.
        val px = Earth1to1.localXOfLon(2.3522).toInt()
        val pz = Earth1to1.localZOfLat(48.8566).toInt()
        val kind = IntArray(256 * 256)
        val height = IntArray(256 * 256)
        EarthUrban.stampChunk(
            px - 128, pz - 128, 256,
            { _, _ -> 35f }, kind, height
        )
        assertTrue(kind.any { it == EarthUrban.ROAD })
        assertTrue(
            kind.any { it == EarthUrban.BUILDING }
        )
    }

    @Test
    fun parisPackCatalogPinned() {
        val paris = EarthPacks.CITY_PACKS.firstOrNull {
            it.id == "paris_city"
        }
        assertNotNull("paris in catalog", paris)
        assertTrue(paris!!.sha256.length == 64)
        assertTrue(
            EarthPacks.CITY_PACKS.any {
                it.id == "meizhou_city"
            }
        )
    }

    @Test
    fun versionPin() {
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 664"))
        assertTrue(gradle.contains("6.513.0"))
    }
}
