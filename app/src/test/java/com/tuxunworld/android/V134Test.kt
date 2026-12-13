package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.34.0: enchanting deepened — second slot, 熔炼/潜息, panel
 * shortfall text, trade/chest experience. Pure logic here; panel
 * rendering and dual-diamond marks are code-reviewed, device
 * verification pending.
 */
class V134Test {

    private fun richExp(): Experience {
        val exp = Experience()
        // Level 12 with progress to spare.
        exp.gain((0..11).sumOf { Experience.needFor(it) } + 3)
        assertEquals(12, exp.level)
        return exp
    }

    @Test
    fun dualEncodingRoundTripAndCanonicalOrder() {
        val bases = listOf(
            Items.WOOD_PICK, Items.STONE_AXE, Items.IRON_HOE,
            Items.FISHING_ROD, Items.IRON_PICK
        )
        for (base in bases) {
            for (t1 in Enchants.TYPES) {
                for (t2 in Enchants.TYPES) {
                    if (t1 >= t2) continue
                    for (l1 in 1..3) {
                        for (l2 in 1..3) {
                            val dual = Enchants.dualVariantOf(
                                base, t1, l1, t2, l2
                            )
                            // Apply order does not matter.
                            assertEquals(
                                dual,
                                Enchants.dualVariantOf(
                                    base, t2, l2, t1, l1
                                )
                            )
                            assertTrue(dual >= 10000)
                            assertTrue(Enchants.isVariant(dual))
                            assertTrue(Enchants.isDual(dual))
                            assertEquals(base, Enchants.baseItem(dual))
                            assertEquals(t1, Enchants.typeOf(dual))
                            assertEquals(l1, Enchants.levelOf(dual))
                            assertEquals(
                                l1, Enchants.levelOfType(dual, t1)
                            )
                            assertEquals(
                                l2, Enchants.levelOfType(dual, t2)
                            )
                            assertEquals(
                                listOf(t1 to l1, t2 to l2),
                                Enchants.enchantsOf(dual)
                            )
                            assertTrue(Items.isTool(dual))
                            assertEquals(
                                Items.maxDurability(base),
                                Items.maxDurability(dual)
                            )
                        }
                    }
                }
            }
        }
        // Garbage ids in the dual range are not variants.
        assertFalse(Enchants.isVariant(99999))
        assertFalse(Enchants.isVariant(10000))
        // Same type twice is not a legal dual.
        val sameType = 10000 + (Items.STONE_PICK - 100) * 10000 +
            Enchants.SWIFT * 1000 + 100 + Enchants.SWIFT * 10 + 1
        assertFalse(Enchants.isVariant(sameType))
        // Display name carries both.
        val named = Enchants.dualVariantOf(
            Items.STONE_PICK, Enchants.FORTUNE, 1, Enchants.SWIFT, 2
        )
        assertEquals("石镐·疾掘II+聚宝I", Items.name(named))
    }

    @Test
    fun oldSingleEncodingUnchanged() {
        // v1.19.0 ids parse exactly as before (old saves keep tools).
        val old = 1000 + (Items.IRON_PICK - 100) * 100 +
            Enchants.FORTUNE * 10 + 2
        assertTrue(Enchants.isVariant(old))
        assertFalse(Enchants.isDual(old))
        assertEquals(Items.IRON_PICK, Enchants.baseItem(old))
        assertEquals(Enchants.FORTUNE, Enchants.typeOf(old))
        assertEquals(2, Enchants.levelOf(old))
        assertEquals(
            listOf(Enchants.FORTUNE to 2), Enchants.enchantsOf(old)
        )
        assertEquals("铁镐·聚宝II", Items.name(old))
        // Inventory + durability save round trip for a dual tool.
        val dual = Enchants.dualVariantOf(
            Items.IRON_PICK, Enchants.SWIFT, 3, Enchants.SMELT, 2
        )
        val inv = Inventory()
        inv.add(old, 1)
        inv.add(dual, 2)
        val restored = Inventory()
        assertTrue(restored.decode(inv.encode()))
        assertEquals(1, restored.count(old))
        assertEquals(2, restored.count(dual))
        val durability = ToolDurability()
        durability.setRemaining(dual, 123)
        val restoredDurability = ToolDurability()
        restoredDurability.decode(durability.encode())
        assertEquals(123, restoredDurability.remaining(dual))
        // Hotbar encoding keeps dual ids.
        val hotbar = listOf(dual, old, Items.STICK)
        assertEquals(
            hotbar,
            Inventory.decodeHotbar(
                Inventory.encodeHotbar(hotbar), listOf(1, 2, 3)
            )
        )
    }

