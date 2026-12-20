package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * v3.3.0 performance round: HUD layout, map coordinate,
 * render lighting and building predicates inlined,
 * eleventh batch. Same decisions and values; terrain,
 * ecosystem, mesh faces, far vertices, block ids, save
 * encoding and render-distance semantics are untouched.
 */
class V330Test {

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
    fun sprintAndPointerMatchOldFormula() {
        val rnd = Random(330)
        var checked = 0
        var sprint = 0
        repeat(40000) {
            val x = rnd.nextFloat() * 2.4f - 1.2f
            val f = rnd.nextFloat() * 2.4f - 1.2f
            val old = sqrt(x * x + f * f) > 0.92f && f > 0.5f
            assertEquals(
                old, PointerTracker.isSprintPush(x, f)
            )
            if (old) sprint++
            checked++
        }
        // Boundary shapes: full forward sprints, full
        // sideways and full back never do.
        assertTrue(PointerTracker.isSprintPush(0f, 1f))
        assertTrue(!PointerTracker.isSprintPush(1f, 0f))
        assertTrue(!PointerTracker.isSprintPush(0f, -1f))
        assertTrue(!PointerTracker.isSprintPush(0f, 0.92f))
        val tracker = PointerTracker()
        assertEquals(null, tracker.roleOf(1))
        assertTrue(!tracker.hasRole(TouchRole.JOYSTICK))
        tracker.assign(1, TouchRole.JOYSTICK)
        tracker.assign(2, TouchRole.LOOK)
        assertEquals(TouchRole.JOYSTICK, tracker.roleOf(1))
        assertEquals(TouchRole.LOOK, tracker.roleOf(2))
        assertTrue(tracker.hasRole(TouchRole.JOYSTICK))
        assertTrue(tracker.hasRole(TouchRole.LOOK))
        assertTrue(!tracker.hasRole(TouchRole.JUMP))
        assertEquals(
            TouchRole.JOYSTICK, tracker.release(1)
        )
        assertTrue(!tracker.hasRole(TouchRole.JOYSTICK))
        println("V330 sprint checked=$checked sprint=$sprint")
        assertTrue(sprint > 1000)
    }

    @Test
    fun mapScaleMatchesOldFormula() {
        var checked = 0
        for (scale in listOf(
            -1f, 0f, 0.01f, 0.045f, 0.1f, 0.55f, 1f,
            3.2f, 10f
        )) {
            assertEquals(
                scale.coerceIn(MapView.MIN_SCALE, 3.2f),
                MapView.clampScale(scale)
            )
            var cell = 1
            while (cell * scale < 4f && cell < 131072) cell *= 2 // v6.505 global span
            assertEquals(cell, MapView.cellBlocks(scale))
            checked += 2
            for (w in listOf(0, 320, 1080, 2400)) {
                val oldSpan =
                    if (scale <= 0f) 0 else (w / scale).toInt()
                assertEquals(
                    oldSpan, MapView.spanBlocks(w, scale)
                )
                assertEquals(
                    abs(oldSpan) > 0,
                    MapView.isFiniteSpan(w, scale)
                )
                if (scale > 0f) {
                    assertEquals(
                        (w / (cell * scale)).toInt() + 2,
                        MapView.gridCells(w, scale)
                    )
                    // Sample grid stays bounded at every
                    // real zoom (v5.6.0 4px cell floor;
                    // the ANR-fix promise, render cols
                    // also coerce to MAX_GRID).
                    if (scale >= MapView.MIN_SCALE) {
                        assertTrue(
                            MapView.gridCells(w, scale) <=
                                w / 4 + 3
                        )
                    }
                }
                checked += 3
            }
        }
        // Biome names still route through RegionLabel.
        for (biome in Survival.Biome.entries) {
            for (h in listOf(20, 64, 120)) {
                assertEquals(
                    RegionLabel.name(biome, h, World.SEA),
                    MapView.biomeName(biome, h)
                )
                checked++
            }
        }
        println("V330 map checked=$checked")
    }

    @Test
    fun buildingMatchesOldValues() {
        var checked = 0
        var stone = 0
        var wood = 0
        var named = 0
        for (b in 0..1023) {
            val kind = Building.kindOf(b)
            // itemOf round-trips building variants to
            // their bag item, everything else to itself.
            val item = Building.itemOf(b)
            if (kind >= 0) {
                assertTrue(Building.isBuildingItem(item))
                assertEquals(
                    kind,
                    Building.kindOf(
                        Building.placedId(item, 0)
                    )
                )
            } else {
                assertEquals(b, item)
            }
            val name = Building.nameOf(b)
            assertTrue(name.isNotEmpty())
            if (kind >= 0) {
                assertTrue(name != "方块")
                named++
            } else {
                assertEquals("方块", name)
            }
            assertTrue(Building.hardness(b) > 0f)
            assertTrue(Building.color(b) != 0)
            if (Building.isStoneLike(b)) stone++
            if (Building.isWoodLike(b)) wood++
            assertTrue(
                !Building.isStoneLike(b) ||
                    !Building.isWoodLike(b)
            )
            checked += 6
        }
        // Placed variants: every bag item, every facing
        // shape, clamped facings included.
        var placed = 0
        for (item in 0..300) {
            assertEquals(
                Building.placedId(item, 0),
                Building.iconBlock(item)
            )
            assertEquals(
                item in Items.WOOL_RED..Items.ARCH_DECK,
                Building.isBuildingItem(item)
            )
            for (f in -1..5) {
                val id = Building.placedId(item, f)
                if (Building.isBuildingItem(item)) {
                    assertTrue(Building.isAny(id))
                    assertEquals(
                        item, Building.itemOf(id)
                    )
                    placed++
                } else {
                    assertEquals(Blocks.AIR, id)
                }
                checked++
            }
        }
        println(
            "V330 building checked=$checked stone=$stone " +
                "wood=$wood named=$named placed=$placed"
        )
        assertTrue(stone > 0 && wood > 0 && named > 50)
        assertTrue(placed > 300)
    }

