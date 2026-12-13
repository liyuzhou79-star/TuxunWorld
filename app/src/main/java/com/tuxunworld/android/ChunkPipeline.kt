package com.tuxunworld.android

import kotlin.math.abs
import kotlin.math.max

/**
 * Chunk streaming budgets and retry rules (v1.9.0), pure logic so the
 * frame-budget behaviour is unit tested instead of guessed.
 *
 * The GL thread only installs finished data and uploads finished meshes.
 * Generation and meshing run on background threads, nearest chunks
 * first, and every frame has a hard cap on uploads and uploaded floats
 * so a burst of finished chunks cannot stall a 144fps frame.
 */
object ChunkPipeline {
    /** Background generation tasks allowed in flight at once. */
    const val MAX_GENERATING = 12

    /** Background mesh tasks allowed in flight at once. */
    const val MAX_MESHING = 12

    /** Finished generations installed per frame at most. */
    const val MAX_INSTALLS_PER_FRAME = 2

    /** Finished meshes uploaded per frame at most. */
    const val MAX_UPLOADS_PER_FRAME = 2

    /** Uploaded vertex floats per frame at most (both mesh passes). */
    const val MAX_UPLOAD_FLOATS_PER_FRAME = 160_000

    /** New background tasks submitted per frame at most. */
    const val MAX_SUBMITS_PER_FRAME = 8

    /** Delay before a failed generation/mesh task is retried. */
    const val RETRY_DELAY_MS = 350L

    /** Chebyshev chunk distance (square radius, matches streaming). */
    fun distance(cx: Int, cz: Int, centerX: Int, centerZ: Int): Int =
        max(abs(cx - centerX), abs(cz - centerZ))

    /**
     * Priority for background work: edited/near chunks first. Lower is
     * sooner. [urgent] is for player edits and self-healing rebuilds.
     */
    fun priority(distance: Int, urgent: Boolean): Int =
        if (urgent) distance else 100 + distance

    /** A chunk is only unloaded well beyond the view radius. */
    fun shouldUnload(distance: Int, viewRadius: Int): Boolean =
        distance > viewRadius + 2

    /** Near chunks must never be unloaded by a streaming race. */
    fun isNear(distance: Int, viewRadius: Int): Boolean =
        distance <= viewRadius + 1

    /**
     * Decide whether one more finished mesh may upload this frame.
     * The first upload always goes through (even a huge mountain mesh)
     * so progress never deadlocks; later ones respect both budgets.
     */
    fun canUpload(
        uploadsThisFrame: Int,
        floatsThisFrame: Int,
        nextFloats: Int
    ): Boolean {
        if (uploadsThisFrame <= 0) return true
        if (uploadsThisFrame >= MAX_UPLOADS_PER_FRAME) return false
        return floatsThisFrame + nextFloats <= MAX_UPLOAD_FLOATS_PER_FRAME
    }

    /** Fog window that hides the ungenerated ring beyond the view radius. */
    fun fogStart(viewRadius: Int): Float =
        max(16f, (viewRadius - 1) * World.CHUNK.toFloat())

    fun fogEnd(viewRadius: Int): Float =
        (viewRadius + 1) * World.CHUNK.toFloat()
}

/**
 * De-duplication gate for background chunk tasks: the same chunk can
 * never be generated or meshed twice at the same time, failures release
 * the slot and arm a retry delay instead of leaving a permanent hole.
 */
class ChunkTaskGate(private val maxInFlight: Int) {
    private val inFlight = HashSet<Long>()
    private val retryAtMs = HashMap<Long, Long>()

    @Synchronized
    fun tryAcquire(key: Long, nowMs: Long): Boolean {
        if (key in inFlight) return false
        if (inFlight.size >= maxInFlight) return false
        val retry = retryAtMs[key]
        if (retry != null && nowMs < retry) return false
        retryAtMs.remove(key)
        inFlight.add(key)
        return true
    }

    @Synchronized
    fun isInFlight(key: Long): Boolean = key in inFlight

    @Synchronized
    fun inFlightCount(): Int = inFlight.size

    /** Task finished (success or stale result): free the slot. */
    @Synchronized
    fun release(key: Long) {
        inFlight.remove(key)
    }

    /** Task failed: free the slot and retry after a short delay. */
    @Synchronized
    fun fail(key: Long, nowMs: Long) {
        inFlight.remove(key)
        retryAtMs[key] = nowMs + ChunkPipeline.RETRY_DELAY_MS
    }

    @Synchronized
    fun clear() {
        inFlight.clear()
        retryAtMs.clear()
    }
}

/** Player movement constants with the jump-height contract (v1.9.0). */
object Movement {
    const val GRAVITY = 26f

    /** Take-off speed chosen so the jump apex is about 1.25 blocks. */
    const val JUMP_VELOCITY = 8.05f

    /** Apex height in blocks for a take-off speed under [GRAVITY]. */
    fun jumpHeight(velocity: Float = JUMP_VELOCITY): Float =
        velocity * velocity / (2f * GRAVITY)

    /**
     * Ledge step-up assist may only lift the player onto a ledge about
     * one block above where the jump (or swim) started — never two.
     */
    fun canStepUp(targetTopY: Float, startY: Float): Boolean =
        targetTopY <= startY + 1.05f
}