    @Test
    fun secondSlotAndUpgradeInPlace() {
        val inv = Inventory()
        inv.add(Items.STONE_PICK, 1)
        inv.add(Blocks.CRYSTAL.toInt(), 10)
        val exp = richExp()
        fun option(source: Int, type: Int) =
            Enchants.optionsFor(inv).first {
                it.source == source && it.type == type
            }
        // Plain -> 疾掘 I (2 levels + 1 crystal).
        val swift1 = Enchants.apply(
            inv, exp, option(Items.STONE_PICK, Enchants.SWIFT)
        )
        assertEquals(
            Enchants.variantOf(Items.STONE_PICK, Enchants.SWIFT, 1),
            swift1
        )
        assertEquals(10, exp.level)
        assertEquals(9, inv.count(Blocks.CRYSTAL.toInt()))
        // Different type goes into the second slot, first one kept.
        val second = option(swift1, Enchants.FORTUNE)
        assertTrue(second.addsSecond)
        assertFalse(second.overwrites)
        assertEquals(1, second.targetLevel)
        val dual = Enchants.apply(inv, exp, second)
        assertEquals(
            Enchants.dualVariantOf(
                Items.STONE_PICK, Enchants.SWIFT, 1,
                Enchants.FORTUNE, 1
            ),
            dual
        )
        assertEquals(0, inv.count(swift1))
        assertEquals(1, inv.count(dual))
        // Upgrading one slot leaves the other untouched.
        val upgrade = option(dual, Enchants.SWIFT)
        assertEquals(2, upgrade.targetLevel)
        assertFalse(upgrade.addsSecond)
        assertFalse(upgrade.overwrites)
        val upgraded = Enchants.apply(inv, exp, upgrade)
        assertEquals(
            listOf(Enchants.SWIFT to 2, Enchants.FORTUNE to 1),
            Enchants.enchantsOf(upgraded)
        )
        // Maxed type offers no further upgrade row.
        val maxed = Enchants.dualVariantOf(
            Items.STONE_PICK, Enchants.SWIFT, 3, Enchants.FORTUNE, 1
        )
        assertEquals(0, Enchants.targetLevel(maxed, Enchants.SWIFT))
        assertEquals(2, Enchants.targetLevel(maxed, Enchants.FORTUNE))
    }

    @Test
    fun fullSlotsReplaceLowerLevelNamed() {
        // Both slots taken: third type replaces the lower level.
        val dual = Enchants.dualVariantOf(
            Items.IRON_AXE, Enchants.SWIFT, 3, Enchants.EDGE, 1
        )
        assertEquals(
            Enchants.EDGE to 1,
            Enchants.replacedBy(dual, Enchants.TOUGH)
        )
        val result = Enchants.withEnchant(dual, Enchants.TOUGH)
        assertEquals(
            listOf(Enchants.SWIFT to 3, Enchants.TOUGH to 1),
            Enchants.enchantsOf(result)
        )
        // Tie: the higher-numbered type goes.
        val tied = Enchants.dualVariantOf(
            Items.IRON_AXE, Enchants.SWIFT, 2, Enchants.EDGE, 2
        )
        assertEquals(
            Enchants.EDGE to 2,
            Enchants.replacedBy(tied, Enchants.BREATH)
        )
        // Carried type / free slot never replaces.
        assertEquals(0 to 0, Enchants.replacedBy(dual, Enchants.SWIFT))
        val single = Enchants.variantOf(
            Items.IRON_AXE, Enchants.SWIFT, 3
        )
        assertEquals(
            0 to 0, Enchants.replacedBy(single, Enchants.EDGE)
        )
        assertEquals(0 to 0, Enchants.replacedBy(Items.IRON_AXE, 1))
        // Panel option exposes the named victim.
        val inv = Inventory()
        inv.add(dual, 1)
        val option = Enchants.optionsFor(inv).first {
            it.source == dual && it.type == Enchants.TOUGH
        }
        assertTrue(option.overwrites)
        assertEquals(Enchants.EDGE, option.replacedType)
        assertEquals(1, option.replacedLevel)
    }

