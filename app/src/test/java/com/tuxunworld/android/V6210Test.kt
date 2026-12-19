package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPOutputStream

/** v6.21.0 ring-5 footway on-demand pack. */
class V6210Test {

    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path), File("../$path"), File("repo/$path"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" + path
            )
        )
        return candidates.first { it.exists() }
    }

    /** Synthetic roads-only TWBJ pack, gzipped. */
    private fun packBytes(): ByteArray {
        val buf = ByteBuffer.allocate(4096)
            .order(ByteOrder.LITTLE_ENDIAN)
        buf.put("TWBJ".toByteArray())
        buf.put(1)
        buf.putInt(1) // names
        buf.putShort(0)
        buf.putInt(0) // buildings
        buf.putInt(2) // roads
        // Footway segment far from the synthetic road.
        buf.putShort(500); buf.putShort(500)
        buf.putShort(700); buf.putShort(500)
        buf.put(6); buf.put(9); buf.putShort(0)
        buf.putShort(500); buf.putShort(560)
        buf.putShort(700); buf.putShort(560)
        buf.put(6); buf.put(10); buf.putShort(0)
        buf.putInt(0) // areas
        buf.putInt(0) // pois
        val raw = ByteArray(buf.position())
        buf.flip(); buf.get(raw)
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(raw) }
        return out.toByteArray()
    }

    @Test
    fun extraRoadsMergeOnce() {
        BeijingTemplate.injectForTest()
        try {
            assertFalse(BeijingTemplate.extraRoadsLoaded)
            assertEquals(
                BeijingTemplate.GRASS,
                BeijingTemplate.columnAt(600, 500, 1f).kind
            )
            val before = BeijingTemplate.roadCount
            val added = BeijingTemplate.loadExtraRoads(
                ByteArrayInputStream(packBytes())
            )
            assertEquals(2, added)
            assertTrue(BeijingTemplate.extraRoadsLoaded)
            assertEquals(before + 2, BeijingTemplate.roadCount)
            assertEquals(
                BeijingTemplate.ROAD,
                BeijingTemplate.columnAt(600, 500, 1f).kind
            )
            assertEquals(
                9,
                BeijingTemplate.columnAt(600, 500, 1f)
                    .roadClass
            )
            // Second merge without reload adds nothing.
            assertEquals(
                0,
                BeijingTemplate.loadExtraRoads(
                    ByteArrayInputStream(packBytes())
                )
            )
            assertEquals(before + 2, BeijingTemplate.roadCount)
        } finally {
            BeijingTemplate.clearForTest()
        }
        assertFalse(BeijingTemplate.extraRoadsLoaded)
    }

    @Test
    fun packConstantsAndWiring() {
        assertTrue(
            BeijingTemplate.FOOTWAY_PACK_URL.endsWith(
                "/v6.21.0/beijing_ring5_footway"
            )
        )
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt"
        ).readText()
        assertTrue(main.contains("downloadFootwayPack"))
        assertTrue(main.contains("mergeFootwayPack"))
        assertTrue(main.contains("下载步道包"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 606"))
        assertTrue(gradle.contains("versionName = \"6.455.0\""))
    }
}
