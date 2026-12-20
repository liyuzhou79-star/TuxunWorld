package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.119.0 explored-map recency order. */
class V61190Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun decodeKeepsRecencyOrder() {
        val keys = (0 until 50).map {
            ExploredMap.key(it * 37 - 900, 500 - it * 53)
        }
        val back = ExploredMap.decode(
            ExploredMap.encode(keys)
        )
        assertEquals(keys, back.toList())
        // Duplicate moves to the tail (most recent).
        val dup = ExploredMap.decode("0,0;1,1;2,2;0,0")
        assertEquals(
            listOf(
                ExploredMap.key(1, 1),
                ExploredMap.key(2, 2),
                ExploredMap.key(0, 0)
            ),
            dup.toList()
        )
    }

    @Test
    fun decodeOverCapKeepsNewest() {
        val text = (0 until 7000).joinToString(";") {
            "$it,${-it}"
        }
        val back = ExploredMap.decode(text)
        assertEquals(ExploredMap.MAX_ENTRIES, back.size)
        assertEquals(
            ExploredMap.key(1000, -1000), back.first()
        )
        assertEquals(
            ExploredMap.key(6999, -6999), back.last()
        )
        assertFalse(ExploredMap.key(0, 0) in back)
    }

    @Test
    fun revisitRefreshWired() {
        val rd = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt").readText()
        assertTrue(
            rd.contains("state.exploredChunks.remove(k)")
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 660"))
        assertTrue(gradle.contains("versionName = \"6.509.0\""))
    }
}
