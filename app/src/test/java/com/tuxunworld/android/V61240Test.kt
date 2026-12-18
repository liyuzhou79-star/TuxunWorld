package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.124.0 far-coordinate entity distances. */
class V61240Test {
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
        assertTrue(renderer.contains("(state.pxD - m.xD)"))
        assertTrue(renderer.contains("(state.pxD - a.xD)"))
        assertTrue(renderer.contains("(state.pxD - v.xD)"))
        assertFalse(renderer.contains("val dx = state.px - m.x"))
        assertFalse(renderer.contains("val dx = state.px - a.x"))
        assertFalse(renderer.contains("val pdx = state.px - v.x"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 450"))
        assertTrue(gradle.contains("versionName = \"6.299.0\""))
    }
}
