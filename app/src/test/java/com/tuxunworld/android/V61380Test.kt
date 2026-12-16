package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.138.0 black-sand coast share (generator v38). */
class V61380Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    private fun share(gen: Int): Pair<Float, Int> {
        var land = 0
        var black = 0
        var bad = 0
        val incompat = Ecology32.INCOMPATIBLE.toSet()
        for (seed in longArrayOf(
            650650L, 1234567L, 20261216L
        )) {
            val w = World(
                seed, generatorVersion = gen,
                exaggerated = true
            )
            val step = 16
            val n = 220
            var prevRow = arrayOfNulls<Survival.Biome>(n)
            for (gz in 0 until n) {
                val row = arrayOfNulls<Survival.Biome>(n)
                for (gx in 0 until n) {
                    val x = gx * step - 1760
                    val z = gz * step - 1760
                    if (w.terrainHeight(x, z) <
                        w.seaLevel
                    ) {
                        continue
                    }
                    val b = w.biomeAt(x, z)
                    row[gx] = b
                    land++
                    if (b == Survival.Biome.BLACK_SAND) {
                        black++
                    }
                    val left = if (gx > 0) {
                        row[gx - 1]
                    } else {
                        null
                    }
                    if (left != null && left != b &&
                        (left to b) in incompat
                    ) {
                        bad++
                    }
                    val up = prevRow[gx]
                    if (up != null && up != b &&
                        (up to b) in incompat
                    ) {
                        bad++
                    }
                }
                prevRow = row
            }
        }
        return (black * 100f / maxOf(1, land)) to bad
    }

    @Test
    fun blackSandShareRises() {
        val (oldShare, _) = share(37)
        val (newShare, bad) = share(38)
        println(
            "V61380 blackSand old=$oldShare% " +
                "new=$newShare%"
        )
        assertTrue(
            "new=$newShare old=$oldShare",
            newShare > oldShare * 2f
        )
        assertTrue("new=$newShare", newShare > 0.3f)
        assertEquals(0, bad)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 289"))
        assertTrue(gradle.contains(
            "versionName = \"6.138.0\""))
    }
}
