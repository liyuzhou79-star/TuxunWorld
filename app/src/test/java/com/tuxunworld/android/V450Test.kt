package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v4.5.0 stage 8 natural deepening (generator v18,
 * new saves only): climate snow line, hydrology
 * moisture and riverbank green belts, shore and arid
 * transitions, moisture-graded vegetation and ecotone
 * tree mixing. Biome identity stays the v17 field.
 */
class V450Test {

    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path),
            File("../$path"),
            File("repo/$path"),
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
    fun climateAndHydrologyMonotone() {
        val sea = World.SEA
        // Lapse: higher is colder, capped, lowland exact.
        assertEquals(
            0.6f, Nature18.lapseTemp(0.6f, sea + 10, sea),
            0.0001f
        )
        assertTrue(
            Nature18.lapseTemp(0.6f, sea + 60, sea) <
                Nature18.lapseTemp(0.6f, sea + 30, sea)
        )
        assertTrue(
            Nature18.lapseTemp(0.6f, sea + 500, sea) >= 0.42f
        )
        // Moisture rises with river mask and coast.
        var prev = -1f
        for (r in listOf(0f, 0.2f, 0.5f, 0.8f, 1f)) {
            val m = Nature18.moisture(0.4f, r, sea + 20, sea)
            assertTrue("river $r", m > prev)
            prev = m
        }
        assertTrue(
            Nature18.moisture(0.4f, 0f, sea + 1, sea) >
                Nature18.moisture(0.4f, 0f, sea + 20, sea)
        )
        assertTrue(
            Nature18.moisture(0.95f, 1f, sea + 1, sea) <= 1f
        )
        // Snow line: cold lower, warm higher.
        assertTrue(
            Nature18.effectiveSnowLine(0.2f, 0.5f, 60) <
                Nature18.effectiveSnowLine(0.7f, 0.5f, 60)
        )
        // Snow cover: up with height, down with warmth.
        var prevCover = -1f
        for (h in listOf(sea + 5, sea + 20, 45, 60, 80)) {
            val c = Nature18.snowCover(
                0.35f, h, sea, 60, 0.5f
            )
            assertTrue("height $h cover $c", c >= prevCover)
            prevCover = c
        }
        assertTrue(
            Nature18.snowCover(0.15f, 55, sea, 60, 0.5f) >
                Nature18.snowCover(0.75f, 55, sea, 60, 0.5f)
        )
        // Cold low slope holds patchy snow; warm does not.
        assertTrue(
            Nature18.snowCover(0.15f, sea + 16, sea, 60, 0.5f) >
                0.5f
        )
        assertEquals(
            0f,
            Nature18.snowCover(0.8f, sea + 16, sea, 60, 0.5f),
            0.0001f
        )
    }

    @Test
    fun shoreAridRiparianTransitions() {
        val sea = World.SEA
        // Sand fades with height and with moisture.
        assertTrue(
            Nature18.shoreSandChance(sea + 1, sea, 0.5f) >
                Nature18.shoreSandChance(sea + 2, sea, 0.5f)
        )
        assertTrue(
            Nature18.shoreSandChance(sea + 2, sea, 0.5f) >
                Nature18.shoreSandChance(sea + 3, sea, 0.5f)
        )
        assertTrue(
            Nature18.shoreSandChance(sea + 2, sea, 0.1f) >
                Nature18.shoreSandChance(sea + 2, sea, 0.9f)
        )
        assertEquals(
            0f, Nature18.shoreSandChance(sea + 6, sea, 0.1f)
        )
        // Arid exposure: hot and dry only.
        assertTrue(Nature18.aridExposure(0.85f, 0.1f) > 0.4f)
        assertEquals(0f, Nature18.aridExposure(0.85f, 0.9f), 0.0001f)
        assertEquals(0f, Nature18.aridExposure(0.4f, 0.1f), 0.0001f)
        // Riparian belt: low bank beside channel only.
        assertTrue(Nature18.riparian(0.3f, sea + 3, sea) > 0.5f)
        assertEquals(0f, Nature18.riparian(0.3f, sea + 9, sea), 0.0001f)
        assertEquals(0f, Nature18.riparian(0f, sea + 3, sea), 0.0001f)
        assertTrue(
            Nature18.riparian(0.9f, sea + 3, sea) <
                Nature18.riparian(0.3f, sea + 3, sea)
        )
    }

    @Test
    fun vegetationFactorBoundedAndGraded() {
        val sea = World.SEA
        for (biome in Survival.Biome.entries) {
            for (temp in listOf(0.05f, 0.5f, 0.95f)) {
                for (moist in listOf(0f, 0.5f, 1f)) {
                    val f = Nature18.vegetationFactor(
                        biome, temp, moist, sea + 40, sea,
                        6, 0.4f
                    )
                    assertTrue(
                        "$biome $temp $moist f=$f",
                        f in 0.35f..1.65f
                    )
                }
            }
        }
        // Wet warm oak forest denser than dry oak forest.
        assertTrue(
            Nature18.vegetationFactor(
                Survival.Biome.OAK_FOREST, 0.55f, 0.9f,
                sea + 8, sea, 0, 0f
            ) > Nature18.vegetationFactor(
                Survival.Biome.OAK_FOREST, 0.55f, 0.15f,
                sea + 8, sea, 0, 0f
            )
        )
        // Riverbank grassland denser than dry interior.
        assertTrue(
            Nature18.vegetationFactor(
                Survival.Biome.GRASSLAND, 0.6f, 0.65f,
                sea + 3, sea, 0, 0.3f
            ) > Nature18.vegetationFactor(
                Survival.Biome.GRASSLAND, 0.6f, 0.25f,
                sea + 12, sea, 0, 0f
            )
        )
        // Steep and high ground sparser.
        assertTrue(
            Nature18.vegetationFactor(
                Survival.Biome.OAK_FOREST, 0.55f, 0.7f,
                sea + 8, sea, 0, 0f
            ) > Nature18.vegetationFactor(
                Survival.Biome.OAK_FOREST, 0.55f, 0.7f,
                sea + 8, sea, 5, 0f
            )
        )
        // Cold-adapted conifer keeps a floor in the cold.
        assertTrue(
            Nature18.vegetationFactor(
                Survival.Biome.CONIFER_FOREST, 0.15f, 0.6f,
                sea + 10, sea, 0, 0f
            ) > Nature18.vegetationFactor(
                Survival.Biome.OAK_FOREST, 0.15f, 0.6f,
                sea + 10, sea, 0, 0f
            )
        )
    }

    @Test
    fun ecotoneMixingOnlyNearTies() {
        assertTrue(Nature18.ecotoneWeight(0f) > 0.9f)
        assertEquals(0f, Nature18.ecotoneWeight(0.5f), 0.0001f)
        assertTrue(Nature18.shouldMix(0.01f, 0.1f))
        assertTrue(!Nature18.shouldMix(0.01f, 0.9f))
        assertTrue(!Nature18.shouldMix(0.5f, 0f))
        // Top-two scoring agrees with the biome decision
        // on land away from pre-scoring districts.
        var checked = 0
        var mixed = 0
        var temp = 0.05f
        while (temp < 1f) {
            var hum = 0.05f
            while (hum < 1f) {
                val top = Ecology32.topTwo(
                    temp, hum, World.SEA + 12, World.SEA, 60,
                    0.5f, 0.5f, 0.5f, 1f,
                    v17ShareAdjust = true
                )
                val decided = Survival.biomeForV15(
                    temp, hum, World.SEA + 12, World.SEA, 60,
                    0.5f, 0.5f, 0.5f, 1f,
                    v17ShareAdjust = true
                )
                assertEquals(
                    "temp=$temp hum=$hum", decided, top.best
                )
                assertTrue(top.margin >= 0f)
                if (Nature18.shouldMix(top.margin, 0.1f)) {
                    mixed++
                }
                checked++
                hum += 0.05f
            }
            temp += 0.05f
        }
        println("V450 climateGrid checked=$checked mixed=$mixed")
        assertTrue(checked > 300)
        assertTrue("some transition bands", mixed > 0)
        assertTrue("not everywhere", mixed < checked * 3 / 4)
    }

    @Test
    fun samplingBiomeFieldUnchangedSurfaceGraded() {
        val old = World(
            450450L, generatorVersion = 17, exaggerated = true
        )
        val fresh = World(
            450450L, generatorVersion = 18, exaggerated = true
        )
        val counts = HashMap<Survival.Biome, Int>()
        val incompat = Ecology32.INCOMPATIBLE.toSet()
        var land = 0
        var badEdges = 0
        var surfaceDiff = 0
        var prevRow = HashMap<Int, Survival.Biome>()
        val step = 32
        val n = 192
        for (gz in 0 until n) {
            val row = HashMap<Int, Survival.Biome>()
            var prev: Survival.Biome? = null
            for (gx in 0 until n) {
                val x = gx * step - 2560
                val z = gz * step - 2560
                val h = fresh.terrainHeight(x, z)
                if (h < fresh.seaLevel) {
                    prev = null
                    continue
                }
                val b = fresh.displayBiomeAt(x, z)
                // Biome field identical to v17: shares and
                // patches cannot collapse in v18.
                assertEquals(old.displayBiomeAt(x, z), b)
                counts[b] = (counts[b] ?: 0) + 1
                land++
                if (prev != null &&
                    ((b to prev) in incompat ||
                        (prev to b) in incompat)
                ) {
                    badEdges++
                }
                val up = prevRow[gx]
                if (up != null &&
                    ((b to up) in incompat ||
                        (up to b) in incompat)
                ) {
                    badEdges++
                }
                prev = b
                row[gx] = b
                if (fresh.surfaceBlockAt(x, z, h) !=
                    old.surfaceBlockAt(x, z, h)
                ) {
                    surfaceDiff++
                }
            }
            prevRow = row
        }
        println(
            "V450 land=$land present=${counts.size} " +
                "badEdges=$badEdges surfaceDiff=$surfaceDiff"
        )
        assertTrue("land=$land", land > 12000)
        assertTrue("present=${counts.size}", counts.size >= 18)
        assertEquals(0, badEdges)
        // Surface grading is real but not a repaint.
        assertTrue("surfaceDiff=$surfaceDiff", surfaceDiff > 50)
        assertTrue(surfaceDiff < land / 3)
    }

    @Test
    fun chunkDeterministicAndWiring() {
        val a = World(450451L, generatorVersion = 18)
        val b = World(450451L, generatorVersion = 18)
        val spawn = a.spawnBlock()
        val cx = a.chunkXOf(spawn[0])
        val cz = a.chunkZOf(spawn[2])
        a.ensureChunk(cx, cz)
        b.ensureChunk(cx, cz)
        var checked = 0
        for (lx in 0 until 16 step 3) {
            for (lz in 0 until 16 step 3) {
                val x = cx * 16 + lx
                val z = cz * 16 + lz
                val h = a.terrainHeight(x, z)
                for (y in listOf(h - 2, h, h + 1, h + 4)) {
                    if (y in 0 until World.HEIGHT) {
                        assertEquals(
                            a.get(x, y, z), b.get(x, y, z)
                        )
                        checked++
                    }
                }
            }
        }
        assertTrue(checked > 50)
        // Generator v18 wiring: new saves, save clamp,
        // LAN clamp; old generator values preserved.
        assertTrue(
            src("MainActivity.kt")
                .contains("generatorVersion = 37")
        )
        assertTrue(
            src("SaveStore.kt").contains("coerceIn(1, 37)")
        )
        assertTrue(src("Lan.kt").contains("coerceIn(1, 37)"))
        assertTrue(src("World.kt").contains("Nature18."))
        assertTrue(
            src("Survival.kt").contains("object Nature18")
        )
        assertEquals(
            17,
            SaveStore.decodeMeta("generatorVersion=17\n")
                .generatorVersion
        )
        assertEquals(
            37,
            SaveStore.decodeMeta("generatorVersion=99\n")
                .generatorVersion
        )
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 275"))
        assertTrue(gradle.contains("versionName = \"6.124.0\""))
    }
}
