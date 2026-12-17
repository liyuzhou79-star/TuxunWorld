package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.24.0 Shanghai Bund international architecture. */
class V6240Test {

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
    fun bundNamesNoFalsePositive() {
        assertEquals(
            BeijingTemplate.LM_BUND_CLOCK,
            BeijingTemplate.landmarkOf("上海海关")
        )
        assertEquals(
            BeijingTemplate.LM_BUND_PEACE,
            BeijingTemplate.landmarkOf("和平饭店南楼")
        )
        for (name in BeijingTemplate.BUND_CLASSIC_NAMES) {
            assertEquals(
                name, BeijingTemplate.LM_BUND_CLASSIC,
                BeijingTemplate.landmarkOf(name)
            )
        }
        assertEquals(12, BeijingTemplate.BUND_CLASSIC_NAMES.size)
        // Not on the Bund row: Lujiazui HSBC tower and
        // the SPD bank building across town.
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkOf("汇丰银行大楼")
        )
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkOf("上海浦东发展银行")
        )
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkOf("外滩中心")
        )
    }

    @Test
    fun clockTowerThreeTiers() {
        val tower = recipe(
            BeijingTemplate.LM_BUND_CLOCK, 0.5f, 0.5f
        )
        val shoulder = recipe(
            BeijingTemplate.LM_BUND_CLOCK, 0.70f, 0.5f
        )
        val wing = recipe(
            BeijingTemplate.LM_BUND_CLOCK, 0.95f, 0.5f
        )
        assertEquals(1f, tower.heightFrac, 0.001f)
        assertEquals(0.58f, shoulder.heightFrac, 0.001f)
        assertEquals(0.40f, wing.heightFrac, 0.001f)
        assertEquals(8, tower.shell)
        assertEquals(0f, wing.baseFrac, 0.001f)
    }

    @Test
    fun peacePyramidAndClassicCornice() {
        val apex = recipe(
            BeijingTemplate.LM_BUND_PEACE, 0.5f, 0.5f
        )
        val eave = recipe(
            BeijingTemplate.LM_BUND_PEACE, 0.98f, 0.5f
        )
        assertEquals(1f, apex.heightFrac, 0.001f)
        assertTrue(eave.heightFrac in 0.76f..0.82f)
        assertEquals(9, apex.shell)
        // Slope is monotonic outward.
        val mid = recipe(
            BeijingTemplate.LM_BUND_PEACE, 0.75f, 0.5f
        )
        assertTrue(apex.heightFrac > mid.heightFrac)
        assertTrue(mid.heightFrac > eave.heightFrac)

        val classicCore = recipe(
            BeijingTemplate.LM_BUND_CLASSIC, 0.5f, 0.5f
        )
        val classicEdge = recipe(
            BeijingTemplate.LM_BUND_CLASSIC, 0.98f, 0.5f
        )
        assertEquals(1f, classicCore.heightFrac, 0.001f)
        assertTrue(classicEdge.heightFrac in 0.92f..0.96f)
        assertEquals(8, classicCore.shell)
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("recipe.shell == 8"))
        assertTrue(world.contains("recipe.shell == 9"))
        assertTrue(world.contains("LM_BUND_CLOCK"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 357"))
        assertTrue(gradle.contains("versionName = \"6.206.0\""))
    }
}
