package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.67.0 Ore descriptions. */
class V6670Test {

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
    fun oreDescriptions() {
        assertTrue(
            Items.describe(Blocks.COPPER_ORE).contains("铜锭")
        )
        assertTrue(
            Items.describe(Blocks.AZURE_ORE).contains("蓝光")
        )
        assertTrue(
            Items.describe(Blocks.STARLIGHT_ORE).contains("星辉")
        )
        assertTrue(
            Items.describe(Blocks.JADE_ORE).contains("翠玉")
        )
        assertTrue(
            Items.describe(Blocks.YAO_DIAMOND_ORE)
                .contains("曜钻")
        )
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 522"))
        assertTrue(gradle.contains("versionName = \"6.371.0\""))
    }
}
