package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.23.0 Shanghai Lujiazui landmark recipes. */
class V6230Test {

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

    private fun recipe(lm: Int, u: Float, v: Float) =
        BeijingTemplate.landmarkRecipe(lm, u, v)!!

    @Test
    fun landmarkNamesNoFalsePositive() {
        assertEquals(
            BeijingTemplate.LM_PEARL,
            BeijingTemplate.landmarkOf("东方明珠电视塔")
        )
        assertEquals(
            BeijingTemplate.LM_SH_TOWER,
            BeijingTemplate.landmarkOf("上海中心大厦")
        )
        assertEquals(
            BeijingTemplate.LM_SWFC,
            BeijingTemplate.landmarkOf("上海环球金融中心")
        )
        assertEquals(
            BeijingTemplate.LM_JINMAO,
            BeijingTemplate.landmarkOf("金茂大厦")
        )
        // Across the river, must not wear the recipe.
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkOf("招商局上海中心")
        )
        // Peace Hotel gained its own recipe in
        // v6.24.0 (Bund row).
        assertEquals(
            BeijingTemplate.LM_BUND_PEACE,
            BeijingTemplate.landmarkOf("和平饭店南楼")
        )
    }

    @Test
    fun pearlSpheresLegsAntenna() {
        val core = recipe(BeijingTemplate.LM_PEARL, 0.5f, 0.5f)
        assertEquals(0.82f, core.heightFrac, 0.001f)
        assertEquals(0f, core.baseFrac, 0.001f)
        assertEquals(4, core.shell)
        // Mid-radius column: lower sphere, air gap,
        // upper sphere in one column.
        val mid = recipe(BeijingTemplate.LM_PEARL, 0.65f, 0.5f)
        assertTrue(mid.baseFrac in 0.10f..0.20f)
        assertTrue(mid.gapBaseFrac > mid.baseFrac)
        assertTrue(mid.gapTopFrac > mid.gapBaseFrac)
        assertTrue(mid.heightFrac > mid.gapTopFrac)
        assertTrue(mid.heightFrac in 0.55f..0.62f)
        // Lower sphere rim beyond the upper radius.
        val rim = recipe(BeijingTemplate.LM_PEARL, 0.75f, 0.5f)
        assertTrue(rim.heightFrac in 0.20f..0.33f)
        assertTrue(rim.baseFrac > 0.10f)
        // Leg sector (angle 0) slopes down outward;
        // between legs the skirt stays a low podium.
        val legIn = recipe(BeijingTemplate.LM_PEARL, 0.80f, 0.5f)
        val legOut = recipe(BeijingTemplate.LM_PEARL, 0.92f, 0.5f)
        assertTrue(legIn.heightFrac > legOut.heightFrac)
        assertTrue(legOut.baseFrac < 0.05f)
        val podium = recipe(
            BeijingTemplate.LM_PEARL, 0.5f, 0.93f
        )
        assertTrue(podium.heightFrac < 0.08f)
    }

    @Test
    fun towerTaperSwfcHoleJinmaoSteps() {
        val towerCore = recipe(
            BeijingTemplate.LM_SH_TOWER, 0.5f, 0.5f
        )
        val towerEdge = recipe(
            BeijingTemplate.LM_SH_TOWER, 0.97f, 0.5f
        )
        assertEquals(1f, towerCore.heightFrac, 0.001f)
        assertTrue(towerEdge.heightFrac < 0.75f)
        assertEquals(5, towerCore.shell)

        val swfcMid = recipe(
            BeijingTemplate.LM_SWFC, 0.5f, 0.5f
        )
        val swfcSide = recipe(
            BeijingTemplate.LM_SWFC, 0.95f, 0.5f
        )
        assertEquals(6, swfcMid.shell)
        assertTrue(swfcMid.gapBaseFrac in 0.60f..0.68f)
        assertTrue(swfcMid.gapTopFrac > swfcMid.gapBaseFrac)
        assertTrue(swfcMid.heightFrac > swfcMid.gapTopFrac)
        assertEquals(0f, swfcMid.baseFrac, 0.001f)
        assertEquals(-1f, swfcSide.gapBaseFrac, 0.001f)
        // Trapezoid: hole floor rises off-centre.
        val swfcOff = recipe(
            BeijingTemplate.LM_SWFC, 0.60f, 0.5f
        )
        assertTrue(
            swfcOff.gapBaseFrac > swfcMid.gapBaseFrac
        )

        val steps = listOf(0.5f, 0.62f, 0.72f, 0.82f, 0.92f)
            .map { u ->
                recipe(BeijingTemplate.LM_JINMAO, u, 0.5f)
                    .heightFrac
            }
        assertEquals(0.74f, steps[0], 0.001f)
        for (i in 1 until steps.size) {
            assertTrue(steps[i] < steps[i - 1])
        }
        assertEquals(
            7,
            recipe(BeijingTemplate.LM_JINMAO, 0.5f, 0.5f).shell
        )
    }

    @Test
    fun relativeTopOrder() {
        // Compressed real heights: tower tallest,
        // then SWFC, Pearl antenna, Jin Mao.
        val tower = recipe(
            BeijingTemplate.LM_SH_TOWER, 0.5f, 0.5f
        ).heightFrac
        val swfc = recipe(
            BeijingTemplate.LM_SWFC, 0.5f, 0.5f
        ).heightFrac
        val pearl = recipe(
            BeijingTemplate.LM_PEARL, 0.5f, 0.5f
        ).heightFrac
        val jinmao = recipe(
            BeijingTemplate.LM_JINMAO, 0.5f, 0.5f
        ).heightFrac
        assertTrue(tower > swfc)
        assertTrue(swfc > pearl)
        assertTrue(pearl > jinmao)
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("gapBaseFrac"))
        assertTrue(world.contains("recipe.shell == 4"))
        assertTrue(world.contains("recipe.shell == 7"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 453"))
        assertTrue(gradle.contains("versionName = \"6.302.0\""))
    }
}
