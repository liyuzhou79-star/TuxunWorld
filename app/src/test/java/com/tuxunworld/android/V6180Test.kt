package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.18.0 handmade landmark recipes. */
class V6180Test {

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
    fun landmarkNames() {
        assertEquals(
            BeijingTemplate.LM_BIRDNEST,
            BeijingTemplate.landmarkOf("国家体育场")
        )
        assertEquals(
            BeijingTemplate.LM_BIRDNEST,
            BeijingTemplate.landmarkOf("鸟巢")
        )
        assertEquals(
            BeijingTemplate.LM_CCTV,
            BeijingTemplate.landmarkOf("中央电视台总部大楼")
        )
        assertEquals(
            BeijingTemplate.LM_QINIAN,
            BeijingTemplate.landmarkOf("祈年殿")
        )
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkOf("天安门")
        )
        assertNull(
            BeijingTemplate.landmarkRecipe(
                BeijingTemplate.LM_NONE, 0.5f, 0.5f
            )
        )
    }

    @Test
    fun birdnestBowl() {
        val centre = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_BIRDNEST, 0.5f, 0.5f
        )!!
        val rim = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_BIRDNEST, 0.98f, 0.5f
        )!!
        val mid = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_BIRDNEST, 0.75f, 0.5f
        )!!
        assertTrue(centre.heightFrac < 0.3f)
        assertTrue(mid.heightFrac > centre.heightFrac)
        assertTrue(rim.heightFrac > 0.95f)
        assertEquals(1, rim.shell)
        assertEquals(0f, rim.baseFrac, 0.001f)
    }

    @Test
    fun cctvCantileverHole() {
        val leg = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_CCTV, 0.1f, 0.5f
        )!!
        val leg2 = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_CCTV, 0.9f, 0.5f
        )!!
        val mid = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_CCTV, 0.5f, 0.5f
        )!!
        assertEquals(0f, leg.baseFrac, 0.001f)
        assertEquals(0f, leg2.baseFrac, 0.001f)
        assertTrue(mid.baseFrac > 0.6f)
        assertEquals(1f, mid.heightFrac, 0.001f)
        assertEquals(2, mid.shell)
        // No asset loaded in this test: no overhang.
        BeijingTemplate.clearForTest()
        assertEquals(
            0, BeijingTemplate.cantileverHeightM(0, 0)
        )
    }

    @Test
    fun qinianThreeTiers() {
        val h = listOf(0.5f, 0.75f, 0.92f, 0.99f).map { u ->
            BeijingTemplate.landmarkRecipe(
                BeijingTemplate.LM_QINIAN, u, 0.5f
            )!!.heightFrac
        }
        assertEquals(1f, h[0], 0.001f)
        assertTrue(h[1] < h[0] && h[2] < h[1] && h[3] < h[2])
        assertEquals(
            3,
            BeijingTemplate.landmarkRecipe(
                BeijingTemplate.LM_QINIAN, 0.5f, 0.5f
            )!!.shell
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("landmarkRecipe"))
        assertTrue(world.contains("cantileverHeightM"))
        assertTrue(world.contains("LM_QINIAN"))
        // Isolation table stays the 70-item standard.
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 628"))
        assertTrue(gradle.contains("versionName = \"6.477.0\""))
    }
}
