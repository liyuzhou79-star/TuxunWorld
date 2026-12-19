package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.136.0 particle swap-remove guards. */
class V61360Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun swapRemoveKeepsRest() {
        val a = mutableListOf(1, 2, 3, 4)
        Perf.swapRemove(a, 1)
        assertEquals(listOf(1, 4, 3), a)
        Perf.swapRemove(a, 2)
        assertEquals(listOf(1, 4), a)
        Perf.swapRemove(a, 0)
        assertEquals(listOf(4), a)
        Perf.swapRemove(a, 0)
        assertTrue(a.isEmpty())
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt").readText()
        val body = renderer.substringAfter(
            "private fun updateParticles")
            .substringBefore("private fun drawParticles")
        assertTrue(body.contains("Perf.swapRemove"))
        assertTrue(!body.contains("iterator()"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 601"))
        assertTrue(gradle.contains(
            "versionName = \"6.450.0\""))
    }
}
