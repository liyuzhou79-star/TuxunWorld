package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.86.0 cutout audit + material sounds. */
class V6860Test {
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
    fun everyCutoutBlockIsTransparentShape() {
        val cutout = Textures.CUTOUT_TILES.toSet()
        val offenders = ArrayList<Int>()
        for (block in 1..Blocks.MAX_ID) {
            val usesCutout = (0..5).any { dir ->
                Textures.tileFor(block, dir) in cutout
            }
            if (usesCutout &&
                !(Blocks.isTransparent(block) &&
                    Blocks.isShape(block))
            ) {
                offenders.add(block)
            }
        }
        assertEquals(
            "cutout blocks must be transparent+shape: $offenders",
            emptyList<Int>(), offenders
        )
        assertTrue(Blocks.isTransparent(Blocks.MANGROVE_ROOT))
        assertTrue(Blocks.isShape(Blocks.MANGROVE_ROOT))
        assertEquals(5, Blocks.shapeBoxes(Blocks.MANGROVE_ROOT).size)
        assertTrue(Blocks.isTransparent(Blocks.BERRY_BUSH))
        assertTrue(Blocks.isShape(Blocks.BERRY_BUSH))
    }

    @Test
    fun materialSoundMapping() {
        assertEquals("dig_stone1", SoundFx.digClip(SoundFx.MAT_STONE, 1))
        assertEquals("dig_wood2", SoundFx.digClip(SoundFx.MAT_WOOD, 2))
        assertEquals("break_glass0", SoundFx.breakClip(SoundFx.MAT_GLASS, 0))
        assertEquals("break_ore1", SoundFx.breakClip(SoundFx.MAT_ORE, 1))
        assertEquals("step_snow2", SoundFx.stepClip(SoundFx.MAT_SNOW, 2))
        assertEquals("step_wood0", SoundFx.stepClip(SoundFx.MAT_WOOD, 0))
        assertEquals("step_stone1", SoundFx.stepClip(SoundFx.MAT_STONE, 1))
        val credits = repoFile("CREDITS.md").readText()
        assertTrue(credits.contains("impactMining_000/001/002"))
        assertTrue(credits.contains("footstep_concrete"))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 350"))
        assertTrue(gradle.contains("versionName = \"6.199.0\""))
    }
}
