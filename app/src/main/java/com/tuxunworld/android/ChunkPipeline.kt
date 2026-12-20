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
    /**
     * Background worker threads (v1.81.0): fixed 2 was
     * set when workers ran at full priority and fought
     * the render thread. They have run at NORM-2 since
     * v1.16.0 and the GL side has a hard time slice, so
     * on an 8-core phone 2 workers left most of the CPU
     * idle while a radius-32 ring (3365 chunks x
     * generate+mesh) queued behind them. Scale with
     * cores, keeping headroom for GL/main/audio: 4-core
     * devices stay at 2, 8-core go to 4 (throughput
     * ceiling about double), never above 4 (thermal /
     * snapshot memory). Frame budget is unchanged.
     */
    inline fun workerCount(cores: Int): Int =
        (cores - 3).coerceIn(2, 4)

    /**
     * Hot chunks (v5.6.0): the blurry placeholder
     * ring in front of the player loaded slowly
     * while digging one block in it loaded at once.
     * The edit path bypassed the neighbour wait,
     * the pending backpressure, the 100+dist queue
     * band, the shared submit budget and the upload
     * float cap; normal streaming queued a chunk
     * three rings ahead of the player's face behind
     * distant work on every one of those gates.
     * A hot chunk -- within [HOT_RADIUS] rings and
     * ahead of the heading/movement direction, or
     * within two rings in any direction -- now gets
     * the edit path's treatment with bounded
     * exemptions, so the view fills before arrival
     * without digging. Every exemption is capped
     * (extra submits/installs/floats per frame,
     * pending headroom, gate slots reserved), the
     * time slice and upload time cap still bind,
     * and neither radius nor quality shrinks.
     */
    const val HOT_RADIUS = 5
    const val HOT_AHEAD_DOT = 0.25f
    const val HOT_EXTRA_SUBMITS = 6

    /**
     * Extra hot submits while turning fast (v6.87.0):
     * a quick swing faces a fresh ring; feeding it
     * sooner cuts pop-in without touching the render
     * distance. yawRate is radians per second.
     */
    fun turnPrefetchExtra(yawRate: Float): Int {
        val r = kotlin.math.abs(yawRate)
        return when {
            r >= 3.5f -> 10
            r >= 2.0f -> 6
            r >= 1.0f -> 3
            else -> 0
        }
    }
    const val HOT_EXTRA_INSTALLS = 4
    const val HOT_UPLOAD_EXTRA_FLOATS = 192_000
    const val HOT_PENDING_EXTRA = 8
    const val HOT_GATE_RESERVE = 2

    /** In the player's face / flight path? */
    inline fun isHot(distance: Int, aheadDot: Float): Boolean =
        distance <= 2 ||
            (distance <= HOT_RADIUS &&
                aheadDot >= HOT_AHEAD_DOT)

    /**
     * Heading swung enough to rescan (v5.6.0):
     * turning in place never moved the stream
     * centre, so the missing scan stayed in its
     * cooldown/backoff and the newly faced blurry
     * ring had nobody scanning for it. A heading
     * dot under 0.7 (about 45 degrees) against the
     * last scan heading clears the cooldown.
     */
    inline fun headingSwung(dot: Float): Boolean = dot < 0.7f

    /**
     * Finished meshes waiting for GL upload (v1.81.0
     * backpressure): one pending mesh holds roughly
     * 0.2-0.8MB of vertex floats, and the old hard cap
     * of 48 silently dropped finished meshes beyond it
     * (a whole background mesh build wasted, then the
     * missing scan rebuilt it). Instead, non-urgent
     * mesh submission pauses while pending + in-flight
     * reaches this cap; the missing scan revisits the
     * chunk once uploads drain, so nothing is lost and
     * the target radius never shrinks. Urgent edit
     * remeshes always bypass. Cap is about four frames
     * of uploads at the matching radius.
     */
    inline fun pendingMeshCap(detailRadius: Int): Int = when {
        detailRadius >= 24 -> 32
        detailRadius >= 12 -> 24
        else -> 16
    }

    /** May one more non-urgent mesh build be submitted? */
    inline fun canSubmitMesh(
        pendingUploads: Int,
        meshInFlight: Int,
        urgent: Boolean,
        detailRadius: Int,
        hot: Boolean = false
    ): Boolean = urgent ||
        pendingUploads + meshInFlight <
            pendingMeshCap(detailRadius) +
            (if (hot) HOT_PENDING_EXTRA else 0)

    /**
     * Chunk-local vertex offset (v1.81.0): band/far
     * vertices are stored relative to their chunk
     * origin (0..16), so half-block shape offsets stay
     * exact at any world coordinate. The shader still
     * computes aPos - uOrigin; per mesh the renderer
     * sets uOrigin to this value (render origin minus
     * chunk origin, subtracted in Double then narrowed:
     * magnitude stays within a few hundred blocks, so
     * the Float is precise at +/-10M and beyond).
     */
    inline fun chunkOriginUniform(
        renderOrigin: Double, chunkCoord: Int
    ): Float = (renderOrigin -
        chunkCoord.toDouble() * World.CHUNK).toFloat()

    /**
     * Neighbour-remesh coalescing window (v1.81.0,
     * v1.80 device log): every genInstall dirtied its
     * four meshed neighbours immediately, so during
     * ring loading one chunk was remeshed and
     * re-uploaded once per neighbour install (the log
     * showed the same chunk in meshUpload repeatedly,
     * far more uploads than installs). Non-near
     * neighbours now wait out this window; repeat
     * marks only push the due time back, so a burst
     * of installs costs one remesh. Near neighbours
     * (visible border) still remesh immediately.
     */
    const val NEIGHBOUR_REMESH_DELAY_MS = 600L

    /** Due time for a neighbour remesh; 0 = immediate. */
    inline fun neighbourRemeshDue(
        nowMs: Long, distance: Int, hot: Boolean = false
    ): Long =
        if (hot || distance <= 2) {
            0L
        } else {
            nowMs + NEIGHBOUR_REMESH_DELAY_MS
        }

    /**
     * First-mesh neighbour wait (v3.9.0, stage 5):
     * a chunk whose neighbours have not generated yet
     * used to mesh at once against air borders, then
     * remesh and re-upload whole when the neighbours
     * landed -- about two builds and two uploads per
     * chunk all the way round the loading ring, which
     * is the main worker/upload tax at radius 16.
     * A non-urgent first mesh farther than the near
     * ring now waits up to [MESH_WAIT_MS] for its
     * in-circle neighbours; the far placeholder covers
     * it meanwhile (placeholder-worthwhile already
     * keys on "no mesh building"), the install of the
     * last neighbour pulls the submit forward, and
     * the timeout submits anyway so a neighbour held
     * back by the heap guard can never deadlock the
     * ring (its later install remeshes as before).
     * Neighbours outside the stream circle never
     * block: the ring edge meshes immediately.
     * Target radius and loaded counting are unchanged.
     */
    const val MESH_WAIT_MS = 500L

    /** Neighbour sides for wait/border logic: W, E, N, S. */
    const val SIDE_WEST = 0
    const val SIDE_EAST = 1
    const val SIDE_NORTH = 2
    const val SIDE_SOUTH = 3

    /**
     * Should this first mesh wait for neighbours?
     * [loadedMask] bit per side: neighbour voxel data
     * present. [inCircleMask] bit per side: neighbour
     * inside the stream circle (will generate).
     * [waitedMs] time already waited; negative means
     * not yet waiting. Urgent (edit) and near chunks
     * never wait.
     */
    inline fun meshShouldWait(
        distance: Int,
        urgent: Boolean,
        loadedMask: Int,
        inCircleMask: Int,
        waitedMs: Long,
        hot: Boolean = false
    ): Boolean {
        if (urgent || hot || distance <= 2) return false
        if (waitedMs >= MESH_WAIT_MS) return false
        val missingInCircle = inCircleMask and
            loadedMask.inv() and 0xF
        return missingInCircle != 0
    }

    /**
     * Neighbour border-plane hash (v3.9.0): the mesh
     * worker hashes the four border planes captured
     * in its snapshot (the touching column/row of
     * each neighbour, exact block ids, y 0..topY+1).
     * When a neighbour installs after the snapshot
     * but its touching plane hashes identical --
     * deterministic regeneration after an unload /
     * walk-back reinstall -- the border faces the
     * mesh already has are exactly right and the
     * coalesced remesh is skipped. Any difference,
     * a missing hash, or a mesh still building takes
     * the old remesh path; the hash only ever skips
     * work, never changes a picture verdict. Placed
     * lights are not covered by the hash and do not
     * need to be: light edits dirty the 3x3 around
     * them, structure lights are seed-determined.
     */
    const val BORDER_HASH_SEED = -3750763034362895579L

    /** One cell into a border hash (FNV-1a style). */
    inline fun borderHashMix(hash: Long, blockId: Int): Long {
        var h = hash xor (blockId.toLong() and 0xFFFFL)
        h *= 1099511628211L
        h = h xor (h ushr 29)
        return h
    }

    /** Far in-flight cap by heap tier (v3.9.0). */
    inline fun farCap(heapUsedRatio: Float): Int =
        if (heapUsedRatio >= HEAP_CRITICAL_RATIO) {
            12
        } else {
            32
        }

    /**
     * Upload slice planning (v1.81.0): the old gate
     * let the first upload of a frame through whole,
     * so a 1M-float mountain mesh (4MB) uploaded in
     * one frame and stream spiked to 10-48ms. Meshes
     * now upload in slices under a hard per-frame
     * float cap; oversize meshes span frames, are
     * never dropped, and the target radius is
     * unchanged (loaded progress just takes longer).
     */
    inline fun uploadSlice(remainingFloats: Int, budgetLeft: Int): Int =
        minOf(remainingFloats, budgetLeft).coerceAtLeast(0)

    /** Frames an upload of [totalFloats] needs at cap. */
    inline fun uploadFramesNeeded(totalFloats: Int, perFrame: Int): Int =
        if (totalFloats <= 0 || perFrame <= 0) {
            0
        } else {
            (totalFloats + perFrame - 1) / perFrame
        }

    /**
     * Worst-case finished-mesh floats resident while
     * waiting for upload (v1.81.0 heap backpressure):
     * pending cap plus in-flight mesh gate, at an
     * assumed average mesh size. Bounds the vertex
     * arrays the 256MB heap must hold on top of
     * resident chunks; submission pauses at the cap
     * (canSubmitMesh) instead of piling up.
     */
    inline fun worstPendingFloats(
        detailRadius: Int, avgFloatsPerMesh: Int
    ): Long = (pendingMeshCap(detailRadius) + MAX_MESHING)
        .toLong() * avgFloatsPerMesh

    /**
     * Far minimum quota (v1.81.0): far streaming ran
     * after the missing scan inside the same slice,
     * so at large radius the deadline was already
     * spent and far submits broke on the first
     * candidate every frame (device log far=0/0 for
     * a minute). Far now always gets this many
     * submits and uploads per frame, bounded, ahead
     * of the detail deadline.
     */
    const val FAR_MIN_PER_FRAME = 2

    /**
     * Deep-band culling (v1.82.0, local count over
     * 121 generated chunks per scene): in deep-
     * underground worlds most faces are cave walls
     * below the surface — depth 128 normal 6778
     * faces/chunk with 77% in deep bands, depth 312
     * 94%, exaggerated depth 312 67%; the legacy
     * shallow world has none. Those faces are drawn
     * every frame although the surface occludes
     * them, which matches the device face counts
     * (0.9M-7.4M). A band is deep when its actual
     * highest vertex sits at least 2 blocks below
     * the chunk's lowest surface column (computed
     * on the meshing worker from the snapshot), so
     * chunks with a cave mouth, deep pit or ocean
     * floor pull the minimum down and never qualify
     * — conservative by construction. The verdict
     * uses the chunk's own surface, never eye
     * height, so flying high cannot cull distant
     * lowland surface bands. Drawing skips a deep
     * band only beyond [DEEP_NEAR_RADIUS] chunks
     * (near cave interiors still draw) and only
     * while the player is above ground; underground
     * or in a ravine everything draws as before.
     * The render-distance target is untouched.
     */
    const val DEEP_NEAR_RADIUS = 6

    /** Is a band wholly below the chunk surface? */
    inline fun isDeepBand(bandMaxY: Float, surfaceMinY: Int): Boolean =
        bandMaxY <= surfaceMinY - 2f

    /** May this deep band be skipped this frame? */
    inline fun deepBandCulled(
        deep: Boolean, distance: Int, heightAbove: Float
    ): Boolean = deep && distance > DEEP_NEAR_RADIUS &&
        heightAbove > 0.5f

    /**
     * Deep-band delayed upload (v1.88.0): deep bands
     * beyond [DEEP_NEAR_RADIUS] are already skipped
     * at draw time above ground, yet packing, direct
     * buffers, upload bytes and GPU residency were
     * still paid in full -- local model (6669
     * faces/chunk, 77% deep at depth 128, 44B/face):
     * radius 26 resident about 627MB, radius 32
     * about 942MB, past the 768MB upload guard, so
     * loading stalled behind the guard. Non-urgent
     * meshes farther than this radius now strip
     * deep bands on the worker before packing; the
     * surface bands upload whole and on the same
     * schedule, so the render-distance promise and
     * load progress are untouched. Radius 9 (the
     * fluent baseline) defers nothing: the defer
     * radius floors at 10. Radius 26 defers
     * 1512/2241 chunks (resident model 627->301MB),
     * radius 32 defers 2276/3365 (942->451MB, back
     * under the guard).
     */
    inline fun deepDeferRadius(detailRadius: Int): Int =
        maxOf(10, detailRadius / 2)

    /** Strip deep bands from this mesh build? */
    inline fun deepDeferred(
        distance: Int, detailRadius: Int,
        urgent: Boolean, heightAbove: Float
    ): Boolean = !urgent &&
        distance > deepDeferRadius(detailRadius) &&
        // Near the ground a stripped deep band is a
        // visible hole into the mountain (v4.8.0
        // x-ray fix); only defer well above ground.
        heightAbove > 6f

    /**
     * Restore a deferred chunk's deep bands?
     * Above ground the restore radius sits 2 rings
     * inside the defer radius (hysteresis, so
     * walking a boundary never thrashes rebuilds).
     * Underground deep bands are the cave walls
     * themselves, so restore reaches
     * [DEEP_RESTORE_UNDERGROUND_EXTRA] rings past
     * the defer radius -- but never the whole
     * detail circle at once (radius 26 would queue
     * 1512 rebuilds in one descent); farther deep
     * bands stay deferred behind rock and restore
     * as the player moves. The missing scan submits
     * nearest first inside the normal submit
     * budget, so restoration spreads over frames.
     */
    const val DEEP_RESTORE_UNDERGROUND_EXTRA = 4

    inline fun deepRestoreDue(
        distance: Int, detailRadius: Int,
        heightAbove: Float
    ): Boolean {
        val defer = deepDeferRadius(detailRadius)
        return if (heightAbove > 0.5f) {
            distance <= defer - 2
        } else {
            distance <= minOf(
                detailRadius,
                defer + DEEP_RESTORE_UNDERGROUND_EXTRA
            )
        }
    }

    /**
     * Far placeholder worth building (v1.88.0)?
     * Inside the detail radius a placeholder whose
     * full mesh is already building almost never
     * draws: the placeholder task queues behind
     * mesh work (118+dist/4 vs 100+dist) and the
     * detail upload deletes it on landing. Skipping
     * it frees the worker for horizon far terrain
     * and detail meshes; if the mesh build fails,
     * the next far scan submits the placeholder
     * then. Horizon chunks (beyond detail) and
     * chunks with no mesh building keep theirs.
     */
    inline fun farPlaceholderWorthwhile(
        distance: Int, detailRadius: Int,
        meshInFlight: Boolean
    ): Boolean = distance > detailRadius ||
        !meshInFlight

    /**
     * Scan deadline cadence (v1.82.0): the missing
     * and far scans walked up to 640 candidates a
     * frame and only checked the time slice after a
     * submission, so a fully loaded ring paid ~1280
     * hash lookups with no deadline at all. Checking
     * every 64 candidates bounds that walk inside
     * the slice; the cursor keeps nearest-first
     * order and resumes next frame.
     */
    const val SCAN_DEADLINE_EVERY = 64

    inline fun scanDeadlineDue(scannedThisFrame: Int): Boolean =
        scannedThisFrame > 0 &&
            scannedThisFrame % SCAN_DEADLINE_EVERY == 0

    /**
     * Unload deletions per frame (v1.82.0): crossing
     * a chunk border at large radius iterated both
     * resident tables and deleted dozens of chunk
     * VAO/VBO sets in one frame. Deletions are now
     * capped per frame and the scan resumes next
     * frame; leftover far meshes are fog-culled
     * meanwhile, so nothing shows as void and the
     * target radius is unchanged.
     */
    const val MAX_UNLOADS_PER_FRAME = 16

    /**
     * Dirty edit-remesh keys taken per frame
     * (v1.83.0): the dirty set used to drain whole
     * every frame and re-queue every key past the
     * submit budget one synchronized add at a time
     * (model: 512 dirty keys at 24 submits/frame =
     * 5720 key visits over 22 frames). Now at most
     * this many keys leave the set per frame; the
     * rest stay queued untouched, and the submit
     * loop also honours the slice deadline after
     * its first submission (each submission copies
     * a chunk snapshot on the GL thread).
     */
    const val MAX_DIRTY_PER_FRAME = 64

    /**
     * Farm targets processed per 1s tick (v1.83.0):
     * moisture/growth used to walk every farmland
     * and crop edit in one tick, unbounded for a
     * large farm, and every change also marked
     * chunks dirty into the same frame's stream
     * work. Processing now rotates through the
     * target list this many at a time; growth
     * probability per processed crop is unchanged
     * and a small farm still finishes in one tick.
     */
    const val MAX_FARM_PER_TICK = 512

    /**
     * Finished-result intake per frame (v1.84.0):
     * the mesh-result queue used to drain whole
     * every frame, each result linearly scanning
     * the pending list (cap+16, about 48 at radius
     * 26) for a same-chunk duplicate, with no time
     * slice check; stale generation/far results
     * likewise continued uncounted. After a hitch
     * the workers deliver in a burst (model: 64
     * results = about 3072 pending comparisons in
     * one frame). Intake now caps at this many per
     * queue per frame (model burst: 768), the rest
     * stay queued in order, gate slots release as
     * results are taken, nothing is dropped.
     */
    const val MAX_MESH_RESULTS_PER_FRAME = 16
    const val MAX_GEN_RESULTS_PER_FRAME = 16
    const val MAX_FAR_RESULTS_PER_FRAME = 16

    /**
     * Water-flow wakes processed per tick
     * (v1.84.0): up to 256 remote edits land per
     * tick and each queued a flow wake, all of
     * which the same tick then scanned (about 81
     * world reads per wake, model 20736 reads in
     * one frame). Wakes now process at most this
     * many per tick (model about 5184 reads), the
     * rest stay queued; flow budget semantics are
     * unchanged.
     */
    const val MAX_FLOW_WAKE_PER_TICK = 64

    /**
     * Self-heal rescan cooldown in milliseconds
     * (v1.84.0): the missing/far scans cooled down
     * 15 FRAMES after a full pass that submitted
     * nothing, so at the device steady 99-143fps
     * (v1.83 log, view 23/render 10, loaded full,
     * queues 0) the rescan still ran every ~111ms
     * and scanned 5558-8617 candidates/sec for
     * nothing. The cooldown is now time-based:
     * 500ms at any frame rate (unchanged at 30fps,
     * model scanned/sec falls about 4.5x at
     * 135fps). Centre/radius moves, edits and
     * installs still act immediately; a failed
     * chunk retry waits at most this long extra.
     */
    const val SCAN_COOLDOWN_MS = 500L

    /** Longest rescan cooldown under backoff. */
    const val SCAN_COOLDOWN_MAX_MS = 2000L

    /**
     * Next rescan cooldown (v1.84.0 exponential
     * backoff): consecutive full passes that
     * submit nothing double the wait 500 -> 1000
     * -> 2000ms cap; a submitted pass or a centre
     * move resets to [SCAN_COOLDOWN_MS]. Steady
     * full-load scanned/sec falls another ~4x
     * past the time-based cooldown.
     */
    inline fun nextScanCooldownMs(current: Long): Long =
        minOf(SCAN_COOLDOWN_MAX_MS, maxOf(
            SCAN_COOLDOWN_MS, current * 2
        ))

    /**
     * One glBufferSubData slice cap (v1.84.0):
     * 16384 floats = 64KB. A single call used to
     * carry up to the whole frame float budget
     * (256k floats = 1MB, doubled at radius 24+)
     * in one driver call; slices now step at
     * 64KB and the upload loop also honours
     * [MAX_UPLOAD_TIME_US] between slices, so no
     * single call or frame can spike stream the
     * way the v1.83 streamMax 53-56ms window did.
     * Total per-frame floats are unchanged.
     */
    const val MAX_UPLOAD_SLICE_FLOATS = 16_384

    /**
     * Upload time budget per frame (v1.84.0),
     * checked between 64KB slices after the
     * first: calibration value, with uploadUs in
     * the perf line to measure the real
     * glBufferSubData cost on device before
     * tightening further. Loading may take a few
     * frames longer; the target never shrinks.
     */
    const val MAX_UPLOAD_TIME_US = 3_000L

    /**
     * Pending-upload order key (v1.84.0): urgent
     * first, then chunk distance clamped to 63,
     * packed for a 128-bucket counting sort with
     * reused scratch. The comparator sort it
     * replaces recomputed both distances on every
     * comparison (model n=48: 203 comparisons,
     * 360 distance calls, plus a capturing lambda
     * per sort); the bucket pass computes each
     * distance once and is stable, so equal keys
     * keep arrival order exactly as the stable
     * comparator sort did.
     */
    inline fun pendingOrderKey(
        urgent: Boolean, distance: Int, hot: Boolean = false
    ): Int =
        // Hot uploads (v5.6.0) sit between urgent
        // edits and normal distance order.
        (when {
            urgent -> 0
            hot -> 16
            else -> 64
        }) + distance.coerceIn(0, 63)

    /** Entries of a rotating slice [start, start+cap). */
    inline fun sliceCount(total: Int, cap: Int): Int =
        minOf(total, cap).coerceAtLeast(0)

    /**
     * Heap-aware pending cap (v1.82.0): the device
     * heap sat at 218-255 of 256MB while the pending
     * cap ignored heap pressure, so finished-mesh
     * arrays piled into GC. Above 85% heap use the
     * non-urgent cap halves (floor 8); urgent edit
     * remeshes always bypass via [canSubmitMesh].
     */
    inline fun pendingMeshCap(
        detailRadius: Int, heapUsedRatio: Float
    ): Int {
        val base = pendingMeshCap(detailRadius)
        return when {
            // Critical tier (v3.4.0 heap): quarter cap,
            // urgent remeshes still bypass.
            heapUsedRatio >= HEAP_CRITICAL_RATIO ->
                maxOf(6, base / 4)
            heapUsedRatio > 0.85f -> maxOf(8, base / 2)
            else -> base
        }
    }

    /**
     * Heap pressure tiers (v3.4.0): the 256MB heap
     * pinned with tens of KB free and OOM landed on
     * whichever thread allocated next. Non-urgent
     * generation/mesh work queues down by tier;
     * urgent near work, target radius and quality
     * never change, far never replaces detail.
     */
    const val HEAP_HIGH_RATIO = 0.80f
    const val HEAP_CRITICAL_RATIO = 0.90f

    /** In-flight generation cap by heap tier. */
    inline fun genCap(heapUsedRatio: Float): Int = when {
        heapUsedRatio >= HEAP_CRITICAL_RATIO -> 3
        heapUsedRatio >= HEAP_HIGH_RATIO -> 6
        else -> MAX_GENERATING
    }

    /** In-flight mesh cap by heap tier. */
    inline fun meshCap(heapUsedRatio: Float): Int = when {
        heapUsedRatio >= HEAP_CRITICAL_RATIO -> 3
        heapUsedRatio >= HEAP_HIGH_RATIO -> 6
        else -> MAX_MESHING
    }

    /**
     * Resident bytes held by in-flight + pending
     * work at a tier (v3.4.0 heap curve model):
     * each generating chunk holds voxel sections,
     * each meshing/pending chunk a packed mesh.
     */
    inline fun inFlightResidentBytes(
        heapUsedRatio: Float, detailRadius: Int,
        voxelBytesPerChunk: Long, meshBytesPerChunk: Long
    ): Long = genCap(heapUsedRatio) *
        voxelBytesPerChunk +
        (meshCap(heapUsedRatio) +
            pendingMeshCap(detailRadius, heapUsedRatio)) *
        meshBytesPerChunk

    inline fun canSubmitMesh(
        pendingUploads: Int,
        meshInFlight: Int,
        urgent: Boolean,
        detailRadius: Int,
        heapUsedRatio: Float,
        hot: Boolean = false
    ): Boolean = urgent ||
        pendingUploads + meshInFlight <
            pendingMeshCap(detailRadius, heapUsedRatio) +
            (if (hot) HOT_PENDING_EXTRA else 0)

    /**
     * Crash guards (v1.85.0, large-radius flash-exit
     * hardening; crash log still pending, so these
     * bound every known unbounded growth instead of
     * guessing one cause). Above [HEAP_GUARD_RATIO]
     * non-urgent generation/far submission pauses
     * (urgent near work continues); above
     * [GPU_MESH_CAP_BYTES] resident mesh bytes,
     * non-urgent uploads wait in queue with the far
     * placeholder covering and loaded progress
     * honestly stalled. Neither shrinks the target
     * radius: work resumes as soon as pressure
     * drops. Packed resident estimate: radius 26
     * full circle at the depth-128 local count
     * (6669 faces/chunk) is about 657MB, radius 32
     * about 944MB, against 1.67GB/2.4GB before
     * packing; the cap sits between as a driver-
     * kill guard, not a quality setting.
     */
    const val HEAP_GUARD_RATIO = 0.92f
    const val GPU_MESH_CAP_BYTES = 768L * 1048576L

    inline fun heapGuardBlocks(heapUsedRatio: Float): Boolean =
        heapUsedRatio > HEAP_GUARD_RATIO

    /**
     * Heap guard as a rate limit, not a wall
     * (v1.86.0): the v1.85 device log showed heap
     * pinned at 242-255/256MB (used/max counts
     * uncollected garbage, so the ratio can sit
     * above the guard with a modest live set),
     * guardHits in the hundreds per second and
     * detail loading stuck at 64/293 with far
     * placeholders covering the render radius
     * indefinitely -- the guard itself broke the
     * render-distance promise. Under pressure the
     * nearest missing chunks still generate, at
     * [HEAP_GUARD_GEN_PER_FRAME] per frame (the
     * scan is nearest-first), so detail always
     * completes and far placeholders are always
     * temporary; allocation stays bounded and a
     * periodic GC hint (Renderer) separates
     * garbage from live set.
     */
    const val HEAP_GUARD_GEN_PER_FRAME = 1

    inline fun heapGuardBlocks(
        heapUsedRatio: Float,
        distance: Int,
        guardGenThisFrame: Int
    ): Boolean = heapUsedRatio > HEAP_GUARD_RATIO &&
        distance > 1 &&
        guardGenThisFrame >= HEAP_GUARD_GEN_PER_FRAME

    inline fun gpuGuardBlocks(
        residentBytes: Long, urgent: Boolean
    ): Boolean = !urgent &&
        residentBytes > GPU_MESH_CAP_BYTES

    /** Background generation tasks allowed in flight at once. */
    const val MAX_GENERATING = 12

    /** Background mesh tasks allowed in flight at once. */
    const val MAX_MESHING = 12

    /** Finished generations installed per frame at most. */
    const val MAX_INSTALLS_PER_FRAME = 6

    /** Finished meshes uploaded per frame at most. */
    const val MAX_UPLOADS_PER_FRAME = 6

    /** Uploaded vertex floats per frame at most (both mesh passes). */
    const val MAX_UPLOAD_FLOATS_PER_FRAME = 320_000

    /** New background tasks submitted per frame at most. */
    const val MAX_SUBMITS_PER_FRAME = 16

    /** View-distance slider range in chunks (v1.16.0). */
    const val MIN_VIEW_CHUNKS = 3
    const val MAX_VIEW_CHUNKS = 32
    const val DEFAULT_VIEW_CHUNKS = 4

    /** Full-detail chunks reach this far; beyond it simplified far
     *  terrain takes over so a 32-chunk view stays affordable. */
    const val FULL_DETAIL_RADIUS = 8

    /** Delay before a failed generation/mesh task is retried. */
    const val RETRY_DELAY_MS = 350L

    /** Chebyshev chunk distance (square radius, matches streaming). */
    inline fun distance(cx: Int, cz: Int, centerX: Int, centerZ: Int): Int =
        max(abs(cx - centerX), abs(cz - centerZ))

    /**
     * Priority for background work: edited/near chunks first. Lower is
     * sooner. [urgent] is for player edits and self-healing rebuilds.
     */
    inline fun priority(distance: Int, urgent: Boolean): Int =
        // Near work never queues behind far work
        // (v4.8.0): a chunk at the player's face used
        // to wait behind distant meshes at 100+dist.
        if (urgent || distance <= 2) {
            distance
        } else {
            100 + distance
        }

    /**
     * Heading-aware priority (v1.80.0): chunks ahead of
     * the player's facing/movement direction build
     * before equally near chunks behind, so flying
     * into new country fills the view first. The bonus
     * is capped well under one ring's distance step
     * growth, so near chunks still beat far ones and
     * urgent edits still beat everything. [aheadDot]
     * is the cosine between the chunk offset and the
     * heading, -1..1.
     */
    inline fun priority(
        distance: Int, urgent: Boolean, aheadDot: Float
    ): Int {
        // Heading tilt (v4.8.0): ahead chunks jump a
        // full ring band, behind chunks drop one, so
        // flying into new country fills the view first
        // instead of the ring closing uniformly.
        // Hot band (v5.6.0): ahead-and-near work
        // queues with urgent/near work at its own
        // distance, not at 100+distance behind the
        // whole ring; an edit at arm's length still
        // sorts first by its smaller distance.
        if (!urgent && isHot(distance, aheadDot)) {
            return distance
        }
        val tilt = when {
            urgent || distance <= 2 -> 0
            aheadDot > 0.5f -> -minOf(8, distance)
            aheadDot < -0.5f -> 8
            else -> 0
        }
        return priority(distance, urgent) + tilt
    }

    /**
     * Far heightfield draw arbitration (v1.80.0): the
     * smooth far mesh draws beyond the render radius
     * (the horizon ring) and inside it only as a
     * placeholder while the full-detail mesh is not
     * drawable yet. A loaded full-detail chunk is
     * never covered by its far placeholder.
     */
    inline fun farDrawn(
        distance: Int, detail: Int, fullDrawable: Boolean
    ): Boolean = distance > detail || !fullDrawable

    /** Chunks in the stream circle of [radius]. */
    fun circleChunkCount(radius: Int): Int {
        var count = 0
        for (dz in -radius..radius) {
            for (dx in -radius..radius) {
                if (inStreamCircle(dx, dz, radius)) count++
            }
        }
        return count
    }

    /** Load progress percent, honest when incomplete. */
    inline fun loadPercent(loaded: Int, total: Int): Int =
        if (total <= 0) {
            100
        } else {
            (loaded.coerceIn(0, total) * 100) / total
        }

    /** A chunk is only unloaded well beyond the view radius. */
    inline fun shouldUnload(distance: Int, viewRadius: Int): Boolean =
        distance > viewRadius + 2

    /** Near chunks must never be unloaded by a streaming race. */
    inline fun isNear(distance: Int, viewRadius: Int): Boolean =
        distance <= viewRadius + 1

    /**
     * Decide whether one more finished mesh may upload this frame.
     * The first upload always goes through (even a huge mountain mesh)
     * so progress never deadlocks; later ones respect both budgets.
     */
    inline fun canUpload(
        uploadsThisFrame: Int,
        floatsThisFrame: Int,
        nextFloats: Int
    ): Boolean {
        if (uploadsThisFrame <= 0) return true
        if (uploadsThisFrame >= MAX_UPLOADS_PER_FRAME) return false
        return floatsThisFrame + nextFloats <= MAX_UPLOAD_FLOATS_PER_FRAME
    }

    /** Hard caps for long-session lists (v1.14.0 audit). */
    const val MAX_DROPS = 256
    const val MAX_FLOW_QUEUE = 4096
    const val MAX_PARTICLES = 420
    /** Drops farther than this from the player despawn (blocks). */
    const val DROP_DESPAWN_DIST = 80f

    /**
     * Per-frame streaming budget (v1.16.0). Counts are ceilings; the
     * real limiter is [sliceMs], a hard GL-thread time slice checked
     * between items. Low frame rates shrink the slice but never to
     * zero, and the next frame re-judges from scratch, so streaming
     * can never lock the frame rate into a low gear.
     */
    data class Budget(
        val installs: Int,
        val uploads: Int,
        val uploadFloats: Int,
        val submits: Int,
        val sliceMs: Float
    )

    // v5.6.0 p95 tightening: count ceilings are
    // unchanged, but the per-frame time slice is
    // smaller at every tier (full 2.0 -> 1.4ms), so
    // streaming spreads over more frames instead of
    // spiking single frames at 100+ fps targets.
    // Loading still completes; the slice, not the
    // counts, was the frame-time tail.
    val BUDGET_FULL = Budget(
        MAX_INSTALLS_PER_FRAME, MAX_UPLOADS_PER_FRAME,
        MAX_UPLOAD_FLOATS_PER_FRAME, MAX_SUBMITS_PER_FRAME, 1.4f
    )
    val BUDGET_MEDIUM = Budget(3, 3, 192_000, 10, 1.1f)
    val BUDGET_LOW = Budget(2, 2, 128_000, 8, 0.8f)
    val BUDGET_MIN = Budget(2, 2, 96_000, 6, 0.55f)

    /**
     * Adaptive budget (v1.14.0): when the measured frame rate falls
     * below the cap, streaming work per frame shrinks so exploration
     * degrades to slower chunk pop-in instead of stutter; it scales
     * back up automatically when frames recover. No data yet (fps
     * <= 0) means full budget. [capFps] <= 0 = unlimited, judged
     * against 144 so the high-refresh target never regresses.
     */
    // v3.0.0: four base budgets x three radius
    // tiers precomputed once. budgetForRadius used
    // to base.copy(...) a fresh Budget every frame
    // at detail >= 12 (144 short-lived objects a
    // second at 144fps feeding GC); every field is
    // a val, so sharing the table entries is safe
    // and each entry equals the old copy formula
    // field for field.
    @PublishedApi
    internal val BUDGET_TABLE: Array<Budget> = arrayOf(
        BUDGET_FULL, BUDGET_MEDIUM, BUDGET_LOW,
        BUDGET_MIN,
        BUDGET_FULL.copy(
            installs = BUDGET_FULL.installs + 2,
            uploads = BUDGET_FULL.uploads + 2,
            uploadFloats =
                BUDGET_FULL.uploadFloats * 3 / 2,
            submits = BUDGET_FULL.submits + 6
        ),
        BUDGET_MEDIUM.copy(
            installs = BUDGET_MEDIUM.installs + 2,
            uploads = BUDGET_MEDIUM.uploads + 2,
            uploadFloats =
                BUDGET_MEDIUM.uploadFloats * 3 / 2,
            submits = BUDGET_MEDIUM.submits + 6
        ),
        BUDGET_LOW.copy(
            installs = BUDGET_LOW.installs + 2,
            uploads = BUDGET_LOW.uploads + 2,
            uploadFloats =
                BUDGET_LOW.uploadFloats * 3 / 2,
            submits = BUDGET_LOW.submits + 6
        ),
        BUDGET_MIN.copy(
            installs = BUDGET_MIN.installs + 2,
            uploads = BUDGET_MIN.uploads + 2,
            uploadFloats =
                BUDGET_MIN.uploadFloats * 3 / 2,
            submits = BUDGET_MIN.submits + 6
        ),
        BUDGET_FULL.copy(
            installs = BUDGET_FULL.installs + 4,
            uploads = BUDGET_FULL.uploads + 4,
            uploadFloats = BUDGET_FULL.uploadFloats * 2,
            submits = BUDGET_FULL.submits * 2
        ),
        BUDGET_MEDIUM.copy(
            installs = BUDGET_MEDIUM.installs + 4,
            uploads = BUDGET_MEDIUM.uploads + 4,
            uploadFloats =
                BUDGET_MEDIUM.uploadFloats * 2,
            submits = BUDGET_MEDIUM.submits * 2
        ),
        BUDGET_LOW.copy(
            installs = BUDGET_LOW.installs + 4,
            uploads = BUDGET_LOW.uploads + 4,
            uploadFloats = BUDGET_LOW.uploadFloats * 2,
            submits = BUDGET_LOW.submits * 2
        ),
        BUDGET_MIN.copy(
            installs = BUDGET_MIN.installs + 4,
            uploads = BUDGET_MIN.uploads + 4,
            uploadFloats = BUDGET_MIN.uploadFloats * 2,
            submits = BUDGET_MIN.submits * 2
        )
    )

    /** Base budget tier 0..3 for [budgetFor]. */
    @PublishedApi
    internal inline fun budgetTier(
        fps: Float, capFps: Int
    ): Int {
        if (fps <= 0f) return 0
        val target = if (capFps > 0) capFps.toFloat() else 144f
        val ratio = fps / target
        return when {
            ratio >= 0.85f -> 0
            ratio >= 0.60f -> 1
            ratio >= 0.40f -> 2
            else -> 3
        }
    }

    inline fun budgetFor(fps: Float, capFps: Int): Budget =
        BUDGET_TABLE[budgetTier(fps, capFps)]

    /**
     * Radius-aware budget (v1.80.0): filling a 16/32
     * render radius needs more submits/installs/
     * uploads per frame than the classic radius, or
     * the ring takes minutes to close. The count
     * ceilings rise with the target radius; the hard
     * time slice is unchanged, so frame rate stays
     * protected and incomplete loading simply takes
     * longer (progress is shown, target never shrinks).
     */
    inline fun budgetForRadius(
        fps: Float, capFps: Int, detailRadius: Int
    ): Budget = BUDGET_TABLE[
        budgetTier(fps, capFps) + when {
            detailRadius >= 24 -> 8
            detailRadius >= 12 -> 4
            else -> 0
        }
    ]

    /** Budget-aware upload gate; first upload always goes through. */
    inline fun canUpload(
        budget: Budget,
        uploadsThisFrame: Int,
        floatsThisFrame: Int,
        nextFloats: Int
    ): Boolean {
        if (uploadsThisFrame <= 0) return true
        if (uploadsThisFrame >= budget.uploads) return false
        return floatsThisFrame + nextFloats <= budget.uploadFloats
    }

    /**
     * Fog window synced to the view distance (v1.16.0): clear for
     * most of the view, closing just inside the loaded edge so the
     * ungenerated ring never shows as open void, at 3 chunks or 32.
     */
    inline fun fogStart(viewRadius: Int): Float {
        val view = viewRadius.coerceIn(MIN_VIEW_CHUNKS, MAX_VIEW_CHUNKS)
        return max(24f, view * World.CHUNK * 0.62f)
    }

    inline fun fogEnd(viewRadius: Int): Float {
        val view = viewRadius.coerceIn(MIN_VIEW_CHUNKS, MAX_VIEW_CHUNKS)
        return view * World.CHUNK * 0.98f
    }

    /** Far plane that always covers the chosen view distance. */
    inline fun farPlane(viewRadius: Int): Float {
        val view = viewRadius.coerceIn(MIN_VIEW_CHUNKS, MAX_VIEW_CHUNKS)
        return max(220f, view * World.CHUNK + 96f)
    }

    /** Full-detail streaming radius for a view distance. */
    inline fun fullDetailRadius(viewRadius: Int): Int =
        viewRadius.coerceIn(MIN_VIEW_CHUNKS, FULL_DETAIL_RADIUS)

    /**
     * Circular streaming (v1.31.0): candidates used to fill the
     * whole square of side 2r+1, but the corner chunks' nearest
     * point sits far past the fog end (the shader's ring term is
     * exactly 1 there, so the whole chunk is flat fog colour)
     * while still costing generation, meshing, upload and a draw
     * every frame. A chunk is streamed when its centre is within
     * radius + 0.75 chunks: edge chunks (r, 0) and (r, 1) stay,
     * corners go. Radius 32 drops 4225 candidates to 3365.
     */
    inline fun inStreamCircle(dx: Int, dz: Int, radius: Int): Boolean {
        val limit = radius + 0.75f
        return dx * dx + dz * dz <= limit * limit
    }

    /**
     * Circular unload with hysteresis (v1.31.0, tightened
     * v1.76.0): a chunk leaves only outside the stream
     * circle (radius + 0.75), so walking a circle boundary
     * never thrashes generate/unload. The margin was
     * +2.75, which kept a 1-3 ring shell of full-detail
     * meshes/voxels/VBOs resident beyond the detail
     * radius all session (detail 16: 1225 resident vs 989
     * streamed); +1.75 still leaves a full ring of
     * hysteresis and cuts residency ~10% at detail 16.
     */
    inline fun shouldUnloadCircle(dx: Int, dz: Int, radius: Int): Boolean {
        val limit = radius + 1.75f
        return dx * dx + dz * dz > limit * limit
    }

    /**
     * Overlap double-draw skip (v1.76.0): beyond the detail
     * radius the far heightfield already draws, yet resident
     * full meshes in the unload-hysteresis shell drew too,
     * so the fps/altitude LOD gave back much of its saving
     * to a double-drawn ring (196 chunks at detail 16).
     * The full mesh is skipped only when the same chunk's
     * far mesh is usable at draw time (live table lookup,
     * never a cached flag — the v1.71.0 lesson); far
     * missing or unusable keeps the full mesh, so no void
     * ring can open.
     */
    inline fun fullDrawSkipped(
        distance: Int, detail: Int, farUsable: Boolean
    ): Boolean = distance > detail && farUsable

    /** Stale far task (v1.76.0): far builds used to check
     *  only the world token at run time, so fast flight
     *  filled both workers with heightfields already left
     *  behind while near generation queued. Same distance
     *  skip generation/meshing already had. */
    inline fun staleFarTask(distance: Int, viewRadius: Int): Boolean =
        distance > viewRadius + 2

    /** Explored-set cap (v1.76.0): trim oldest tenth
     *  instead of clearing all 40000 (map blanking). */
    // Explored cap (v3.4.0 heap): 40000 boxed Long
    // entries estimated ~1.9MB resident; 24000 keeps
    // the same map behaviour near the player (oldest
    // tenth trims first) for ~1.15MB.
    /**
     * Cell key (v6.100.0): 25+25+9 bits, unique for
     * x/z within +-16,777,216 and y 0..511. The old
     * 21/22-bit packings collided for cells a few
     * million blocks apart (fluid queue dedup, piston
     * sweep, dig target), inside the 10M-block range
     * that must work.
     */
    inline fun cellKey(x: Int, y: Int, z: Int): Long =
        if (y in 0..511 &&
            x in -16777216..16777215 &&
            z in -16777216..16777215
        ) {
            ((x.toLong() and 0x1FFFFFFL) shl 34) or
                ((z.toLong() and 0x1FFFFFFL) shl 9) or
                (y.toLong() and 0x1FFL)
        } else {
            // Earth 1:1 range (v6.501.0): x/z to
            // +-20.04M and y -11000..9000 cannot pack
            // exactly in 64 bits (26+26+15=67). Keys
            // are only compared for equality/dedup,
            // never decoded, so out-of-range cells use
            // a strong 63-bit mix tagged with the sign
            // bit (exact keys never set it). Fixes the
            // silent y>511 wrap the audit found.
            var h = x.toLong() * -7046029254386353131L
            h = h xor (y.toLong() * -4417276706812531889L)
            h = h xor (z.toLong() * 1609587929392839161L)
            h = h xor (h ushr 29)
            h *= -8796714831421723037L
            h xor (h ushr 32) or Long.MIN_VALUE
        }

    const val EXPLORED_CAP = 24000
    inline fun exploredTrimCount(size: Int): Int =
        if (size > EXPLORED_CAP) EXPLORED_CAP / 10 else 0

    /** Bounded-cache trim (v1.76.0): 512-entry caches used
     *  to clear wholesale at the cap, so the next batch
     *  recomputed everything; trimming half keeps ~50%
     *  of hits. Returns entries to drop. */
    const val CACHE_CAP = 512
    inline fun cacheTrimCount(size: Int): Int =
        if (size > CACHE_CAP) size / 2 else 0

    /**
     * Fog-end draw culling (v1.31.0): when the nearest point of
     * a chunk's XZ box is past the fog end, every fragment's
     * ring term is 1 and the chunk renders as flat fog colour,
     * identical to the sky behind it. [nearestDistSq] is the
     * squared XZ distance from the eye to that nearest point;
     * 3D distance is never smaller, so the test is exact.
     */
    inline fun fogCulled(nearestDistSq: Float, fogEnd: Float): Boolean =
        fogEnd > 0f && nearestDistSq > fogEnd * fogEnd

    /**
     * [fogCulled] with the square precomputed once per
     * frame (v1.80.0): the draw loops re-squared the
     * fog end for every near and far mesh (thousands
     * of times a frame at large radius). Callers pass
     * 0 when fogEnd <= 0, so the verdict matches
     * [fogCulled] value for value.
     */
    inline fun fogCulledSq(
        nearestDistSq: Float, fogEndSq: Float
    ): Boolean =
        fogEndSq > 0f && nearestDistSq > fogEndSq

    /**
     * Packed stream candidates (v1.39.0): offsets from the
     * stream centre with squared distance in the high bits, so
     * one primitive IntArray sort orders nearest first. The old
     * ArrayList<IntArray> rebuilt thousands of two-element
     * arrays (plus a boxing sort) on every chunk-border
     * crossing at large radii. Offsets fit because radii are
     * capped at 33 (view 32 + stream ring); the candidate set
     * is exactly the old scan's — [minChebyshev] keeps only
     * offsets whose Chebyshev distance exceeds it (far terrain
     * beyond the detail radius), -1 keeps everything in the
     * stream circle. Ties order by offset instead of scan
     * order: submission order only, never the picture.
     */
    /**
     * Candidate-table cache (v1.89.0): the table depends
     * only on (radius, minChebyshev) and callers only
     * read it, yet every chunk-border crossing rebuilt
     * it on the GL thread (radius 33: two 67x67 scans
     * plus a 3421-entry sort, far view 32 the same
     * again). Shared tables make a crossing a lookup;
     * contents and order are the old builder's exactly.
     * Callers must never mutate the returned array.
     */
    private val candidateCache = HashMap<Int, IntArray>()

    /** Candidate-table cap (v6.114.0): dragging the
     *  render/view sliders through every step used to
     *  keep one table per step forever. Tables are
     *  pure functions, so evicting half recomputes
     *  identically; the render radius never shrinks. */
    const val MAX_CANDIDATE_TABLES = 24

    fun streamCandidates(radius: Int, minChebyshev: Int = -1): IntArray {
        val cacheKey = (radius shl 8) or (minChebyshev + 1)
        synchronized(candidateCache) {
            candidateCache[cacheKey]?.let { return it }
        }
        var count = 0
        for (dz in -radius..radius) {
            for (dx in -radius..radius) {
                if (max(abs(dx), abs(dz)) > minChebyshev &&
                    inStreamCircle(dx, dz, radius)
                ) {
                    count++
                }
            }
        }
        val out = IntArray(count)
        var at = 0
        for (dz in -radius..radius) {
            for (dx in -radius..radius) {
                if (max(abs(dx), abs(dz)) > minChebyshev &&
                    inStreamCircle(dx, dz, radius)
                ) {
                    out[at++] = packCandidate(dx, dz)
                }
            }
        }
        out.sort()
        synchronized(candidateCache) {
            if (candidateCache.size >= MAX_CANDIDATE_TABLES &&
                cacheKey !in candidateCache
            ) {
                var drop = candidateCache.size / 2
                val it = candidateCache.keys.iterator()
                while (drop > 0 && it.hasNext()) {
                    it.next(); it.remove(); drop--
                }
            }
            candidateCache[cacheKey] = out
        }
        return out
    }

    /** Pack one candidate offset; sort key is distance squared. */
    inline fun packCandidate(dx: Int, dz: Int): Int =
        ((dx * dx + dz * dz) shl 14) or ((dx + 64) shl 7) or (dz + 64)

    inline fun candidateDx(packed: Int): Int = ((packed shr 7) and 0x7F) - 64

    inline fun candidateDz(packed: Int): Int = (packed and 0x7F) - 64

    /**
     * Far-terrain candidates scanned per frame at most
     * (v1.45.0): at view radius 32 the far ring holds about
     * three thousand candidates, and the old scan walked all
     * of them in one frame every 16 frames (15-frame cooldown
     * after a fruitless full scan) — thousands of map lookups
     * landing on a single frame, nine times a second at
     * 144fps. A cursor now spreads one full pass over a few
     * frames; nearest-first order is unchanged because the
     * candidate array is already sorted and the cursor only
     * ever moves forward within a pass.
     */
    const val FAR_SCAN_PER_FRAME = 640

    /** End index (exclusive) of this frame's far scan slice. */
    inline fun farScanEnd(total: Int, cursor: Int): Int =
        minOf(total, cursor + FAR_SCAN_PER_FRAME)

    /**
     * Missing-chunk candidates scanned per frame at most
     * (v1.52.0): at render radius 32 the candidate list is
     * ~3.6k entries and the old scan walked all of them in
     * one frame every 16 frames, loaded or not — a periodic
     * frame spike. Same cursor amortization as the far
     * scan: nearest-first order holds within a pass, a full
     * pass that submits nothing still cools down, and edit
     * remeshes/installs never wait on this scan.
     */
    const val MISSING_SCAN_PER_FRAME = 640

    /** End index (exclusive) of this frame's missing scan. */
    inline fun missingScanEnd(total: Int, cursor: Int): Int =
        minOf(total, cursor + MISSING_SCAN_PER_FRAME)

    /**
     * Far-terrain fallback coverage (v1.71.0): the far
     * heightfield used to start beyond the detail radius,
     * so a full-detail chunk that was still generating (or
     * had just been unloaded by an altitude detail shrink
     * before its far replacement was built) showed as a
     * void cliff face with ocean/horizon beside it. Far
     * candidates now cover the whole view circle, nearest
     * first, and the far mesh is drawn wherever the full
     * mesh is missing or empty; a present full mesh always
     * wins, so there is no seam z-fighting.
     */
    inline fun farDrawn(fullPresent: Boolean, fullEmpty: Boolean): Boolean =
        !fullPresent || fullEmpty

    /**
     * Live far arbitration (v1.72.0 emergency fix): the
     * v1.71.0 draw loop trusted a cached coveredByFull flag
     * written at upload/unload time. Once that flag and the
     * full mesh's actual drawable state disagreed (counts
     * present but band VAOs dead, upload failure, table
     * cleared under a stale flag), the far fallback was
     * skipped while the full mesh drew nothing — a whole
     * invisible world with no self-heal, because the
     * missing scan also skipped any mesh with counts > 0.
     * Arbitration is now judged live at draw time: the far
     * mesh draws unless a full mesh is present AND actually
     * drawable right now.
     */
    inline fun farDrawnLive(
        fullPresent: Boolean, fullDrawable: Boolean
    ): Boolean = !(fullPresent && fullDrawable)

    /**
     * A far mesh only counts as landed when it can draw
     * (v1.72.0): an entry left by a failed upload
     * (count 0 or VAO 0) must neither release the unload
     * guard nor satisfy the far scan, or the surrendered
     * ring stays void forever.
     */
    inline fun farUsable(count: Int, vao: Int): Boolean =
        count > 0 && vao != 0

    /**
     * Far submit/upload budget per frame (v1.74.0): the
     * cliff-face void ring reported since v1.69.0 is the
     * detail radius shrinking in one step (altitude/fps
     * simplification, v1.26.0) while the far ring that
     * replaces the surrendered chunks built at 2 per frame
     * behind every generation/mesh task (priority
     * 500+dist). The draw arbitration stays the v1.70.0
     * distance rule restored in v1.73.0; only the far
     * build pace rises, still inside the frame time slice.
     */
    const val FAR_PER_FRAME = 4

    /** Far task priority: behind near gen/mesh, not last. */
    inline fun farPriority(distance: Int): Int = 160 + distance

    /**
     * Far priority with placeholder urgency (v1.80.0):
     * placeholders inside the render radius must land
     * before the full chunk does or they are useless,
     * yet the old 160+dist queued them behind every
     * generation/mesh task (100+dist) during heavy
     * loading. Inside-radius placeholders now queue
     * at 140+dist/4 — still behind near full-detail
     * work, ahead of the horizon ring.
     */
    inline fun farPriority(distance: Int, detail: Int): Int =
        if (distance <= detail) {
            118 + distance / 4
        } else {
            farPriority(distance)
        }

    /**
     * Far submits/uploads per frame by target radius
     * (v1.80.0): at radius 32 the placeholder+horizon
     * set is ~3.4k chunks; 4/frame needed ~840 frames
     * to cover it, so the smooth placeholder arrived
     * after the concrete chunk it was covering for.
     * The frame time slice still bounds GL work.
     */
    /**
     * Floating render origin (v1.80.0): vertices and
     * the MVP used absolute world coordinates, so at
     * ~1.9M blocks Float spacing (0.125) already made
     * the world jitter/twist on camera turns, and at
     * ~10M (spacing 1.0) movement itself stepped.
     * Rendering now subtracts a 512-block-aligned
     * origin near the camera in the vertex shader and
     * builds the view around eye-minus-origin, so
     * every rendered coordinate stays within a few
     * hundred blocks of zero at any world position.
     * Block-face vertices are integers, exact in
     * Float to 16.7M, so faces stay put; sub-block
     * shape offsets past ~8M still quantise in the
     * VBO (chunk-local vertices are the next step).
     */
    const val ORIGIN_STEP = 512.0

    inline fun renderOrigin(coord: Double): Double =
        kotlin.math.floor(coord / ORIGIN_STEP) * ORIGIN_STEP

    /** Eye position relative to its render origin. */
    inline fun relativeCoord(coord: Double): Float =
        (coord - renderOrigin(coord)).toFloat()

    inline fun farPerFrame(detail: Int): Int = when {
        detail >= 24 -> 12
        detail >= 12 -> 8
        else -> FAR_PER_FRAME
    }

    /**
     * Far pace with the view/detail gap (v1.88.0):
     * the pace above only looked at the detail
     * radius, so view 32 / render 9 paved its
     * 3365-chunk horizon ring at 4/frame (842
     * frames) while detail work was light. The gap
     * is the far workload: gap >= 16 paces at
     * 12/frame (842 -> 281 frames), gap >= 8 at
     * 8/frame, otherwise the detail-based pace.
     * The frame time slice, FAR_MIN quota and task
     * priorities are unchanged, so detail loading
     * is never starved by the faster horizon.
     */
    inline fun farPerFrame(detail: Int, view: Int): Int {
        val gap = view - detail
        val byGap = when {
            gap >= 16 -> 12
            gap >= 8 -> 8
            else -> FAR_PER_FRAME
        }
        return maxOf(farPerFrame(detail), byGap)
    }

    /**
     * Detail-shrink unload guard (v1.71.0): a full chunk
     * inside the view area is kept (mesh and voxel data)
     * until its far replacement exists; the far upload
     * then unloads it. Chunks left far behind the view
     * unload as before, far mesh or not. Since v1.72.0
     * [farPresent] means a usable far mesh ([farUsable]),
     * not merely a table entry.
     */
    inline fun keepFullUntilFar(
        distance: Int, viewRadius: Int, farPresent: Boolean
    ): Boolean = distance <= viewRadius + 1 && !farPresent
}

