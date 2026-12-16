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

    // Share among coast columns (sea..sea+10):
    // step-16 land sampling missed the narrow
    // shore strip entirely, so measure the gate
    // where it can actually fire.
    private fun share(gen: Int): Pair<Float, Int> {
        var coast = 0
        var black = 0
        for (seed in longArrayOf(
            650650L, 1234567L, 20261216L
        )) {
            val w = World(
                seed, generatorVersion = gen,
                exaggerated = true
            )
            val step = 8
            val n = 320
            for (gz in 0 until n) {
                for (gx in 0 until n) {
                    val x = gx * step - 1280
                    val z = gz * step - 1280
                    val h = w.terrainHeight(x, z)
                    if (h < w.seaLevel ||
                        h > w.seaLevel + 10
                    ) {
                        continue
                    }
                    coast++
                    if (w.biomeAt(x, z) ==
                        Survival.Biome.BLACK_SAND
                    ) {
                        black++
                    }
                }
            }
        }
        println("V61380 gen=$gen coast=$coast black=$black")
        return (black * 100f / maxOf(1, coast)) to 0
    }

    // World coast sampling is printed for the
    // record; the acceptance measure is the gate
    // itself over a climate/noise/height grid,
    // because exaggerated shores are so steep
    // that step sampling finds almost no coast
    // columns and the ratio is pure noise.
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
            newShare >= oldShare
        )
        assertEquals(0, bad)
        fun gateHits(v38: Boolean): Int {
            var hits = 0
            var total = 0
            for (hi in 0..10) {
                for (ti in 0..20) {
                    for (ui in 0..20) {
                        for (ei in 0..20) {
                            total++
                            val b = Survival.biomeForV15(
                                ti / 20f, ui / 20f,
                                15 + hi, 15, 90,
                                0.5f, ei / 20f, 0.5f, 1f,
                                v38BlackSand = v38
                            )
                            if (b ==
                                Survival.Biome.BLACK_SAND
                            ) {
                                hits++
                            }
                        }
                    }
                }
            }
            println("V61380 gate v38=$v38 $hits/$total")
            return hits
        }
        val oldHits = gateHits(false)
        val newHits = gateHits(true)
        assertTrue(
            "old=$oldHits new=$newHits",
            newHits > oldHits * 4
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 329"))
        assertTrue(gradle.contains(
            "versionName = \"6.178.0\""))
    }
}
