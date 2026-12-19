package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61390Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(
            System.getProperty("user.dir")
        )
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    private fun countVillages(gen: Int): Int {
        var n = 0
        for (seed in longArrayOf(650650L, 20261216L)) {
            val w = World(
                seed, generatorVersion = gen,
                exaggerated = true
            )
            for (rz in -20..20) for (rx in -20..20) {
                if (w.villageCenter(rx, rz) != null) n++
            }
        }
        return n
    }

    private fun countMansions(gen: Int): Int {
        var n = 0
        for (seed in longArrayOf(650650L, 20261216L)) {
            val w = World(
                seed, generatorVersion = gen,
                exaggerated = true
            )
            for (rz in -10..10) for (rx in -10..10) {
                if (w.mansionCenter(rx, rz) != null) n++
            }
        }
        return n
    }

    @Test
    fun villageMarkersSameRangeAndRates() {
        // Marker scan stride bounds the work at the
        // full 30000 span and never hides villages.
        assertTrue(MapMarkers.buildingsVisible(30000f))
        val stride = MapMarkers.scanStride(30000f, 160)
        val across = 30000 / 160 + 3
        assertTrue(stride >= 2)
        assertTrue(
            (across / stride) * (across / stride) <= 3600
        )
        assertEquals(1, MapMarkers.scanStride(2000f, 160))
        val map = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MapView.kt"
        ).readText()
        assertTrue(!map.contains("span <= 8000f"))
        // Rates: villages about 5% fewer, mansions
        // clearly more (generator v39, new saves).
        val vOld = countVillages(38)
        val vNew = countVillages(39)
        println("V61390 villages old=$vOld new=$vNew")
        assertTrue("vOld=$vOld vNew=$vNew", vNew < vOld)
        assertTrue(
            "vOld=$vOld vNew=$vNew",
            vNew > vOld * 0.82f
        )
        val mOld = countMansions(38)
        val mNew = countMansions(39)
        println("V61390 mansions old=$mOld new=$mNew")
        assertTrue(
            "mOld=$mOld mNew=$mNew",
            mNew > mOld * 1.3f
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 573"))
        assertTrue(gradle.contains(
            "versionName = \"6.422.0\""))
    }
}
