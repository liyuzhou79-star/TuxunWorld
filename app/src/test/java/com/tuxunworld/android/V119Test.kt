package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.19.0: experience levels and enchanting. Priority sweep fixes
 * (waterfall callback throttle, villager door dirty flag) are
 * renderer-side and covered by code review; the pure logic is here.
 */
class V119Test {

    @Test
    fun experienceSourcesAndCurve() {
        assertEquals(3, Experience.xpForBlock(Blocks.COAL))
        assertEquals(5, Experience.xpForBlock(Blocks.IRON_ORE))
        assertEquals(8, Experience.xpForBlock(Blocks.GOLD))
        assertEquals(12, Experience.xpForBlock(Blocks.CRYSTAL))
        assertEquals(0, Experience.xpForBlock(Blocks.STONE))
        assertEquals(12, Experience.needFor(0))
        assertEquals(20, Experience.needFor(1))
        assertEquals(52, Experience.needFor(5))
        val exp = Experience()
        assertEquals(0, exp.gain(11))
        assertEquals(0, exp.level)
        assertEquals(11, exp.points)
        assertEquals(1, exp.gain(1))
        assertEquals(1, exp.level)
        assertEquals(0, exp.points)
        // Multi-level gain in one go.
        val big = Experience()
        val gained = big.gain(12 + 20 + 28 + 5)
        assertEquals(3, gained)
        assertEquals(3, big.level)
        assertEquals(5, big.points)
        assertTrue(big.fraction() in 0f..1f)
    }

    @Test
    fun spendLevelsKeepsProgressAndDeathHalves() {
        val exp = Experience()
        exp.gain(12 + 20 + 28 + 18) // level 3, 18/36 progress
        assertEquals(3, exp.level)
        assertTrue(exp.spendLevels(2))
        assertEquals(1, exp.level)
        // Half progress of need(1)=20 is 10 points.
        assertEquals(10, exp.points)
        assertFalse(exp.spendLevels(2))
        assertEquals(1, exp.level)
        assertEquals(10, exp.points)
        exp.onDeath()
        assertEquals(1, exp.level)
        assertEquals(5, exp.points)
    }

    @Test
    fun experienceSaveRoundTrip() {
        val exp = Experience()
        exp.gain(12 + 20 + 7)
        val restored = Experience()
        restored.decode(exp.encode())
        assertEquals(2, restored.level)
        assertEquals(7, restored.points)
        // Old save / garbage defaults to zero, never crashes.
        restored.decode(null)
        assertEquals(0, restored.level)
        restored.decode("garbage")
        assertEquals(0, restored.level)
        restored.decode("-3:99")
        assertEquals(0, restored.level)
        val meta = SaveMeta(experience = "4:13")
        val decoded = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals("4:13", decoded.experience)
        assertEquals("", SaveStore.decodeMeta("name=x\n").experience)
    }

    @Test
    fun variantEncodingRoundTrip() {
        for (base in listOf(
            Items.WOOD_PICK, Items.STONE_AXE, Items.IRON_HOE,
            Items.FISHING_ROD
        )) {
            for (type in Enchants.TYPES) {
                for (level in 1..3) {
                    val variant = Enchants.variantOf(base, type, level)
                    assertTrue(Enchants.isVariant(variant))
                    assertEquals(base, Enchants.baseItem(variant))
                    assertEquals(type, Enchants.typeOf(variant))
                    assertEquals(level, Enchants.levelOf(variant))
                }
            }
        }
        assertFalse(Enchants.isVariant(Items.STONE_PICK))
        assertFalse(Enchants.isVariant(Blocks.STONE.toInt()))
        assertFalse(Enchants.isVariant(99999))
        val swift2 = Enchants.variantOf(
            Items.STONE_PICK, Enchants.SWIFT, 2
        )
        assertEquals("石镐·疾掘II", Items.name(swift2))
        assertTrue(Items.isTool(swift2))
        assertEquals(Items.CAT_TOOLS, Items.categoryOf(swift2))
        assertEquals(
            Items.maxDurability(Items.STONE_PICK),
            Items.maxDurability(swift2)
        )
    }

