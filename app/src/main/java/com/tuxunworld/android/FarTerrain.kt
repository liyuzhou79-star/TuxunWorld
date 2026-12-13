package com.tuxunworld.android

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Simplified far terrain (v1.16.0): beyond the full-detail radius a
 * chunk is one heightfield surface (8x8 quads) sampled from the
 * terrain formula, so view distance can reach 32 chunks without
 * generating or meshing thousands of full chunks. Built on a
 * background thread at low priority; the GL thread only uploads.
 * Vertex format matches chunk meshes: (x, y, z, u, v, shade).
 */
object FarTerrain {
    class FarMeshData(
        val vertices: FloatArray,
        val minY: Float,
        val maxY: Float
    )

    /** Blocks per far quad edge. */
    const val STEP = 2

    fun build(world: World, cx: Int, cz: Int): FarMeshData {
        val x0 = cx * World.CHUNK
        val z0 = cz * World.CHUNK
        val cells = World.CHUNK / STEP
        // Corner heights, (cells+1) x (cells+1).
        val heights = FloatArray((cells + 1) * (cells + 1))
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (gz in 0..cells) {
            for (gx in 0..cells) {
                val est = world.surfaceEstimate(
                    x0 + gx * STEP, z0 + gz * STEP
                )
                val h = est[0]
                val y = if (h < World.SEA) {
                    World.SEA + 0.88f
                } else {
                    h + 1f
                }
                heights[gz * (cells + 1) + gx] = y
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        val out = FloatArray(cells * cells * 6 * 6)
        var at = 0
        for (gz in 0 until cells) {
            for (gx in 0 until cells) {
                val est = world.surfaceEstimate(
                    x0 + gx * STEP + STEP / 2,
                    z0 + gz * STEP + STEP / 2
                )
                val block = est[1].toByte()
                val uv = Textures.uv(Textures.tileFor(block, 2))
                val y00 = heights[gz * (cells + 1) + gx]
                val y10 = heights[gz * (cells + 1) + gx + 1]
                val y01 = heights[(gz + 1) * (cells + 1) + gx]
                val y11 = heights[(gz + 1) * (cells + 1) + gx + 1]
                // Slope shading keeps ridges readable at distance.
                val slope = max(
                    abs(y10 - y00), abs(y01 - y00)
                ) + max(abs(y11 - y10), abs(y11 - y01))
                val shade = (1f - min(0.38f, slope * 0.035f))
                    .coerceIn(0.55f, 1f)
                val px = (x0 + gx * STEP).toFloat()
                val pz = (z0 + gz * STEP).toFloat()
                val s = STEP.toFloat()
                // Two triangles, counter-clockwise seen from above.
                val verts = floatArrayOf(
                    px, y00, pz, uv[0], uv[3], shade,
                    px, y01, pz + s, uv[0], uv[1], shade,
                    px + s, y11, pz + s, uv[2], uv[1], shade,
                    px, y00, pz, uv[0], uv[3], shade,
                    px + s, y11, pz + s, uv[2], uv[1], shade,
                    px + s, y10, pz, uv[2], uv[3], shade
                )
                verts.copyInto(out, at)
                at += verts.size
            }
        }
        return FarMeshData(out, minY, maxY)
    }
}
