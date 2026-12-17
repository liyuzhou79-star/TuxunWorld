package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.30.0 Beijing landmarks II. */
class V6300Test {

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
    fun namesExact() {
        assertEquals(
            BeijingTemplate.LM_CITIC,
            BeijingTemplate.landmarkOf("中国尊")
        )
        assertEquals(
            BeijingTemplate.LM_WATERCUBE,
            BeijingTemplate.landmarkOf("国家游泳中心")
        )
        assertEquals(
            BeijingTemplate.LM_EGG,
            BeijingTemplate.landmarkOf("国家大剧院")
        )
        assertEquals(
            BeijingTemplate.LM_MONUMENT,
            BeijingTemplate.landmarkOf("人民英雄纪念碑")
        )
        assertEquals(
            BeijingTemplate.LM_GATE,
            BeijingTemplate.landmarkOf("正阳门")
        )
        // Arrow towers joined the gate recipe in
        // v6.44.0.
        assertEquals(
            BeijingTemplate.LM_GATE,
            BeijingTemplate.landmarkOf("正阳门箭楼")
        )
    }

    @Test
    fun shapes() {
        // CITIC crown rim above centre.
        assertTrue(
            recipe(BeijingTemplate.LM_CITIC, 0.98f, 0.5f)
                .heightFrac >
                recipe(BeijingTemplate.LM_CITIC, 0.5f, 0.5f)
                    .heightFrac
        )
        // Water Cube stays a full-height box.
        assertEquals(
            1f,
            recipe(BeijingTemplate.LM_WATERCUBE, 0.9f, 0.9f)
                .heightFrac, 0.001f
        )
        // Egg dome centre high, rim low.
        assertEquals(
            1f,
            recipe(BeijingTemplate.LM_EGG, 0.5f, 0.5f)
                .heightFrac, 0.001f
        )
        assertTrue(
            recipe(BeijingTemplate.LM_EGG, 0.98f, 0.5f)
                .heightFrac < 0.55f
        )
        // Monument tapers, gate tiers step down.
        assertTrue(
            recipe(BeijingTemplate.LM_MONUMENT, 0.98f, 0.5f)
                .heightFrac < 0.85f
        )
        val gate = listOf(0.5f, 0.75f, 0.95f).map {
            recipe(BeijingTemplate.LM_GATE, it, 0.5f)
                .heightFrac
        }
        assertTrue(gate[0] > gate[1] && gate[1] > gate[2])
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        for (shell in 15..18) {
            assertTrue(
                "shell $shell",
                world.contains("recipe.shell == $shell")
            )
        }
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 334"))
        assertTrue(gradle.contains("versionName = \"6.183.0\""))
    }
}
