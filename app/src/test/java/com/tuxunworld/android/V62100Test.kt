package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

class V62100Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    private fun gz(data: ByteArray): ByteArrayInputStream {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(data) }
        return ByteArrayInputStream(bos.toByteArray())
    }

    @Test
    fun boundedGridRead() {
        val exact = byteArrayOf(1, 2, 3, 4)
        assertArrayEquals(
            exact,
            EarthTemplate.readBoundedGrid(gz(exact), 4)
        )
        assertArrayEquals(
            byteArrayOf(1, 2),
            EarthTemplate.readBoundedGrid(
                gz(byteArrayOf(1, 2)), 4
            )
        )
        try {
            EarthTemplate.readBoundedGrid(
                gz(byteArrayOf(1, 2, 3, 4, 5)), 4
            )
            fail("oversized grid accepted")
        } catch (e: IllegalArgumentException) {
            assertTrue(
                e.message!!.contains("oversized")
            )
        }
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 361"))
        assertTrue(gradle.contains(
            "versionName = \"6.210.0\""))
    }
}
