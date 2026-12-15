package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v4.4.0: animal front faces, true bird flight and
 * the map UI redo (solid dot markers, building legend
 * filters, distribution highlight by parent biome,
 * span gating and buffered rendering caps).
 */
class V440Test {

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
    fun everySpeciesHasFrontFace() {
        for (kind in 0 until Animals.KIND_COUNT) {
            val f = Animals.faceFor(kind)
            assertTrue("kind $kind headY", f.headY in 0.1f..1.1f)
            assertTrue("kind $kind headZ", f.headZ > 0.2f)
            assertTrue(
                "kind $kind eyes inside head",
                f.eyeDx + f.eyeSize <= f.headHalfW + 0.02f
            )
            assertTrue("kind $kind nose", f.noseW > 0.03f)
            assertTrue("kind $kind muzzle", f.muzzle >= 0.03f)
        }
        // Distinct noses: beaks vs muzzles vs panda nose.
        assertTrue(
            Animals.faceFor(Animals.BIRD).muzzle >
                Animals.faceFor(Animals.SHEEP).muzzle
        )
        assertTrue(
            Animals.faceFor(Animals.RAINFOREST_TOUCAN).muzzle >
                Animals.faceFor(Animals.BIRD).muzzle
        )
        val renderer = src("Renderer.kt")
        assertTrue(renderer.contains("Animals.faceFor"))
    }

    @Test
    fun birdFlightStateMachine() {
        assertEquals(
            BirdFlight.TAKEOFF,
            BirdFlight.nextState(BirdFlight.PERCH, false)
        )
        assertEquals(
            BirdFlight.CIRCLE,
            BirdFlight.nextState(BirdFlight.TAKEOFF, false)
        )
        assertEquals(
            BirdFlight.LAND,
            BirdFlight.nextState(BirdFlight.TAKEOFF, true)
        )
        assertEquals(
            BirdFlight.LAND,
            BirdFlight.nextState(BirdFlight.CIRCLE, false)
        )
        assertEquals(
            BirdFlight.PERCH,
            BirdFlight.nextState(BirdFlight.LAND, false)
        )
        // Takeoff climbs, circle holds altitude, landing
        // descends, airborne never sinks into ground.
        assertTrue(
            BirdFlight.verticalSpeed(
                BirdFlight.TAKEOFF, 70f, 82f, 64f
            ) > 2f
        )
        assertTrue(
            BirdFlight.verticalSpeed(
                BirdFlight.CIRCLE, 82f, 82f, 64f
            ) == 0f
        )
        assertTrue(
            BirdFlight.verticalSpeed(
                BirdFlight.LAND, 80f, 64f, 64f
            ) < 0f
        )
        assertTrue(
            BirdFlight.verticalSpeed(
                BirdFlight.CIRCLE, 64.5f, 60f, 64f
            ) > 2f
        )
        // Wings: fast/strong takeoff, glide circle.
        assertTrue(
            BirdFlight.wingRate(BirdFlight.TAKEOFF) >
                BirdFlight.wingRate(BirdFlight.CIRCLE)
        )
        assertTrue(
            BirdFlight.wingAmp(BirdFlight.TAKEOFF) >
                BirdFlight.wingAmp(BirdFlight.CIRCLE)
        )
        assertTrue(BirdFlight.unstickVy(BirdFlight.CIRCLE) > 3f)
        assertTrue(Animals.isFlyer(Animals.BIRD))
        assertTrue(Animals.isFlyer(Animals.CANYON_SWIFT))
        assertTrue(Animals.isFlutterer(Animals.CHICKEN))
        assertTrue(!Animals.isFlyer(Animals.SHEEP))
        val renderer = src("Renderer.kt")
        assertTrue(renderer.contains("BirdFlight.verticalSpeed"))
        assertTrue(renderer.contains("unstickVy"))
    }

    @Test
    fun mapMarkersDotsFiltersSpan() {
        assertTrue(MapMarkers.buildingsVisible(4096f))
        assertTrue(MapMarkers.buildingsVisible(30000f))
        assertTrue(!MapMarkers.buildingsVisible(30001f))
        // Dot radius clamped at both zoom ends.
        assertTrue(MapMarkers.dotRadiusDp(0.05f, false) >= 3.5f)
        assertTrue(MapMarkers.dotRadiusDp(3.2f, false) <= 7f)
        assertTrue(MapMarkers.dotRadiusDp(3.2f, true) <= 9f)
        assertTrue(
            MapMarkers.dotRadiusDp(0.55f, true) >
                MapMarkers.dotRadiusDp(0.55f, false)
        )
        // Building table: village, mansion, watchtower
        // with distinct colours, watchtower red.
        assertEquals(3, MapMarkers.BUILDINGS.size)
        val colors = MapMarkers.BUILDINGS.map { it.second }
        assertEquals(3, colors.toSet().size)
        assertEquals(
            MapMarkers.WATCHTOWER_COLOR,
            MapMarkers.BUILDINGS[2].second
        )
        val map = src("MapView.kt")
        assertFalse(map.contains("drawWatchtowerMarkers"))
        assertFalse(map.contains("buildingsVisible(width"))
        assertFalse(map.contains("highlightBiome"))
        assertTrue(src("MapEngine.kt").contains("parentBiomeOf"))
    }

    @Test
    fun highlightParentBiomeRules() {
        val w = World(440440L, generatorVersion = 17)
        var plateauDerived = 0
        var checked = 0
        var x = -3000
        while (x <= 3000) {
            var z = -3000
            while (z <= 3000) {
                val parent = w.parentBiomeAt(x, z)
                val display = w.displayBiomeAt(x, z)
                if (w.isPlateau(x, z) &&
                    display != Survival.Biome.MEADOW &&
                    display != Survival.Biome.SNOW &&
                    display != Survival.Biome.DESERT &&
                    !w.abstractStacked(x, z)
                ) {
                    // Derived inside plateau belongs to
                    // the plateau parent, not itself.
                    assertEquals(
                        Survival.Biome.MEADOW, parent
                    )
                    plateauDerived++
                }
                checked++
                z += 61
            }
            x += 61
        }
        assertTrue(checked > 5000)
        println("V440 plateauDerived=$plateauDerived")
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 162"))
        assertTrue(gradle.contains("versionName = \"6.11.0\""))
    }
}
