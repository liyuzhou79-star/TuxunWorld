package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v4.8.0 device-feedback seven, root fixes: edit
 * remesh fast lane, missing-neighbour stone borders
 * (x-ray), near/heading loading priority, map
 * highlight invalidation, full village label,
 * restrained map UI, three-building filter wiring.
 */
class V480Test {

    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path),
            File("../$path"),
            File("repo/$path"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" + path
            )
        )
        return candidates.first { it.exists() }
    }

    private fun src(name: String): String = repoFile(
        "app/src/main/java/com/tuxunworld/android/$name"
    ).readText()

    @Test
    fun missingNeighbourBorderIsStoneNotAir() {
        val lone = World(480480L, generatorVersion = 20)
        lone.ensureChunk(3, 3)
        val snap = lone.chunkFlatSnapshot(3, 3)!!
        try {
            for (y in listOf(0, 10, snap.topY)) {
                assertEquals(
                    Blocks.STONE, snap.getLocal(-1, y, 3)
                )
                assertEquals(
                    Blocks.STONE, snap.getLocal(16, y, 3)
                )
                assertEquals(
                    Blocks.STONE, snap.getLocal(3, y, -1)
                )
                assertEquals(
                    Blocks.STONE, snap.getLocal(3, y, 16)
                )
                assertEquals(
                    Blocks.STONE, snap.getLocal(-1, y, -1)
                )
            }
        } finally {
            snap.release()
        }
        // Deep bands: near ground never strips.
        assertFalse(
            ChunkPipeline.deepDeferred(26, 26, false, 6f)
        )
        assertFalse(
            ChunkPipeline.deepDeferred(26, 26, false, 1.6f)
        )
        assertTrue(
            ChunkPipeline.deepDeferred(26, 26, false, 20f)
        )
    }

    @Test
    fun nearAndHeadingPriority() {
        // Face chunks beat distant work even when not
        // flagged urgent.
        assertTrue(
            ChunkPipeline.priority(2, urgent = false) <
                ChunkPipeline.priority(9, urgent = false)
        )
        assertTrue(
            ChunkPipeline.priority(0, urgent = false) <
                ChunkPipeline.priority(20, urgent = false)
        )
        // Heading tilt: ahead before behind at the
        // same distance, by a full band.
        val ahead = ChunkPipeline.priority(
            12, urgent = false, aheadDot = 1f
        )
        val behind = ChunkPipeline.priority(
            12, urgent = false, aheadDot = -1f
        )
        val side = ChunkPipeline.priority(
            12, urgent = false, aheadDot = 0f
        )
        assertTrue(ahead < side)
        assertTrue(side < behind)
        assertTrue(behind - ahead >= 16)
        // Urgent edits still beat everything.
        assertTrue(
            ChunkPipeline.priority(
                1, urgent = true, aheadDot = -1f
            ) < ahead
        )
    }

    @Test
    fun editFastLaneWiring() {
        val r = src("Renderer.kt")
        assertTrue(r.contains("urgentExecutor"))
        assertTrue(r.contains("urgentMeshResults"))
        assertTrue(
            r.contains(
                "urgentMeshResults.poll()\n" +
                    "                ?: meshResults.poll()"
            )
        )
        assertTrue(r.contains("editLagMs="))
        assertTrue(r.contains("urgentExecutor.execute"))
    }

    @Test
    fun mapHighlightLabelFilterWiring() {
        val m = src("MapView.kt")
        // v6.4.0: highlight is an overlay mask over
        // the sampled grid (sea + old generators
        // included by the sampler), never baked into
        // the base bitmap, so no render can cover it.
        assertFalse(m.contains("rebuildHighlightMask()"))
        assertFalse(m.contains("highlightBitmap"))
        assertTrue(
            src("MapEngine.kt").contains("fun highlightMask(")
        )
        // Full village name, drawn beside the dot.
        assertFalse(m.contains("\"村庄\""))
        assertFalse(m.contains(", \"村\")"))
        assertFalse(m.contains("label.isNotEmpty()"))
        // No capsule button.
        assertFalse(m.contains("btn.height() / 2f"))
        // Filter table is exactly the three buildings,
        // solid dots share the marker colours.
        assertEquals(3, MapMarkers.BUILDINGS.size)
        assertEquals(
            listOf("村庄", "林间大宅", "瞭望塔"),
            MapMarkers.BUILDINGS.map { it.first }
        )
        assertEquals(
            MapMarkers.VILLAGE_COLOR,
            MapMarkers.BUILDINGS[0].second
        )
        assertEquals(
            MapMarkers.MANSION_COLOR,
            MapMarkers.BUILDINGS[1].second
        )
        assertEquals(
            MapMarkers.WATCHTOWER_COLOR,
            MapMarkers.BUILDINGS[2].second
        )
        // Span hide + explored/near pure gates.
        assertTrue(MapMarkers.buildingsVisible(4096f))
        assertFalse(MapMarkers.buildingsVisible(30001f))
        assertTrue(
            MapMarkers.mansionVisible(
                true, 20, false, 9999.0, true
            )
        )
        assertFalse(
            MapMarkers.mansionVisible(
                false, 20, false, 10.0, true
            )
        )
        assertTrue(MapMarkers.villageVisible(true, false))
        assertFalse(MapMarkers.villageVisible(false, false))
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 162"))
        assertTrue(gradle.contains("versionName = \"6.11.0\""))
    }
}
