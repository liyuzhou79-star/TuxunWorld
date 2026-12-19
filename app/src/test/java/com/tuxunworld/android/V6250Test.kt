package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.25.0 Yuyuan flying eaves. */
class V6250Test {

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
    fun eavesGating() {
        // Not Shanghai loaded: no eaves recipe, Beijing
        // ancient style keeps its current look.
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkAt(
                "湖心亭", 7, 5,
                BeijingTemplate.YUYUAN_CX,
                BeijingTemplate.YUYUAN_CZ
            )
        )
        // Named recipes always win over the eaves rule.
        assertEquals(
            BeijingTemplate.LM_PEARL,
            BeijingTemplate.landmarkAt(
                "东方明珠电视塔", 7, 255,
                BeijingTemplate.YUYUAN_CX,
                BeijingTemplate.YUYUAN_CZ
            )
        )
        assertEquals(
            BeijingTemplate.LM_BUND_CLOCK,
            BeijingTemplate.landmarkAt(
                "上海海关", 0, 90, 82f, -3022f
            )
        )
    }

    @Test
    fun eavesRoofShape() {
        val ridge = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_EAVES, 0.5f, 0.5f
        )!!
        val slope = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_EAVES, 0.75f, 0.5f
        )!!
        val eave = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_EAVES, 0.98f, 0.5f
        )!!
        val corner = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_EAVES, 0.95f, 0.95f
        )!!
        assertEquals(1f, ridge.heightFrac, 0.001f)
        assertTrue(ridge.heightFrac > slope.heightFrac)
        assertTrue(slope.heightFrac > eave.heightFrac)
        assertTrue(eave.heightFrac in 0.60f..0.72f)
        // Corners kick back up above the eave line.
        assertTrue(corner.heightFrac > eave.heightFrac)
        assertEquals(3, ridge.shell)
        assertEquals(0f, ridge.baseFrac, 0.001f)
    }

    @Test
    fun yuyuanCentrePinned() {
        // Huxinting centre verified in the pack.
        assertEquals(461f, BeijingTemplate.YUYUAN_CX, 0.001f)
        assertEquals(-812f, BeijingTemplate.YUYUAN_CZ, 0.001f)
        assertTrue(BeijingTemplate.YUYUAN_RADIUS_U <= 320f)
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("recipe.shell == 3"))
        assertTrue(world.contains("LM_EAVES"))
        val tpl = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "BeijingTemplate.kt"
        ).readText()
        assertTrue(tpl.contains("fun landmarkAt"))
        assertTrue(tpl.contains("EarthTemplate.SHANGHAI"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 600"))
        assertTrue(gradle.contains("versionName = \"6.449.0\""))
    }
}
