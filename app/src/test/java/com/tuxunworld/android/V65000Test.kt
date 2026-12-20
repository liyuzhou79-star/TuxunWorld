package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V65000Test {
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
    fun earth1to1Core() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(Earth1to1.WIDTH_M == 40075017)
        assertTrue(Earth1to1.EVEREST_M == 8849 && Earth1to1.TRENCH_M == -10935)
        assertTrue(Earth1to1.wrapX(Earth1to1.WIDTH_M / 2 + 5) == -Earth1to1.WIDTH_M / 2 + 4)
        assertTrue(kotlin.math.abs(Earth1to1.lonOfX(Earth1to1.xOfLon(116.12)) - 116.12) < 0.001)
        assertTrue(kotlin.math.abs(Earth1to1.latOfZ(Earth1to1.zOfLat(24.29)) - 24.29) < 0.001)
        assertTrue(Earth1to1.Place("梅州", 116.12, 24.29, 300000).tier == Earth1to1.PlaceTier.REGION)
        assertTrue(Earth1to1.pickLabels(listOf(Earth1to1.Place("北京", 116.4, 39.9, 21000000, true)), Earth1to1.PlaceTier.GLOBAL, 116.0, 40.0, 20.0).size == 1)
        assertTrue(Earth1to1.labelFacing(116.0, 24.0, 0.82f, 0.41f, 0.40f))
        assertTrue(!Earth1to1.labelFacing(-64.0, -24.0, 0.82f, 0.41f, 0.40f))
        assertTrue(TemplateLibrary.CATALOG.any { it.id == Earth1to1.TEMPLATE_ID })
        assertTrue(ren.contains("tileFxLut"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 656"))
        assertTrue(gradle.contains(
            "versionName = \"6.505.0\""))
    }
}
