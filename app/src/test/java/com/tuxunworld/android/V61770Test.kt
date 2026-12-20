package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61770Test {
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
    fun farChunkEditsDroppedNearKept() {
        fun key(cx: Int, cz: Int): Long =
            (cx.toLong() shl 32) or
                (cz.toLong() and 0xFFFFFFFFL)
        val bytes = World.encodeEditsFrom(
            7L,
            mapOf(
                key(100_000_000, 0) to
                    mapOf(0 to Blocks.BRICK),
                key(0, -100_000_000) to
                    mapOf(0 to Blocks.BRICK),
                key(3, -2) to mapOf(5 to Blocks.BRICK)
            )
        )
        val world = World(7L)
        assertTrue(world.applyEncoded(bytes))
        assertEquals(1, world.editsByChunk.size)
        assertTrue(world.editsByChunk.containsKey(
            key(3, -2)))
        assertEquals(
            Blocks.BRICK,
            world.editsByChunk[key(3, -2)]?.get(5)
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 621"))
        assertTrue(gradle.contains(
            "versionName = \"6.470.0\""))
    }
}
