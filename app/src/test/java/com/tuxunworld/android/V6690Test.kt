package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.69.0 Smelt expansion. */
class V6690Test {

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
    fun copperAndStarSandSmelt() {
        val smelt1 = Enchants.variantOf(
            Items.STONE_PICK, Enchants.SMELT, 1
        )
        val smelt2 = Enchants.variantOf(
            Items.STONE_PICK, Enchants.SMELT, 2
        )
        assertEquals(
            Items.COPPER_INGOT,
            Enchants.smeltDrop(Blocks.COPPER_ORE, smelt1)
        )
        assertNull(Enchants.smeltDrop(Blocks.STAR_SAND, smelt1))
        assertEquals(
            Blocks.GLASS.toInt(),
            Enchants.smeltDrop(Blocks.STAR_SAND, smelt2)
        )
        assertNull(
            Enchants.smeltDrop(Blocks.COPPER_ORE, Items.STONE_PICK)
        )
        assertTrue(
            Enchants.effectText(Enchants.SMELT, 1).contains("铜")
        )
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 358"))
        assertTrue(gradle.contains("versionName = \"6.207.0\""))
    }
}
