package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/**
 * v2.8.0 performance round: stream/draw
 * predicates, enchant/item predicates and
 * survival/minimap/hunger/swim/inventory
 * predicates inlined, sixth batch. Same
 * decisions and values, expanded at the call
 * site instead of one more small call;
 * terrain, ecosystem, mesh faces, far
 * vertices, tool ids and render-distance
 * semantics are untouched; chunk hashes are
 * the exact pre-change values carried from
 * v1.97.0's goldens.
 */
class V280Test {

    private fun source(name: String): String {
        val candidates = listOf(
            File("src/main/java/com/tuxunworld/android/$name"),
            File("app/src/main/java/com/tuxunworld/android/$name"),
            File(
                "repo/app/src/main/java/com/tuxunworld/" +
                    "android/$name"
            )
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun streamPredicatesMatchOldFormulas() {
        var checked = 0
        var inCircle32 = 0
        val rnd = Random(280)
        for (i in 0 until 40000) {
            val cx = rnd.nextInt(-2000, 2000)
            val cz = rnd.nextInt(-2000, 2000)
            val px = rnd.nextInt(-2000, 2000)
            val pz = rnd.nextInt(-2000, 2000)
            val dist = max(abs(cx - px), abs(cz - pz))
            assertEquals(
                dist, ChunkPipeline.distance(cx, cz, px, pz)
            )
            val urgent = i % 3 == 0
            val base = if (urgent || dist <= 2) {
                dist
            } else {
                100 + dist
            }
            assertEquals(
                base,
                ChunkPipeline.priority(dist, urgent)
            )
            val dot = rnd.nextFloat() * 2f - 1f
            val tilt = when {
                urgent || dist <= 2 -> 0
                dot > 0.5f -> -minOf(8, dist)
                dot < -0.5f -> 8
                else -> 0
            }
            // Hot band (v5.6.0): ahead-and-near
            // queues at its own distance.
            val expected = if (
                !urgent && ChunkPipeline.isHot(dist, dot)
            ) {
                dist
            } else {
                base + tilt
            }
            assertEquals(
                expected,
                ChunkPipeline.priority(dist, urgent, dot)
            )
            val dx = rnd.nextInt(-40, 41)
            val dz = rnd.nextInt(-40, 41)
            val radius = rnd.nextInt(3, 33)
            val limit = radius + 0.75f
            assertEquals(
                dx * dx + dz * dz <= limit * limit,
                ChunkPipeline.inStreamCircle(dx, dz, radius)
            )
            val ulimit = radius + 1.75f
            assertEquals(
                dx * dx + dz * dz > ulimit * ulimit,
                ChunkPipeline.shouldUnloadCircle(dx, dz, radius)
            )
            assertEquals(
                dist > radius + 2,
                ChunkPipeline.shouldUnload(dist, radius)
            )
            assertEquals(
                dist <= radius + 1,
                ChunkPipeline.isNear(dist, radius)
            )
            assertEquals(
                dist > radius + 2,
                ChunkPipeline.staleFarTask(dist, radius)
            )
            val packed = ChunkPipeline.packCandidate(dx, dz)
            assertEquals(dx, ChunkPipeline.candidateDx(packed))
            assertEquals(dz, ChunkPipeline.candidateDz(packed))
            assertEquals(
                ((dx * dx + dz * dz) shl 14) or
                    ((dx + 64) shl 7) or (dz + 64),
                packed
            )
            val fogEnd = rnd.nextFloat() * 600f
            val nearSq = rnd.nextFloat() * 400000f
            assertEquals(
                fogEnd > 0f && nearSq > fogEnd * fogEnd,
                ChunkPipeline.fogCulled(nearSq, fogEnd)
            )
            assertEquals(
                fogEnd * fogEnd > 0f &&
                    nearSq > fogEnd * fogEnd,
                ChunkPipeline.fogCulledSq(
                    nearSq, fogEnd * fogEnd
                )
            )
            checked++
        }
        for (dz in -32..32) {
            for (dx in -32..32) {
                if (ChunkPipeline.inStreamCircle(dx, dz, 32)) {
                    inCircle32++
                }
            }
        }
        // Candidate table the scan walks each frame slice.
        val table = ChunkPipeline.streamCandidates(32)
        assertEquals(inCircle32, table.size)
        assertEquals(
            minOf(table.size, 640),
            ChunkPipeline.farScanEnd(table.size, 0)
        )
        assertEquals(
            minOf(table.size, 640),
            ChunkPipeline.missingScanEnd(table.size, 0)
        )
        for (detail in listOf(3, 9, 16, 26, 32)) {
            val cap = when {
                detail >= 24 -> 32
                detail >= 12 -> 24
                else -> 16
            }
            assertEquals(cap, ChunkPipeline.pendingMeshCap(detail))
            assertEquals(
                maxOf(6, cap / 4),
                ChunkPipeline.pendingMeshCap(detail, 0.9f)
            )
            assertTrue(
                ChunkPipeline.canSubmitMesh(0, 0, false, detail)
            )
            assertTrue(
                !ChunkPipeline.canSubmitMesh(
                    cap, 0, false, detail
                )
            )
            assertTrue(
                ChunkPipeline.canSubmitMesh(cap, 0, true, detail)
            )
            assertEquals(
                160 + detail, ChunkPipeline.farPriority(detail)
            )
            assertEquals(
                118 + detail / 4,
                ChunkPipeline.farPriority(detail, detail)
            )
            assertEquals(
                160 + detail + 5,
                ChunkPipeline.farPriority(detail + 5, detail)
            )
        }
        assertEquals(
            0L, ChunkPipeline.neighbourRemeshDue(1000L, 2)
        )
        assertEquals(
            1600L, ChunkPipeline.neighbourRemeshDue(1000L, 3)
        )
        assertEquals(5, ChunkPipeline.uploadSlice(9, 5))
        assertEquals(0, ChunkPipeline.uploadSlice(9, -1))
        assertEquals(3, ChunkPipeline.uploadFramesNeeded(10, 4))
        assertEquals(0, ChunkPipeline.uploadFramesNeeded(0, 4))
        assertTrue(ChunkPipeline.farUsable(6, 7))
        assertTrue(!ChunkPipeline.farUsable(0, 7))
        assertTrue(!ChunkPipeline.farUsable(6, 0))
        assertTrue(ChunkPipeline.farDrawnLive(false, true))
        assertTrue(!ChunkPipeline.farDrawnLive(true, true))
        assertTrue(ChunkPipeline.farDrawn(false, false))
        assertTrue(!ChunkPipeline.farDrawn(true, false))
        assertTrue(ChunkPipeline.farDrawn(10, 9, true))
        assertTrue(!ChunkPipeline.farDrawn(9, 9, true))
        assertTrue(ChunkPipeline.fullDrawSkipped(10, 9, true))
        assertTrue(!ChunkPipeline.fullDrawSkipped(10, 9, false))
        println(
            "v280 stream checked=$checked " +
                "inCircle32=$inCircle32 table=${table.size}"
        )
        assertTrue(checked == 40000 && inCircle32 > 3000)
    }

    @Test
    fun enchantPredicatesMatchOldFormulas() {
        val tools = listOf(
            Items.WOOD_PICK, Items.STONE_PICK,
            Items.WOOD_AXE, Items.STONE_AXE,
            Items.WOOD_HOE, Items.STONE_HOE,
            Items.FISHING_ROD, Items.IRON_PICK,
            Items.IRON_AXE, Items.IRON_HOE, Items.YAO_PICK
        )
        var checked = 0
        var variants = 0
        for (base in tools) {
            assertEquals(base, Enchants.baseItem(base))
            assertEquals(0, Enchants.typeOf(base))
            assertEquals(0, Enchants.levelOf(base))
            assertTrue(!Enchants.isVariant(base))
            for (type in 1..6) {
                for (level in 1..3) {
                    val id = 1000 + (base - 100) * 100 +
                        type * 10 + level
                    assertEquals(
                        id, Enchants.variantOf(base, type, level)
                    )
                    assertEquals(base, Enchants.baseItem(id))
                    assertEquals(type, Enchants.typeOf(id))
                    assertEquals(level, Enchants.levelOf(id))
                    assertEquals(
                        level, Enchants.levelOfType(id, type)
                    )
                    assertEquals(
                        0,
                        Enchants.levelOfType(
                            id, if (type == 6) 1 else type + 1
                        )
                    )
                    assertTrue(Enchants.isVariant(id))
                    assertTrue(!Enchants.isDual(id))
                    variants++
                    checked++
                }
            }
            for (t1 in 1..6) {
                for (t2 in t1 + 1..6) {
                    val id = Enchants.dualVariantOf(
                        base, t2, 2, t1, 3
                    )
                    assertEquals(
                        10000 + (base - 100) * 10000 +
                            t1 * 1000 + 3 * 100 + t2 * 10 + 2,
                        id
                    )
                    assertEquals(base, Enchants.baseItem(id))
                    assertTrue(Enchants.isDual(id))
                    assertTrue(Enchants.isVariant(id))
                    assertEquals(3, Enchants.levelOfType(id, t1))
                    assertEquals(2, Enchants.levelOfType(id, t2))
                    variants++
                    checked++
                }
            }
        }
        // Garbage ids are not variants.
        for (bad in listOf(-5, 0, 1, 999, 1000, 1099, 10000)) {
            assertTrue(!Enchants.isVariant(bad))
            checked++
        }
        val swift = Enchants.variantOf(
            Items.STONE_PICK, Enchants.SWIFT, 3
        )
        assertEquals(
            (1f + 0.35f * 3).toRawBits(),
            Enchants.digFactor(swift, true).toRawBits()
        )
        assertEquals(
            (1f + 0.15f * 3).toRawBits(),
            Enchants.digFactor(swift, false).toRawBits()
        )
        assertEquals(
            1f.toRawBits(),
            Enchants.digFactor(Items.STONE_PICK, true)
                .toRawBits()
        )
        val edge = Enchants.variantOf(
            Items.IRON_AXE, Enchants.EDGE, 2
        )
        assertEquals(4, Enchants.damageBonus(edge))
        assertEquals(0, Enchants.damageBonus(Items.IRON_AXE))
        val breath = Enchants.variantOf(
            Items.WOOD_PICK, Enchants.BREATH, 3
        )
        assertEquals(36, Enchants.breathSeconds(3))
        assertEquals(
            (12f / 36f).toRawBits(),
            Enchants.breathDrainFactor(breath).toRawBits()
        )
        assertEquals(
            1f.toRawBits(),
            Enchants.breathDrainFactor(Items.WOOD_PICK)
                .toRawBits()
        )
        val smelt = Enchants.variantOf(
            Items.STONE_PICK, Enchants.SMELT, 3
        )
        assertEquals(
            Items.IRON_INGOT,
            Enchants.smeltDrop(Blocks.IRON_ORE, smelt)
        )
        assertEquals(
            Blocks.GLASS.toInt(),
            Enchants.smeltDrop(Blocks.SAND, smelt)
        )
        assertEquals(3, Enchants.smeltBonusInterval(smelt))
        assertEquals(2, Enchants.costLevels(1))
        assertEquals(5, Enchants.costLevels(3))
        assertEquals(1, Enchants.costCrystal(2))
        assertEquals(2, Enchants.costCrystal(3))
        println(
            "v280 enchant checked=$checked variants=$variants"
        )
        assertTrue(variants > 300)
    }

    @Test
    fun itemPredicatesMatchOldDecisions() {
        val toolBases = setOf(
            Items.WOOD_PICK, Items.STONE_PICK,
            Items.WOOD_AXE, Items.STONE_AXE,
            Items.WOOD_HOE, Items.STONE_HOE,
            Items.FISHING_ROD, Items.IRON_PICK,
            Items.IRON_AXE, Items.IRON_HOE, Items.YAO_PICK
        )
        var checked = 0
        var tools = 0
        var foods = 0
        for (item in 0..Blocks.MAX_ID) {
            val base = Enchants.baseItem(item)
            assertEquals(base in toolBases, Items.isTool(item))
            assertEquals(
                base == Items.WOOD_HOE ||
                    base == Items.STONE_HOE ||
                    base == Items.IRON_HOE,
                Items.isHoe(item)
            )
            val wantFood = when (item) {
                Items.BERRY -> 4f
                Items.BERRY_BREAD -> 10f
                Items.BREAD -> 12f
                Items.RAW_FISH -> 6f
                Items.COOKED_FISH -> 16f
                Blocks.MUSHROOM_BROWN -> 3f
                Blocks.MUSHROOM_RED -> 2f
                else -> 0f
            }
            assertEquals(
                wantFood.toRawBits(),
                Items.foodValue(item).toRawBits()
            )
            assertEquals(wantFood > 0f, Items.isFood(item))
            val wantDur = when (base) {
                Items.WOOD_PICK, Items.WOOD_AXE,
                Items.WOOD_HOE -> 60
                Items.STONE_PICK, Items.STONE_AXE,
                Items.STONE_HOE -> 140
                Items.FISHING_ROD -> 80
                Items.IRON_PICK, Items.IRON_AXE,
                Items.IRON_HOE -> 320
                Items.YAO_PICK -> 900
                else -> 0
            }
            assertEquals(wantDur, Items.maxDurability(item))
            assertTrue(
                Items.inCategory(item, Items.CAT_ALL)
            )
            assertEquals(
                Items.categoryOf(item) == Items.CAT_TOOLS,
                Items.inCategory(item, Items.CAT_TOOLS)
            )
            if (Items.isTool(item)) tools++
            if (Items.isFood(item)) foods++
            checked++
        }
        assertEquals(
            2.6f.toRawBits(),
            Items.digMultiplier(Items.WOOD_PICK, Blocks.STONE)
                .toRawBits()
        )
        assertEquals(
            4.2f.toRawBits(),
            Items.digMultiplier(Items.STONE_PICK, Blocks.STONE)
                .toRawBits()
        )
        assertEquals(
            6.5f.toRawBits(),
            Items.digMultiplier(Items.IRON_PICK, Blocks.STONE)
                .toRawBits()
        )
        assertEquals(
            1f.toRawBits(),
            Items.digMultiplier(0, Blocks.STONE).toRawBits()
        )
        assertEquals(
            4.2f.toRawBits(),
            Items.digMultiplier(Items.STONE_AXE, Blocks.LOG)
                .toRawBits()
        )
        assertEquals(
            3.2f.toRawBits(),
            Items.digMultiplier(Items.STONE_HOE, Blocks.GRASS)
                .toRawBits()
        )
        val swift = Enchants.variantOf(
            Items.STONE_PICK, Enchants.SWIFT, 2
        )
        assertEquals(
            (4.2f * (1f + 0.35f * 2)).toRawBits(),
            Items.digMultiplier(swift, Blocks.STONE)
                .toRawBits()
        )
        println(
            "v280 items checked=$checked tools=$tools " +
                "foods=$foods"
        )
        assertEquals(11, tools) // v6.3.0 yao pick
        assertEquals(7, foods) // v6.65.0 mushrooms
    }

    @Test
    fun survivalAndInventoryMatchOldFormulas() {
        var checked = 0
        val rnd = Random(281)
        for (i in 0 until 20000) {
            val t = rnd.nextFloat() * 1.2f - 0.1f
            assertEquals(
                t >= 0.55f && t < 0.95f, Survival.isNight(t)
            )
            assertEquals(
                t in 0.02f..0.48f, Survival.isDaytime(t)
            )
            assertEquals(
                Survival.isNight(t), Survival.canSleep(t)
            )
            val vy = -rnd.nextFloat() * 40f
            val speed = -vy
            val height = speed * speed / (2f * Movement.GRAVITY)
            val wantFall = Survival.fallDamageForDistance(height)
            assertEquals(wantFall, Survival.fallDamage(vy))
            val hunger = rnd.nextFloat() * 24f - 2f
            assertEquals(
                hunger > 6f, Hunger.canSprint(hunger, false)
            )
            assertTrue(Hunger.canSprint(hunger, true))
            assertEquals(
                hunger >= 19.99f, Hunger.canRegen(hunger, false)
            )
            assertEquals(
                kotlin.math.ceil(
                    hunger.coerceIn(0f, 20f)
                ).toInt(),
                Hunger.displayPoints(hunger)
            )
            val wx = rnd.nextInt(-100000, 100000)
            val px = rnd.nextInt(-100000, 100000)
            assertEquals(
                32 + (wx - px) / 3, Minimap.cellX(wx, px)
            )
            assertEquals(
                32 + (wx - px) / 3, Minimap.cellZ(wx, px)
            )
            val cell = Minimap.cellX(wx, px)
            assertEquals(cell in 0 until 65, Minimap.inside(cell))
            assertEquals(
                cell.coerceIn(0, 64), Minimap.markerCell(wx, px)
            )
            checked++
        }
        assertEquals(65 * 65, Minimap.SIZE * Minimap.SIZE)
        assertEquals(2, Minimap.nextMode(1))
        assertEquals(1, Minimap.nextMode(2))
        assertEquals(
            (-3.8f).toRawBits(),
            Swim.targetVy(true, false, true).toRawBits()
        )
        assertEquals(
            4.4f.toRawBits(),
            Swim.targetVy(false, true, false).toRawBits()
        )
        assertEquals(
            1.2f.toRawBits(),
            Swim.targetVy(false, false, true).toRawBits()
        )
        assertEquals(
            0.35f.toRawBits(),
            Swim.targetVy(false, false, false).toRawBits()
        )
        assertEquals(2, Hunger.starveHealth(1))
        assertEquals(9, Hunger.starveHealth(10))
        assertEquals(null, Hunger.eat(20f, 4f))
        assertEquals(
            14f.toRawBits(), Hunger.eat(10f, 4f)!!.toRawBits()
        )
        val inv = Inventory()
        assertEquals(0, inv.count(Blocks.STONE.toInt()))
        assertTrue(!inv.canPlace(Blocks.STONE.toInt()))
        inv.add(Blocks.STONE.toInt(), 130)
        assertEquals(130, inv.count(Blocks.STONE.toInt()))
        assertTrue(inv.canPlace(Blocks.STONE.toInt()))
        assertEquals(64, inv.dropAmount(Blocks.STONE.toInt()))
        inv.creative = true
        assertTrue(inv.canPlace(999))
        assertEquals(64, inv.dropAmount(999))
        assertEquals(0, Inventory.stacksFor(0))
        assertEquals(1, Inventory.stacksFor(64))
        assertEquals(3, Inventory.stacksFor(130))
        assertEquals("×0", Inventory.countLabel(0, false))
        assertEquals("×12", Inventory.countLabel(12, false))
        assertEquals(
            "×130（3组）", Inventory.countLabel(130, false)
        )
        assertEquals("∞", Inventory.countLabel(130, true))
        println("v280 survival checked=$checked")
        assertEquals(20000, checked)
    }

    @Test
    fun chunksMatchPreChangeGoldens() {
        val cases = listOf(
            ChunkCase(20261215L, 14, true, 128, 0, 0,
                -6084632194954749973L),
            ChunkCase(20261215L, 14, true, 128, 3, -2,
                -2212445433273919057L),
            ChunkCase(20261215L, 14, true, 128, -40, 25,
                -1636343793088492697L),
            ChunkCase(20261215L, 14, true, 312, 0, 0,
                -4675578313714568790L),
            ChunkCase(20261215L, 14, true, 312, 3, -2,
                6337891285908866739L),
            ChunkCase(424242L, 11, true, 0, 0, 0,
                -4966355258677971032L),
            ChunkCase(424242L, 5, false, 0, -40, 25,
                -3189626112210016168L),
            ChunkCase(-98765L, 14, false, 208, 500, -500,
                120740072740047987L)
        )
        for (c in cases) {
            val w = World(
                c.seed, c.version, c.exaggerated, 0.3f,
                0, c.depth
            )
            val snap = w.generateChunkData(c.cx, c.cz)
                .snapshot()
            var h = 0L
            for (v in snap) h = h * 31 + v
            assertEquals(
                "chunk v${c.version} depth${c.depth} " +
                    "${c.cx},${c.cz}",
                c.hash, h
            )
        }
    }

    private class ChunkCase(
        val seed: Long,
        val version: Int,
        val exaggerated: Boolean,
        val depth: Int,
        val cx: Int,
        val cz: Int,
        val hash: Long
    )

    @Test
    fun wiringGuards() {
        val pipeline = source("ChunkPipeline.kt")
        for (needle in listOf(
            "inline fun distance(",
            "inline fun priority(",
            "inline fun inStreamCircle(",
            "inline fun shouldUnloadCircle(",
            "inline fun fogCulledSq(",
            "inline fun packCandidate(",
            "inline fun candidateDx(",
            "inline fun farScanEnd(",
            "inline fun missingScanEnd(",
            "inline fun farDrawnLive(",
            "inline fun farUsable(",
            "inline fun farPriority(",
            "inline fun canSubmitMesh(",
            "inline fun pendingMeshCap(",
            "inline fun chunkOriginUniform("
        )) {
            assertTrue(needle, pipeline.contains(needle))
        }
        val enchant = source("Enchant.kt")
        for (needle in listOf(
            "inline fun variantOf(",
            "inline fun isVariant(",
            "inline fun baseItem(",
            "inline fun levelOfType(",
            "inline fun digFactor(",
            "inline fun breathDrainFactor(",
            "@PublishedApi internal inline fun isType("
        )) {
            assertTrue(needle, enchant.contains(needle))
        }
        val items = source("Items.kt")
        for (needle in listOf(
            "inline fun categoryOf(",
            "inline fun isTool(",
            "inline fun foodValue(",
            "inline fun digMultiplier(",
            "@PublishedApi internal inline fun isStoneLike("
        )) {
            assertTrue(needle, items.contains(needle))
        }
        val survival = source("Survival.kt")
        for (needle in listOf(
            "inline fun fallDamage(",
            "inline fun isNight(",
            "inline fun cellX(",
            "inline fun canSprint(",
            "inline fun targetVy("
        )) {
            assertTrue(needle, survival.contains(needle))
        }
        val inventory = source("Inventory.kt")
        for (needle in listOf(
            "inline fun count(",
            "inline fun canPlace(",
            "inline fun stacksFor(",
            "@PublishedApi internal val counts"
        )) {
            assertTrue(needle, inventory.contains(needle))
        }
    }
}