    @Test
    fun costsAndShortfallText() {
        val inv = Inventory()
        inv.add(Items.WOOD_PICK, 1)
        inv.add(Blocks.CRYSTAL.toInt(), 0)
        val exp = Experience()
        exp.gain(Experience.needFor(0)) // level 1
        val option = Enchants.optionsFor(inv).first {
            it.source == Items.WOOD_PICK && it.type == Enchants.SMELT
        }
        // I costs 2 levels + 1 crystal: short both.
        assertFalse(Enchants.canAfford(inv, exp, option))
        assertEquals(
            "还差 1 级、还差 1 水晶矿石",
            Enchants.missingText(inv, exp, option)
        )
        assertEquals(-1, Enchants.apply(inv, exp, option))
        assertEquals(1, inv.count(Items.WOOD_PICK))
        assertEquals(1, exp.level)
        // Enough levels, still no crystal.
        exp.gain(Experience.needFor(1))
        assertEquals(
            "还差 1 水晶矿石",
            Enchants.missingText(inv, exp, option)
        )
        inv.add(Blocks.CRYSTAL.toInt(), 1)
        assertNull(Enchants.missingText(inv, exp, option))
        assertTrue(Enchants.canAfford(inv, exp, option))
        // Creative: free, no shortfall.
        val creative = Inventory()
        creative.creative = true
        val free = Enchants.optionsFor(creative).first {
            it.source == Items.IRON_PICK && it.type == Enchants.BREATH
        }
        assertNull(Enchants.missingText(creative, Experience(), free))
        assertTrue(
            Enchants.apply(creative, Experience(), free) > 1000
        )
    }

    @Test
    fun smeltDropsByLevel() {
        val smelt1 = Enchants.variantOf(
            Items.STONE_PICK, Enchants.SMELT, 1
        )
        val smelt2 = Enchants.variantOf(
            Items.STONE_PICK, Enchants.SMELT, 2
        )
        val smelt3 = Enchants.variantOf(
            Items.STONE_PICK, Enchants.SMELT, 3
        )
        assertEquals(
            Items.IRON_INGOT,
            Enchants.smeltDrop(Blocks.IRON_ORE, smelt1)
        )
        assertNull(Enchants.smeltDrop(Blocks.SAND, smelt1))
        assertEquals(
            Blocks.GLASS.toInt(),
            Enchants.smeltDrop(Blocks.SAND, smelt2)
        )
        // No smelted form: untouched at every level.
        for (tool in listOf(smelt1, smelt2, smelt3)) {
            assertNull(Enchants.smeltDrop(Blocks.GOLD, tool))
            assertNull(Enchants.smeltDrop(Blocks.CRYSTAL, tool))
            assertNull(Enchants.smeltDrop(Blocks.STONE, tool))
            assertNull(Enchants.smeltDrop(Blocks.LOG, tool))
        }
        // Plain / other-enchant tools never smelt.
        assertNull(
            Enchants.smeltDrop(Blocks.IRON_ORE, Items.STONE_PICK)
        )
        assertNull(
            Enchants.smeltDrop(
                Blocks.IRON_ORE,
                Enchants.variantOf(
                    Items.STONE_PICK, Enchants.SWIFT, 3
                )
            )
        )
        // III bonus interval + deterministic counter.
        assertEquals(0, Enchants.smeltBonusInterval(smelt2))
        assertEquals(3, Enchants.smeltBonusInterval(smelt3))
        val counter = UseCounter()
        assertFalse(counter.tick(smelt3, 3))
        assertFalse(counter.tick(smelt3, 3))
        assertTrue(counter.tick(smelt3, 3))
        // Dual 熔炼+聚宝: both effects live on one tool.
        val dual = Enchants.dualVariantOf(
            Items.IRON_PICK, Enchants.FORTUNE, 3, Enchants.SMELT, 3
        )
        assertEquals(
            Items.IRON_INGOT,
            Enchants.smeltDrop(Blocks.IRON_ORE, dual)
        )
        assertEquals(2, Enchants.fortuneInterval(dual))
        assertEquals(3, Enchants.smeltBonusInterval(dual))
    }

