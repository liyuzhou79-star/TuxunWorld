package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64990Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    @Test
    fun tileFxLutReplacesFragmentChains() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        // LUT wiring: table, upload, unit-2 bind, vertex fetch.
        assertTrue(ren.contains("TILE_FX_LUT"))
        assertTrue(ren.contains("uploadTileFxLut"))
        assertTrue(ren.contains("texevent tileFxLut"))
        assertTrue(ren.split("texelFetch(uTileFx").size == 10)
        assertTrue(ren.split("flat in vec4 vFx;").size == 3)
        assertTrue(ren.contains("vFx.x >= 0.14"))
        assertTrue(ren.contains("uBright < 1.05 && vNight.w"))
        // Main fragment shaders no longer walk per-tile
        // chains: only the simple/safe fallbacks keep
        // cutTile compares (42 left, was 800+).
        assertTrue(ren.split("cutTile ==").size - 1 <= 50)
        assertTrue(ren.contains("TILE_FX_LUT") /* superseded by LUT v6.499.0 */)
        // Ripple quintic from the prepared build stays.
        assertTrue(ren.split("quintic (v6.499.0)").size == 3)

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 650"))
        assertTrue(gradle.contains(
            "versionName = \"6.499.0\""))
    }
}
