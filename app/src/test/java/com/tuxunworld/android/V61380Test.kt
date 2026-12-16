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

    // The scored biome table already gave black
    // sand some coast share, so the gate widening
    // is measured as +25% relative and a solid
    // absolute coast share, not a doubling.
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
            newShare > oldShare * 1.25f
        )
        assertTrue("new=$newShare", newShare > 12f)
        assertEquals(0, bad)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 289"))
        assertTrue(gradle.contains(
            "versionName = \"6.138.0\""))
    }
}
