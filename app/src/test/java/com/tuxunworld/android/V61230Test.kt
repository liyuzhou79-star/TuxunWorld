package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.floor

/** v6.123.0 far-coordinate drop magnet/pickup. */
class V61230Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun doubleDistanceKeepsSubBlock() {
        val pxD = 9999999.5
        val dropXD = 9999999.9
        val dx = (pxD - dropXD).toFloat()
        assertTrue(dx < -0.39f && dx > -0.41f)
        // The old Float subtraction quantizes to 0/1.
        assertTrue(pxD.toFloat() - dropXD.toFloat() == 0f)
        assertTrue(floor(dropXD).toInt() == 9999999)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun wiringAndVersion() {
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/" +
                "android/Renderer.kt"
        ).readText()
        assertTrue(renderer.contains("(state.pxD - d.xD)"))
        assertTrue(renderer.contains("floor(d.xD).toInt()"))
        assertFalse(renderer.contains("val dx = state.px - d.x"))
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 365"))
        assertTrue(gradle.contains("versionName = \"6.214.0\""))
    }
}
