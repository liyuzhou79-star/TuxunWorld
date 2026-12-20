package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

class V65060Test {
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
    fun urgentEarthFixes() {
        // Root cause: migrate dropped template id 6, so
        // the L0 grid never loaded (flat all-beach spawn,
        // blue map, Earth saves became main world).
        assertEquals(
            Earth1to1.TEMPLATE_ID,
            EarthTemplate.migrate(Earth1to1.TEMPLATE_ID)
        )
        assertEquals(
            EarthTemplate.NONE,
            EarthTemplate.migrate(EarthTemplate.REMOVED_SHUIZHAI)
        )
        // Meizhou surface is green, not desert/beach.
        assertEquals(
            Earth1to1.SURF_GRASS,
            Earth1to1.surfaceKind(116.12, 24.29, 241f)
        )
        // Sea/land sign + true desert still sand.
        assertEquals(
            Earth1to1.SURF_SEA,
            Earth1to1.surfaceKind(-150.0, 0.0, -2615f)
        )
        assertEquals(
            Earth1to1.SURF_DESERT,
            Earth1to1.surfaceKind(10.0, 23.0, 742f)
        )
        assertEquals(
            Earth1to1.SURF_SAND,
            Earth1to1.surfaceKind(121.47, 31.23, 1f)
        )
        // Relief: heights roll near spawn with L0 loaded.
        Earth1to1.injectL0ForTest(
            ShortArray(Earth1to1.L0_W * Earth1to1.L0_H) { 241 }
        )
        val hs = (0 until 60).map {
            Earth1to1.coarseHeightAt(it * 31, it * 47, 15)
        }
        assertTrue(hs.max() - hs.min() >= 6)
        // Base height stays smooth for roads/buildings.
        val bs = (0 until 60).map {
            Earth1to1.baseHeightAt(it * 31, it * 47, 15)
        }
        assertTrue(bs.max() - bs.min() <= 1)
        Earth1to1.clearL0ForTest()
        // Labels: nearest place always shows + pin name.
        val near = Earth1to1.nearestPlace(116.12, 24.29)
        assertEquals("梅州", near?.name)
        val labels = Earth1to1.pickLabels(
            Earth1to1.places, Earth1to1.PlaceTier.GLOBAL,
            116.12, 24.29, 0.05
        )
        assertTrue(labels.any { it.name == "梅州" })
        val map = mainFile("MapView.kt")
        assertTrue(map.contains("nearestPlace(pinLon, pinLat)"))
        val engine = mainFile("MapEngine.kt")
        assertTrue(engine.contains("Earth1to1.surfaceKind"))
        val main = mainFile("MainActivity.kt")
        assertTrue(main.contains("loadEarthCityPack()"))
    }

    @Test
    fun cityPackParseWidthHeight() {
        val tsv = "# (c) OpenStreetMap contributors, ODbL\n" +
            "R\t1\t3\t0\t-100,0;100,0\n" +
            "R\t6\t0\t1\t0,-100;0,100\n" +
            "R\t12\t2\t0\t-100,50;100,50\n" +
            "B\t1230\t-1\t6\t1\t10,10;40,10;40,40;10,40\n" +
            "B\t4560\t250\t-1\t5\t60,60;90,60;90,90;60,90\n" +
            "bad line\n"
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use {
            it.write(tsv.toByteArray(Charsets.UTF_8))
        }
        val data = EarthCity.parse(
            bos.toByteArray().inputStream()
        )
        assertEquals(3, data.roads.size)
        assertEquals(2, data.buildings.size)
        // Width tiers: trunk wide, street narrow, rail.
        assertTrue(
            EarthCity.roadWidthM(1, 0) >
                EarthCity.roadWidthM(6, 0)
        )
        assertTrue(
            EarthCity.roadWidthM(6, 0) >
                EarthCity.roadWidthM(10, 0)
        )
        assertEquals(10, EarthCity.roadWidthM(12, 2))
        assertTrue(data.roads[1].bridge)
        // Height: levels x3, surveyed tag wins, estimate.
        assertEquals(18, data.buildings[0].heightM)
        assertEquals(25, data.buildings[1].heightM)
        assertEquals(6, EarthCity.buildingHeightM(-1, -1, 2))
        // Spatial index + geometry.
        assertEquals(
            3, data.roadsNear(-16, -16, 15, 15).size
        )
        assertTrue(
            EarthCity.insideBuilding(data.buildings[0], 25, 25)
        )
        assertTrue(
            !EarthCity.insideBuilding(data.buildings[0], 5, 5)
        )
        assertTrue(
            EarthCity.roadDist(data.roads[0], 0, 3) < 3.1f
        )
        // Whole-building colour is deterministic.
        assertEquals(
            EarthCity.buildingBlock(1230L),
            EarthCity.buildingBlock(1230L)
        )
        // SHA pin rejects tampered bytes.
        assertTrue(
            !EarthPacks.verify(
                bos.toByteArray(), EarthPacks.MEIZHOU_CITY
            )
        )
        assertEquals(64, EarthPacks.MEIZHOU_CITY.sha256.length)
        assertTrue(
            EarthPacks.CATALOG.contains(EarthPacks.MEIZHOU_CITY)
        )
    }

    @Test
    fun cityIsolationAndVersion() {
        val world = mainFile("World.kt")
        // Overlay only inside the Earth chunk generator.
        assertTrue(world.contains("EarthCity.data"))
        assertTrue(world.contains("Blocks.ASPHALT"))
        val gen = world.indexOf("generateEarth1to1Chunk")
        val overlay = world.indexOf("EarthCity.data")
        assertTrue(overlay > gen)
        val main = mainFile("MainActivity.kt")
        assertTrue(main.contains("downloadEarthCityPack"))
        // Detail page has one places row + one city row.
        assertEquals(
            1, main.split("packButton.text = \"下载地名包\"").size - 1
        )
        assertTrue(main.contains("下载梅州道路建筑包"))
        val credits = repoFile("CREDITS.md").readText()
        assertTrue(credits.contains("earth_meizhou_city"))
        assertTrue(credits.contains("OpenStreetMap"))
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 660"))
        assertTrue(
            gradle.contains("versionName = \"6.509.0\"")
        )
    }
}