/**
 * Render distance (v1.27.0): the full-detail chunk radius is now
 * its own setting (1..32) instead of the old fixed 8-chunk cap,
 * but it can never exceed the view distance — chunks beyond the
 * visible range would be generated for nothing. The slider shows
 * the whole 1..32 range; the part beyond the view distance is
 * greyed out and dragging into it clamps with a hint. Raising
 * the view distance unlocks more of the slider. Pure logic.
 */
object RenderDistance {
    const val MIN_RENDER_CHUNKS = 1
    const val MAX_RENDER_CHUNKS = 32

    /** Default for players who never touched the setting: the
     *  exact pre-v1.27 behaviour, so nothing regresses. */
    inline fun defaultFor(viewRadius: Int): Int =
        ChunkPipeline.fullDetailRadius(viewRadius)

    /** Clamp a requested render distance to the view distance. */
    inline fun clampRender(requested: Int, viewRadius: Int): Int =
        requested.coerceIn(
            MIN_RENDER_CHUNKS,
            viewRadius.coerceIn(
                ChunkPipeline.MIN_VIEW_CHUNKS,
                ChunkPipeline.MAX_VIEW_CHUNKS
            )
        )

    /** True when the player tried to go past the view distance
     *  (the grey zone) and the hint should show. */
    inline fun isBlocked(requested: Int, viewRadius: Int): Boolean =
        requested > viewRadius.coerceIn(
            ChunkPipeline.MIN_VIEW_CHUNKS,
            ChunkPipeline.MAX_VIEW_CHUNKS
        )

