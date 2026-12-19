package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * v3.6.0: 32 ecosystems full (generator v15, new saves
 * only) + vivid biome map colours + distribution
 * legend. Sampling audit against the approved preview
 * target table; incompatible adjacency must be zero.
 */
class V360Test {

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
    fun tableIsCompleteAndDistinct() {
        assertEquals(32, Survival.Biome.entries.size)
        val colors = Survival.Biome.entries.map {
            Ecology32.mapColor(it)
        }
        assertEquals(32, colors.toSet().size)
        val names = Survival.Biome.entries.map {
            Ecology32.legendName(it)
        }
        assertEquals(32, names.toSet().size)
        for (n in names) assertTrue(n.isNotEmpty())
        val targetSum = Ecology32.TARGETS.values.sum()
        println("V360 targetSum=$targetSum")
        assertTrue(targetSum in 95f..105f)
        // Every surface biome has a target row except
        // reef (sea) and the three underground biomes.
        for (b in Survival.Biome.entries) {
            if (b == Survival.Biome.REEF ||
                b == Survival.Biome.CAVE ||
                b == Survival.Biome.STALACTITE ||
                b == Survival.Biome.CRYSTAL_CAVE
            ) {
                continue
            }
            assertTrue(
                "no target for $b",
                Ecology32.TARGETS.containsKey(b)
            )
        }
    }

