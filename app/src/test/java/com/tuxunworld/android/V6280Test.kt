package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.28.0 Old Shanghai and Expo landmarks. */
class V6280Test {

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
    fun namesExactNoFalsePositive() {
        assertEquals(
            BeijingTemplate.LM_DECO,
            BeijingTemplate.landmarkOf("国际饭店")
        )
        assertEquals(
            BeijingTemplate.LM_DASHIJIE,
            BeijingTemplate.landmarkOf("大世界")
        )
        assertEquals(
            BeijingTemplate.LM_CHINA_PAV,
            BeijingTemplate.landmarkOf("中华艺术宫")
        )
        assertEquals(
            BeijingTemplate.LM_MUSEUM,
            BeijingTemplate.landmarkOf("上海博物馆")
        )
        assertEquals(
            BeijingTemplate.LM_THEATRE,
            BeijingTemplate.landmarkOf("上海大剧院")
        )
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkOf("北京国际饭店")
        )
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkOf("上海博物馆东馆")
        )
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkOf("上海博物馆商店")
        )
    }

    @Test
    fun shapes() {
        // Deco setbacks fall outward.
        val deco = listOf(0.5f, 0.65f, 0.8f, 0.95f).map {
            recipe(BeijingTemplate.LM_DECO, it, 0.5f)
                .heightFrac
        }
        assertEquals(1f, deco[0], 0.001f)
        for (i in 1 until deco.size) {
            assertTrue(deco[i] < deco[i - 1])
        }
        // Great World tower over podium.
        assertEquals(
            1f,
            recipe(BeijingTemplate.LM_DASHIJIE, 0.5f, 0.5f)
                .heightFrac, 0.001f
        )
        assertTrue(
            recipe(BeijingTemplate.LM_DASHIJIE, 0.95f, 0.5f)
                .heightFrac < 0.45f
        )
        // China Pavilion rim higher than centre.
        val pavCentre = recipe(
            BeijingTemplate.LM_CHINA_PAV, 0.5f, 0.5f
        ).heightFrac
        val pavRim = recipe(
            BeijingTemplate.LM_CHINA_PAV, 0.98f, 0.5f
        ).heightFrac
        assertTrue(pavRim > pavCentre + 0.3f)
        // Museum dome centre high, edge low.
        assertEquals(
            1f,
            recipe(BeijingTemplate.LM_MUSEUM, 0.5f, 0.5f)
                .heightFrac, 0.001f
        )
        assertTrue(
            recipe(BeijingTemplate.LM_MUSEUM, 0.98f, 0.5f)
                .heightFrac < 0.75f
        )
        // Theatre roof rises across.
        assertTrue(
            recipe(BeijingTemplate.LM_THEATRE, 0.95f, 0.5f)
                .heightFrac >
                recipe(BeijingTemplate.LM_THEATRE, 0.05f, 0.5f)
                    .heightFrac + 0.3f
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        for (shell in 10..14) {
            assertTrue(
                "shell $shell",
                world.contains("recipe.shell == $shell")
            )
        }
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 426"))
        assertTrue(gradle.contains("versionName = \"6.275.0\""))
    }
}