    /** Grey zone start as a slider fraction 0..1 (1 = no grey). */
    inline fun capFraction(viewRadius: Int): Float {
        val view = viewRadius.coerceIn(
            ChunkPipeline.MIN_VIEW_CHUNKS,
            ChunkPipeline.MAX_VIEW_CHUNKS
        )
        return (view - MIN_RENDER_CHUNKS).toFloat() /
            (MAX_RENDER_CHUNKS - MIN_RENDER_CHUNKS)
    }

    /** Full-detail base radius before altitude/fps protection. */
    inline fun effectiveBase(viewRadius: Int, renderRadius: Int): Int =
        clampRender(renderRadius, viewRadius)
}

/**
 * De-duplication gate for background chunk tasks: the same chunk can
 * never be generated or meshed twice at the same time, failures release
 * the slot and arm a retry delay instead of leaving a permanent hole.
 */
class ChunkTaskGate(
    private val maxInFlight: Int,
    private val hotReserve: Int = 0
) {
    /**
     * Dynamic in-flight limit (v3.4.0 heap tiers):
     * Renderer lowers it under heap pressure; work
     * already in flight finishes, new non-urgent
     * submissions queue. Never above the hard max.
     */
    @Volatile var limit: Int = maxInFlight
        set(value) {
            field = value.coerceIn(1, maxInFlight)
        }
    private val inFlight = HashSet<Long>()
    private val retryAtMs = HashMap<Long, Long>()

    @Synchronized
    fun tryAcquire(
        key: Long, nowMs: Long, hotSlot: Boolean = false
    ): Boolean {
        if (key in inFlight) return false
        // Reserved slots (v5.6.0): normal work stops
        // [hotReserve] short of the limit on the
        // gen/mesh gates, so a saturated far queue
        // can never lock a hot/urgent chunk out of
        // submitting. Normal depth stays far above
        // the worker count, so throughput is kept.
        val cap = if (hotSlot) {
            limit
        } else {
            maxOf(1, limit - hotReserve)
        }
        if (inFlight.size >= cap) return false
        val retry = retryAtMs[key]
        if (retry != null && nowMs < retry) return false
        retryAtMs.remove(key)
        pruneRetries(nowMs)
        inFlight.add(key)
        return true
    }

    /**
     * The retry table must not grow forever (v1.14.0 audit: every
     * failed chunk left a permanent entry). Expired entries are
     * dropped opportunistically and the table is hard-capped.
     */
    @Synchronized
    fun pruneRetries(nowMs: Long) {
        if (retryAtMs.size <= MAX_RETRY_ENTRIES) {
            // Cheap path: only sweep when the table is getting big.
            if (retryAtMs.size <= 64) return
        }
        val it = retryAtMs.entries.iterator()
        while (it.hasNext()) {
            if (it.next().value <= nowMs) it.remove()
        }
        // Still over the cap (all entries fresh): drop arbitrary
        // oldest-inserted entries; a lost retry delay only means
        // one earlier retry, never a lost chunk.
        while (retryAtMs.size > MAX_RETRY_ENTRIES) {
            val first = retryAtMs.keys.firstOrNull() ?: break
            retryAtMs.remove(first)
        }
    }

    @Synchronized
    fun retryCount(): Int = retryAtMs.size

    @Synchronized
    fun isInFlight(key: Long): Boolean = key in inFlight

    @Synchronized
    fun inFlightCount(): Int = inFlight.size

    /** No slot free: scans can stop instead of
     *  walking candidates that cannot submit
     *  (v1.81.0: up to 640 wasted hash lookups a
     *  frame while both gates were saturated). */
    @Synchronized
    fun isFull(): Boolean = inFlight.size >= limit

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
        pruneRetries(nowMs)
    }

    companion object {
        /** Hard cap on remembered failed chunks. */
        const val MAX_RETRY_ENTRIES = 256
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
    inline fun jumpHeight(velocity: Float = JUMP_VELOCITY): Float =
        velocity * velocity / (2f * GRAVITY)

    /**
     * Ledge step-up assist may only lift the player onto a ledge about
     * one block above where the jump (or swim) started — never two.
     */
    inline fun canStepUp(targetTopY: Float, startY: Float): Boolean =
        targetTopY <= startY + 1.05f
}

