package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V65070Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    private fun mainFile(name: String): String = repoFile(
        "app/src/main/java/com/tuxunworld/android/$name"
    ).readText()

    @Test
    fun bandReadWriteSeamsAndExtremes() {
        assertEquals(157, BandedChunkColumn.BAND_COUNT)
        assertEquals(-86, BandedChunkColumn.MIN_BAND)
        assertEquals(70, BandedChunkColumn.MAX_BAND)
        assertEquals(
            -11008,
            BandedChunkColumn.bandBaseY(
                BandedChunkColumn.bandOf(-11000)
            )
        )
        val col = BandedChunkColumn()
        assertEquals(
            Earth1to1.MIN_Y - 1, col.actualTopY()
        )
        val ys = listOf(
            -11000, -10935, -129, -128, -1, 0, 127,
            128, 8849, 9000
        )
        for ((i, y) in ys.withIndex()) {
            col.setLocal(i, y, 3, Blocks.STONE)
            assertEquals(
                Blocks.STONE, col.getLocal(i, y, 3)
            )
            // Neighbour column stays air: no aliasing
            // across bands/sections.
            assertEquals(
                Blocks.AIR, col.getLocal(i, y, 4)
            )
        }
        assertEquals(9000, col.actualTopY())
        assertEquals(9000, col.columnTopY(9, 3))
        // Out of range: read air, write rejected.
        col.setLocal(0, 9001, 0, Blocks.STONE)
        col.setLocal(0, -11001, 0, Blocks.STONE)
        assertEquals(Blocks.AIR, col.getLocal(0, 9001, 0))
        assertEquals(
            Blocks.AIR, col.getLocal(0, -11001, 0)
        )
        // Dig the top cell: top rescans down.
        col.setLocal(9, 9000, 3, Blocks.AIR)
        assertEquals(8849, col.actualTopY())
        // Negative fillColumn range.
        col.fillColumn(2, 2, -300, -129, Blocks.DIRT)
        assertEquals(Blocks.DIRT, col.getLocal(2, -300, 2))
        assertEquals(Blocks.DIRT, col.getLocal(2, -129, 2))
        assertEquals(Blocks.AIR, col.getLocal(2, -128, 2))
    }

    @Test
    fun uniformSharedMaterialiseCompact() {
        val a = BandedChunkColumn()
        val b = BandedChunkColumn()
        a.setUniformSection(100, Blocks.STONE)
        b.setUniformSection(-5000, Blocks.STONE)
        assertEquals(1, a.uniformSectionCount())
        assertEquals(0, a.denseSectionCount())
        assertEquals(Blocks.STONE, a.getLocal(0, 96, 0))
        assertEquals(Blocks.STONE, a.getLocal(15, 111, 15))
        assertEquals(Blocks.AIR, a.getLocal(0, 112, 0))
        // One shared singleton per block id.
        assertSame(
            BandedChunkColumn.uniformOf(Blocks.STONE),
            BandedChunkColumn.uniformOf(Blocks.STONE)
        )
        // Same-value write stays uniform.
        a.setLocal(1, 100, 1, Blocks.STONE)
        assertEquals(1, a.uniformSectionCount())
        assertEquals(0, a.denseSectionCount())
        // Real change materialises, neighbours keep
        // the uniform value.
        a.setLocal(1, 100, 1, Blocks.GRASS)
        assertEquals(0, a.uniformSectionCount())
        assertEquals(1, a.denseSectionCount())
        assertEquals(Blocks.GRASS, a.getLocal(1, 100, 1))
        assertEquals(Blocks.STONE, a.getLocal(2, 100, 1))
        // Writing it back + compact collapses to the
        // shared uniform again.
        a.setLocal(1, 100, 1, Blocks.STONE)
        a.compact()
        assertEquals(1, a.uniformSectionCount())
        assertEquals(0, a.denseSectionCount())
        // Uniform air frees the section.
        a.setUniformSection(100, Blocks.AIR)
        assertEquals(0, a.sectionCount())
        assertEquals(Blocks.AIR, a.getLocal(1, 100, 1))
    }

    @Test
    fun everestAndTrenchColumnsStaySparse() {
        val everest = generateEarthBandColumn(
            heightAt = { _, _ -> Earth1to1.EVEREST_M },
            surfaceAt = { _, _, _ -> Blocks.SNOW }
        )
        assertEquals(
            Blocks.SNOW, everest.getLocal(0, 8849, 0)
        )
        assertEquals(
            Blocks.STONE, everest.getLocal(0, 4000, 0)
        )
        assertEquals(
            Blocks.BEDROCK,
            everest.getLocal(0, Earth1to1.MIN_Y, 0)
        )
        assertEquals(8849, everest.actualTopY())
        assertTrue(everest.uniformSectionCount() > 500)
        assertTrue(everest.denseSectionCount() <= 4)
        assertTrue(everest.residentBytes() < 64_000)

        val trench = generateEarthBandColumn(
            heightAt = { _, _ -> Earth1to1.TRENCH_M },
            surfaceAt = { _, _, _ -> Blocks.SAND }
        )
        assertEquals(
            Blocks.SAND, trench.getLocal(0, -10935, 0)
        )
        assertEquals(
            Blocks.WATER, trench.getLocal(0, -5000, 0)
        )
        assertEquals(
            Blocks.WATER, trench.getLocal(0, 0, 0)
        )
        assertEquals(Blocks.AIR, trench.getLocal(0, 1, 0))
        assertEquals(
            Blocks.BEDROCK,
            trench.getLocal(0, Earth1to1.MIN_Y, 0)
        )
        assertEquals(0, trench.actualTopY())
        assertTrue(trench.uniformSectionCount() > 600)
        assertTrue(trench.denseSectionCount() <= 4)
        assertTrue(trench.residentBytes() < 64_000)
    }

    @Test
    fun trueMappingAndOldHeightsUnchanged() {
        // True 1:1 extremes reachable, clamped to range.
        assertEquals(8849, Earth1to1.trueHeightOffset(8849f))
        assertEquals(
            -10935, Earth1to1.trueHeightOffset(-10935f)
        )
        assertEquals(9000, Earth1to1.trueHeightOffset(99999f))
        assertEquals(
            -11000, Earth1to1.trueHeightOffset(-99999f)
        )
        assertEquals(241, Earth1to1.trueHeightOffset(241.4f))
        // Old sqrt playable mapping byte-identical
        // values (old Earth saves keep terrain).
        assertEquals(206, Earth1to1.heightOffset(8849f))
        assertEquals(-115, Earth1to1.heightOffset(-10935f))
        assertEquals(0, Earth1to1.heightOffset(0f))
        // Main world constants untouched.
        assertEquals(1024, World.HEIGHT)
        assertEquals(15, World.SEA)
        // World wiring: band column at true heights.
        Earth1to1.injectL0ForTest(
            ShortArray(Earth1to1.L0_W * Earth1to1.L0_H) { 241 }
        )
        val world = World(
            1L, earthTemplate = Earth1to1.TEMPLATE_ID
        )
        val col = world.earthBandColumn(0, 0)
        assertTrue(col.actualTopY() in 220..265)
        assertEquals(
            Blocks.BEDROCK,
            col.getLocal(0, Earth1to1.MIN_Y, 0)
        )
        assertEquals(
            Blocks.STONE, col.getLocal(0, -5000, 0)
        )
        assertTrue(col.residentBytes() < 64_000)
        Earth1to1.clearL0ForTest()
    }

    @Test
    fun isolationCopyAndVersion() {
        // Band storage is Earth-only; main-world
        // ChunkColumn path has no band references.
        val world = mainFile("World.kt")
        assertTrue(world.contains("fun earthBandColumn"))
        val chunkColumn = world.substring(
            world.indexOf("class ChunkColumn"),
            world.indexOf("class ChunkSnapshot")
        )
        assertTrue(!chunkColumn.contains("Banded"))
        assertTrue(!chunkColumn.contains("Earth1to1"))
        // In-game copy says what this phase is/isn't.
        val lib = mainFile("TemplateLibrary.kt")
        assertTrue(lib.contains("高度暂压缩"))
        assertTrue(lib.contains("垂直band地基已落地"))
        assertTrue(lib.contains("真1:1渲染下一期"))
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 663"))
        assertTrue(
            gradle.contains("versionName = \"6.512.0\"")
        )
    }
}
