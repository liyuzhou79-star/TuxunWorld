package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.125.0 far-coordinate aimed attacks. */
class V61250Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun wiringAndVersion() {
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/" +
                "android/Renderer.kt"
        ).readText()
        assertTrue(renderer.contains("(m.xD - state.pxD)"))
        assertTrue(renderer.contains("(a.xD - state.pxD)"))
        assertTrue(renderer.contains(
            "fleeDirection(adx, adz, 0f, 0f)"))
        assertFalse(renderer.contains("val cx = m.x - state.px"))
        assertFalse(renderer.contains("val cx = a.x - state.px"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 363"))
        assertTrue(gradle.contains("versionName = \"6.212.0\""))
    }
}
