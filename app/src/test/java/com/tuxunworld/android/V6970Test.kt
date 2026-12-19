package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.97.0 far respawn/marker Double. */
class V6970Test {
    @Test
    fun farRespawnMarkerExactRoundTrip() {
        val meta = SaveMeta(
            respawnXD = 9999999.5, respawnZD = -9999998.5,
            mapMarkerXD = 9999997.0, mapMarkerZD = -9999996.0
        )
        val back = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals(9999999.5, back.respawnXD, 0.0)
        assertEquals(-9999998.5, back.respawnZD, 0.0)
        assertEquals(9999997.0, back.mapMarkerXD, 0.0)
        assertEquals(-9999996.0, back.mapMarkerZD, 0.0)
        // Old save without Double keys falls back to NaN.
        val old = SaveStore.decodeMeta("respawnX=12.5\n")
        assertTrue(old.respawnXD.isNaN())
        assertEquals(12.5f, old.respawnX)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = listOf(
            File("app/build.gradle.kts"),
            File("../app/build.gradle.kts"),
            File(System.getProperty("user.home") +
                "/workspace/tuxunworld-project/repo/" +
                "app/build.gradle.kts")
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 581"))
        assertTrue(gradle.contains("versionName = \"6.430.0\""))
    }
}
