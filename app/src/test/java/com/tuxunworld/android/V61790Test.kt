package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61790Test {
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
    fun particlesRecycleThroughPool() {
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        assertTrue(renderer.contains("particlePool"))
        assertTrue(renderer.contains("obtainParticle"))
        assertTrue(renderer.contains(
            "particlePool.add(p)"))
        assertFalse(renderer.contains(
            "particles.add(\n                Particle("))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 629"))
        assertTrue(gradle.contains(
            "versionName = \"6.478.0\""))
    }
}