/**
 * Render-distance semantics (v1.80.0): the setting
 * is a promise — render distance is the radius of
 * real full-detail blocks, clamped only by the view
 * distance. Altitude/fps protection used to shrink
 * it silently (v1.26.0 caps); that is removed.
 * Protection now lives in the frame time slice,
 * the loading budget and the far-horizon step, and
 * incomplete loading shows as progress, never as a
 * smaller target. Pure logic, unit tested.
 */
object DetailScale {
    /** Height above surface where far simplification starts. */
    const val START_HEIGHT = 24f
    const val MID_HEIGHT = 48f
    const val HIGH_HEIGHT = 96f
    /** Kept for source compatibility; radius no longer waits. */
    const val GROW_DELAY_MS = 3000L
    const val SHRINK_STEP_MS = 200L

    /**
     * Target full-detail radius (v1.80.0 semantics):
     * the player's render distance, clamped to the
     * view distance, is authoritative. Altitude, fps
     * and the legacy auto-simplify setting NEVER
     * shrink it — the old caps (3/2/1 by height,
     * 14/12/10/8/6 by fps) left only a five-to-seven
     * chunk diameter of real blocks when the player
     * set render distance to max and flew high, which
     * contradicts what the setting promises. Loading
     * may take time at radius 16/32; progress is
     * shown honestly instead of shrinking the target.
     */
    inline fun targetRadius(
        viewRadius: Int,
        heightAbove: Float,
        fps: Float,
        autoSimplify: Boolean
    ): Int = targetRadius(
        viewRadius, RenderDistance.defaultFor(viewRadius),
        heightAbove, fps, autoSimplify
    )