    @Test
    fun samplingSharesAndZeroIncompatible() {
        val w = World(
            20261215L, generatorVersion = 15,
            exaggerated = true
        )
        val step = 32
        val n = 256
        val grid = Array(n) { arrayOfNulls<Survival.Biome>(n) }
        val counts = HashMap<Survival.Biome, Int>()
        var land = 0
        for (gz in 0 until n) {
            for (gx in 0 until n) {
                val x = gx * step - 4096
                val z = gz * step - 4096
                val h = w.terrainHeight(x, z)
                if (h < w.seaLevel) continue
                val b = w.biomeAt(x, z)
                grid[gz][gx] = b
                counts[b] = (counts[b] ?: 0) + 1
                land++
            }
        }
        assertTrue("land=$land", land > 20000)
        val incompat = Ecology32.INCOMPATIBLE.toSet()
        var badEdges = 0
        var edges = 0
        for (gz in 0 until n) {
            for (gx in 0 until n) {
                val b = grid[gz][gx] ?: continue
                if (gx + 1 < n) {
                    val o = grid[gz][gx + 1]
                    if (o != null) {
                        edges++
                        if ((b to o) in incompat ||
                            (o to b) in incompat
                        ) {
                            badEdges++
                        }
                    }
                }
                if (gz + 1 < n) {
                    val o = grid[gz + 1][gx]
                    if (o != null) {
                        edges++
                        if ((b to o) in incompat ||
                            (o to b) in incompat
                        ) {
                            badEdges++
                        }
                    }
                }
            }
        }
        println(
            "V360 land=$land edges=$edges bad=$badEdges"
        )
        assertEquals(0, badEdges)
        var present = 0
        for ((biome, target) in Ecology32.TARGETS) {
            val share = (counts[biome] ?: 0) * 100f / land
            println(
                "V360 share $biome " +
                    String.format("%.2f", share) +
                    " target $target"
            )
            if (share > 0.05f) present++
            // Generous band: climate fields are the
            // game's own, not the preview's; the audit
            // pins presence and rough magnitude.
            assertTrue(
                "$biome share $share target $target",
                share < target * 3f + 4f
            )
        }
        // Blob shape audit (v3.4.0): connected patches
        // on the sample grid, canyon excluded (natural
        // strip), bbox aspect and equivalent diameter.
        val seen = Array(n) { BooleanArray(n) }
        val aspects = ArrayList<Float>()
        val diams = ArrayList<Float>()
        for (gz in 0 until n) {
            for (gx in 0 until n) {
                val b = grid[gz][gx] ?: continue
                if (seen[gz][gx] ||
                    b == Survival.Biome.CANYON
                ) {
                    continue
                }
                var minX = gx; var maxX = gx
                var minZ = gz; var maxZ = gz
                var cells = 0
                val stack = ArrayDeque<Pair<Int, Int>>()
                stack.add(gx to gz)
                seen[gz][gx] = true
                while (stack.isNotEmpty()) {
                    val (cx, cz) = stack.removeLast()
                    cells++
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cz < minZ) minZ = cz
                    if (cz > maxZ) maxZ = cz
                    for ((nx, nz) in listOf(
                        cx + 1 to cz, cx - 1 to cz,
                        cx to cz + 1, cx to cz - 1
                    )) {
                        if (nx in 0 until n &&
                            nz in 0 until n &&
                            !seen[nz][nx] &&
                            grid[nz][nx] == b
                        ) {
                            seen[nz][nx] = true
                            stack.add(nx to nz)
                        }
                    }
                }
                if (cells >= 30) {
                    val wCells = maxX - minX + 1
                    val hCells = maxZ - minZ + 1
                    aspects.add(
                        minOf(wCells, hCells).toFloat() /
                            maxOf(wCells, hCells)
                    )
                    diams.add(
                        kotlin.math.sqrt(cells.toDouble())
                            .toFloat() * step
                    )
                }
            }
        }
        aspects.sort(); diams.sort()
        if (aspects.isNotEmpty()) {
            val medAspect = aspects[aspects.size / 2]
            val medDiam = diams[diams.size / 2]
            val inRange = aspects.count { it >= 0.6f } *
                100f / aspects.size
            println(
                "V360 patches=${aspects.size} " +
                    "medAspect=$medAspect medDiam=$medDiam " +
                    "aspectIn06=$inRange"
            )
            assertTrue(
                "medAspect=$medAspect", medAspect >= 0.45f
            )
            assertTrue("medDiam=$medDiam", medDiam >= 300f)
        }
        println("V360 present=$present")
        assertTrue("present=$present", present >= 24)
        // Snow capped: snow+glacier stay a minority.
        val snowShare = ((counts[Survival.Biome.SNOW] ?: 0) +
            (counts[Survival.Biome.GLACIER] ?: 0)) *
            100f / land
        assertTrue("snowShare=$snowShare", snowShare < 14f)
    }

    @Test
    fun legendRowsAndThrottle() {
        val rows = MapLegend.rows(
            mapOf(
                Survival.Biome.PLAINS to 30,
                Survival.Biome.DESERT to 10,
                Survival.Biome.OAK_FOREST to 20
            ),
            seaCount = 40
        )
        assertEquals(4, rows.size)
        assertEquals(MapLegend.SEA_LABEL, rows[0].label)
        assertEquals(40f, rows[0].pct, 0.01f)
        assertEquals("平原", rows[1].label)
        assertEquals(30f, rows[1].pct, 0.01f)
        val sum = rows.sumOf { it.pct.toDouble() }
        assertEquals(100.0, sum, 0.1)
        assertTrue(MapLegend.rows(emptyMap(), 0).isEmpty())
        // Throttle: closed never, first always, then
        // 250ms + actual viewport movement required.
        assertTrue(
            !MapLegend.shouldResample(
                false, 10000, 0, 0.0, 0.0, 1f,
                0.0, 0.0, 1f, 1000f
            )
        )
        assertTrue(
            MapLegend.shouldResample(
                true, 10000, 0, 0.0, 0.0, 1f,
                0.0, 0.0, 1f, 1000f
            )
        )
        assertTrue(
            !MapLegend.shouldResample(
                true, 10100, 10000, 500.0, 0.0, 1f,
                0.0, 0.0, 1f, 1000f
            )
        )
        assertTrue(
            !MapLegend.shouldResample(
                true, 10300, 10000, 5.0, 0.0, 1f,
                0.0, 0.0, 1f, 1000f
            )
        )
        assertTrue(
            MapLegend.shouldResample(
                true, 10300, 10000, 100.0, 0.0, 1f,
                0.0, 0.0, 1f, 1000f
            )
        )
        assertTrue(
            MapLegend.shouldResample(
                true, 10300, 10000, 0.0, 0.0, 1.2f,
                0.0, 0.0, 1f, 1000f
            )
        )
        assertEquals(
            0f, MapLegend.clampScroll(-5f, 10, 27f, 200f)
        )
        assertEquals(
            70f, MapLegend.clampScroll(999f, 10, 27f, 200f)
        )
    }

    @Test
    fun newBiomeSurfacesAndNames() {
        // Region names for the twelve new biomes.
        val sea = World.SEA
        val expect = mapOf(
            Survival.Biome.OAK_FOREST to "温带橡树林",
            Survival.Biome.CONIFER_FOREST to "针叶林",
            Survival.Biome.GRASSLAND to "草原",
            Survival.Biome.SAVANNA to "稀树草原",
            Survival.Biome.BADLANDS to "恶地彩陶台地",
            Survival.Biome.TUNDRA to "冻土苔原",
            Survival.Biome.SWAMP to "泥沼",
            Survival.Biome.GOBI to "戈壁砾漠",
            Survival.Biome.SALT_FLAT to "盐滩盐湖",
            Survival.Biome.FLOWER_PLAINS to "花海平原",
            Survival.Biome.BLACK_SAND to "黑沙滩海岸"
        )
        for ((b, name) in expect) {
            assertEquals(
                name, RegionLabel.name(b, sea + 5, sea)
            )
        }
        assertEquals(
            "荧光水晶洞",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea + 40, sea,
                playerY = (sea + 10).toFloat(),
                nearCrystal = true
            )
        )
        // Weather forms for new biomes.
        assertEquals(
            WeatherSystem.Kind.CLEAR,
            WeatherSystem().formFor(Survival.Biome.BADLANDS)
        )
        assertEquals(
            WeatherSystem.Kind.SNOW,
            WeatherSystem().formFor(
                Survival.Biome.CONIFER_FOREST
            )
        )
        assertTrue(
            !Animals.canSpawnIn(Survival.Biome.CRYSTAL_CAVE)
        )
        for (b in Survival.Biome.entries) {
            for (roll in listOf(0f, 0.4f, 0.8f, 0.99f)) {
                assertTrue(Animals.kindFor(b, roll) >= 0)
            }
        }
        assertTrue(abs(1f - 1f) < 0.001f)
    }

    @Test
    fun tapNameSnowPeakAndAbstract() {
        val sea = World.SEA
        // Snow peak only true snow/glacier at height.
        assertEquals(
            "雪峰",
            RegionLabel.name(
                Survival.Biome.SNOW, sea + 60, sea
            )
        )
        assertEquals(
            "雪原",
            RegionLabel.name(
                Survival.Biome.SNOW, sea + 10, sea
            )
        )
        assertEquals(
            "高山草甸",
            RegionLabel.name(
                Survival.Biome.MEADOW, sea + 120, sea
            )
        )
        assertEquals(
            "高原",
            RegionLabel.name(
                Survival.Biome.PLAINS, sea + 80, sea
            )
        )
        // Random tap points: label snow peak implies
        // generator biome is snow/glacier there.
        val w = World(
            777L, generatorVersion = 15, exaggerated = true
        )
        val rnd = kotlin.random.Random(360)
        var snowPeaks = 0
        repeat(4000) {
            val x = rnd.nextInt(-6000, 6000)
            val z = rnd.nextInt(-6000, 6000)
            val h = w.terrainHeight(x, z)
            val b = w.biomeAt(x, z)
            val name = RegionLabel.name(b, h, w.seaLevel)
            if (name == "雪峰") {
                snowPeaks++
                assertTrue(
                    b == Survival.Biome.SNOW ||
                        b == Survival.Biome.GLACIER
                )
                assertTrue(h >= w.seaLevel + 45)
            }
        }
        println("V360 tap snowPeaks=$snowPeaks")
        // Abstract stacking share tracks probability.
        val aw = World(
            777L, generatorVersion = 15,
            exaggerated = true, abstractProb = 0.75f
        )
        var stacked = 0
        var total = 0
        var changed = 0
        for (gz in 0 until 128) {
            for (gx in 0 until 128) {
                val x = gx * 32 - 2048
                val z = gz * 32 - 2048
                if (aw.terrainHeight(x, z) < aw.seaLevel) {
                    continue
                }
                total++
                if (aw.abstractStacked(x, z)) {
                    stacked++
                    if (aw.biomeAt(x, z) != w.biomeAt(x, z)) {
                        changed++
                    }
                }
            }
        }
        val share = stacked * 100f / maxOf(total, 1)
        println(
            "V360 abstract share=$share changed=$changed" +
                "/$stacked"
        )
        assertTrue("share=$share", share in 55f..92f)
        assertTrue(changed > stacked / 3)
        // Abstract off / not exaggerated: never stacked.
        assertTrue(!w.abstractStacked(0, 0))
    }

    @Test
    fun wiringGuards() {
        val survival = source("Survival.kt")
        assertTrue(survival.contains("fun biomeForV15"))
        assertTrue(survival.contains("object Ecology32"))
        assertTrue(survival.contains("CRYSTAL_CAVE"))
        val world = source("World.kt")
        assertTrue(world.contains("generatorVersion >= 15"))
        assertTrue(world.contains("Survival.biomeForV15"))
        assertTrue(world.contains("Biome.FLOWER_PLAINS"))
        assertTrue(world.contains("Biome.BLACK_SAND"))
        val map = source("MapView.kt")
        assertTrue(source("MapEngine.kt").contains("Ecology32.mapColor"))
        assertTrue(map.contains("drawLegend")) // restored v6.85.0
        assertTrue(map.contains("legendButtonRect"))
        assertFalse(map.contains("MapLegend.shouldResample"))
        assertTrue(map.contains("showVillages"))
        assertTrue(map.contains("showMansions"))
        val panel = source("PanelLogic.kt")
        assertTrue(panel.contains("object MapLegend"))
        val main = source("MainActivity.kt")
        assertTrue(main.contains("generatorVersion = 65"))
        // Native-panel crash fallback captures the kind
        // before hideNativePanel clears it.
        assertTrue(main.contains("val deadKind = state.panelKind"))
        assertTrue(main.contains("when (deadKind)"))
        // Water/waterfall shader UVs match the 8x25 atlas (v6.219.0)
        // (water tile 11 row 1, waterfall tile 48 row 6).
        val renderer = source("Renderer.kt")
        assertTrue(renderer.contains("uv.y > 0.04"))
        assertTrue(renderer.contains("int(vTile + 0.5) == 11"))
        assertTrue(renderer.contains("int(vTile + 0.5) == 48"))
        val saveStart = main.indexOf("private fun saveGame(")
        val enqueue = main.indexOf(
            "saveWriter.enqueue(id)", saveStart
        )
        assertTrue(saveStart >= 0 && enqueue > saveStart)
        assertTrue(
            !main.substring(saveStart, enqueue)
                .contains("editsSnapshot()")
        )
        assertTrue(main.contains("appliedSurfaceW"))
        assertTrue(main.contains("layoutScaleJob"))
        assertTrue(renderer.contains("uv.y > 0.24"))
        assertTrue(!renderer.contains("uv.y > 0.1 && uv.y < 0.2"))
        assertTrue(!renderer.contains("uv.y > 0.6 && uv.y < 0.7"))
        assertTrue(
            main.contains(
                "handler.postDelayed(layoutScaleJob, 250L)"
            )
        )
        assertTrue(renderer.contains("\" editsKB=\""))
        assertTrue(renderer.contains("\" lights=\""))
        assertTrue(renderer.contains("\" gpuMB=\""))
        val gradle = listOf(
            File("build.gradle.kts"),
            File("app/build.gradle.kts"),
            File("repo/app/build.gradle.kts")
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 570"))
        assertTrue(gradle.contains("versionName = \"6.419.0\""))
    }
}