    @Test
    fun breathAirByLevel() {
        assertEquals(12, Enchants.breathSeconds(0))
        assertEquals(20, Enchants.breathSeconds(1))
        assertEquals(28, Enchants.breathSeconds(2))
        assertEquals(36, Enchants.breathSeconds(3))
        // Drain factor makes total air match the advertised seconds
        // against the survival air pool.
        for (level in 1..3) {
            val tool = Enchants.variantOf(
                Items.FISHING_ROD, Enchants.BREATH, level
            )
            val total = Survival.AIR_SECONDS /
                Enchants.breathDrainFactor(tool)
            assertEquals(
                Enchants.breathSeconds(level).toFloat(), total, 0.001f
            )
        }
        assertEquals(
            1f,
            Enchants.breathDrainFactor(Items.FISHING_ROD), 0f
        )
        // Dual 潜息+坚韧 both apply.
        val dual = Enchants.dualVariantOf(
            Items.FISHING_ROD, Enchants.TOUGH, 2, Enchants.BREATH, 3
        )
        assertEquals(3, Enchants.wearInterval(dual))
        assertEquals(
            12f / 36f, Enchants.breathDrainFactor(dual), 0.001f
        )
    }

    @Test
    fun dualEffectsStackAndDescribe() {
        val dual = Enchants.dualVariantOf(
            Items.IRON_AXE, Enchants.SWIFT, 2, Enchants.EDGE, 3
        )
        // 疾掘 dig factor and 锋芒 damage at the same time.
        val plain = Items.digMultiplier(Items.IRON_AXE, Blocks.LOG)
        assertEquals(
            plain * 1.7f,
            Items.digMultiplier(dual, Blocks.LOG), 0.001f
        )
        assertEquals(8 + 6, Survival.attackDamage(dual))
        // Inventory description lists both effects.
        val text = Items.describe(dual)
        assertTrue(text.contains("疾掘II"))
        assertTrue(text.contains("锋芒III"))
        assertTrue(text.contains("打怪伤害 +6"))
        // Plain tool description unchanged in shape.
        assertFalse(Items.describe(Items.IRON_AXE).contains("疾掘"))
        // Effect texts for the new types.
        assertTrue(
            Enchants.effectText(Enchants.SMELT, 1).contains("铁锭")
        )
        assertTrue(
            Enchants.effectText(Enchants.BREATH, 3).contains("36")
        )
    }

    @Test
    fun optionsOrderOwnedFirst() {
        val inv = Inventory()
        inv.creative = true
        val dual = Enchants.dualVariantOf(
            Items.STONE_PICK, Enchants.SWIFT, 1, Enchants.BREATH, 1
        )
        inv.add(dual, 1)
        inv.add(Items.WOOD_AXE, 1)
        val options = Enchants.optionsFor(inv)
        // Owned enchanted first, owned plain next, creative kinds
        // after; six types per source.
        assertEquals(dual, options[0].source)
        assertEquals(Items.WOOD_AXE, options[6].source)
        assertTrue(options.size > 60)
        val sources = options.map { it.source }.distinct()
        assertEquals(dual, sources[0])
        assertEquals(Items.WOOD_AXE, sources[1])
        // Survival: only owned tools appear.
        val survival = Inventory()
        survival.add(Items.WOOD_PICK, 2)
        val survivalOptions = Enchants.optionsFor(survival)
        assertEquals(6, survivalOptions.size)
        assertTrue(
            survivalOptions.all { it.source == Items.WOOD_PICK }
        )
        assertEquals(
            Enchants.TYPES, survivalOptions.map { it.type }
        )
    }

    @Test
    fun newExperienceSources() {
        assertEquals(3, Experience.XP_TRADE)
        assertEquals(6, Experience.XP_CHEST)
        // Existing sources unchanged (no inflation).
        assertEquals(3, Experience.XP_COAL)
        assertEquals(12, Experience.XP_CRYSTAL)
        assertEquals(6, Experience.XP_MONSTER)
        assertEquals(5, Experience.XP_FISH)
        assertEquals(4, Experience.XP_HARVEST)
    }
}