    inline fun targetRadius(
        viewRadius: Int,
        renderRadius: Int,
        heightAbove: Float,
        fps: Float,
        autoSimplify: Boolean
    ): Int = RenderDistance.effectiveBase(
        viewRadius, renderRadius
    )

    /**
     * What auto-simplify means now (v1.80.0): only
     * the smooth far horizon (beyond the render
     * radius, plus not-yet-loaded placeholders) gets
     * coarser when flying high or fps is low. It
     * never touches the full-detail radius, so a
     * legacy saved `true` cannot override the
     * player's render distance.
     */
    inline fun farSimplified(
        autoSimplify: Boolean,
        heightAbove: Float,
        fps: Float
    ): Boolean = autoSimplify &&
        (heightAbove > MID_HEIGHT || fps >= 1f && fps < 45f)

    /** Far heightfield quad edge for a detail mode. */
    inline fun farStep(simplified: Boolean): Int = if (simplified) 4 else 2
}

/** Radius state: applies the setting immediately (v1.80.0). */
class DetailRadiusController {
    var radius: Int = ChunkPipeline.DEFAULT_VIEW_CHUNKS
        private set

    /**
     * Feed the current conditions; returns the radius
     * to stream and draw full detail at. Since
     * v1.80.0 the target applies immediately: no
     * shrink stepping, no grow hysteresis — those
     * existed to soften the old altitude caps, and
     * the setting is authoritative now. Streaming
     * fills the radius near-to-far inside the frame
     * budget; the far placeholder covers the rest
     * until each chunk lands.
     */
    fun update(
        viewRadius: Int,
        heightAbove: Float,
        fps: Float,
        autoSimplify: Boolean,
        nowMs: Long
    ): Int = update(
        viewRadius, RenderDistance.defaultFor(viewRadius),
        heightAbove, fps, autoSimplify, nowMs
    )

