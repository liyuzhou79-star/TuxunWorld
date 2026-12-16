package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.20.0 template generation performance. */
class V6200Test {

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

    @Test
    fun neighborTableSemantics() {
        val b = BeijingTemplate.BUILDING
        val r = BeijingTemplate.ROAD
        val g = BeijingTemplate.GRASS
        // Interior building column: not edge, no road.
        assertFalse(
            BeijingTemplate.edgeOf(intArrayOf(b, b, b, b), b)
        )
        assertFalse(
            BeijingTemplate.touchesRoadOf(
                intArrayOf(b, b, b, b)
            )
        )
        // Edge against grass, not a shopfront.
        assertTrue(
            BeijingTemplate.edgeOf(intArrayOf(b, g, b, b), b)
        )
        assertFalse(
            BeijingTemplate.touchesRoadOf(
                intArrayOf(b, g, b, b)
            )
        )
        // Edge against road: shopfront.
        assertTrue(
            BeijingTemplate.edgeOf(intArrayOf(r, b, b, b), b)
        )
        assertTrue(
            BeijingTemplate.touchesRoadOf(
                intArrayOf(r, b, b, b)
            )
        )
        // Water shoreline uses the same table.
        val w = BeijingTemplate.WATER
        assertTrue(
            BeijingTemplate.edgeOf(intArrayOf(w, w, g, w), w)
        )
        assertFalse(
            BeijingTemplate.edgeOf(intArrayOf(w, w, w, w), w)
        )
    }

    @Test
    fun neighborKindsMatchesOldFunctions() {
        BeijingTemplate.injectForTest()
        try {
            // Synthetic building spans -20..20, road z~60.
            for ((x, z) in listOf(
                0 to 0, 20 to 0, 21 to 0, 0 to 33, 0 to 60
            )) {
                val kinds = BeijingTemplate.neighborKinds(
                    x, z, 1f
                )
                assertEquals(4, kinds.size)
                assertEquals(
                    BeijingTemplate.isEdge(
                        x, z, 1f, BeijingTemplate.BUILDING
                    ),
                    BeijingTemplate.edgeOf(
                        kinds, BeijingTemplate.BUILDING
                    )
                )
                assertEquals(
                    BeijingTemplate.touchesRoad(x, z, 1f),
                    BeijingTemplate.touchesRoadOf(kinds)
                )
            }
        } finally {
            BeijingTemplate.clearForTest()
        }
    }

    @Test
    fun heightForCodeEquivalence() {
        for (code in 0..12) {
            for (m in listOf(-100f, 0f, 50f, 300f, 1200f)) {
                val h = EarthTemplate.heightForCode(code, m)
                when (code) {
                    10 -> assertEquals(
                        EarthTemplate.riverBedHeight(m), h
                    )
                    9 -> assertEquals(
                        EarthTemplate.lakeBedHeight(m), h
                    )
                    5 -> if (m > 0f) assertEquals(
                        EarthTemplate.landHeight(m) + 6, h
                    )
                }
            }
        }
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("neighborKinds"))
        assertTrue(world.contains("heightAtCode"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 275"))
        assertTrue(gradle.contains("versionName = \"6.124.0\""))
    }
}
