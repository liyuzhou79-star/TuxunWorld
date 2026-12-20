package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

class V65050Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    @Test
    fun earthPlacesPack() {
        val tsv = "北京\t11639723\t3990750\t18960744\t1\n" +
            "梅州\t11612000\t2429000\t500000\t0\n" +
            "bad line\n" +
            "越界\t99999999\t0\t1\t0\n"
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use {
            it.write(tsv.toByteArray(Charsets.UTF_8))
        }
        val places = EarthPacks.parsePlaces(
            bos.toByteArray().inputStream()
        )
        assertEquals(2, places.size)
        assertEquals("北京", places[0].name)
        assertTrue(places[0].capital)
        assertEquals(
            Earth1to1.PlaceTier.GLOBAL, places[0].tier
        )
        assertTrue(kotlin.math.abs(places[1].lon - 116.12) < 0.001)
        // SHA pin rejects tampered bytes.
        assertTrue(!EarthPacks.verify(
            bos.toByteArray(), EarthPacks.PLACES_L1
        ))
        assertEquals(64, EarthPacks.PLACES_L1.sha256.length)
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/MainActivity.kt"
        ).readText()
        assertTrue(main.contains("downloadEarthPlacesPack"))
        assertTrue(main.contains("loadEarthPlacesPack"))
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 656"))
        assertTrue(gradle.contains("versionName = \"6.505.0\""))
    }
}
