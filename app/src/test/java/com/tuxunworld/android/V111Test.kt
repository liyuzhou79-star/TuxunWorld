package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.11.0 CC0 assets: atlas geometry stays compatible with the C++ UI. */
class V111Test {

    @Test
    fun atlasGeometryIs128PxTiles() {
        assertEquals(8, Textures.COLS)
        assertEquals(13, Textures.ROWS) // rows 8-9 added v1.24.0
        assertEquals(128, Textures.TILE)
        // Every used tile maps inside the atlas with a sane inset.
        for (tile in 0..45) {
            val uv = Textures.uv(tile)
            assertTrue(uv[0] >= 0f && uv[2] <= 1f && uv[0] < uv[2])
            assertTrue(uv[1] >= 0f && uv[3] <= 1f && uv[1] < uv[3])
        }
    }
}