    @Test
    fun enchantCostsAndStacking() {
        val inv = Inventory()
        inv.add(Items.STONE_PICK, 3)
        inv.add(Blocks.CRYSTAL.toInt(), 3)
        val exp = Experience()
        exp.gain(12 + 20 + 28 + 36 + 44) // level 5
        val option = Enchants.optionsFor(inv).first {
            it.source == Items.STONE_PICK && it.type == Enchants.SWIFT
        }
        assertEquals(1, option.targetLevel)
        val result = Enchants.apply(inv, exp, option)
        assertEquals(
            Enchants.variantOf(Items.STONE_PICK, Enchants.SWIFT, 1),
            result
        )
        // One plain tool became the variant; the rest stay plain and
        // stack separately. Costs: 2 levels + 1 crystal.
        assertEquals(2, inv.count(Items.STONE_PICK))
        assertEquals(1, inv.count(result))
        assertEquals(3, exp.level)
        assertEquals(2, inv.count(Blocks.CRYSTAL.toInt()))
        // Upgrade the variant to II: 3 levels + 1 crystal.
        val upgrade = Enchants.optionsFor(inv).first {
            it.source == result && it.type == Enchants.SWIFT
        }
        assertEquals(2, upgrade.targetLevel)
        val result2 = Enchants.apply(inv, exp, upgrade)
        assertEquals(
            Enchants.variantOf(Items.STONE_PICK, Enchants.SWIFT, 2),
            result2
        )
        assertEquals(0, inv.count(result))
        assertEquals(1, inv.count(result2))
        assertEquals(0, exp.level)
        assertEquals(1, inv.count(Blocks.CRYSTAL.toInt()))
        // Cannot afford III now: nothing changes.
        val poor = Enchants.optionsFor(inv).first {
            it.source == result2 && it.type == Enchants.SWIFT
        }
        assertEquals(3, poor.targetLevel)
        assertFalse(Enchants.canAfford(inv, exp, poor))
        assertEquals(-1, Enchants.apply(inv, exp, poor))
        assertEquals(1, inv.count(result2))
        assertEquals(1, inv.count(Blocks.CRYSTAL.toInt()))
        // A different type starts at I in the second slot
        // (v1.34.0; before that it overwrote the first).
        val overwrite = Enchants.optionsFor(inv).first {
            it.source == result2 && it.type == Enchants.EDGE
        }
        assertEquals(1, overwrite.targetLevel)
        assertFalse(overwrite.overwrites)
        assertTrue(overwrite.addsSecond)
        // Creative enchants free.
        val creative = Inventory()
        creative.creative = true
        val freeOption = Enchants.optionsFor(creative).first {
            it.source == Items.IRON_PICK && it.type == Enchants.EDGE
        }
        val freeExp = Experience()
        val freeResult = Enchants.apply(creative, freeExp, freeOption)
        assertTrue(freeResult > 1000)
        assertEquals(0, freeExp.level)
        assertEquals(1, creative.count(freeResult))
    }

    @Test
    fun enchantEffects() {
        val swift3 = Enchants.variantOf(
            Items.STONE_PICK, Enchants.SWIFT, 3
        )
        val plain = Items.digMultiplier(Items.STONE_PICK, Blocks.STONE)
        val enchanted = Items.digMultiplier(swift3, Blocks.STONE)
        assertEquals(plain * 2.05f, enchanted, 0.001f)
        // Off-tool still gets the smaller bonus.
        assertEquals(
            1.45f, Items.digMultiplier(swift3, Blocks.LOG), 0.001f
        )
        // 锋芒 damage on top of tool base (iron filled in this版).
        assertEquals(8, Survival.attackDamage(Items.IRON_PICK))
        assertEquals(5, Survival.attackDamage(Items.IRON_HOE))
        assertEquals(
            14,
            Survival.attackDamage(
                Enchants.variantOf(Items.IRON_AXE, Enchants.EDGE, 3)
            )
        )
        assertEquals(2, Survival.attackDamage(Items.STICK))
        // 坚韧 wear interval + deterministic counter.
        val tough2 = Enchants.variantOf(
            Items.WOOD_AXE, Enchants.TOUGH, 2
        )
        assertEquals(3, Enchants.wearInterval(tough2))
        assertEquals(1, Enchants.wearInterval(Items.WOOD_AXE))
        val counter = UseCounter()
        assertFalse(counter.tick(tough2, 3))
        assertFalse(counter.tick(tough2, 3))
        assertTrue(counter.tick(tough2, 3))
        assertFalse(counter.tick(tough2, 3))
        assertTrue(counter.tick(Items.WOOD_AXE, 1))
        // 聚宝 interval.
        assertEquals(
            2,
            Enchants.fortuneInterval(
                Enchants.variantOf(Items.IRON_PICK, Enchants.FORTUNE, 3)
            )
        )
        assertEquals(0, Enchants.fortuneInterval(Items.IRON_PICK))
    }

