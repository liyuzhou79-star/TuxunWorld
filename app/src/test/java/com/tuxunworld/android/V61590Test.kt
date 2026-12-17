package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61590Test {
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
    fun playerCellAndKnockbackFromDouble() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        assertTrue(!ren.contains("floor(state.px)"))
        assertTrue(!ren.contains("floor(state.pz)"))
        assertTrue(ren.contains("floor(state.pxD)"))
        assertTrue(ren.contains(
            "fromX: Double, fromZ: Double"))
        assertTrue(ren.contains(
            "(state.pxD - fromX).toFloat()"))
        assertTrue(ren.contains("m.xD, m.zD"))
        assertTrue(ren.contains(
            "(markerX - state.pxD).toFloat()"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 347"))
        assertTrue(gradle.contains(
            "versionName = \"6.196.0\""))
    }
}
