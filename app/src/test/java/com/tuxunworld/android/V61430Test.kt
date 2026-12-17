package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61430Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(
            System.getProperty("user.dir")
        )
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    @Test
    fun iceBrightLeavesNatural() {
        fun lum(c: Int) = 0.30f * ((c shr 16) and 0xFF) +
            0.59f * ((c shr 8) and 0xFF) +
            0.11f * (c and 0xFF)
        fun spread(c: Int): Int {
            val v = listOf(
                (c shr 16) and 0xFF,
                (c shr 8) and 0xFF, c and 0xFF
            )
            return v.max() - v.min()
        }
        val ice = Blocks.color(Blocks.ICE)
        assertTrue("ice lum=${lum(ice)}", lum(ice) > 210f)
        assertTrue(((ice shr 8) and 0xFF) > 200)
        // Light leaves desaturated vs neon 0x6FC84A.
        val leaf = Blocks.color(Blocks.LEAVES_LIGHT)
        assertTrue(spread(leaf) < spread(0xFF6FC84A.toInt()))
        val tx = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Textures.kt"
        ).readText()
        assertTrue(tx.contains("Translucent bright blue"))
        assertTrue(tx.contains("Desaturated natural"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 420"))
        assertTrue(gradle.contains(
            "versionName = \"6.269.0\""))
    }
}