    @Test
    fun enchantTableBlockAndRecipe() {
        assertEquals("附魔台", Blocks.NAMES[Blocks.ENCHANT_TABLE])
        assertTrue(Blocks.isSolid(Blocks.ENCHANT_TABLE))
        assertTrue(
            Blocks.ENCHANT_TABLE.toInt() in Blocks.PLACEABLE
        )
        assertEquals(49, Textures.tileFor(Blocks.ENCHANT_TABLE, 4))
        assertEquals(
            Blocks.ENCHANT_TABLE.toInt(),
            Drops.yieldFor(Blocks.ENCHANT_TABLE)
        )
        val recipe = Crafting.RECIPES.first {
            it.result == Blocks.ENCHANT_TABLE.toInt()
        }
        assertEquals(2, recipe.cost[Blocks.CRYSTAL.toInt()])
        assertEquals(4, recipe.cost[Blocks.PLANKS.toInt()])
        assertEquals(2, recipe.cost[Blocks.STONE.toInt()])
        // Variant survives inventory save encoding as its own stack.
        val inv = Inventory()
        val variant = Enchants.variantOf(
            Items.IRON_PICK, Enchants.FORTUNE, 2
        )
        inv.add(Items.IRON_PICK, 2)
        inv.add(variant, 1)
        val restored = Inventory()
        assertTrue(restored.decode(inv.encode()))
        assertEquals(2, restored.count(Items.IRON_PICK))
        assertEquals(1, restored.count(variant))
        // Durability carries to the variant and encodes with it.
        val durability = ToolDurability()
        durability.setRemaining(variant, 100)
        assertEquals(100, durability.remaining(variant))
        val restoredDurability = ToolDurability()
        restoredDurability.decode(durability.encode())
        assertEquals(100, restoredDurability.remaining(variant))
    }

    @Test
    fun crashLogEntryAndAutoCopy() {
        val entry = CrashLog.formatEntry(
            dateText = "2026-12-13",
            versionName = "1.19.0",
            device = "Meizu M381Q",
            system = "Android 16 (SDK 36)",
            threadName = "main",
            breadcrumbs = listOf("启动", "主菜单"),
            stack = "java.lang.RuntimeException: boom"
        )
        assertTrue(entry.contains("版本：1.19.0"))
        assertTrue(entry.contains("设备：Meizu M381Q"))
        assertTrue(entry.contains("系统：Android 16"))
        assertTrue(entry.contains("最近操作：启动 > 主菜单"))
        assertTrue(entry.contains("RuntimeException"))
        // Auto-copy only for a genuinely new (grown) log, once.
        assertFalse(CrashLog.shouldAutoCopy(0L, 0L))
        assertTrue(CrashLog.shouldAutoCopy(0L, 512L))
        assertTrue(CrashLog.shouldAutoCopy(512L, 1024L))
        assertFalse(CrashLog.shouldAutoCopy(1024L, 1024L))
        assertFalse(CrashLog.shouldAutoCopy(1024L, 0L))
        // Breadcrumbs are capped and keep the newest actions.
        Breadcrumbs.clear()
        repeat(Breadcrumbs.MAX + 5) { Breadcrumbs.add("动作" + it) }
        val snap = Breadcrumbs.snapshot()
        assertEquals(Breadcrumbs.MAX, snap.size)
        assertEquals("动作5", snap.first())
        Breadcrumbs.clear()
        assertTrue(Breadcrumbs.snapshot().isEmpty())
    }
}
