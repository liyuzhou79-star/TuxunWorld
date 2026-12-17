package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.27.0 Template map building height colours. */
class V6270Test {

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

    private fun lum(c: Int): Int {
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        return (r * 3 + g * 6 + b) / 10
    }

    @Test
    fun heightRampDistinguishesSupertalls() {
        val heights = listOf(5, 20, 50, 100, 200, 255)
        val colors = heights.map {
            BeijingTemplate.buildingMapColor(it, 0, 0)
        }
        // Every band a different colour, luminance
        // strictly falling with height: no saturation
        // plateau above 62 m like the old linear shade.
        assertEquals(colors.size, colors.toSet().size)
        for (i in 1 until colors.size) {
            assertTrue(
                "lum ${heights[i]}",
                lum(colors[i]) < lum(colors[i - 1])
            )
        }
        // Alpha always opaque.
        for (c in colors) {
            assertEquals(0xFF, (c ushr 24) and 0xFF)
        }
    }

    @Test
    fun ancientAndLandmarkDistinct() {
        val plain = BeijingTemplate.buildingMapColor(20, 0, 0)
        val ancient =
            BeijingTemplate.buildingMapColor(20, 7, 0)
        assertTrue(plain != ancient)
        // Ancient ramp also darkens with height.
        assertTrue(
            lum(BeijingTemplate.buildingMapColor(60, 7, 0)) <
                lum(ancient)
        )
        // Landmark gold blend pops at the same height.
        val landmark = BeijingTemplate.buildingMapColor(
            255, 6, BeijingTemplate.LM_SH_TOWER
        )
        val supertall =
            BeijingTemplate.buildingMapColor(255, 6, 0)
        assertTrue(landmark != supertall)
        assertTrue(
            ((landmark shr 16) and 0xFF) >
                ((supertall shr 16) and 0xFF)
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val tpl = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "BeijingTemplate.kt"
        ).readText()
        assertTrue(tpl.contains("fun buildingMapColor"))
        assertTrue(tpl.contains("col.landmark"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 355"))
        assertTrue(gradle.contains("versionName = \"6.204.0\""))
    }
}
