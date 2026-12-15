package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.7.0 UI overhaul: search, info card, food, settings. */
class V670Test {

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

    private fun src(name: String): String = repoFile(
        "app/src/main/java/com/tuxunworld/android/$name"
    ).readText()

    @Test
    fun searchMatchesAllTerms() {
        assertTrue(UiLogic.matches("", "石头"))
        assertTrue(UiLogic.matches("石", "石头", "镐挖更快"))
        assertTrue(UiLogic.matches("石 镐", "石头", "镐挖更快"))
        assertFalse(UiLogic.matches("石 斧", "石头", "镐挖更快"))
        assertTrue(UiLogic.matches("STONE", "stone block"))
        val items = listOf(1, 2, 3)
        val names = mapOf(1 to "石头", 2 to "木板", 3 to "石砖")
        val out = UiLogic.filterItems(
            items, "石",
            { names[it] ?: "" }, { "" }, { "方块" }
        )
        assertEquals(listOf(1, 3), out)
        assertEquals(items, UiLogic.filterItems(
            items, "  ", { "" }, { "" }, { "" }
        ))
    }

    @Test
    fun foodAndCrosshairCard() {
        assertEquals("", UiLogic.foodLabel(0f))
        assertTrue(UiLogic.foodLabel(4f).contains("恢复 4 点饥饿"))
        assertTrue(
            UiLogic.foodLabel(16f).count { it == '🍗' } >
                UiLogic.foodLabel(4f).count { it == '🍗' }
        )
        assertEquals("", UiLogic.crosshairCard("", Blocks.STONE, 1f))
        val card = UiLogic.crosshairCard(
            "石头", Blocks.STONE, Blocks.hardness(Blocks.STONE)
        )
        assertTrue(card.startsWith("石头"))
        assertTrue(card.contains("镐"))
        assertEquals("一碰就碎", UiLogic.hardnessLabel(0f))
        assertEquals("很硬", UiLogic.hardnessLabel(9f))
    }

    @Test
    fun settingsSearchAndWiring670() {
        assertTrue(UiLogic.settingVisible("", "画面", "音量"))
        assertTrue(UiLogic.settingVisible("音量", "声音", "音量：80%"))
        assertTrue(UiLogic.settingVisible("声音", "声音", "音量"))
        assertFalse(UiLogic.settingVisible("帧率", "声音", "音量"))
        val main = src("MainActivity.kt")
        assertTrue(main.contains("UiLogic.filterItems"))
        assertTrue(main.contains("UiLogic.crosshairCard"))
        assertTrue(main.contains("UiLogic.foodLabel"))
        assertTrue(main.contains("UiLogic.settingVisible"))
        assertTrue(main.contains("搜索物品"))
        assertTrue(main.contains("搜索设置"))
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 158"))
        assertTrue(gradle.contains("versionName = \"6.7.0\""))
    }
}
