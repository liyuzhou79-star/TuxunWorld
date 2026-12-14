package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.79.0: remaining transparent-world candidates
 * (uniform cache, texture completeness/mipmap,
 * framebuffer, depth) plus camera-position sanitizing
 * and a per-frame GL-call reduction. Terrain goldens
 * prove the old formulas froze.
 */
class V179Test {

    @Test
    fun cameraCoordSanitized() {
        assertEquals(
            12.5f, GlWorldState.sanitizeCoord(12.5f, 0f), 0f
        )
        assertEquals(
            -3f, GlWorldState.sanitizeCoord(-3f, 9f), 0f
        )
        assertEquals(
            9f,
            GlWorldState.sanitizeCoord(Float.NaN, 9f), 0f
        )
        assertEquals(
            9f,
            GlWorldState.sanitizeCoord(
                Float.POSITIVE_INFINITY, 9f
            ), 0f
        )
        assertEquals(
            9f,
            GlWorldState.sanitizeCoord(
                Float.NEGATIVE_INFINITY, 9f
            ), 0f
        )
    }

    @Test
    fun matrixFiniteCheck() {
        assertTrue(
            GlWorldState.matrixFinite(FloatArray(16) { 1f })
        )
        assertTrue(
            GlWorldState.matrixFinite(FloatArray(16))
        )
        val nan = FloatArray(16) { 1f }
        nan[5] = Float.NaN
        assertFalse(GlWorldState.matrixFinite(nan))
        val inf = FloatArray(16) { 1f }
        inf[15] = Float.POSITIVE_INFINITY
        assertFalse(GlWorldState.matrixFinite(inf))
    }

    @Test
    fun maxMipLevelFromAtlasSize() {
        // Shipped atlas 1024x2304 keeps the old level 11.
        assertEquals(
            11, AtlasTextureState.maxMipLevel(1024, 2304)
        )
        assertEquals(
            11,
            AtlasTextureState.maxMipLevel(
                Textures.COLS * Textures.TILE,
                Textures.ROWS * Textures.TILE
            )
        )
        assertEquals(10, AtlasTextureState.maxMipLevel(1024, 1024))
        assertEquals(0, AtlasTextureState.maxMipLevel(1, 1))
        assertEquals(1, AtlasTextureState.maxMipLevel(2, 3))
        assertEquals(7, AtlasTextureState.maxMipLevel(128, 64))
    }

    @Test
    fun textureLineCarriesV179Fields() {
        val line = DiagLog.textureLine(
            7, 7, 0, 9987, 9728, 33071, 33071,
            0, 3, 2, 2, 4, "world-entry",
            11, 1, 12, 1, 5, 6, 7, 8,
            1f, 1f,
            false, true, true, false, 15,
            false, 2400, 1080, false, 0,
            true, 0,
            0, 11, 0, 0, 515, 12, 8f, 18f, true, false,
            42, true, 98304, 4096, 2
        )
        for (field in listOf(
            "mip=0/11", "fb=0", "sampler=0",
            "depthFunc=515", "curProg=12",
"atlasU=8.0/18.0", "mvpFin=1", "eyeFin=0",
            "quadIbo=42/1", "iboBytes=98304",
            "iboFaces=4096", "retiredIbo=2"
        )) {
            assertTrue(field + " in " + line, line.contains(field))
        }
    }

    @Test
    fun hardeningWiringGuards() {
        val renderer = listOf(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt",
            "src/main/java/com/tuxunworld/android/Renderer.kt",
            "repo/app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).map { java.io.File(it) }.first { it.exists() }.readText()
        // Camera position + MVP finiteness.
        assertTrue(renderer.contains("sanitizeCoord"))
        assertTrue(renderer.contains("matrixFinite(mvp)"))
        assertTrue(renderer.contains("non-finite MVP"))
        // Far program simple-shader retry.
        assertTrue(renderer.contains("FRAG_SIMPLE"))
        assertTrue(renderer.contains("farProgram link failed"))
        // Critical uniform validation.
        assertTrue(
            renderer.contains("missing uniform locations")
        )
        // Sampler-object clear + computed mip level.
        assertTrue(renderer.contains("glBindSampler(0, 0)"))
        assertTrue(renderer.contains("maxMipLevel("))
        assertFalse(
            renderer.contains("GL_TEXTURE_MAX_LEVEL, 11")
        )
        // Segmented upload/mipmap errors.
        assertTrue(renderer.contains("atlas texImage glErr="))
        assertTrue(renderer.contains("atlas mipmap glErr="))
        // Draw-time readbacks for the tex line.
        assertTrue(renderer.contains("GL_FRAMEBUFFER_BINDING"))
        assertTrue(renderer.contains("GL_SAMPLER_BINDING"))
        assertTrue(renderer.contains("GL_DEPTH_FUNC"))
        assertTrue(renderer.contains("GL_CURRENT_PROGRAM"))
        assertTrue(renderer.contains("glGetUniformfv"))
        // Perf: second atlas bind skips parameter re-assert.
        assertTrue(
            renderer.contains(
                "bindAtlasForWorld(reassertParams = false)"
            )
        )
        assertEquals(
            4, renderer.split("atlasTexParams()").size - 1
        )
        // EBO scratch-alias root cause (v1.79.0): the
        // only remaining mention is the explanatory
        // comment; no code may alias generated names
        // into shared scratch again.
        assertEquals(
            1, renderer.split("val ids = glIdScratch")
                .size - 1
        )
        assertTrue(renderer.contains("retiredIbos"))
        assertTrue(renderer.contains("val newId = ids[0]"))
        assertTrue(renderer.contains("quadIbo = newId"))
        assertTrue(
            renderer.contains("glIsBuffer(quadIbo)")
        )
        assertTrue(
            renderer.contains("quadIbo dead after reset")
        )
        assertTrue(
            renderer.contains("GL_BUFFER_SIZE")
        )
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        fun chunkHash(w: World, cx: Int, cz: Int): Long {
            val d = w.generateChunkData(cx, cz)
            var hash = 1469598103934665603L
            for (y in 0 until 512) {
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val b = d[(y * World.CHUNK + lz) *
                            World.CHUNK + lx].toLong()
                        hash = (hash xor b) * 1099511628211L
                    }
                }
            }
            return hash
        }
        data class Gold(
            val seed: Long, val ver: Int, val ex: Boolean,
            val cx: Int, val cz: Int, val hash: Long
        )
        val gold = listOf(
            Gold(12345L, 10, true, 0, 0, -4260105755584580075L),
            Gold(12345L, 10, true, 3, -2, 1618150181438637459L),
            Gold(999L, 10, true, 12, 9, -6828419324046044977L),
            Gold(777L, 9, true, 0, 0, -6783223925238550732L),
            Gold(42L, 7, false, 0, 0, 1497240471024225427L),
            Gold(42L, 4, false, -5, 4, -7346010730458898776L),
            Gold(42L, 1, false, 0, 0, 2091421538862123017L)
        )
        for (g in gold) {
            val w = World(g.seed, g.ver, g.ex, 0.3f)
            assertEquals(
                "seed=${g.seed} ver=${g.ver} chunk=${g.cx},${g.cz}",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }
}
