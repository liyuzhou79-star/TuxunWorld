package com.tuxunworld.android

/**
 * Bridge to the C++ chunk mesher (v1.16.0), same .so as the native UI.
 *
 * The native side is a pure function over an immutable snapshot plus
 * rule tables built from [Blocks]/[Textures]; see
 * cpp/chunk_mesher_core.h. Any load/call failure returns null here
 * and [ChunkMesher] rebuilds the chunk in Kotlin, so a broken native
 * path can never leave a hole in the world.
 */
object NativeMesher {
    val loaded: Boolean = try {
        System.loadLibrary("tuxunui")
        true
    } catch (e: Throwable) {
        false
    }

    /**
     * Build one chunk mesh natively. Returns [opaque, trans] vertex
     * arrays, or null when the library is unavailable or rejects the
     * input. Never throws.
     */
    fun build(
        cx: Int,
        cz: Int,
        topY: Int,
        blocks: ShortArray,
        torches: FloatArray,
        tables: ChunkMesher.NativeTables,
        aoStrength: Float
    ): Array<FloatArray>? {
        if (!loaded) return null
        return try {
            nativeBuildMesh(
                cx, cz, topY, blocks, torches,
                tables.tiles, tables.flags, tables.shapeOffsets,
                tables.shapeBoxes, tables.uv, aoStrength
            )
        } catch (e: Throwable) {
            null
        }
    }

    private external fun nativeBuildMesh(
        cx: Int,
        cz: Int,
        topY: Int,
        blocks: ShortArray,
        torches: FloatArray,
        tiles: IntArray,
        flags: ByteArray,
        shapeOffsets: IntArray,
        shapeBoxes: FloatArray,
        uv: FloatArray,
        aoStrength: Float
    ): Array<FloatArray>?
}