    fun update(
        viewRadius: Int,
        renderRadius: Int,
        heightAbove: Float,
        fps: Float,
        autoSimplify: Boolean,
        nowMs: Long
    ): Int {
        radius = DetailScale.targetRadius(
            viewRadius, renderRadius, heightAbove, fps,
            autoSimplify
        )
        return radius
    }
}

/**
 * World-draw GL state contract (v1.74.0). Device log
 * evidence: chunks resident, draws issued, faces counted,
 * yet the world was partly/wholly invisible in game while
 * the menu preview (orbit camera) showed it. The renderer
 * now re-asserts this state before every world draw, so
 * whatever the preview, HUD, panels or a surface recreate
 * left behind cannot leak into the world pass. Pure
 * values, unit tested; Renderer applies them verbatim.
 */
object GlWorldState {
    const val DEPTH_TEST = true
    const val DEPTH_WRITE = true
    const val BLEND = false
    const val SCISSOR = false
    const val CULL_FACE = false
    const val COLOR_WRITE = true
    const val FRAMEBUFFER = 0
    const val TEXTURE_UNIT = 0

    // v3.0.0: yaw wrap constants precomputed once;
    // bit-identical to (Math.PI * 2).toFloat() and
    // Math.PI.toFloat() evaluated per call.
    @PublishedApi
    internal val TWO_PI_F: Float = (Math.PI * 2).toFloat()

