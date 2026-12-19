package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.128.0 HUD layout decode guards. */
class V61280Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun badOffsetsFallBack() {
        val bad = HudLayout.decodeLayout(
            "NaN,Infinity,-Infinity,1e30,-1e30,abc,,12")
        assertEquals(0f, bad[0])
        assertEquals(0f, bad[1])
        assertEquals(0f, bad[2])
        assertEquals(1000f, bad[3])
        assertEquals(-1000f, bad[4])
        assertEquals(0f, bad[5])
        assertEquals(0f, bad[6])
        assertEquals(12f, bad[7])
        // Missing tail stays at the default 0.
        assertEquals(0f, bad[19])
        for (v in bad) assertTrue(v.isFinite())
    }

    @Test
    fun legalLayoutRoundTrips() {
        val layout = FloatArray(HudLayout.LAYOUT_COUNT * 2)
        for (i in layout.indices) {
            layout[i] = (i * 37 % 401 - 200).toFloat()
        }
        val loaded = HudLayout.decodeLayout(
            HudLayout.encodeLayout(layout))
        for (i in layout.indices) {
            assertEquals(layout[i], loaded[i])
        }
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 580"))
        assertTrue(gradle.contains(
            "versionName = \"6.429.0\""))
    }
}
