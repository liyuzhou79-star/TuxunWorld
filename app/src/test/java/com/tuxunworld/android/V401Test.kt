package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v4.0.1 emergency: entering a world showed terrain for
 * a second, then blocks vanished near-to-far while
 * animals/HUD/minimap stayed and fps stayed capped.
 * The chunk fragment shaders declared uCam at mediump
 * while the vertex stage defaults highp; strict drivers
 * link-fail that mismatch, the simple retry carried the
 * same declaration, and every chunk draw became a no-op
 * as installed meshes suppressed the far placeholders.
 * Guards: cross-stage precision, safe link fallback,
 * depth-only FBO declaration, full shadow state restore
 * with glErr latch, and shadow diagnostics.
 */
class V401Test {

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

    private fun renderer(): String = repoFile(
        "app/src/main/java/com/tuxunworld/android/Renderer.kt"
    ).readText()

    @Test
    fun crossStagePrecisionMatches() {
        val r = renderer()
        // Both chunk fragment variants declare uCam highp,
        // matching the vertex stage default.
        assertEquals(
            2, r.split("uniform highp vec3 uCam;").size - 1
        )
        val frags = r.substringAfter(
            "private const val FRAG_CHUNK ="
        )
        assertFalse(frags.contains("uniform vec3 uCam;"))
        assertFalse(frags.contains("in float vShade;"))
        assertFalse(frags.contains("in float vDist;"))
        assertTrue(frags.contains("in highp float vShade;"))
        assertTrue(frags.contains("in highp float vDist;"))
    }

    @Test
    fun safeShaderFallbackWired() {
        val r = renderer()
        assertTrue(r.contains("FRAG_CHUNK_SAFE"))
        assertTrue(r.contains("\"chunk-safe\""))
        assertTrue(r.contains("\"chunk-packed-safe\""))
        val safe = r.substringAfter(
            "private const val FRAG_CHUNK_SAFE"
        ).substringBefore("private const val VERT_DEPTH")
        assertFalse(safe.contains("uShadowMap"))
        assertFalse(safe.contains("uCam"))
        assertFalse(safe.contains("uLightMvp"))
        // Opaque grey fallback survives in the safe shader.
        assertTrue(safe.contains("uOpaqueFallback"))
        assertTrue(safe.contains("0.55, 0.55, 0.55"))
    }

    @Test
    fun shadowFboAndStateRestore() {
        val r = renderer()
        assertTrue(r.contains("glDrawBuffers"))
        assertTrue(r.contains("glReadBuffer(GLES30.GL_NONE)"))
        assertTrue(
            r.contains("glColorMask(false, false, false, false)")
        )
        assertTrue(
            r.contains("glColorMask(true, true, true, true)")
        )
        assertTrue(r.contains("lastShadowGlError"))
        assertTrue(r.contains("shadow pass glErr="))
        assertTrue(r.contains("shadowFailed = true"))
        // Shadow texture binds only when usable, else 0.
        assertTrue(
            r.contains("shadowStrength > 0.001f && !shadowFailed")
        )
    }

    @Test
    fun shadowDiagnosticsLine() {
        val r = renderer()
        assertTrue(r.contains("\"shadow faces=\""))
        assertTrue(r.contains("\" draws=\""))
        assertTrue(r.contains("\" glErr=\""))
        assertTrue(r.contains("\" shadowDraws=\""))
        assertTrue(r.contains("\" chunkLink=\""))
        assertTrue(r.contains("\" packedLink=\""))
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        val hotfix = gradle.contains("versionCode = 131") &&
            gradle.contains("versionName = \"4.0.1\"")
        val material = gradle.contains("versionCode = 554") &&
            gradle.contains("versionName = \"6.403.0\"")
        val content = gradle.contains("versionCode = 554") &&
            gradle.contains("versionName = \"6.403.0\"")
        assertTrue(hotfix || material || content)
    }
}
