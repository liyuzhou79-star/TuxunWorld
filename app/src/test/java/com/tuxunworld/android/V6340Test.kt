package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.34.0 City rooftop clutter. */
class V6340Test {

    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path), File("../$path"), File("repo/$path"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" + path
            )
        )
        return candidates.first { it.exists() }
    }

    @Test
    fun rooftopSparseDeterministic() {
        var ac = 0
        var tank = 0
        var none = 0
        for (x in 0 until 300) for (z in 0 until 300) {
            when (BeijingTemplate.rooftopAt(x, z)) {
                1 -> ac++
                2 -> tank++
                0 -> none++
                else -> throw AssertionError("rooftop")
            }
        }
        assertTrue(ac > 0 && tank > 0)
        assertTrue(ac + tank < none / 20)
        assertEquals(
            BeijingTemplate.rooftopAt(41, 97),
            BeijingTemplate.rooftopAt(41, 97)
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("rooftopAt"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 602"))
        assertTrue(gradle.contains("versionName = \"6.451.0\""))
    }
}
