package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61410Test {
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

    @Test
    fun mapSharpness() {
        // Hillshade span is wide: NW slope bright,
        // SE slope dark, high ground brighter.
        val bright = MapEngine.hillshade(60, 68, 68, 15, 8)
        val dark = MapEngine.hillshade(68, 60, 60, 15, 8)
        assertTrue("bright=$bright dark=$dark",
            bright - dark > 0.3f)
        val high = MapEngine.hillshade(105, 105, 105, 15, 8)
        val low = MapEngine.hillshade(16, 16, 16, 15, 8)
        assertTrue(high - low > 0.2f)
        // Vivid pushes channels apart.
        fun spread(c: Int): Int {
            val v = listOf(
                (c shr 16) and 0xFF,
                (c shr 8) and 0xFF, c and 0xFF
            )
            return v.max() - v.min()
        }
        val raw = 0xFF6FA84A.toInt()
        assertTrue(spread(MapEngine.vivid(raw)) >
            spread(raw) + 10)
        // Finer cells at the same scale, budget cap
        // still bounds the grid when zoomed far out.
        val cell = MapEngine.cellFor(0.25f, 1080, 2400,
            1.6f, 4000000)
        assertTrue("cell=$cell", cell <= 8)
        val far = MapEngine.cellFor(0.01f, 1080, 2400,
            1.6f, 400000)
        val cols = 1080 / 0.01f * 1.6f / far
        val rows = 2400 / 0.01f * 1.6f / far
        assertTrue(cols * rows <= 400000f * 1.05f)
        // Sharp pixels + contour in source.
        val view = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MapView.kt"
        ).readText()
        assertTrue(view.contains("isFilterBitmap = false"))
        val engine = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MapEngine.kt"
        ).readText()
        assertTrue(engine.contains("Contour line"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 531"))
        assertTrue(gradle.contains(
            "versionName = \"6.380.0\""))
    }
}
