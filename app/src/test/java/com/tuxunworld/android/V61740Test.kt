package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class V61740Test {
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
    fun yawNormalisedOnDecode() {
        val huge = SaveStore.decodeMeta(
            "name=x\nyaw=1e30\n"
        )
        assertTrue(abs(huge.yaw) <= Math.PI.toFloat())
        val spun = SaveStore.decodeMeta(
            "name=x\nyaw=100.0\n"
        )
        assertTrue(abs(spun.yaw) <= Math.PI.toFloat())
        assertEquals(
            GlWorldState.sanitizeYaw(100f), spun.yaw, 0f
        )
        val normal = SaveStore.decodeMeta(
            "name=x\nyaw=0.6\n"
        )
        assertEquals(0.6f, normal.yaw, 0f)
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        assertFalse(renderer.contains("while (dy >"))
        assertFalse(renderer.contains("while (dy <"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 366"))
        assertTrue(gradle.contains(
            "versionName = \"6.215.0\""))
    }
}