    @PublishedApi
    internal val PI_F: Float = Math.PI.toFloat()

    /** Finite yaw wrapped to [-pi, pi]; bad input -> 0.6. */
    inline fun sanitizeYaw(yaw: Float): Float {
        if (!yaw.isFinite()) return 0.6f
        var y = yaw % TWO_PI_F
        if (y > PI_F) y -= TWO_PI_F
        if (y < -PI_F) y += TWO_PI_F
        return y
    }

    /** Finite pitch clamped like touch look; bad -> -0.08. */
    inline fun sanitizePitch(pitch: Float): Float =
        if (pitch.isFinite()) {
            World.clampPitch(pitch)
        } else {
            -0.08f
        }

    /** Aspect from surface size; degenerate -> 16:9-ish. */
    inline fun sanitizeAspect(width: Int, height: Int): Float =
        if (width > 0 && height > 0) {
            (width.toFloat() / height.toFloat())
                .coerceIn(0.25f, 4f)
        } else {
            1.78f
        }

    /**
     * Finite camera coordinate (v1.79.0): yaw/pitch were
     * sanitized in v1.74.0 but the player position never
     * was. A NaN/Infinity position makes the whole MVP
     * non-finite, so draws are issued and counted yet no
     * fragment is ever produced and the opaque grey
     * fallback cannot fire, while the menu preview
     * (spawn-orbit camera) stays visible.
     */
    inline fun sanitizeCoord(v: Float, fallback: Float): Float =
        if (v.isFinite()) v else fallback

