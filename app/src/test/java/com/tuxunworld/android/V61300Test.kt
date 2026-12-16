package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.130.0 resting-drop sleep guards. */
class V61300Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun restingVerdicts() {
        // Landed, still, fresh check: sleep.
        assertTrue(Perf.dropResting(0f, 0f, 0f, 10f, 9.9f))
        // Stale check: wake and recheck the ground.
        assertFalse(Perf.dropResting(0f, 0f, 0f, 10f, 9.7f))
        // Never landed: awake.
        assertFalse(Perf.dropResting(0f, 0f, 0f, 10f, -1f))
        // Falling or sliding: awake.
        assertFalse(Perf.dropResting(0f, -1f, 0f, 10f, 9.9f))
        assertFalse(Perf.dropResting(0.5f, 0f, 0f, 10f, 9.9f))
        // Basalt recipe withdrawn: block id 118 is the
        // iron-pick item id, recipes stay at 105.
        assertEquals(105, Crafting.RECIPES.size)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 282"))
        assertTrue(gradle.contains(
            "versionName = \"6.131.0\""))
    }
}
