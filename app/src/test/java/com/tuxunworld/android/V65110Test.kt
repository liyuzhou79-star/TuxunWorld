package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

class V65110Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    private fun gzipped(data: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(data) }
        return bos.toByteArray()
    }

    @Test
    fun readBoundedGridGzipInput() {
        val data = ByteArray(1000) { (it * 7 % 251).toByte() }
        val back = EarthTemplate.readBoundedGrid(
            ByteArrayInputStream(gzipped(data)), 1000)
        assertArrayEquals(data, back)
        // Short gzip input returns what arrived.
        val short = EarthTemplate.readBoundedGrid(
            ByteArrayInputStream(gzipped(data.copyOf(10))), 1000)
        assertEquals(10, short.size)
    }

    @Test
    fun readBoundedGridRawInput() {
        // AAPT-decompressed asset shape (v6.512.0 crash):
        // raw bytes, no gzip magic, must read as-is.
        val data = ByteArray(1000) { (it * 13 % 241).toByte() }
        val back = EarthTemplate.readBoundedGrid(
            ByteArrayInputStream(data), 1000)
        assertArrayEquals(data, back)
        val short = EarthTemplate.readBoundedGrid(
            ByteArrayInputStream(data.copyOf(3)), 1000)
        assertArrayEquals(data.copyOf(3), short)
        val empty = EarthTemplate.readBoundedGrid(
            ByteArrayInputStream(ByteArray(0)), 1000)
        assertEquals(0, empty.size)
        val one = EarthTemplate.readBoundedGrid(
            ByteArrayInputStream(byteArrayOf(0x1F)), 1000)
        assertArrayEquals(byteArrayOf(0x1F), one)
    }

    @Test
    fun readBoundedGridOversizedRejected() {
        val data = ByteArray(1001) { 1 }
        try {
            EarthTemplate.readBoundedGrid(
                ByteArrayInputStream(gzipped(data)), 1000)
            fail("gzip oversized must reject")
        } catch (e: IllegalArgumentException) {
            // expected
        }
        try {
            EarthTemplate.readBoundedGrid(
                ByteArrayInputStream(data), 1000)
            fail("raw oversized must reject")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun assetRenamedAndIsolationAndVersionPin() {
        // Renamed asset present, old .gz name gone,
        // content still gzip (magic 1f 8b).
        val asset = repoFile(
            "app/src/main/assets/earth/earth_l0_elev")
        assertTrue(asset.isFile)
        val head = asset.inputStream().use {
            byteArrayOf(it.read().toByte(), it.read().toByte())
        }
        assertEquals(0x1F.toByte(), head[0])
        assertEquals(0x8B.toByte(), head[1])
        assertTrue(!repoFile(
            "app/src/main/assets/earth/earth_l0_elev.gz"
        ).exists())
        // Main world never touches the template grid reader.
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/" +
                "android/World.kt").readText()
        assertTrue(!world.contains("readBoundedGrid"))
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 663"))
        assertTrue(
            gradle.contains("versionName = \"6.512.0\""))
    }
}
