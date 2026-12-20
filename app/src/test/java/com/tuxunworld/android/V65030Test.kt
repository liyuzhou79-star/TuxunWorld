package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V65030Test {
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
    fun earthGlobePlaces() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(Earth1to1.GLOBE_PLACES.size == 32)
        assertTrue(Earth1to1.GLOBE_PLACES[0].name == "梅州")
        assertTrue(Earth1to1.GLOBE_PLACES.any { it.name == "珠穆朗玛峰" })
        assertTrue(Earth1to1.GLOBE_PLACES.all { it.lat in -90.0..90.0 })
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 660"))
        assertTrue(gradle.contains(
            "versionName = \"6.509.0\""))
    }
}