    @Test
    fun facingBedBitsPitchMatchOldFormula() {
        val rnd = Random(331)
        var checked = 0
        val counts = IntArray(4)
        repeat(40000) {
            val yaw = rnd.nextFloat() * 12.566f - 6.283f
            val fx = kotlin.math.sin(yaw)
            val fz = -kotlin.math.cos(yaw)
            val old = if (abs(fz) >= abs(fx)) {
                if (fz >= 0f) 0 else 2
            } else {
                if (fx >= 0f) 1 else 3
            }
            assertEquals(old, Blocks.facingFromYaw(yaw))
            counts[old]++
            checked++
        }
        for (c in counts) assertTrue(c > 5000)
        // Bed halves point at each other, both ways.
        for (f in 0..3) {
            val foot = Blocks.bedFootId(f)
            val head = Blocks.bedHeadId(f)
            val fromFoot = Blocks.bedPartnerOffset(foot)
            val fromHead = Blocks.bedPartnerOffset(head)
            assertEquals(-fromFoot[0], fromHead[0])
            assertEquals(-fromFoot[1], fromHead[1])
            assertEquals(
                1, abs(fromFoot[0]) + abs(fromFoot[1])
            )
            checked += 3
        }
        for (size in -1..200) {
            val old = when {
                size <= 2 -> 1
                size <= 4 -> 2
                size <= 8 -> 3
                size <= 16 -> 4
                size <= 32 -> 5
                size <= 64 -> 6
                else -> 0
            }
            assertEquals(old, PackedSection.bitsFor(size))
            checked++
        }
        repeat(20000) {
            val p = rnd.nextFloat() * 8f - 4f
            assertEquals(
                minOf(1.55f, maxOf(-1.55f, p)),
                World.clampPitch(p)
            )
            checked++
        }
        println("V330 facing checked=$checked")
    }

    @Test
    fun wiringGuards() {
        val hud = source("HudView.kt")
        assertTrue(hud.contains("inline fun roleOf"))
        assertTrue(hud.contains("inline fun hasRole"))
        assertTrue(hud.contains("inline fun isSprintPush"))
        assertTrue(hud.contains("private inline fun dp("))
        assertTrue(hud.contains("private inline fun joyRadius"))
        assertTrue(hud.contains("private inline fun layoutOff"))
        assertTrue(hud.contains("private inline fun joyCenterX"))
        assertTrue(hud.contains("private inline fun joyCenterY"))
        assertTrue(
            hud.contains("private inline fun hotbarSlotSize")
        )
        val map = source("MapView.kt")
        assertTrue(map.contains("private inline fun density"))
        assertTrue(map.contains("private inline fun screenX"))
        assertTrue(map.contains("private inline fun screenY"))
        // v6.4.0: dim/shade moved into the unified
        // map engine as unexplored()/shade().
        val engine = source("MapEngine.kt")
        assertTrue(engine.contains("fun unexplored("))
        assertTrue(engine.contains("fun shade("))
        assertTrue(map.contains("inline fun clampScale"))
        assertTrue(map.contains("inline fun cellBlocks"))
        assertTrue(map.contains("inline fun gridCells"))
        assertTrue(map.contains("inline fun spanBlocks"))
        assertTrue(map.contains("inline fun isFiniteSpan"))
        assertTrue(map.contains("inline fun biomeName"))
        val renderer = source("Renderer.kt")
        assertTrue(renderer.contains("inline fun eyeY"))
        assertTrue(
            renderer.contains("private inline fun ridingCart")
        )
        assertTrue(
            renderer.contains("private inline fun aheadDot")
        )
        assertTrue(
            renderer.contains(
                "private inline fun nearestChunkDistSq"
            )
        )
        assertTrue(
            renderer.contains("private inline fun chunkFade")
        )
        assertTrue(renderer.contains("private inline fun sunSin"))
        assertTrue(renderer.contains("private inline fun sunCos"))
        assertTrue(
            renderer.contains("private inline fun daylight")
        )
        assertTrue(
            renderer.contains("private inline fun brightness")
        )
        assertTrue(
            renderer.contains("private inline fun mixFlash")
        )
        assertTrue(
            renderer.contains("private inline fun heldItem")
        )
        assertTrue(
            renderer.contains("private inline fun flowKey")
        )
        val building = source("Building.kt")
        assertTrue(building.contains("inline fun placedId"))
        assertTrue(building.contains("inline fun iconBlock"))
        assertTrue(building.contains("inline fun isBuildingItem"))
        assertTrue(building.contains("inline fun itemOf"))
        assertTrue(building.contains("inline fun nameOf"))
        assertTrue(building.contains("inline fun hardness"))
        assertTrue(building.contains("inline fun isStoneLike"))
        assertTrue(building.contains("inline fun isWoodLike"))
        assertTrue(building.contains("inline fun color(b"))
        val world = source("World.kt")
        assertTrue(world.contains("inline fun bedPartnerOffset"))
        assertTrue(world.contains("inline fun facingFromYaw"))
        assertTrue(world.contains("inline fun bitsFor"))
        assertTrue(world.contains("inline fun clampPitch"))
        val gradle = listOf(
            File("build.gradle.kts"),
            File("app/build.gradle.kts"),
            File("repo/app/build.gradle.kts")
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 657"))
        assertTrue(gradle.contains("versionName = \"6.506.0\""))
    }
}