    /** True when every matrix element is finite. */
    inline fun matrixFinite(m: FloatArray): Boolean {
        for (v in m) if (!v.isFinite()) return false
        return true
    }

    /** FOV: cart speed widening, always finite and sane. */
    inline fun sanitizeFov(riding: Boolean, cartSpeed: Float): Float {
        val fov = if (riding && cartSpeed.isFinite()) {
            72f + minOf(12f, cartSpeed * 0.9f)
        } else {
            72f
        }
        return fov.coerceIn(50f, 95f)
    }
}

/**
 * Atlas texture lifecycle (v1.75.0): blocks rendered fully
 * transparent while collision/drops/water stayed normal and
 * draw calls were issued, i.e. chunk fragments sampled a
 * transparent atlas and were discarded. The atlas image,
 * its parameters and every handle derived from the GL
 * context must therefore be re-established on each surface
 * generation, world entry and art-style switch instead of
 * trusting a cached texture id across those transitions.
 * Pure decisions, unit tested; Renderer/NativeUi apply them.
 */
object AtlasTextureState {
    /** Re-upload when the surface, style or handle changed,
     *  or when a world entry explicitly requests it. */
    inline fun needsUpload(
        surfaceGen: Int, uploadedGen: Int,
        styleVersion: Int, uploadedStyleVersion: Int,
        textureId: Int, worldEntryPending: Boolean
    ): Boolean =
        textureId == 0 || worldEntryPending ||
            surfaceGen != uploadedGen ||
            styleVersion != uploadedStyleVersion

    /** Handles minted in an older surface generation (dynamic
     *  label atlas, name plates) must be dropped, never
     *  reused: in a fresh context the same id can name the
     *  world atlas, and uploading labels into it turns every
     *  block transparent. */
    inline fun dropStaleHandles(
        handleGen: Int, surfaceGen: Int
    ): Boolean = handleGen != surfaceGen

    /** Fog window always ordered, so smoothstep can never
     *  wash the whole world to fog colour. */
    inline fun fogEnd(start: Float, end: Float): Float =
        if (end.isFinite() && start.isFinite()) {
            maxOf(end, start + 1f)
        } else {
            96f
        }

    inline fun fogStart(start: Float): Float =
        if (start.isFinite()) start.coerceAtLeast(1f) else 48f

    /**
     * Highest complete mip level for a [w]x[h] image
     * (v1.79.0): floor(log2(max(w, h))). The atlas
     * MAX_LEVEL used to be a hardcoded 11 that happened
     * to match 1024x2304; deriving it from the image
     * size keeps the texture complete if the atlas
     * ever changes height again.
     */
    inline fun maxMipLevel(w: Int, h: Int): Int {
        var m = maxOf(w, h)
        var level = 0
        while (m > 1) {
            m = m shr 1
            level++
        }
        return level
    }
}
