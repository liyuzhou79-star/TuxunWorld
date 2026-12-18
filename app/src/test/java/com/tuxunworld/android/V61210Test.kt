package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.121.0 mansion recency refresh. */
class V61210Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun touchKeepsVisitedManor() {
        val entries = LinkedHashMap<Long, Int>()
        for (i in 0 until MansionState.MAX_ENTRIES) {
            MansionState.touch(
                entries, MansionState.key(i, 0), i
            )
        }
        // Revisit the oldest manor, then add one more:
        // the revisited one survives, next-oldest goes.
        MansionState.touch(
            entries, MansionState.key(0, 0), 7
        )
        MansionState.touch(
            entries, MansionState.key(999, 0), 1
        )
        assertEquals(MansionState.MAX_ENTRIES, entries.size)
        assertEquals(7, entries[MansionState.key(0, 0)])
        assertTrue(MansionState.key(1, 0) !in entries)
        assertEquals(
            MansionState.key(999, 0), entries.keys.last()
        )
    }

    @Test
    fun decodeDuplicateMovesToTail() {
        val text = (0 until 70).joinToString(";") {
            "$it,0:$it"
        } + ";0,0:99"
        val out = MansionState.decode(text)
        assertEquals(MansionState.MAX_ENTRIES, out.size)
        assertEquals(99, out[MansionState.key(0, 0)])
        assertEquals(
            MansionState.key(0, 0), out.keys.last()
        )
        val round = MansionState.decode(
            MansionState.encode(out)
        )
        assertEquals(out.keys.toList(), round.keys.toList())
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun wiringAndVersion() {
        val hud = repoFile(
            "app/src/main/java/com/tuxunworld/" +
                "android/HudView.kt"
        ).readText()
        assertTrue(hud.contains("MansionState.touch("))
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/" +
                "android/Renderer.kt"
        ).readText()
        assertTrue(renderer.contains("MansionState.touch("))
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 519"))
        assertTrue(gradle.contains("versionName = \"6.368.0\""))
    }
}
