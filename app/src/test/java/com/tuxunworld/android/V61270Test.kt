package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.127.0 drop-shadow ground cache. */
class V61270Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun staleVerdict() {
        // First frame (cache unset) scans.
        assertTrue(Perf.dropShadowStale(
            5, 7, 64, Int.MIN_VALUE, Int.MIN_VALUE,
            Int.MIN_VALUE, 0f, -1f))
        // Same cell/height, fresh cache: reuse.
        assertFalse(Perf.dropShadowStale(
            5, 7, 64, 5, 7, 64, 1.10f, 1.0f))
        // Crossed a cell: rescan.
        assertTrue(Perf.dropShadowStale(
            6, 7, 64, 5, 7, 64, 1.10f, 1.0f))
        assertTrue(Perf.dropShadowStale(
            5, 8, 64, 5, 7, 64, 1.10f, 1.0f))
        // Fell across a block: rescan.
        assertTrue(Perf.dropShadowStale(
            5, 7, 63, 5, 7, 64, 1.10f, 1.0f))
        // Cache aged out (block dug away under a
        // resting drop): rescan at 0.25s.
        assertTrue(Perf.dropShadowStale(
            5, 7, 64, 5, 7, 64, 1.25f, 1.0f))
        assertFalse(Perf.dropShadowStale(
            5, 7, 64, 5, 7, 64, 1.24f, 1.0f))
    }

    @Test
    fun wiringAndVersion() {
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/" +
                "android/Renderer.kt").readText()
        assertTrue(renderer.contains("dropShadowStale"))
        assertTrue(renderer.contains("shadowGroundY"))
        assertTrue(renderer.contains(
            "val groundY = d.shadowGroundY"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 580"))
        assertTrue(gradle.contains(
            "versionName = \"6.429.0\""))
    }
}
