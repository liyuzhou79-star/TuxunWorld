package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.129.0 NaN-through-coerceIn guards. */
class V61290Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun finiteClampVerdicts() {
        assertEquals(1f, Perf.finiteClamp(
            Float.NaN, 1f, 0.5f, 2f))
        assertEquals(1f, Perf.finiteClamp(
            Float.POSITIVE_INFINITY, 1f, 0.5f, 2f))
        assertEquals(1f, Perf.finiteClamp(
            Float.NEGATIVE_INFINITY, 1f, 0.5f, 2f))
        assertEquals(2f, Perf.finiteClamp(9f, 1f, 0.5f, 2f))
        assertEquals(0.5f, Perf.finiteClamp(
            0.1f, 1f, 0.5f, 2f))
        assertEquals(1.5f, Perf.finiteClamp(
            1.5f, 1f, 0.5f, 2f))
        assertEquals(1f, HudLayout.clampButtonScale(
            Float.NaN))
    }

    @Test
    fun corruptSaveAndPeerFieldsHeal() {
        val meta = SaveStore.decodeMeta(
            "name=x\nearthScale=NaN\n")
        assertEquals(1f, meta.earthScale)
        val meta2 = SaveStore.decodeMeta(
            "name=x\nearthScale=1.5\n")
        assertEquals(1.5f, meta2.earthScale)
        val line = "TW1 WORLD 42 37 0 0 0 0 0 - - " +
            "0.3 128 NaN NaN NaN NaN 3 18 0"
        val msg = LanProtocol.decode(line) as LanProtocol.Msg.WorldMsg
        assertEquals(0f, msg.abstractProb)
        assertEquals(1f, msg.abstractArea)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 509"))
        assertTrue(gradle.contains(
            "versionName = \"6.358.0\""))
    }
}
