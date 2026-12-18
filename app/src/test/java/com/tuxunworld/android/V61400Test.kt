package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61400Test {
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
    fun skyIslandClearanceAndSampling() {
        // Pure clearance rules: 45..70 over the
        // highest ground, never past the ceiling,
        // so an 800-900 snow peak gets the same
        // floating gap as a plain.
        assertEquals(45, SkyIsland.clearance(0f))
        assertEquals(70, SkyIsland.clearance(0.999f))
        assertEquals(18, SkyIsland.radius(0f))
        assertEquals(30, SkyIsland.radius(0.999f))
        assertEquals(905, SkyIsland.topFor(850, 55, 992))
        assertEquals(-1, SkyIsland.topFor(950, 70, 992))
        assertTrue(
            SkyIsland.thickness(0f, 24) >
                SkyIsland.thickness(23f, 24)
        )
        assertEquals(0, SkyIsland.thickness(25f, 24))
        // Sampling: islands exist in new worlds,
        // tops respect the ceiling, old generator
        // has none.
        var found = 0
        var regions = 0
        for (seed in longArrayOf(650650L, 20261216L)) {
            val w = World(
                seed, generatorVersion = 65,
                exaggerated = true
            )
            val old = World(
                seed, generatorVersion = 39,
                exaggerated = true
            )
            for (rz in -6..6) for (rx in -6..6) {
                regions++
                assertTrue(
                    old.skyIslandCenter(rx, rz) == null
                )
                val c = w.skyIslandCenter(rx, rz)
                    ?: continue
                found++
                assertTrue(c[1] <= 1024 - 32)
                assertTrue(
                    c[3] in SkyIsland.MIN_RADIUS..
                        SkyIsland.MAX_RADIUS
                )
                // Clearance over sampled ground.
                var maxGround = Int.MIN_VALUE
                var gz = c[2] - c[3]
                while (gz <= c[2] + c[3]) {
                    var gx = c[0] - c[3]
                    while (gx <= c[0] + c[3]) {
                        val h = w.terrainHeight(gx, gz) -
                            w.yOffset
                        if (h > maxGround) maxGround = h
                        gx += 4
                    }
                    gz += 4
                }
                val gap = c[1] - maxGround
                assertTrue(
                    "gap=$gap",
                    gap in SkyIsland.MIN_CLEARANCE..
                        SkyIsland.MAX_CLEARANCE
                )
            }
        }
        println("V61400 islands $found/$regions")
        assertTrue("found=$found", found >= 20)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 531"))
        assertTrue(gradle.contains(
            "versionName = \"6.380.0\""))
    }
}
