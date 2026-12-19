package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61580Test {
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
    fun entityFrustumCull() {
        // Identity MVP: clip cube -1..1 on each axis.
        val mvp = FloatArray(16)
        mvp[0] = 1f; mvp[5] = 1f; mvp[10] = 1f
        mvp[15] = 1f
        val planes = FloatArray(24)
        Perf.frustumPlanes(mvp, planes)
        // Generous entity box around origin: visible.
        assertTrue(Perf.aabbVisible(
            planes, -2f, -1f, -2f, 2f, 3f, 2f))
        // Same box far behind/right: culled.
        assertFalse(Perf.aabbVisible(
            planes, 98f, -1f, -2f, 102f, 3f, 2f))
        assertFalse(Perf.aabbVisible(
            planes, -2f, -1f, 98f, 2f, 3f, 102f))
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        assertTrue(ren.contains(
            "private fun entityVisible("))
        assertTrue(ren.contains(
            "if (!entityVisible(erx, m.y, erz))"))
        assertTrue(ren.contains(
            "if (!entityVisible(erx, v.y, erz))"))
        assertTrue(ren.contains(
            "if (!entityVisible(erx, a.y, erz))"))
        assertTrue(ren.contains(
            "if (!entityVisible(rx, d.y, rz))"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 608"))
        assertTrue(gradle.contains(
            "versionName = \"6.457.0\""))
    }
}
