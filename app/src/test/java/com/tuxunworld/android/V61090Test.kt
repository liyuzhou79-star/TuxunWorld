package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.109.0 explored visible subset. */
class V61090Test {
    @Test
    fun subsetFiltersRectangle() {
        val keys = listOf(
            ExploredMap.key(0, 0),
            ExploredMap.key(-3, 5),
            ExploredMap.key(100, 0),
            ExploredMap.key(0, -100)
        )
        val sub = ExploredMap.visibleSubset(keys, -5, 5, -5, 5)
        assertEquals(2, sub.size)
        assertTrue(ExploredMap.key(-3, 5) in sub)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = listOf(
            File("app/build.gradle.kts"),
            File("../app/build.gradle.kts"),
            File(System.getProperty("user.home") +
                "/workspace/tuxunworld-project/repo/" +
                "app/build.gradle.kts")
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 479"))
        assertTrue(gradle.contains("versionName = \"6.328.0\""))
    }
}
