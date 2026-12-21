package com.tuxunworld.android

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * v6.512.0: Earth map never blank, black city/road
 * fabric everywhere, real place names.
 */
class V65120Test {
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
        val l0 = repoFile(
            "app/src/main/assets/earth/earth_l0_elev"
        )
        l0.inputStream().use { Earth1to1.loadL0(it) }
        val places = repoFile(
            "app/src/main/assets/earth/earth_places"
        )
        Earth1to1.packPlaces = places.inputStream().use {
            EarthPacks.parsePlaces(it)
        }
        EarthUrban.clearForTest()
    }

    @After
    fun clearEarthData() {
        Earth1to1.packPlaces = emptyList()
        EarthUrban.clearForTest()
        Earth1to1.clearL0ForTest()
    }

    private fun landFraction(
        level: Int, centreLon: Double, centreLat: Double,
        px: Int = 128
    ): Double {
        val cx = Earth1to1.localXOfLon(centreLon)
        val cz = Earth1to1.localZOfLat(centreLat)
        val tx = EarthTiles.tileOf(level, cx)
        val tz = EarthTiles.tileOf(level, cz)
        val out = IntArray(px * px)
        EarthTiles.renderTile(level, tx, tz, out, px)
        var land = 0
        for (c in out) {
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            // Sea gradient is always b > g > r.
            if (!(b > g && g > r)) land++
        }
        return land.toDouble() / out.size
    }

    @Test
    fun tilesHaveLandParisMeizhouGlobal() {
        // Paris at the screenshot zoom (level 5).
        assertTrue(
            "paris land",
            landFraction(5, 2.35, 48.86) > 0.5
        )
        assertTrue(
            "meizhou land",
            landFraction(5, 116.12, 24.29) > 0.5
        )
        // Global tile: sea and land both present.
        val global = landFraction(-2, 20.0, 20.0)
        assertTrue("global land $global", global in 0.05..0.95)
        // Coarse fallback tile (64px) also has land.
        assertTrue(
            "paris coarse",
            landFraction(5, 2.35, 48.86, 64) > 0.5
        )
    }

    @Test
    fun tileKeyRoundTripNegative() {
        for ((level, tx, tz) in listOf(
            Triple(-3, 0, -35),
            Triple(5, 350, -35),
            Triple(14, 262143, -24000),
            Triple(0, 5, 5)
        )) {
            val k = EarthTiles.key(level, tx, tz)
            assertEquals(level, EarthTiles.keyLevel(k))
            assertEquals(tx, EarthTiles.keyTx(k))
            assertEquals(tz, EarthTiles.keyTz(k))
        }
        // No collision between negative/positive rows.
        assertTrue(
            EarthTiles.key(5, 10, -1) !=
                EarthTiles.key(5, 10, 1)
        )
    }

    @Test
    fun placesShipInApk() {
        val f = repoFile(
            "app/src/main/assets/earth/earth_places"
        )
        assertTrue(f.exists())
        val head = f.inputStream().use {
            byteArrayOf(
                it.read().toByte(), it.read().toByte()
            )
        }
        assertEquals(0x1F.toByte(), head[0])
        assertEquals(0x8B.toByte(), head[1])
        assertTrue(Earth1to1.packPlaces.size >= 34298)
    }

    @Test
    fun labelsParisGlobalMeizhou() {
        // Screenshot scale: ~353 km across, REGION tier.
        val paris = Earth1to1.pickLabels(
            Earth1to1.places, Earth1to1.PlaceTier.REGION,
            2.35, 48.86, 3.17
        )
        assertTrue(
            "paris labels ${paris.map { it.name }}",
            paris.size > 5 &&
                paris.any { it.name == "巴黎" }
        )
        val global = Earth1to1.pickLabels(
            Earth1to1.places, Earth1to1.PlaceTier.GLOBAL,
            0.0, 20.0, 360.0
        )
        assertTrue("global labels", global.size > 10)
        val meizhou = Earth1to1.pickLabels(
            Earth1to1.places, Earth1to1.PlaceTier.TOWN,
            116.12, 24.29, 0.9
        )
        assertTrue(
            "meizhou labels ${meizhou.map { it.name }}",
            meizhou.any { it.name == "梅州" } &&
                meizhou.size > 1
        )
    }

    @Test
    fun urbanFabricParisOceanDeterministic() {
        val px = Earth1to1.localXOfLon(2.35).toInt()
        val pz = Earth1to1.localZOfLat(48.86).toInt()
        val baseX = px - Math.floorMod(px, 16)
        val baseZ = pz - Math.floorMod(pz, 16)
        // A few chunks around the centre: buildings
        // and roads must both appear (pure black).
        var buildings = 0
        var roads = 0
        for (cz in -2..2) {
            for (cx in -2..2) {
                val kind = IntArray(256)
                val height = IntArray(256)
                EarthUrban.stampChunk(
                    baseX + cx * 16, baseZ + cz * 16, 16,
                    { _, _ -> 35f }, kind, height
                )
                buildings += kind.count {
                    it == EarthUrban.BUILDING
                }
                roads += kind.count {
                    it == EarthUrban.ROAD
                }
            }
        }
        assertTrue("paris buildings $buildings", buildings > 0)
        assertTrue("paris roads $roads", roads > 0)
        // Mid-Pacific: no city, no road.
        val ox = Earth1to1.localXOfLon(-150.0).toInt()
        val oz = Earth1to1.localZOfLat(0.0).toInt()
        val okind = IntArray(256)
        EarthUrban.stampChunk(
            ox, oz, 16, { _, _ -> -4000f },
            okind, IntArray(256)
        )
        assertTrue(okind.all { it == EarthUrban.NONE })
        // Deterministic: same chunk, same stamps.
        val k1 = IntArray(256); val h1 = IntArray(256)
        val k2 = IntArray(256); val h2 = IntArray(256)
        EarthUrban.stampChunk(
            baseX, baseZ, 16, { _, _ -> 35f }, k1, h1
        )
        EarthUrban.stampChunk(
            baseX, baseZ, 16, { _, _ -> 35f }, k2, h2
        )
        assertTrue(k1.contentEquals(k2))
        assertTrue(h1.contentEquals(h2))
        // Meizhou real-pack buildings are pure black.
        assertEquals(
            Blocks.ASPHALT, EarthCity.buildingBlock(12345L)
        )
    }

    @Test
    fun realPlaceNames() {
        val px = Earth1to1.localXOfLon(2.35).toInt()
        val pz = Earth1to1.localZOfLat(48.86).toInt()
        assertEquals(
            "巴黎",
            EarthUrban.placeLabelAt(px, pz, "平原", 35f)
        )
        assertEquals(
            "梅州",
            EarthUrban.placeLabelAt(0, 0, "平原", 90f)
        )
        val ox = Earth1to1.localXOfLon(-150.0).toInt()
        val oz = Earth1to1.localZOfLat(0.0).toInt()
        val ocean = EarthUrban.placeLabelAt(
            ox, oz, "平原", -4000f
        )
        assertTrue("ocean $ocean", ocean.contains("海洋"))
        // Outside a city: name + terrain, never bare.
        val outside = EarthUrban.placeLabelAt(
            px + 30000, pz, "平原", 35f
        )
        assertTrue(
            "outside $outside",
            outside.contains("附近") &&
                outside.contains("平原")
        )
    }

    @Test
    fun wiringAndVersion() {
        fun main(name: String) = repoFile(
            "app/src/main/java/com/tuxunworld/android/$name"
        ).readText()
        assertTrue(
            main("MapView.kt").contains("drawCoarseEarthTile")
        )
        assertTrue(
            main("MapView.kt")
                .contains("drawEarthUrbanOverlay")
        )
        assertTrue(
            main("World.kt").contains("EarthUrban.stampChunk")
        )
        assertTrue(
            main("MainActivity.kt")
                .contains("earth/earth_places")
        )
        assertTrue(
            main("HudView.kt")
                .contains("EarthUrban.placeLabelAt")
        )
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 664"))
        assertTrue(gradle.contains("6.513.0"))
    }
}
