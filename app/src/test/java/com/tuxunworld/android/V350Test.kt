package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v3.5.0 small-fix guards: native-panel fallback order,
 * editsSnapshot on the save worker, idempotent/debounced
 * render scale, water/waterfall shader UVs for the 8x18
 * atlas, heapParts owner counters.
 */
class V350Test {

    private fun source(name: String): String {
        val candidates = listOf(
            File("src/main/java/com/tuxunworld/android/$name"),
            File("app/src/main/java/com/tuxunworld/android/$name"),
            File(
                "repo/app/src/main/java/com/tuxunworld/" +
                    "android/$name"
            )
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun wiringGuards() {
        val main = source("MainActivity.kt")
        // A-1: kind captured before hide clears it.
        val died = main.indexOf("Native panel died")
        assertTrue(died >= 0)
        val block = main.substring(
            died, minOf(main.length, died + 900)
        )
        val capture = block.indexOf(
            "val deadKind = state.panelKind"
        )
        val hide = block.indexOf("hideNativePanel()")
        assertTrue(capture in 0 until hide)
        assertTrue(block.contains("when (deadKind)"))
        assertTrue(!block.contains("when (state.panelKind)"))
        // A-2: no editsSnapshot before enqueue.
        val saveStart = main.indexOf("private fun saveGame(")
        val enqueue = main.indexOf(
            "saveWriter.enqueue(id)", saveStart
        )
        assertTrue(saveStart >= 0 && enqueue > saveStart)
        assertTrue(
            !main.substring(saveStart, enqueue)
                .contains("editsSnapshot()")
        )
        assertTrue(
            main.substring(enqueue, enqueue + 1800)
                .contains("editsSnapshot()")
        )
        // A-3: idempotent + debounced render scale.
        assertTrue(main.contains("appliedSurfaceW"))
        assertTrue(main.contains("layoutScaleJob"))
        assertTrue(
            main.contains("handler.postDelayed(layoutScaleJob, 250L)")
        )
        // Water/waterfall UVs match 8x25 atlas (v6.219.0); packed
        // shaders compare tile ids directly.
        val renderer = source("Renderer.kt")
        assertTrue(renderer.contains("uv.y > 0.04"))
        assertTrue(renderer.contains("uv.y > 0.24"))
        assertTrue(renderer.contains("int(vTile + 0.5) == 11"))
        assertTrue(renderer.contains("int(vTile + 0.5) == 48"))
        assertTrue(!renderer.contains("uv.y > 0.1 && uv.y < 0.2"))
        assertTrue(!renderer.contains("uv.y > 0.6 && uv.y < 0.7"))
        // heapParts owner counters.
        assertTrue(renderer.contains("\" editsKB=\""))
        assertTrue(renderer.contains("\" lights=\""))
        assertTrue(renderer.contains("\" gpuMB=\""))
        val gradle = listOf(
            File("build.gradle.kts"),
            File("app/build.gradle.kts"),
            File("repo/app/build.gradle.kts")
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 514"))
        assertTrue(gradle.contains("versionName = \"6.363.0\""))
    }
}
