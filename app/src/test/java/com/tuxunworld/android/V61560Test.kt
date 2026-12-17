package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.floor

class V61560Test {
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
    fun playerCellFromDouble() {
        // Near 10M the Float view snaps to whole
        // blocks; the Double cell stays exact.
        val pxD = 9999999.7
        assertEquals(9999999, floor(pxD).toInt())
        assertEquals(
            10000000, floor(pxD.toFloat()).toInt()
        )
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        assertTrue(ren.contains(
            "val cx = floor(state.pxD).toInt()"))
        assertTrue(ren.contains(
            "val bx = floor(state.pxD).toInt()"))
        val hud = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "HudView.kt"
        ).readText()
        assertTrue(hud.contains(
            "kotlin.math.floor(state.pxD)"))
        assertTrue(!hud.contains(
            "kotlin.math.floor(state.px)"))
        assertTrue(!hud.contains(
            "kotlin.math.floor(state.pz)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 356"))
        assertTrue(gradle.contains(
            "versionName = \"6.205.0\""))
    }
}
