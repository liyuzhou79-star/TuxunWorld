package com.tuxunworld.android

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** Mutable game state shared between the UI thread (input) and GL thread. */
class GameState(var world: World) {
    @Volatile var playing = false
    /** Frozen = paused / inventory open: world stops, camera stays in first person. */
    @Volatile var frozen = false
    val inventory = Inventory().apply { resetStarter() }
    /** Hotbar item ids (block ids for now); the player can swap entries from the bag. */
    @Volatile var hotbar: List<Int> = Blocks.HOTBAR.map { it.toInt() }
    /**
     * Custom storage layout (v6.137.0): 27 cells,
     * cell -> item id. Where the player puts an
     * item is where it stays, across saves.
     */
    @Volatile var bagLayout: List<Int> =
        List(BagSlots.STORAGE_SLOTS) { 0 }
    /**
     * Player position, Double-authoritative (v1.80.0):
     * Float px/pz quantised movement to 0.125 blocks
     * at 1.9M and whole blocks at 10M. px/pz stay as
     * Float views for the many legacy readers; every
     * assignment syncs the Double, and movement
     * integrates the Double directly. Saves keep the
     * old Float fields (exact to 16.7M for the block
     * part; sub-block drift on reload at extreme
     * range is bounded by the Float spacing).
     */
    @Volatile var pxD = world.spawnX().toDouble()
    @Volatile var pzD = world.spawnZ().toDouble()
    var px: Float
        get() = pxD.toFloat()
        set(v) { pxD = v.toDouble() }
    @Volatile var py = world.spawnY()
    var pz: Float
        get() = pzD.toFloat()
        set(v) { pzD = v.toDouble() }
    var vx = 0f
    var vy = 0f
    var vz = 0f
    @Volatile var yaw = 0.6f
    @Volatile var pitch = -0.08f
    @Volatile var fly = false
    @Volatile var selected = 0
    @Volatile var timeOfDay = 0.08f // just after sunrise
    @Volatile var joyX = 0f
    @Volatile var joyForward = 0f
    @Volatile var jumpHeld = false
    @Volatile var downHeld = false
    @Volatile var sprintHeld = false
    @Volatile var digHeld = false
    @Volatile var placeHeld = false
    @Volatile var hit: Hit? = null
    @Volatile var digProgress = 0f
    @Volatile var fps = 0f
    @Volatile var onGround = false
    /** Settings (persisted by the activity). */
    @Volatile var viewChunks = 4
    /** Full-detail render radius (v1.27.0), never above view. */
    @Volatile var renderChunks = 4
    @Volatile var sensitivity = 1f
    @Volatile var showFps = true
    @Volatile var joyScale = 1f
    @Volatile var joyAlpha = 0.85f
    /** Menu continue-button enabled state, read by the native menu. */
    @Volatile var hasSaveUi = false
    @Volatile var uiDensity = 2f
    /** Native panel currently open (0 = none, else NativeUi.PANEL_*). */
    @Volatile var panelKind = 0
    /** Frame-rate cap: 60/90/120/144, 0 = unlimited. Default 144. */
    @Volatile var fpsCap = 144
    /** Render-resolution scale index into Perf.RENDER_SCALES. */
    @Volatile var renderScaleIndex = 1
    /** Native C++ chunk meshing on/off (v1.16.0, default on). */
    @Volatile var nativeMeshing = true
    /** Altitude auto-simplify (v1.26.0, default on): full-detail
     *  radius shrinks with height above the surface. */
    @Volatile var autoSimplify = true
    /** Font size index into Perf.FONT_SCALES (v1.17.0). */
    @Volatile var fontScaleIndex = Perf.DEFAULT_FONT_SCALE_INDEX
    /** Lighting quality index into Perf.LIGHTING_LABELS (v1.24.0). */
    @Volatile var lightingIndex = Perf.DEFAULT_LIGHTING_INDEX
    /** Brightness/exposure index into Perf.BRIGHTNESS_LABELS. */
    @Volatile var brightnessIndex = Perf.DEFAULT_BRIGHTNESS_INDEX
    @Volatile var digSpeedIndex = Perf.DEFAULT_DIG_SPEED_INDEX
    /** Current display refresh rate (Hz), for the FPS readout. */
    @Volatile var refreshRate = 60f
    /** Survival state (v0.8.0): health 0..20, air 0..1, hurt flash 0..1. */
    @Volatile var health = 20
    @Volatile var air = 1f
    @Volatile var hurtFlash = 0f
    /** Tool durability of the current tool of each kind (v0.9.0). */
    val durability = ToolDurability()
    /** Bed respawn point; hasRespawn=false = world spawn. */
    @Volatile var hasRespawn = false
    /** Persistent map marker pin (v1.25.0), saved per world. */
    @Volatile var hasMapMarker = false
    // Double truth for respawn/marker (v6.97.0): Float
    // spacing is 1 block near 10M, so the bed +0.5 was
    // swallowed and the bed check missed by a block.
    @Volatile var mapMarkerXD = 0.0
    @Volatile var mapMarkerZD = 0.0
    var mapMarkerX: Float
        get() = mapMarkerXD.toFloat()
        set(v) { mapMarkerXD = v.toDouble() }
    var mapMarkerZ: Float
        get() = mapMarkerZD.toFloat()
        set(v) { mapMarkerZD = v.toDouble() }
    @Volatile var respawnXD = 0.0
    @Volatile var respawnZD = 0.0
    var respawnX: Float
        get() = respawnXD.toFloat()
        set(v) { respawnXD = v.toDouble() }
    @Volatile var respawnY = 0f
    var respawnZ: Float
        get() = respawnZD.toFloat()
        set(v) { respawnZD = v.toDouble() }
    /** Minimap: setting on/off + size mode (1 small, 2 large). */
    @Volatile var showMinimap = true
    /** Region name HUD top-left (v1.27.0). */
    @Volatile var showRegionLabel = true
    @Volatile var minimapMode = 1
    /** Explored chunk keys for the fullscreen map (v1.24.0). */
    val exploredChunks: MutableSet<Long> =
        java.util.Collections.synchronizedSet(
            java.util.LinkedHashSet()
        )
    /**
     * Mansion visited/killed-guard state (v1.86.0):
     * centre key -> killed guard mask. Guarded by its own
     * lock; encoded into the save meta.
     */
    val mansionEntries: LinkedHashMap<Long, Int> =
        LinkedHashMap()
    val mansionLock = Any()
    /** Chest contents by position (v1.87.0). Guarded by
     *  [chestLock]; encoded into the save meta. */
    val chestStore = ChestStore()
    val chestLock = Any()
    /** Sleep black-fade 0..1, decays after waking. */
    @Volatile var sleepFade = 0f
    /** Hunger 0..20 (v1.0.0); old saves load full. */
    @Volatile var hunger = 20f
    /** Villager affection/stock book (v1.18.0), saved per world. */
    val villagerBook = VillagerBook()
    /** Experience level/progress (v1.19.0), saved per world. */
    val experience = Experience()
    /** Deterministic 坚韧/聚宝 use counters (v1.19.0). */
    val wearCounter = UseCounter()
    val fortuneCounter = UseCounter()
    val smeltCounter = UseCounter()
    /** HUD button size scale 0.7..1.3 (v1.1.0, default = new smaller base). */
    @Volatile var buttonScale = 1f
    /** Last HUD touch time (ms), for hotbar idle fade. */
    @Volatile var lastTouchMs = System.currentTimeMillis()
    /** Custom HUD layout offsets in dp (HudLayout indices). */
    @Volatile var hudLayout: FloatArray = HudLayout.defaultLayout()
    /** UI coordinate space (view pixels), independent of render scale. */
    /** Weather setting + current kind ordinal (0 clear 1 rain 2 snow). */
    @Volatile var weatherEnabled = true
    @Volatile var weatherKind = 0
    @Volatile var uiWidth = 0
    @Volatile var uiHeight = 0
    /** LAN remote players (v1.21.0), replaced on join/leave. */
    @Volatile var remotePlayers: List<RemotePlayer> = emptyList()
    /** Riding a minecart (v1.27.0): HUD/FOV speed feel reads this. */
    @Volatile var ridingCart = false
    @Volatile var cartSpeed = 0f

    fun resetPlayerToSpawn() {
        px = world.spawnX(); py = world.spawnY(); pz = world.spawnZ()
        vx = 0f; vy = 0f; vz = 0f
        yaw = 0.6f; pitch = -0.08f
    }

    inline fun eyeY(): Float = py + 1.62f

    fun lookDir(): FloatArray {
        val cp = cos(pitch)
        return floatArrayOf(sin(yaw) * cp, sin(pitch), -cos(yaw) * cp)
    }

    /** Allocation-free look direction into [out] (v1.22.0). */
    fun lookDirInto(out: FloatArray) {
        val cp = cos(pitch)
        out[0] = sin(yaw) * cp
        out[1] = sin(pitch)
        out[2] = -cos(yaw) * cp
    }
}

private class FloatList(capacity: Int = 8192) {
    var arr = FloatArray(capacity)
    var size = 0
    fun add(v: Float) {
        if (size == arr.size) arr = arr.copyOf(arr.size * 2)
        arr[size++] = v
    }

    /** Grow once for a whole box/face (v1.31.0 bulk emit). */
    fun ensure(extra: Int) {
        if (size + extra > arr.size) {
            var cap = maxOf(1, arr.size * 2)
            while (cap < size + extra) cap *= 2
            arr = arr.copyOf(cap)
        }
    }

    fun clear() { size = 0 }
}

private class ChunkMesh {
    /** One uploaded vertical band (v1.26.0 section culling). */
    class Band {
        var minY = 0f
        var maxY = 0f
        var opaqueVbo = 0
        /** Index count to draw (faces * 6, v1.28.0 indexed). */
        var opaqueCount = 0
        var opaqueCap = 0
        var opaqueVao = 0
        /** Shared index buffer the VAO captured (v1.31.0 reuse). */
        var opaqueVaoIbo = 0
        var transVbo = 0
        var transCount = 0
        var transCap = 0
        var transVao = 0
        var transVaoIbo = 0
        /** Wholly below chunk surface (v1.82.0). */
        var deep = false
        /** Packed group + index byte offsets (v1.85.0);
         *  counts above stay index counts on both paths. */
        var group = 0
        var opaqueIndexOffset = 0
        var transIndexOffset = 0
    }

    /** One packed buffer group (v1.85.0): single VBO +
     *  u16 EBO + VAO for the whole chunk normally. */
    class Group {
        var vbo = 0
        var ebo = 0
        var vao = 0
    }

    val groups = ArrayList<Group>()
    /** True when bands draw from [groups] (v1.85.0). */
    var packed = false
    /** Resident GPU bytes accounted (v1.85.0). */
    var gpuAccountedBytes = 0L

    val bands = ArrayList<Band>()
    var opaqueCount = 0
    var transCount = 0
    /** Edited while far/unloaded: remesh when back in range (v1.14.0). */
    var needsRemesh = false
    /**
     * At least one band can actually draw right now
     * (v1.72.0): maintained on upload success/failure and
     * buffer deletion. The far fallback arbitration and
     * the missing scan judge this live flag instead of
     * trusting counts or a cached covered flag, so a mesh
     * whose VAOs died can never hide the world forever.
     */
    var drawable = false
    /** Mesh built and legitimately empty: never rebuild until edited. */
    var meshedEmpty = false
    /** First-upload time for the fade-in transition. Only the first
     *  mesh of a chunk fades in; edit remeshes must never reset it
     *  or the whole chunk flashes to fog colour (v1.16.0 fix). */
    var uploadedAtMs = 0L
    /** Highest meshed y, for frustum culling bounds. */
    var topY = 0
    /** Chunk coordinates (v1.35.0 snapshot draw, no key decode). */
    var cx = 0
    var cz = 0
    /** When the voxel snapshot behind this mesh was
     *  captured (v1.86.0): a neighbour installing
     *  after this time invalidates border faces;
     *  installing before it does not, so the
     *  neighbour remesh can be skipped entirely. */
    var snapshotAtMs = 0L
    /** Border-plane hashes of the snapshot behind
     *  this mesh (v3.9.0, W/E/N/S): a neighbour
     *  installing later with an identical touching
     *  plane needs no remesh of this chunk. Null
     *  until the first upload lands. */
    var borderHashes: LongArray? = null
    /** Snapshot topY the border hashes cover. */
    var snapshotTopY = 0
    /** Deep faces stripped for delayed upload
     *  (v1.88.0); 0 = full mesh resident. The
     *  missing scan restores them near/underground. */
    var deepDeferredFaces = 0
}

/** Simplified far-terrain mesh for one chunk (v1.16.0). */
private class FarMesh {
    var vbo = 0
    var vao = 0
    var vaoIbo = 0
    /** Index count to draw (quads * 6, v1.28.0 indexed). */
    var count = 0
    var cap = 0
    var minY = 0f
    var maxY = 0f
    /** Quad edge this mesh was built with (LOD step, v1.26.0). */
    var step = FarTerrain.STEP
    /** Chunk coordinates (v1.35.0 snapshot draw). */
    var cx = 0
    var cz = 0
}

private class DropItem(
    x0: Double, var y: Float, z0: Double,
    var vx: Float, var vy: Float, var vz: Float,
    var item: Int, var age: Float = 0f,
    /** Stack size carried by this drop (v1.17.0, up to 64). */
    var count: Int = 1
) {
    // Double-authoritative position (v1.81.0 far
    // coordinates): Float x/z stepped in whole
    // blocks at 10M. x/z stay Float views for the
    // many legacy readers; integration uses xD/zD.
    var xD: Double = x0
    var zD: Double = z0
    var x: Float
        get() = xD.toFloat()
        set(v) { xD = v.toDouble() }
    var z: Float
        get() = zD.toFloat()
        set(v) { zD = v.toDouble() }
    // Shadow ground cache (v6.127.0): cell + start
    // height the cached ground was scanned for, the
    // ground itself (-1 = none in range) and the
    // drop age at scan time. Never persisted.
    // Resting sleep (v6.130.0): drop age at the last
    // ground check that found solid footing; -1 = awake.
    var restCheckedAge: Float = -1f
    var shadowCellX: Int = Int.MIN_VALUE
    var shadowCellZ: Int = Int.MIN_VALUE
    var shadowStartY: Int = Int.MIN_VALUE
    var shadowGroundY: Float = -1f
    var shadowAtAge: Float = -1f
}

private class Particle(
    x0: Double, var y: Float, z0: Double,
    var vx: Float, var vy: Float, var vz: Float,
    var life: Float, var r: Float, var g: Float, var b: Float,
    var grav: Float = 13f, var sway: Float = 0f
) {
    // Double position (v1.81.0), see DropItem.
    var xD: Double = x0
    var zD: Double = z0
    var x: Float
        get() = xD.toFloat()
        set(v) { xD = v.toDouble() }
    var z: Float
        get() = zD.toFloat()
        set(v) { zD = v.toDouble() }
}

class Renderer(val state: GameState) : GLSurfaceView.Renderer {
    var onEdit: (() -> Unit)? = null
    var onBreak: ((Int) -> Unit)? = null
    var onPlace: ((Int) -> Unit)? = null
    var onDigTick: ((Int) -> Unit)? = null
    var onPickup: ((Int) -> Unit)? = null
    var onPlaceDenied: ((Int) -> Unit)? = null
    var onStep: ((Int) -> Unit)? = null
    var onJump: (() -> Unit)? = null
    var onSplash: (() -> Unit)? = null
    var onHurt: (() -> Unit)? = null
    var onDeath: (() -> Unit)? = null
    var onMonsterHit: (() -> Unit)? = null
    var onMonsterWarn: (() -> Unit)? = null
    var onMonsterDie: (() -> Unit)? = null
    var onToast: ((String) -> Unit)? = null
    var onToolBroken: ((Int) -> Unit)? = null
    var onSleep: (() -> Unit)? = null
    var onEat: ((Int) -> Unit)? = null
    var onRainLevel: ((Float) -> Unit)? = null
    /** Ambience/music context (v4.1.0), ~1.4x per second:
     * biome, night, underground, inWater, dimension,
     * weatherKind, playing. */
    var onAmbience: ((
        Survival.Biome, Boolean, Boolean, Boolean,
        Boolean, Int, Boolean
    ) -> Unit)? = null
    var onThunder: (() -> Unit)? = null
    var onWaterfallLevel: ((Float) -> Unit)? = null
    var onOpenEnchant: (() -> Unit)? = null
    /** Open the chest screen at (x, y, z); loot=true for an
     *  unopened loot chest (v1.87.0). */
    var onOpenChest: ((Int, Int, Int, Boolean) -> Unit)? = null
    var onLevelUp: ((Int) -> Unit)? = null
    /** Player walked into a star gate (v1.20.0); activity swaps worlds. */
    var onPortal: (() -> Unit)? = null
    /** Local player block edit for LAN sync (v1.21.0). */
    var onBlockEdit: ((LanProtocol.Msg.Edit) -> Unit)? = null

    /** Player edit: applies locally and reports for LAN sync. */
    private fun editBlock(x: Int, y: Int, z: Int, b: Int) {
        state.world.set(x, y, z, b)
        onBlockEdit?.invoke(
            LanProtocol.Msg.Edit(
                state.world.dimension, x, y, z,
                LanProtocol.wireBlock(b)
            )
        )
    }

    private val remoteEditQueue =
        java.util.concurrent.ConcurrentLinkedQueue<LanProtocol.Msg.Edit>()
    // ConcurrentLinkedQueue.size() walks the queue; count instead.
    private val remoteEditCount =
        java.util.concurrent.atomic.AtomicInteger(0)

    /** Queue a remote LAN edit; applied on the GL thread in tick. */
    fun applyRemoteEdit(edit: LanProtocol.Msg.Edit) {
        if (remoteEditCount.get() < 4096) {
            remoteEditQueue.add(edit)
            remoteEditCount.incrementAndGet()
        }
    }

    private fun drainRemoteEdits() {
        var budget = 256
        while (budget-- > 0) {
            val edit = remoteEditQueue.poll() ?: break
            remoteEditCount.decrementAndGet()
            // A guest digging a shore wakes the water here too;
            // queueWaterAround is defined below but same class.
            pendingFlowWake.add(flowKey(edit.x, edit.y, edit.z))
            // Edits for the other dimension are dropped (documented):
            // both players should travel together.
            if (edit.dimension != state.world.dimension) continue
            if (edit.y < 0 || edit.y >= World.HEIGHT) continue
            // Wire face back to a plain id (v1.47.0): negative
            // values are the signed-byte face of 128..255, wide
            // ids arrive as themselves.
            val remoteBlock = LanProtocol.normalizedBlock(edit.block)
            state.world.set(edit.x, edit.y, edit.z, remoteBlock)
            markDirtyForLight(edit.x, edit.z, remoteBlock)
            // A remote lever/plate/wire change re-evaluates the
            // local circuit too (idempotent, v1.23.0).
            if (Signal.isSignalBlock(remoteBlock)) {
                recomputeSignal(edit.x, edit.y, edit.z)
            }
            // Rails (v1.27.0): shape/power arrive in the EDIT id;
            // neighbours re-orient locally (deterministic, the
            // peer broadcasts its own neighbour edits too), and a
            // rail whose support was dug away pops off silently
            // (the digging side drops the item, no duplication).
            if (Rail.isRail(remoteBlock) ||
                remoteBlock == Blocks.AIR
            ) {
                reorientRailNeighbours(edit.x, edit.y, edit.z, broadcast = false)
                val above = state.world.get(edit.x, edit.y + 1, edit.z)
                if (Rail.isRail(above) &&
                    !Rail.canSupport(
                        state.world.get(edit.x, edit.y, edit.z)
                    )
                ) {
                    state.world.set(
                        edit.x, edit.y + 1, edit.z, Blocks.AIR
                    )
                    markDirtyAt(edit.x, edit.z)
                    reorientRailNeighbours(
                        edit.x, edit.y + 1, edit.z, broadcast = false
                    )
                }
                // Carpet/gate support dug away remotely pops
                // silently too (the digging side drops the item).
                if (Building.needsSupport(above) &&
                    !Blocks.isSolid(
                        state.world.get(edit.x, edit.y, edit.z)
                    )
                ) {
                    state.world.set(
                        edit.x, edit.y + 1, edit.z, Blocks.AIR
                    )
                    markDirtyAt(edit.x, edit.z)
                }
            }
        }
    }
    // Star-glow signal state (v1.23.0): plates currently held down
    // by the player or a monster, rescanned at 10Hz.
    private data class CellPos(val x: Int, val y: Int, val z: Int)
    private val pressedPlates = HashSet<CellPos>()
    // Reused scan set (v1.60.0): the 10Hz plate scan used
    // to allocate a fresh HashSet plus one CellPos per
    // monster probe, plate or not.
    private val nowPressedPlates = HashSet<CellPos>()
    private var plateScanTimer = 0f

    /**
     * Re-evaluate the signal circuit touching a cell (v1.23.0).
     * Changes go through editBlock so they save and sync over LAN
     * like any other edit; lamps rebuild the 3x3 chunk ring for
     * their light. Failures are logged, never crash the frame.
     */
    /** Nested signal recomputes (piston chains), capped (v1.26.0). */
    private var signalDepth = 0

    private fun recomputeSignal(x: Int, y: Int, z: Int) {
        // A piston pushing a wire can re-trigger the circuit that
        // drives it; cap the chain so a self-exciting loop settles
        // instead of oscillating inside one frame.
        if (signalDepth >= 8) {
            Breadcrumbs.add("星辉机关链式重算超限")
            return
        }
        signalDepth++
        try {
            Breadcrumbs.add("星辉机关重算")
            Signal.recomputeAround(
                { cx, cy, cz -> state.world.get(cx, cy, cz) },
                x, y, z
            ) { cx, cy, cz, next ->
                val cur = state.world.get(cx, cy, cz)
                if (cur == next) return@recomputeAround
                if (Piston.isPiston(cur) && Piston.isPiston(next)) {
                    // Piston state changes are transactions, not
                    // single-cell edits (v1.26.0).
                    if (Piston.isExtended(next)) {
                        extendPiston(cx, cy, cz)
                    } else {
                        retractPiston(cx, cy, cz)
                    }
                } else {
                    editBlock(cx, cy, cz, next)
                    if (Signal.isLamp(next)) {
                        markDirtyAround(cx, cz)
                    } else {
                        markDirtyAt(cx, cz)
                    }
                }
            }
        } catch (e: Throwable) {
            onFrameError?.invoke(e)
        } finally {
            signalDepth--
        }
    }

    /**
     * Extend the piston at ([x], [y], [z]) if the chain can move
     * (v1.26.0). The full chain is planned before any cell changes,
     * so a blocked piston moves nothing. Edit order (chain far to
     * near, head, base last) keeps LAN peers from re-pushing when
     * they apply the same edits and recompute.
     */
    private fun extendPiston(x: Int, y: Int, z: Int) {
        val w = state.world
        val base = w.get(x, y, z)
        val plan = Piston.planPush({ gx, gy, gz -> w.get(gx, gy, gz) }, x, y, z)
        if (plan == null) {
            Breadcrumbs.add("活塞推不动")
            return
        }
        Breadcrumbs.add("活塞伸出")
        val d = Piston.dirOf(base)
        val headX = x + d[0]
        val headY = y + d[1]
        val headZ = z + d[2]
        // Swept cells for the simplified entity shove: head cell
        // plus every chain cell the blocks vacate into.
        val swept = HashSet<Long>()
        fun cellKey(cx: Int, cy: Int, cz: Int): Long =
            ChunkPipeline.cellKey(cx, cy, cz)
        swept.add(cellKey(headX, headY, headZ))
        for (m in plan) swept.add(cellKey(m.x, m.y, m.z))
        for (m in plan.asReversed()) {
            editBlock(m.x + d[0], m.y + d[1], m.z + d[2], m.block)
            markDirtyAt(m.x + d[0], m.z + d[2])
            queueWaterAround(m.x + d[0], m.y + d[1], m.z + d[2])
        }
        editBlock(
            headX, headY, headZ,
            Piston.id(Piston.isSticky(base), false, true, Piston.facingOf(base))
        )
        markDirtyAt(headX, headZ)
        queueWaterAround(headX, headY, headZ)
        editBlock(x, y, z, Piston.desiredId(base, true))
        markDirtyAt(x, z)
        shoveEntities(swept, d)
        spawnParticles(headX, headY, headZ, base, 10)
        onPlace?.invoke(base)
        onEdit?.invoke()
        // Moved signal blocks / pistons may have gained or lost
        // power; re-evaluate at their old and new cells.
        for (m in plan) {
            if (Signal.isSignalBlock(m.block)) {
                recomputeSignal(m.x, m.y, m.z)
                recomputeSignal(m.x + d[0], m.y + d[1], m.z + d[2])
            }
        }
    }

    /**
     * Retract the extended piston at ([x], [y], [z]) (v1.26.0).
     * Edit order (base first, then head cell, then the pulled
     * block's old cell) keeps LAN peers idempotent. A sticky
     * piston pulls the one pushable block beyond its head back
     * into the head cell; a plain piston just withdraws.
     */
    private fun retractPiston(x: Int, y: Int, z: Int) {
        val w = state.world
        val base = w.get(x, y, z)
        if (!Piston.isPiston(base) || !Piston.isExtended(base)) return
        Breadcrumbs.add("活塞缩回")
        val d = Piston.dirOf(base)
        val headX = x + d[0]
        val headY = y + d[1]
        val headZ = z + d[2]
        val head = w.get(headX, headY, headZ)
        val pull = Piston.planPull({ gx, gy, gz -> w.get(gx, gy, gz) }, x, y, z)
        editBlock(x, y, z, Piston.desiredId(base, false))
        markDirtyAt(x, z)
        // Only clear the head cell when it still holds our head
        // (or liquid/air); never overwrite a foreign block.
        if (Piston.isHead(head) || Piston.isReplaceable(head)) {
            editBlock(headX, headY, headZ, pull ?: Blocks.AIR)
            markDirtyAt(headX, headZ)
            queueWaterAround(headX, headY, headZ)
            if (pull != null) {
                editBlock(
                    headX + d[0], headY + d[1], headZ + d[2], Blocks.AIR
                )
                markDirtyAt(headX + d[0], headZ + d[2])
                queueWaterAround(headX + d[0], headY + d[1], headZ + d[2])
            }
        }
        spawnParticles(headX, headY, headZ, base, 6)
        onPlace?.invoke(base)
        onEdit?.invoke()
        if (pull != null && Signal.isSignalBlock(pull)) {
            recomputeSignal(headX, headY, headZ)
            recomputeSignal(headX + d[0], headY + d[1], headZ + d[2])
        }
    }

    /**
     * Simplified entity shove (v1.26.0): anything standing in a
     * swept cell moves one cell along [d]. No crush damage and no
     * per-frame physics; remote LAN players are not shoved (their
     * positions arrive from their own client).
     */
    private fun shoveEntities(swept: Set<Long>, d: IntArray) {
        fun inSwept(px: Float, py: Float, pz: Float): Boolean {
            fun key(cx: Int, cy: Int, cz: Int): Long =
                ChunkPipeline.cellKey(cx, cy, cz)
            val cx = floor(px).toInt()
            val cz = floor(pz).toInt()
            return key(cx, floor(py).toInt(), cz) in swept ||
                key(cx, floor(py + 1f).toInt(), cz) in swept
        }
        if (inSwept(state.px, state.py, state.pz)) {
            state.px += d[0]
            state.py += d[1]
            state.pz += d[2]
            if (d[1] > 0) state.vy = max(state.vy, 2f)
        }
        for (m in monsters) {
            if (inSwept(m.x, m.y, m.z)) {
                m.xD += d[0].toDouble(); m.y += d[1]
                m.zD += d[2].toDouble()
            }
        }
        for (a in animals) {
            if (inSwept(a.x, a.y, a.z)) {
                a.xD += d[0].toDouble(); a.y += d[1]
                a.zD += d[2].toDouble()
            }
        }
        for (v in villagers) {
            if (inSwept(v.x, v.y, v.z)) {
                v.xD += d[0].toDouble(); v.y += d[1]
                v.zD += d[2].toDouble()
            }
        }
        for (cart in carts) {
            if (cart.dimension == state.world.dimension &&
                inSwept(cart.x, cart.y, cart.z)
            ) {
                cart.xD += d[0].toDouble(); cart.y += d[1]
                cart.zD += d[2].toDouble()
                cart.vx = 0f; cart.vz = 0f
            }
        }
        for (drop in drops) {
            if (inSwept(drop.x, drop.y, drop.z)) {
                drop.xD += d[0].toDouble(); drop.y += d[1]
                drop.zD += d[2].toDouble()
                drop.vx += d[0] * 1.5f
                drop.vy += if (d[1] > 0) 2f else 0f
                drop.vz += d[2] * 1.5f
            }
        }
    }


    // ---- rails + minecarts (v1.27.0) -----------------------------------

    // Reused rail-orientation scratch (v6.155.0):
    // desiredShape only reads it, both callers are
    // sequential on the GL thread.
    private val railDyScratch = IntArray(4)

    /** Neighbour rail heights per direction for auto-orientation. */
    private fun railNeighborDy(x: Int, y: Int, z: Int): IntArray {
        val out = railDyScratch
        out.fill(Int.MIN_VALUE)
        val w = state.world
        for (d in 0..3) {
            val nx = x + Rail.DIR_X[d]
            val nz = z + Rail.DIR_Z[d]
            // Probe order 0, +1, -1 as before, unrolled
            // so no intArrayOf per direction.
            when {
                Rail.isRail(w.get(nx, y, nz)) -> out[d] = 0
                Rail.isRail(w.get(nx, y + 1, nz)) ->
                    out[d] = 1
                Rail.isRail(w.get(nx, y - 1, nz)) ->
                    out[d] = -1
            }
        }
        return out
    }

    /** Re-orient one rail cell from its neighbours, if it changed. */
    private fun reorientRailAt(
        x: Int, y: Int, z: Int, broadcast: Boolean
    ) {
        val w = state.world
        val cur = w.get(x, y, z)
        if (!Rail.isRail(cur)) return
        val shape = Rail.shapeOf(cur)
        val axis = if (shape == Rail.SHAPE_EW ||
            (Rail.isSlope(shape) &&
                (Rail.slopeDir(shape) == 1 || Rail.slopeDir(shape) == 3))
        ) {
            1
        } else {
            0
        }
        val want = Rail.desiredShape(railNeighborDy(x, y, z), shape, axis)
        if (want == shape) return
        val next = Rail.withShape(cur, want)
        if (broadcast) {
            editBlock(x, y, z, next)
        } else {
            w.set(x, y, z, next)
        }
        markDirtyAt(x, z)
    }

    /** Re-orient every rail touching a cell (place/dig/remote). */
    private fun reorientRailNeighbours(
        x: Int, y: Int, z: Int, broadcast: Boolean
    ) {
        for (d in 0..3) {
            for (dy in -1..1) {
                reorientRailAt(
                    x + Rail.DIR_X[d], y + dy, z + Rail.DIR_Z[d],
                    broadcast
                )
            }
        }
    }

    /** Cart the crosshair points at, or null (place/dig target). */
    private fun aimedCart(): Rail.Minecart? {
        if (carts.isEmpty()) return null
        state.lookDirInto(lookDirScratch)
        val dir = lookDirScratch
        var best: Rail.Minecart? = null
        var bestT = 4.6f
        for (cart in carts) {
            if (cart.dimension != state.world.dimension) continue
            val cx = (cart.xD - state.pxD).toFloat()
            val cy = (cart.y + 0.35f) - state.eyeY()
            val cz = (cart.zD - state.pzD).toFloat()
            val t = cx * dir[0] + cy * dir[1] + cz * dir[2]
            if (t < 0.3f || t > bestT) continue
            val px = cx - dir[0] * t
            val py = cy - dir[1] * t
            val pz = cz - dir[2] * t
            if (px * px + py * py + pz * pz < 0.85f * 0.85f) {
                best = cart
                bestT = t
            }
        }
        return best
    }

    private fun mountCart(cart: Rail.Minecart) {
        if (!ride.mount(cart.id)) return
        rideCooldown = 0.6f
        state.fly = false
        Breadcrumbs.add("矿车上车")
        onPlace?.invoke(0)
        onToast?.invoke("已上车：摇杆前推加速，跳跃下车")
        refreshCartSnapshot()
        onEdit?.invoke()
    }

    private fun dismountCart(hop: Boolean) {
        val cart = ridingCart()
        if (!ride.dismount()) return
        rideCooldown = 0.6f
        state.ridingCart = false
        state.cartSpeed = 0f
        Breadcrumbs.add("矿车下车")
        if (cart != null) {
            val perpX = -cart.headingZ
            val perpZ = cart.headingX
            val offsets = arrayOf(
                floatArrayOf(perpX * 1.15f, perpZ * 1.15f),
                floatArrayOf(-perpX * 1.15f, -perpZ * 1.15f),
                floatArrayOf(-cart.headingX * 1.15f, -cart.headingZ * 1.15f)
            )
            for (off in offsets) {
                val nx = cart.xD + off[0]
                val nz = cart.zD + off[1]
                val feet = state.world.get(
                    floor(nx).toInt(), floor(cart.y + 0.2f).toInt(),
                    floor(nz).toInt()
                )
                val head = state.world.get(
                    floor(nx).toInt(), floor(cart.y + 1.2f).toInt(),
                    floor(nz).toInt()
                )
                if (!Blocks.isSolid(feet) && !Blocks.isSolid(head)) {
                    state.pxD = nx
                    state.pzD = nz
                    break
                }
            }
            state.py = cart.y + 0.25f
            state.vx = cart.vx * 0.4f
            state.vz = cart.vz * 0.4f
            state.vy = if (hop) 4.6f else 0f
            fallProtectTimer = max(fallProtectTimer, 1.5f)
        }
        onToast?.invoke("已下车")
        refreshCartSnapshot()
        onEdit?.invoke()
    }

    /**
     * Advance every cart in this dimension near the player
     * (v1.27.0). Far carts park where they are; the cap and the
     * distance gate keep the frame cost flat.
     */
    private fun tickCarts(dt: Float, wishX: Float, wishZ: Float) {
        if (carts.isEmpty()) return
        val dim = state.world.dimension
        var i = carts.size - 1
        while (i >= 0) {
            val cart = carts[i]
            if (cart.dimension == dim &&
                (cart.id == ride.cartId ||
                    (cart.xD - state.pxD) * (cart.xD - state.pxD) +
                    (cart.zD - state.pzD) * (cart.zD - state.pzD) <
                    96.0 * 96.0)
            ) {
                val ridingThis = cart.id == ride.cartId
                val result = Rail.stepCart(
                    { gx, gy, gz -> state.world.get(gx, gy, gz) },
                    cart, dt,
                    if (ridingThis) wishX else 0f,
                    if (ridingThis) wishZ else 0f
                )
                if (result.hitEnd) Breadcrumbs.add("矿车断轨停车")
                if (result.offRail) {
                    // Track dug out from under the cart: it drops
                    // as an item instead of floating or vanishing.
                    carts.removeAt(i)
                    Breadcrumbs.add("矿车轨道没了掉落")
                    addDrop(
                        obtainDrop(
                            cart.xD, cart.y + 0.4f, cart.zD,
                            0f, 2.2f, 0f, Items.MINECART
                        )
                    )
                    if (ridingThis) {
                        ride.forceDismount()
                        state.ridingCart = false
                        state.cartSpeed = 0f
                        state.vy = 0f
                        fallProtectTimer = max(fallProtectTimer, 2f)
                        onToast?.invoke("轨道断了，矿车掉下来了")
                    }
                    refreshCartSnapshot()
                    onEdit?.invoke()
                }
            }
            i--
        }
        // Walking into a parked cart pushes it rolling.
        if (!ride.riding && (abs(state.vx) > 0.5f || abs(state.vz) > 0.5f)) {
            for (cart in carts) {
                if (cart.dimension != dim) continue
                val dx = (cart.xD - state.pxD).toFloat()
                val dz = (cart.zD - state.pzD).toFloat()
                val dist2 = dx * dx + dz * dz
                if (dist2 > 0.95f * 0.95f || dist2 < 0.0001f) continue
                if (abs(state.py - cart.y) > 1.4f) continue
                val dist = sqrt(dist2)
                val into = (state.vx * dx + state.vz * dz) / dist
                if (into < 0.8f) continue
                val pushSpeed = min(3.5f, into)
                if (cart.speed() < pushSpeed) {
                    cart.vx = dx / dist * pushSpeed
                    cart.vz = dz / dist * pushSpeed
                    cart.headingX = dx / dist
                    cart.headingZ = dz / dist
                    Breadcrumbs.add("推矿车")
                }
            }
        }
        // Cart-cart: simple push-apart with velocity sharing.
        // Count hoist (v6.238.0): no indices range and
        // no size re-read per pair; 0.7225f is 0.85^2.
        val cartCount = carts.size
        var a = 0
        while (a < cartCount) {
            val ca = carts[a]
            var b = a + 1
            a++
            while (b < cartCount) {
                val cb = carts[b]
                b++
                if (ca.dimension != dim || cb.dimension != dim) continue
                val dx = (cb.xD - ca.xD).toFloat()
                val dz = (cb.zD - ca.zD).toFloat()
                val dist2 = dx * dx + dz * dz
                if (dist2 > 0.7225f || dist2 < 0.0001f) continue
                val dist = sqrt(dist2)
                val nx = dx / dist
                val nz = dz / dist
                val overlap = (0.85f - dist) / 2f
                ca.xD -= (nx * overlap).toDouble()
                ca.zD -= (nz * overlap).toDouble()
                cb.xD += (nx * overlap).toDouble()
                cb.zD += (nz * overlap).toDouble()
                val rel = (cb.vx - ca.vx) * nx + (cb.vz - ca.vz) * nz
                if (rel < 0f) {
                    val avgX = (ca.vx + cb.vx) / 2f
                    val avgZ = (ca.vz + cb.vz) / 2f
                    ca.vx = avgX; ca.vz = avgZ
                    cb.vx = avgX; cb.vz = avgZ
                }
            }
        }
        // A rolling cart shoves monsters/animals aside (no damage).
        for (cart in carts) {
            if (cart.dimension != dim || cart.speed() < 1.2f) continue
            val perpX = -cart.headingZ
            val perpZ = cart.headingX
            for (m in monsters) {
                val dx = (m.xD - cart.xD).toFloat()
                val dz = (m.zD - cart.zD).toFloat()
                if (dx * dx + dz * dz < 0.8f * 0.8f &&
                    abs(m.y - cart.y) < 1.4f
                ) {
                    val side = if (dx * perpX + dz * perpZ >= 0f) 1f else -1f
                    m.xD += (perpX * side * 0.7f).toDouble()
                    m.zD += (perpZ * side * 0.7f).toDouble()
                    cart.vx *= 0.94f; cart.vz *= 0.94f
                }
            }
            for (a in animals) {
                val dx = (a.xD - cart.xD).toFloat()
                val dz = (a.zD - cart.zD).toFloat()
                if (dx * dx + dz * dz < 0.8f * 0.8f &&
                    abs(a.y - cart.y) < 1.4f
                ) {
                    val side = if (dx * perpX + dz * perpZ >= 0f) 1f else -1f
                    a.xD += (perpX * side * 0.7f).toDouble()
                    a.zD += (perpZ * side * 0.7f).toDouble()
                    cart.vx *= 0.94f; cart.vz *= 0.94f
                }
            }
        }
        cartSnapshotTimer -= dt
        if (cartSnapshotTimer <= 0f) {
            cartSnapshotTimer = 0.5f
            refreshCartSnapshot()
        }
    }

    private val cartData = FloatList(8192)
    private val bobberData = FloatList(512)
    private val bobberLine = FloatArray(12)

    /** Minecarts: steel tub, rim, seat and four wheels (v1.27.0). */
    private fun drawCarts() {
        if (carts.isEmpty() || !state.playing) return
        val dim = state.world.dimension
        val data = cartData
        data.clear()
        for (cart in carts) {
            if (cart.dimension != dim) continue
            val dx = (cart.xD - state.pxD).toFloat()
            val dz = (cart.zD - state.pzD).toFloat()
            if (dx * dx + dz * dz > 128f * 128f) continue
            val erx = (cart.xD - originX).toFloat()
            val erz = (cart.zD - originZ).toFloat()
            val f = cart.facing
            // Floor and seat.
            emitBox(data, erx, cart.y, erz, f,
                0f, 0.22f, 0f, 0.42f, 0.07f, 0.42f, 0.36f, 0.39f, 0.44f)
            emitBox(data, erx, cart.y, erz, f,
                0f, 0.34f, -0.18f, 0.34f, 0.05f, 0.16f, 0.55f, 0.40f, 0.26f)
            // Walls: front/back/left/right with a lighter rim.
            emitBox(data, erx, cart.y, erz, f,
                0f, 0.45f, 0.38f, 0.42f, 0.24f, 0.05f, 0.43f, 0.46f, 0.51f)
            emitBox(data, erx, cart.y, erz, f,
                0f, 0.45f, -0.38f, 0.42f, 0.24f, 0.05f, 0.43f, 0.46f, 0.51f)
            emitBox(data, erx, cart.y, erz, f,
                -0.38f, 0.45f, 0f, 0.05f, 0.24f, 0.38f, 0.40f, 0.43f, 0.48f)
            emitBox(data, erx, cart.y, erz, f,
                0.38f, 0.45f, 0f, 0.05f, 0.24f, 0.38f, 0.40f, 0.43f, 0.48f)
            emitBox(data, erx, cart.y, erz, f,
                0f, 0.70f, 0.38f, 0.44f, 0.035f, 0.07f, 0.62f, 0.65f, 0.70f)
            emitBox(data, erx, cart.y, erz, f,
                0f, 0.70f, -0.38f, 0.44f, 0.035f, 0.07f, 0.62f, 0.65f, 0.70f)
            // Wheels (scalar offsets, v1.35.0: was two
            // floatArrayOf allocations per cart per frame).
            for (wi in 0 until 4) {
                val wx = if (wi < 2) -0.30f else 0.30f
                val wz = if (wi % 2 == 0) -0.30f else 0.30f
                emitBox(data, erx, cart.y, erz, f,
                    wx, 0.10f, wz, 0.07f, 0.10f, 0.10f,
                    0.16f, 0.17f, 0.20f)
            }
        }
        if (data.size == 0) return
        GLES30.glUseProgram(lineProgram)
        drawColoredIndexed(
            data.arr, 1f, data.size, relative = true
        )
    }

    /** Pressure plates (v1.23.0): player/monster feet at 10Hz. */
    private fun tickSignalPlates(dt: Float) {
        plateScanTimer -= dt
        if (plateScanTimer > 0f) return
        plateScanTimer = 0.1f
        val w = state.world
        val nowPressed = nowPressedPlates
        nowPressed.clear()
        // Probe inline (v1.60.0): the cell object is only
        // built when the block really is a plate, and no
        // closure is allocated for the scan.
        run {
            // Player cell from Double (v6.156.0):
            // Float floor quantizes to whole blocks
            // near 10M, plates missed the feet.
            val cx = floor(state.pxD).toInt()
            val cy = floor(state.py + 0.05f).toInt()
            val cz = floor(state.pzD).toInt()
            if (Signal.isPlate(w.get(cx, cy, cz))) {
                nowPressed.add(CellPos(cx, cy, cz))
            }
        }
        for (m in monsters) {
            val cx = floor(m.x).toInt()
            val cy = floor(m.y + 0.05f).toInt()
            val cz = floor(m.z).toInt()
            if (Signal.isPlate(w.get(cx, cy, cz))) {
                nowPressed.add(CellPos(cx, cy, cz))
            }
        }
        var changed = false
        for (cell in nowPressed) {
            if (cell !in pressedPlates &&
                w.get(cell.x, cell.y, cell.z) == Blocks.SIGNAL_PLATE
            ) {
                Breadcrumbs.add("星辉压力板踩下")
                editBlock(cell.x, cell.y, cell.z, Blocks.SIGNAL_PLATE_ON)
                markDirtyAt(cell.x, cell.z)
                recomputeSignal(cell.x, cell.y, cell.z)
                changed = true
            }
        }
        val it = pressedPlates.iterator()
        while (it.hasNext()) {
            val cell = it.next()
            if (cell !in nowPressed) {
                it.remove()
                if (w.get(cell.x, cell.y, cell.z) ==
                    Blocks.SIGNAL_PLATE_ON
                ) {
                    editBlock(cell.x, cell.y, cell.z, Blocks.SIGNAL_PLATE)
                    markDirtyAt(cell.x, cell.z)
                    recomputeSignal(cell.x, cell.y, cell.z)
                    changed = true
                }
            }
        }
        pressedPlates.addAll(nowPressed)
        if (changed) onEdit?.invoke()
    }

    /** Frame-loop failure report (v1.19.0 hotfix): logged, degraded. */
    var onFrameError: ((Throwable) -> Unit)? = null

    private var program = 0
    /** Chunk-band program (v1.29.0): tile-local UV + tile index,
     *  fract-tiled in the shader for greedily merged faces. Far
     *  terrain, drop cubes and name plates keep [program] and
     *  the old atlas-UV format. */
    private var chunkProgram = 0
    private var packedProgram = 0
    private var packedProgramLink = 0
    // Sun shadow map (v4.0.0 fine tier): depth-only
    // programs for the float/packed vertex formats, a
    // lazily created depth FBO, and a failure latch so a
    // driver that cannot do it just loses shadows.
    private var depthProgram = 0
    private var depthPackedProgram = 0
    private var depthProgramLink = 0
    private var depthPackedProgramLink = 0
    private var shadowFbo = 0
    private var shadowTex = 0
    private var shadowFailed = false
    private val lightMvp = FloatArray(16)
    private val lightView = FloatArray(16)
    private val lightProj = FloatArray(16)
    private var shadowDrawCalls = 0
    private var lastShadowStrength = 0f
    private var lastShadowGlError = 0
    private var lineProgram = 0
    private var textureId = 0
    private var uploadedStyleVersion = -1
    /** Atlas lifecycle (v1.75.0): surface generation and the
     *  generation/style the atlas image was uploaded for. */
    private var surfaceGen = 0
    private var uploadedSurfaceGen = -1
    @Volatile private var atlasWorldEntryPending = false
    private var cuOpaqueFallback = -1
    private var uOpaqueFallback = -1
    // Texture diagnostics (v1.78.0): program link status,
    // atlas re-upload count/reason and last fallback values,
    // recorded for the per-second tex log line.
    private var programLink = -1
    private var chunkProgramLink = -1
    private var chunkProgramSimple = false
    private var atlasUploadCount = 0
    private var atlasUploadReason = "none"
    private var lastFallbackFar = -1f
    private var lastFallbackChunk = -1f
    // World-pass GL snapshot (v1.78.0), captured once a
    // second immediately before the chunk opaque pass so
    // the tex line reports draw-time state, not whatever
    // the HUD left bound at frame end.
    private var snapBoundId = -1
    private var snapActiveUnit = -1
    private var snapBlend = false
    private var snapDepthTest = false
    private var snapDepthMask = false
    private var snapCull = false
    private var snapColorMask = -1
    private var snapScissor = false
    private var snapViewportW = -1
    private var snapViewportH = -1
    private var snapRasterDiscard = false
    private var snapGlError = -1
    // v1.79.0 draw-time readbacks: framebuffer and
    // sampler-object bindings, depth function and the
    // program current before the chunk pass.
    private var snapFramebuffer = -1
    private var snapSampler = -1
    private var snapDepthFunc = -1
    private var snapCurrentProgram = -1
    private var mvpFallbacks = 0
    private var snapLastMs = 0L
    private val chunks = HashMap<Long, ChunkMesh>()
    private val dirty = HashSet<Long>()
    private val dirtyScratch = ArrayList<Long>()
    private val particles = ArrayList<Particle>()
    // Particle pool (v6.179.0): dead particles recycle
    // here instead of feeding the GC on every dig;
    // obtain rewrites every field, values identical.
    // Shared look-direction scratch (v6.188.0):
    // every lookDir() call site uses the values
    // immediately and none re-enters, so one
    // reused array replaces per-call allocation.
    private val lookDirScratch = FloatArray(3)
    // Remote nameplate vertex scratch (v6.191.0):
    // refilled per player per frame instead of a
    // fresh floatArrayOf(36) each time.
    private val nameVertsScratch = FloatArray(36)
    private val particlePool = ArrayList<Particle>()

    private fun obtainParticle(
        x0: Double, y: Float, z0: Double,
        vx: Float, vy: Float, vz: Float,
        life: Float, r: Float, g: Float, b: Float,
        grav: Float = 13f, sway: Float = 0f
    ): Particle {
        val p = if (particlePool.isEmpty()) {
            Particle(
                x0, y, z0, vx, vy, vz, life, r, g, b,
                grav, sway
            )
        } else {
            particlePool.removeAt(particlePool.size - 1)
                .also {
                    it.xD = x0; it.y = y; it.zD = z0
                    it.vx = vx; it.vy = vy; it.vz = vz
                    it.life = life
                    it.r = r; it.g = g; it.b = b
                    it.grav = grav; it.sway = sway
                }
        }
        return p
    }
    private val drops = ArrayList<DropItem>()
    // Drop pool (v6.182.0): picked-up/expired drops
    // recycle here; obtain rewrites every field
    // including the shadow/rest caches so no stale
    // ground leaks into the next drop.
    private val dropPool = ArrayList<DropItem>()

    private fun obtainDrop(
        x0: Double, y: Float, z0: Double,
        vx: Float, vy: Float, vz: Float,
        item: Int, count: Int = 1
    ): DropItem {
        if (dropPool.isEmpty()) {
            return DropItem(
                x0, y, z0, vx, vy, vz, item, 0f, count
            )
        }
        val d = dropPool.removeAt(dropPool.size - 1)
        d.xD = x0; d.y = y; d.zD = z0
        d.vx = vx; d.vy = vy; d.vz = vz
        d.item = item; d.age = 0f; d.count = count
        d.restCheckedAge = -1f
        d.shadowCellX = Int.MIN_VALUE
        d.shadowCellZ = Int.MIN_VALUE
        d.shadowStartY = Int.MIN_VALUE
        d.shadowGroundY = -1f
        d.shadowAtAge = -1f
        return d
    }

    private fun recycleDrop(d: DropItem) {
        if (dropPool.size < ChunkPipeline.MAX_DROPS) {
            dropPool.add(d)
        }
    }
    private val rnd = Random(42)
    private var lastNs = 0L
    private var menuAngle = 0f
    private var digKey = Long.MIN_VALUE
    private var placeCooldown = 0f
    private var particleTimer = 0f
    private var shedTimer = 0f
    private var stepTimer = 0f
    private var wasInWater = false
    /** Feet height where the current jump started (step-up guard). */
    private var jumpStartY = 0f
    private var flowTimer = 0f
    // Survival state.
    private var airLeft = Survival.AIR_SECONDS
    private var drownTimer = 0f
    private var regenTimer = 0f
    private var springTimer = 0f
    private var sinceHurt = 99f
    private var hurtCooldown = 0f
    private var fallProtectTimer = 0f
    private var attackCooldown = 0f
    private var knockX = 0f
    private var knockZ = 0f
    private var prevVy = 0f
    private var wasOnGround = true
    // Accumulated downward distance since leaving the
    // ground (v6.79.0 distance-based fall damage).
    private var fallDistance = 0f
    private var prevPyForFall = Float.NaN
    private var monsterSpawnTimer = 3f
    private var snowCoverTimer = 0f
    /** Star-gate re-trigger guard + lava burn tick (v1.20.0). */
    private var portalCooldown = 0f
    private var lavaTimer = 0f
    private var starveTimer = 0f
    private var hungryToastTimer = 0f
    // Farming timers: moisture is checked once a second, growth in
    // longer steps; both only scan player edits in loaded chunks.
    private var farmScanTimer = 0f
    private var farmGrowthTimer = 0f
    /** Farm scan scratch (v1.45.0, see tickFarming). */
    private var farmTargets = IntArray(256 * 3)
    // Rotating farm slice offset (v1.83.0).
    private var farmOffset = 0
    private val farmMemoX = IntArray(128)
    private val farmMemoY = IntArray(128)
    private val farmMemoZ = IntArray(128)
    private val farmMemoVal = BooleanArray(128)
    private val farmMemoStamp = IntArray(128)
    private var farmMemoGen = 0
    // Fishing (v1.12.0).
    private val fishing = Fishing.Session()
    private var fishingSplashTimer = 0f

    /** Original night monster: blocky body, glowing eyes, simple AI. */
    private class Monster(
        x0: Float, var y: Float, z0: Float,
        /** 0 = night shade, 1 = jumper, 2 = ember beast
         *  (v1.20.0), 3 = watcher (v4.2.0). */
        val kind: Int = 0
    ) {
        // Double position (v1.81.0), see DropItem.
        var xD: Double = x0.toDouble()
        var zD: Double = z0.toDouble()
        var x: Float
            get() = xD.toFloat()
            set(v) { xD = v.toDouble() }
        var z: Float
            get() = zD.toFloat()
            set(v) { zD = v.toDouble() }
        var vy = 0f
        var vx = 0f
        var vz = 0f
        var hopCd = 0.4f
        var health = when (kind) {
            1 -> Survival.JUMPER_MAX_HEALTH
            2 -> Survival.EMBER_BEAST_MAX_HEALTH
            3 -> Survival.WATCHER_MAX_HEALTH
            else -> Survival.MONSTER_MAX_HEALTH
        }
        // Watcher combat state (v4.2.0).
        var dashCd = 0f
        var dashTimer = 0f
        var retreatTimer = 0f
        var retreated = false
        val orbitSeed = (x0 * 31f + z0 * 17f).toInt()
        var attackCd = 0f
        /** Attack wind-up remaining; damage only lands after it (v1.9.0). */
        var windup = 0f
        var walkPhase = 0f
        var flash = 0f
        var facing = 0f
        var onGround = false
        // Mansion guard (v1.86.0): anchor patrol point and
        // identity for the persisted killed-mask. Guards do
        // not burn in daylight and count into the cap.
        var guard = false
        var guardKey = 0L
        var guardIndex = -1
        var anchorX = 0f
        var anchorY = 0f
        var anchorZ = 0f
    }

    private val monsters = ArrayList<Monster>()

    // Minecarts (v1.27.0): capped entities, current dimension
    // only ticked, positions saved via a snapshot string the UI
    // thread reads (no list sharing across threads).
    private val carts = ArrayList<Rail.Minecart>()
    private val ride = Rail.RideSession()
    private var nextCartId = 1
    private var rideCooldown = 0f
    private var cartSnapshotTimer = 0f
    @Volatile private var cartsSnapshotText = ""
    @Volatile private var pendingCartsText: String? = null

    /** Saved-cart encoding for SaveMeta (UI thread safe). */
    fun cartsSnapshot(): String = cartsSnapshotText

    /**
     * Load carts for a world being opened (UI thread): applied on
     * the GL thread at the next world reset. Dimension switches
     * and lighting resets do not call this, so carts survive them
     * (each cart carries its dimension).
     */
    fun requestLoadCarts(text: String) {
        pendingCartsText = text
    }

    private fun refreshCartSnapshot() {
        cartsSnapshotText = Rail.encodeCarts(carts)
    }

    private inline fun ridingCart(): Rail.Minecart? =
        carts.firstOrNull { it.id == ride.cartId }

    // Weather (v1.4.0) + precipitation particle pool (fixed, reused).
    private val weather = WeatherSystem()
    private var rainReportTimer = 0f
    private val precip = FloatArray(1600 * 4) // x,y,z,speed relative offsets
    private var precipInit = false
    // Indexed quads (v1.43.0): 4 corners x 6 floats.
    private val precipData = FloatArray(1600 * 24)
    // v1.32.0 weather extras, all fixed pools / buffers.
    private var lastBiome = Survival.Biome.PLAINS
    // Biome column cache (v1.33.0): biomeAt runs temperature,
    // humidity, the full height formula and three ecosystem
    // noises; it only depends on the player's column, so it is
    // recomputed only when that column (or the world) changes.
    private var biomeCacheWorld: World? = null
    private var biomeCacheX = Int.MIN_VALUE
    private var biomeCacheZ = Int.MIN_VALUE
    private val leafPool = FloatArray(220 * 4) // x,y,z,phase offsets
    private var leafInit = false
    private val leafData = FloatArray(220 * 24)
    private val rainbowData = FloatArray(28 * 7 * 36)
    private var rainbowBuilt = false
    private val boltData = FloatArray(14 * 2 * 6)

    /** Passive animal (v1.4.0): sheep / chicken, wanders and flees. */
    private class Animal(
        x0: Float, var y: Float, z0: Float, val kind: Int
    ) {
        // Double position (v1.81.0), see DropItem.
        var xD: Double = x0.toDouble()
        var zD: Double = z0.toDouble()
        var x: Float
            get() = xD.toFloat()
            set(v) { xD = v.toDouble() }
        var z: Float
            get() = zD.toFloat()
            set(v) { zD = v.toDouble() }
        var vy = 0f
        var health = Animals.healthFor(kind)
        var hopTimer = 0f
        var facing = 0f
        var walkPhase = 0f
        var flash = 0f
        var onGround = false
        var wanderTimer = 0f
        var dirX = 0f
        var dirZ = 0f
        var grazeTimer = 0f
        var fleeTimer = 0f
        var fleeX = 0f
        var fleeZ = 0f
        // Colour variant fixed at spawn (reef fish, v1.38.0).
        var variant = 0
        // Bird flight (v4.4.0): state machine + circle centre.
        var flightState = BirdFlight.PERCH
        var flightTimer = 2f
        var circleX = 0f
        var circleZ = 0f
        var cruiseY = 0f
    }

    private val animals = ArrayList<Animal>()
    private var animalTickFlip = false
    private var animalSpawnTimer = 2f

    /** Village villager: wanders by day, walks in the door at night. */
    private class VillagerEnt(
        x0: Float, var y: Float, z0: Float,
        val homeX: Float, val homeZ: Float,
        val centerX: Int, val centerZ: Int,
        val profession: Int, val name: String,
        /** Index within the village (affection book key). */
        val index: Int,
        /** Door geometry from World.houseDoorInfo. */
        val doorX: Int, val baseY: Int, val doorZ: Int,
        val doorFacing: Int
    ) {
        // Double position (v1.81.0), see DropItem.
        var xD: Double = x0.toDouble()
        var zD: Double = z0.toDouble()
        var x: Float
            get() = xD.toFloat()
            set(v) { xD = v.toDouble() }
        var z: Float
            get() = zD.toFloat()
            set(v) { zD = v.toDouble() }
        var vy = 0f
        var facing = 0f
        var walkPhase = 0f
        var onGround = false
        var talkCount = 0
        var targetX = x
        var targetZ = z
        var retargetTimer = 0f
        var route = Villagers.Route.WANDER
        var stuckTimer = 0f
        var stuckCheckX = x
        var stuckCheckZ = z
        var stuckCheckTimer = 0f

        /** Outward unit vector from the house through the door. */
        val outX: Float get() = when (doorFacing) {
            1 -> 1f; 3 -> -1f; else -> 0f
        }
        val outZ: Float get() = when (doorFacing) {
            0 -> 1f; 2 -> -1f; else -> 0f
        }
        val doorOutX: Float get() = doorX + 0.5f + outX * 1.7f
        val doorOutZ: Float get() = doorZ + 0.5f + outZ * 1.7f
        val insideX: Float get() = doorX + 0.5f - outX * 1.7f
        val insideZ: Float get() = doorZ + 0.5f - outZ * 1.7f
    }

    private val villagers = ArrayList<VillagerEnt>()
    private val spawnedVillages = HashSet<Long>()
    private var villagerScanTimer = 1f
    private var prevTimeOfDay = -1f
    // Waterfall splash/sound (v1.18.0): nearest site, rescanned slowly.
    private var waterfallTimer = 0f
    private var waterfallScanTimer = 0f
    private var waterfallReportTimer = 0f
    private var waterfallReportedLevel = -1f
    private var nearestFall: IntArray? = null
    private var flowBudget = 0
    private val flowQueue = ArrayDeque<Long>()
    private val flowQueued = HashSet<Long>()
    // Lava active set (v3.7.0): its own queue, clock and
    // budgets, so viscous lava never delays water.
    private var lavaFlowTimer = 0f
    private var lavaBudget = 0
    private val lavaQueue = ArrayDeque<Long>()
    private val lavaQueued = HashSet<Long>()
    private val flowPush = FloatArray(3)
    // Fluid change scratch (v6.203.0): stepInto
    // fills (x, y, z, block) quads, max 5 changes.
    private val fluidChangeScratch = IntArray(20)

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val mvp = FloatArray(16)

    // Cached shader locations (looked up once per program, not per frame).
    private var uTex = -1
    private var uMvp = -1
    private var uBright = -1
    private var uFogColor = -1
    private var uFogDensity = -1
    private var uFogStart = -1
    private var uFogEnd = -1
    private var uTime = -1
    private var uQuality = -1
    private var uSunTint = -1
    private var uChunkFade = -1
    private var uCam = -1
    private var aPosLoc = -1
    private var aUvLoc = -1
    private var aShadeLoc = -1
    // Chunk program locations (v1.29.0), same uniform names.
    private var cuTex = -1
    private var cuMvp = -1
    private var cuBright = -1
    private var cuFogColor = -1
    private var cuFogDensity = -1
    private var cuFogStart = -1
    private var cuFogEnd = -1
    private var cuTime = -1
    private var cuQuality = -1
    private var cuSunTint = -1
    private var cuChunkFade = -1
    private var cuCam = -1
    private var cuAtlas = -1
    private var cuTileInset = -1
    private var aTileLoc = -1
    // Packed chunk program locations (v1.85.0).
    private var puTex = -1
    private var puMvp = -1
    private var puBright = -1
    private var puFogColor = -1
    private var puFogDensity = -1
    private var puFogStart = -1
    private var puFogEnd = -1
    private var puTime = -1
    private var puQuality = -1
    private var puSunTint = -1
    private var puChunkFade = -1
    private var puCam = -1
    private var puAtlas = -1
    private var puTileInset = -1
    private var puOpaqueFallback = -1
    private var puOrigin = -1
    private var puBandBaseY = -1
    // Shadow/atmosphere locations (v4.0.0), chunk+packed.
    private var cuShadowMap = -1
    private var cuLightMvp = -1
    private var cuShadowStrength = -1
    private var cuSunDir = -1
    private var cuSkyColor = -1
    private var puShadowMap = -1
    private var puLightMvp = -1
    private var puShadowStrength = -1
    private var puSunDir = -1
    private var puSkyColor = -1
    private var duMvp = -1
    private var duOrigin = -1
    private var dpuMvp = -1
    private var dpuOrigin = -1
    private var dpuBandBaseY = -1
    private var lineUMvp = -1
    private var uOrigin = -1
    private var cuOrigin = -1
    private var lineUOrigin = -1
    /** Floating render origin (v1.80.0), 512-aligned. */
    private var originX = 0.0
    private var originZ = 0.0
    private var lineUAlpha = -1
    private var lineAPos = -1
    private var lineAColor = -1

    // Reused per-frame scratch (no per-frame allocation in the hot path).
    private val hudItems = IntArray(11)
    private val hudCounts = IntArray(11)
    private val hudDurability = FloatArray(11)
    // Minimap colour cache: resampled at most every 0.3s / 2 blocks moved,
    // never a full 65x65 recompute per frame (144fps path stays cheap).
    private val minimapColors = IntArray(Minimap.SIZE * Minimap.SIZE)
    private var minimapSampleX = Int.MIN_VALUE
    private var minimapSampleZ = Int.MIN_VALUE
    private var minimapTimer = 0f
    // Row-sliced refresh (v1.35.0): a full 65x65 resample on
    // the GL thread measured tens of ms on the host when most
    // cells were unloaded (height+biome per cell) — a frame
    // spike every 0.3s. Rows now spread over a few frames;
    // colours are the same values, centre fixed at refresh
    // start.
    private var minimapRow = Minimap.SIZE
    private var minimapCenterX = 0
    private var minimapCenterZ = 0
    // Unloaded-cell estimate colours (v1.54.0): the estimate
    // is a pure seed-formula function of the sample point,
    // yet every 0.3s refresh recomputed terrain height and
    // biome for the same points (standing still included).
    // Loaded cells never enter the cache, so edits and
    // chunk loading still show on the next refresh.
    private val minimapEstimateCache = MinimapEstimateCache()
    private var minimapEstimateWorld: World? = null
    private val eyeScratch = FloatArray(3)
    private val sunDirScratch = FloatArray(3)
    private val dirScratch = FloatArray(3)
    private val skyScratch = FloatArray(3)
    private val cloudMvp = FloatArray(16)
    private val cloudModel = FloatArray(16)
    private val cloudVm = FloatArray(16)
    private var particleData = FloatArray(0)
    private val dropData = FloatList(8192)
    // Per-frame scratch, reused instead of allocating (v1.14.0).
    private val horizonData = FloatList(40 * 18)
    private val frustumPlanes = FloatArray(24)
    // Per-mesh frustum x/z plane terms (v1.66.0), shared
    // by the whole-mesh test and every band test.
    private val frustumColumnTerms = FloatArray(12)
    // Near-corner terms (v1.83.0): whole-column
    // fully-inside test skips per-band AABB tests.
    private val frustumNearTerms = FloatArray(12)
    private val dropUvScratch = FloatArray(4)

    // emitBox trig cache (v1.31.0): every box of one entity
    // shares its facing, yet sin/cos ran per box.
    private var boxTrigFacing = Float.NaN
    private var boxSinF = 0f
    private var boxCosF = 1f
    /**
     * Visible bands after section culling (v1.26.0), as parallel
     * lists (v1.28.0): the old Pair list allocated one Pair per
     * visible band per frame; visibleKeys/visibleMeshes were
     * written every frame and read nowhere, now removed.
     */
    // Parallel arrays + count (v1.43.0): two ArrayList adds
    // per visible band per frame (hundreds to thousands at
    // large radius) became direct array writes; order is the
    // same snapshot order as before.
    private var visibleBandMeshes = arrayOfNulls<ChunkMesh>(512)
    private var visibleBandList =
        arrayOfNulls<ChunkMesh.Band>(512)
    private var visibleBandCount = 0
    // Translucent bands split out at cull time
    // (v1.80.0): both passes used to scan the whole
    // visible list, although translucent bands are
    // the minority. Each pass now scans only its own
    // list; order inside a pass is unchanged and
    // visibleBandCount still totals both for the
    // diagnostic log.
    private var visibleTransMeshes =
        arrayOfNulls<ChunkMesh>(128)
    private var visibleTransList =
        arrayOfNulls<ChunkMesh.Band>(128)
    private var visibleTransCount = 0
    // Distance-ordered drawing (v1.83.0): per-band
    // chunk distance recorded at cull time, counting
    // bucket scatter into scratch (opaque near-to-far,
    // translucent far-to-near). Scratch grows with
    // the visible lists; no per-frame allocation.
    private var visibleBandDist = IntArray(512)
    private var visibleTransDist = IntArray(128)
    private var sortBandMeshes = arrayOfNulls<ChunkMesh>(512)
    private var sortBandList = arrayOfNulls<ChunkMesh.Band>(512)
    private var sortTransMeshes = arrayOfNulls<ChunkMesh>(128)
    private var sortTransList = arrayOfNulls<ChunkMesh.Band>(128)
    private val bucketOffsetScratch = IntArray(65)
    private val bucketCursorScratch = IntArray(64)
    /**
     * Draw snapshots (v1.35.0): the draw loop walked both
     * HashMaps every frame — at view radius 32 that is ~3.4k
     * entries of key decoding and pointer chasing before any
     * culling ran, worst exactly at large radius / high
     * altitude. Meshes are mirrored into flat arrays rebuilt
     * only when a map changes (upload of a new chunk, unload,
     * clear); remeshes update the same object in place, so a
     * snapshot never goes stale on content.
     */
    private var chunkSnapshot = arrayOfNulls<ChunkMesh>(512)
    private var chunkSnapshotCount = 0
    private var chunkSnapshotDirty = true
    private var farSnapshot = arrayOfNulls<FarMesh>(512)
    private var farSnapshotCount = 0
    private var farSnapshotDirty = true

    private fun refreshSnapshots() {
        if (chunkSnapshotDirty ||
            chunkSnapshotCount != chunks.size
        ) {
            if (chunkSnapshot.size < chunks.size) {
                chunkSnapshot = arrayOfNulls(
                    max(chunks.size, chunkSnapshot.size * 2)
                )
            }
            var i = 0
            for (mesh in chunks.values) chunkSnapshot[i++] = mesh
            // Clear the tail (v3.9.0): stale slots
            // pinned unloaded mesh objects for the
            // whole session after a radius shrink.
            for (t in i until chunkSnapshotCount) {
                chunkSnapshot[t] = null
            }
            chunkSnapshotCount = i
            chunkSnapshotDirty = false
        }
        if (farSnapshotDirty ||
            farSnapshotCount != farChunks.size
        ) {
            if (farSnapshot.size < farChunks.size) {
                farSnapshot = arrayOfNulls(
                    max(farChunks.size, farSnapshot.size * 2)
                )
            }
            var i = 0
            for (far in farChunks.values) farSnapshot[i++] = far
            for (t in i until farSnapshotCount) {
                farSnapshot[t] = null
            }
            farSnapshotCount = i
            farSnapshotDirty = false
        }
    }
    /** Shared quad index buffer (v1.28.0): face f = vertices
     * 4f..4f+3, triangles 0,1,2 / 0,2,3. Grows on demand;
     * VAOs created earlier keep referencing the older buffer
     * object, which stays alive inside them. */
    private var quadIbo = 0
    private var quadIboFaces = 0
    /** Retired index buffers (v1.79.0): superseded EBO
     * names stay alive until the surface/context
     * generation ends, because live VAOs may still
     * reference them. Cleared, never deleted, in
     * onSurfaceCreated where the context may be new. */
    private val retiredIbos = ArrayList<Int>()
    /** Streaming scan throttles (v1.28.0, see streamChunks). */
    private var unloadPending = false
    private var farUnloadPending = false
    // Unload deletion queues (v1.83.0): one walk of
    // the resident table collects the keys outside
    // the circle; deletions then drain 16/frame from
    // the queue instead of re-walking the whole
    // table every frame to find them. Each key is
    // rechecked against the current centre before
    // deletion, so walking back never unloads a
    // chunk that is in range again.
    private var unloadQueue = LongArray(256)
    private var unloadQueueCount = 0
    private var unloadQueueAt = 0
    private var farUnloadQueue = LongArray(256)
    private var farUnloadQueueCount = 0
    private var farUnloadQueueAt = 0
    private var unloadCenterX = Int.MIN_VALUE
    private var unloadCenterZ = Int.MIN_VALUE
    private var unloadRadius = -1
    // Rescan cooldown deadlines, ms (v1.84.0).
    private var missingScanCooldownUntilMs = 0L
    private var farScanCooldownUntilMs = 0L
    /** Far scan cursor (v1.45.0, see ChunkPipeline). */
    private var farScanCursor = 0
    private var farCycleSubmitted = false
    /** Render-distance target state (v1.80.0 semantics). */
    private val detailController = DetailRadiusController()
    @Volatile private var detailRadius =
        ChunkPipeline.DEFAULT_VIEW_CHUNKS
    /**
     * Target full-detail radius right now (settings
     * display): always the player's render distance
     * clamped to the view distance, never shrunk by
     * altitude, fps or auto-simplify (v1.80.0).
     */
    @Volatile var detailRadiusNow =
        ChunkPipeline.DEFAULT_VIEW_CHUNKS
        private set
    /** Loaded/total chunks inside the target radius. */
    @Volatile var detailLoadedNow = 0
        private set
    @Volatile var detailTotalNow = 0
        private set
    private var heightAboveCache = 0f
    private var heightAboveAtMs = 0L
    private val dropCubeData = FloatList(4096)
    private val dropColorData = FloatList(4096)
    /** Streaming centre/radius, read by background tasks to skip
     *  work that fast flight has already left behind (v1.14.0). */
    @Volatile private var streamCenterX = 0
    @Volatile private var streamCenterZ = 0
    @Volatile private var streamRadius = 8
    /** View radius for stale far-task checks (v1.76.0). */
    @Volatile private var streamViewRadius = 8
    // 24 edge vertices + up to 24 crack segments x2 vertices.
    // (v1.25.0 fix: the old (24+24) sizing overflowed once cracks
    // passed 12 segments, aborting the frame before the HUD drew
    // and making the UI vanish for the rest of the dig.)
    private val highlightData = FloatArray((24 + 48) * 6)
    // GL name scratch (v1.60.0): gen/delete calls took a
    // fresh IntArray(1)/intArrayOf/List copy each time on
    // the GL thread; one reused array serves them all
    // (calls are synchronous and never retain it). The
    // band-delete list grows on demand and is reused.
    private val glIdScratch = IntArray(1)
    // Anisotropy cap cache (v6.212.0): driver constant,
    // queried once instead of glGetFloatv + FloatArray(1)
    // on every frame's atlas re-assert.
    private val anisoScratch = FloatArray(1)
    private var anisoMaxCache = -1f
    private var glIdListScratch = IntArray(64)
    private val crackPointA = FloatArray(3)
    private val crackPointB = FloatArray(3)
    private val billboardData = FloatArray(36)
    private var coloredBuf: java.nio.FloatBuffer? = null
    private var lastFrameStartNs = 0L
    private var fpsWindowStartNs = 0L
    private var fpsWindowFrames = 0
    private var pendingDeath = false

    // Background chunk pipeline (v1.9.0): terrain generation AND mesh
    // building run on worker threads, nearest first; the GL thread only
    // installs finished data and uploads finished meshes inside a hard
    // per-frame budget. Failures release their slot and retry, so a
    // chunk can never be left as a permanent void.
    private class PriorityTask(
        val priority: Int,
        val sequence: Long,
        val body: () -> Unit
    ) : Runnable, Comparable<PriorityTask> {
        override fun run() = body()
        override fun compareTo(other: PriorityTask): Int =
            if (priority != other.priority) {
                priority - other.priority
            } else {
                (sequence - other.sequence).toInt()
            }
    }

    private val taskSequence = AtomicLong(0)
    // Workers at reduced priority (v1.16.0): three
    // full-priority generation threads competed with
    // the render thread and the frame rate sagged
    // while exploring. Count scales with cores since
    // v1.81.0 (see ChunkPipeline.workerCount): the
    // priority cut and the GL time slice stay, an
    // 8-core phone gets 4 workers instead of 2 so a
    // radius-32 ring fills about twice as fast.
    private val workerThreads = ChunkPipeline.workerCount(
        Runtime.getRuntime().availableProcessors()
    )
    private val chunkExecutor = ThreadPoolExecutor(
        workerThreads, workerThreads, 0L,
        TimeUnit.MILLISECONDS,
        PriorityBlockingQueue<Runnable>()
    ) { r ->
        Thread(r, "chunk-worker").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 2
        }
    }

    /**
     * Cosine between a chunk offset and the player's
     * heading (v1.80.0 queue priority): movement
     * direction when moving, facing otherwise.
     */
    private inline fun aheadDot(dx: Int, dz: Int): Float {
        if (dx == 0 && dz == 0) return 1f
        var hx = state.vx
        var hz = state.vz
        if (hx * hx + hz * hz < 0.25f) {
            hx = kotlin.math.sin(state.yaw)
            hz = -kotlin.math.cos(state.yaw)
        }
        val len = kotlin.math.sqrt(
            (dx * dx + dz * dz).toFloat()
        )
        val hLen = kotlin.math.sqrt(hx * hx + hz * hz)
        if (len <= 0f || hLen <= 0f) return 0f
        return (dx * hx + dz * hz) / (len * hLen)
    }

    private fun submitChunkTask(priority: Int, body: () -> Unit) {
        chunkExecutor.execute(
            PriorityTask(priority, taskSequence.incrementAndGet(), body)
        )
    }

    private class GenResult(
        val world: World, val token: Long, val cx: Int, val cz: Int,
        val data: ChunkColumn
    )
    private class MeshResult(
        val world: World, val token: Long, val cx: Int, val cz: Int,
        val urgent: Boolean,
        val topY: Int = 0,
        /** Vertical bands partitioned on the worker (v1.26.0). */
        val bands: List<ChunkMesher.BandData> = emptyList(),
        /** Indexed floats actually uploaded (v1.28.0 budget). */
        val uploadFloats: Int = bands.sumOf { it.totalFloats },
        // Face counts only (v1.83.0): the raw mesh
        // (42 floats/face) used to ride along beside
        // the bands (28 floats/face) until upload
        // finished, doubling pending-mesh heap for
        // two counts and an empty check. Local count:
        // depth-128 chunk 6669 faces, resident per
        // pending mesh 1823KB -> 729KB; 32 pending
        // saves ~34MB of the 256MB heap.
        val opaqueFaces: Int = 0,
        val transFaces: Int = 0,
        /** Packed group plan (v1.85.0); null = float
         *  fallback for this chunk. */
        val plan: ChunkMesher.PackedPlan? = null,
        /** Snapshot capture time (v1.86.0), see
         *  ChunkMesh.snapshotAtMs. */
        val snapshotAtMs: Long = 0L,
        /** Deep faces stripped on the worker for
         *  delayed upload (v1.88.0); bands and face
         *  counts above cover only what uploads. */
        val deepDeferredFaces: Int = 0,
        /** Border-plane hashes of the snapshot
         *  (v3.9.0, W/E/N/S), computed on the worker. */
        val borderHashes: LongArray? = null
    ) {
        // Sliced-upload progress (v1.81.0): band index,
        // pass (0 opaque, 1 trans), float offset in the
        // current pass array, and whether any slice has
        // landed. GL thread only.
        var upBand = 0
        var upPass = 0
        var upOffset = 0
        var upStarted = false
        var upOk = true
        val uploadDone: Boolean get() = upBand >= bands.size
        // Packed sliced-upload progress (v1.85.0):
        // segment cursor over (group, band, pass)
        // vertex segments then group index segments,
        // byte offset inside the current segment, and
        // the freshly allocated groups awaiting the
        // atomic swap. GL thread only.
        var upSeg = 0
        var upByteOffset = 0
        // Packed segment table cache (v1.92.0): built
        // once on the first slice, reused by every
        // later slice instead of rebuilt per call.
        var packedSegments: IntArray? = null
        var upPackedDone = false
        val newGroups = ArrayList<ChunkMesh.Group>()
    }
    private val genResults = ConcurrentLinkedQueue<GenResult>()
    // Finished generations awaiting install (v5.6.0):
    // polled into this scratch and installed hot/
    // nearest first, so a far chunk that finished
    // first no longer installs ahead of the blurry
    // ring in front of the player. GL thread only.
    private val genScratch = ArrayList<GenResult>()
    private val meshResults = ConcurrentLinkedQueue<MeshResult>()
    // Edit remesh fast lane (v4.8.0): a broken block
    // used to wait behind generation/mesh work on the
    // shared pool, then behind up to 16 queued results
    // at intake, then behind ordinary uploads -- sound
    // and vibration landed 0.1-0.2s before the block
    // vanished. Urgent meshes now run on a dedicated
    // thread, land in a dedicated queue polled first,
    // and upload ahead of the ordinary float budget.
    private val urgentMeshResults =
        ConcurrentLinkedQueue<MeshResult>()
    // Two edit threads (v4.9.0): digging across a
    // chunk border dirties up to four chunks; one
    // thread rebuilt them serially. meshGate still
    // dedupes per chunk, so no duplicate builds.
    private val urgentExecutor =
        java.util.concurrent.Executors
            .newFixedThreadPool(2) { r ->
                Thread(r, "edit-remesh").apply {
                    isDaemon = true
                    priority = Thread.NORM_PRIORITY
                }
            }
    @Volatile private var editLagMaxMs = 0L
    private val pendingMeshUploads = ArrayList<MeshResult>()
    /** Pending-upload chunk keys (v1.88.0): O(1)
     *  duplicate check in submitMesh instead of a
     *  linear scan (worst 24 submits x 48 pending
     *  comparisons a frame). Maintained at every
     *  add/remove/replace/clear of the list. */
    private val pendingMeshKeys = HashSet<Long>()
    /** Resident deferred-deep accounting (v1.88.0)
     *  for the heapParts line: chunks whose deep
     *  bands are stripped and their face total. */
    private var deepDeferredChunks = 0
    private var deepDeferredFacesResident = 0L
    private var pendingSortDirty = false
    // Neighbour-remesh coalescing (v1.81.0): chunk key
    // -> due time; repeat install marks only push the
    // due time back. GL thread only.
    private val neighbourRemeshDue = HashMap<Long, Long>()
    // Earliest due time in the table (v1.83.0): the
    // per-frame scan is skipped whole while nothing
    // is due, instead of walking every coalesced
    // entry every frame of the 600ms window.
    private var neighbourEarliestDueMs = Long.MAX_VALUE
    private val neighbourRetry = ArrayList<Long>()
    private val neighbourDueScratch = ArrayList<Long>()
    // First-mesh neighbour wait (v3.9.0): chunk key
    // -> timeout due time. Entries leave on submit,
    // timeout, edit, unload-range exit or world
    // switch; the table is bounded by installs
    // inside one wait window. GL thread only.
    private val meshWaitDue = HashMap<Long, Long>()
    private var meshWaitEarliestMs = Long.MAX_VALUE
    private val meshWaitScratch = ArrayList<Long>()
    // Per-second stream sub-counters for the perf line
    // (v1.81.0); plain ints, reset in diagTick.
    private var cntGenInstall = 0
    private var cntMeshUpload = 0
    // Hot-chunk throughput (v5.6.0): submits and
    // uploads that took the bounded hot exemptions,
    // per perf window, beside genInstall/meshUpload.
    private var cntHotSub = 0
    private var cntHotUp = 0
    private var cntUploadFloats = 0
    private var cntDupSkip = 0
    private var cntCoalesced = 0
    // Stage-5 counters (v3.9.0): first meshes
    // deferred for neighbours, released by the last
    // neighbour landing, released by timeout, and
    // neighbour remeshes skipped by border hash.
    private var cntMeshWait = 0
    private var cntWaitReady = 0
    private var cntWaitTimeout = 0
    private var cntBorderSkip = 0
    private var cntFarSub = 0
    private var cntFarUp = 0
    private var cntFarSkip = 0
    private var cntScanned = 0
    private var cntUnloaded = 0
    // Result-intake cap hits this second (v1.84.0).
    private var cntDrainCap = 0
    // Previous perf-window heap for delta (v1.84.0).
    private var prevHeapUsedMb = -1L
    // Cached heap ratio for submitMesh (v1.84.0):
    // Runtime reads per submission were JNI on the
    // GL thread up to budget.submits times a frame;
    // refreshed once a second in diagTick.
    @Volatile private var heapRatioCache = 0f
    private var heapRatioAtMs = 0L
    private var gcHintAtMs = 0L
    private var cntGcHints = 0
    // Snapshot copy counters from mesh workers
    // (v1.84.0): bytes, worst single copy, retries.
    private val cntSnapBytesK =
        java.util.concurrent.atomic.AtomicLong(0)
    private val cntSnapMaxUs =
        java.util.concurrent.atomic.AtomicLong(0)
    private val cntSnapRetry =
        java.util.concurrent.atomic.AtomicInteger(0)
    // Upload calibration counters (v1.84.0).
    private var cntUploadUs = 0L
    // Packed-format counters (v1.85.0): fallback
    // uploads this second, VAO binds last frame.
    private var cntPackedFallback = 0
    private var cntVaoBinds = 0
    private var lastVaoBinds = 0
    // Crash-guard counters (v1.85.0): guard hits
    // this second and resident GPU mesh bytes
    // (packed groups exact, float bands by face
    // account), maintained on swap/delete.
    private var cntGuardHits = 0
    // Beyond-detail meshes culled by fog/frustum
    // before far arbitration this second (v1.90.0):
    // each one is a farChunks hash lookup saved.
    private var cntCullFarSkip = 0
    private var gpuMeshBytes = 0L
    private var cntUpSliceMax = 0
    private var cntScanPasses = 0
    private var texDiagCounter = 0
    private var lastTexReadUs = 0L
    // Scan backoff state (v1.84.0).
    private var missingScanBackoffMs =
        ChunkPipeline.SCAN_COOLDOWN_MS
    private var farScanBackoffMs =
        ChunkPipeline.SCAN_COOLDOWN_MS
    // Pending-upload bucket-sort scratch (v1.84.0):
    // reused, grown on demand, no per-sort lambda or
    // comparator distance recomputation.
    private var pendingSortScratch =
        arrayOfNulls<MeshResult>(64)
    private var pendingKeyScratch = IntArray(64)
    private val pendingBucketOffsets = IntArray(129)
    private val pendingBucketCursor = IntArray(128)
    // Far simplified terrain (v1.16.0): low-priority background
    // heightfields beyond the full-detail radius.
    private class FarResult(
        val world: World, val token: Long, val cx: Int, val cz: Int,
        val data: FarTerrain.FarMeshData, val step: Int
    )
    private val farChunks = HashMap<Long, FarMesh>()
    private val farResults = ConcurrentLinkedQueue<FarResult>()
    // Far in-flight cap (v3.9.0): 24 -> 32 so the
    // placeholder cover keeps up while first meshes
    // wait for neighbours; diagTick lowers the limit
    // to 12 under critical heap pressure. Far task
    // priority stays behind detail work.
    private val farGate = ChunkTaskGate(32)
    private var farCenterX = Int.MIN_VALUE
    private var farCenterZ = Int.MIN_VALUE
    private var farRadius = -1
    private var farDetail = -1
    private var farCandidates: IntArray = IntArray(0)
    /** Structure light cache per chunk (v1.16.0). */
    private val structureLightCache = HashMap<Long, List<FloatArray>>()
    // Kept-verdict scratch (v1.93.0): collectTorches
    // judged every structure light twice per mesh
    // submission (count pass + fill pass, each a
    // chunk-loaded lookup plus a world get). GL
    // thread only, grown on demand, verdicts are
    // rewritten for the whole list every call.
    private var structureKeptScratch = BooleanArray(128)
    private val genGate = ChunkTaskGate(
        ChunkPipeline.MAX_GENERATING,
        ChunkPipeline.HOT_GATE_RESERVE
    )
    private val meshGate = ChunkTaskGate(
        ChunkPipeline.MAX_MESHING,
        ChunkPipeline.HOT_GATE_RESERVE
    )
    /** Chunks edited again while a mesh build was already running. */
    private val meshDirtyAgain = HashSet<Long>()
    /** Bumped on world switch; stale background results are discarded. */
    @Volatile private var worldToken = 0L
    private var missingCache: IntArray = IntArray(0)
    /** Missing-scan cursor + pass flag (v1.52.0). */
    private var missingScanCursor = 0
    private var missingCycleSubmitted = false
    // Heading at the last missing-scan reset
    // (v5.6.0): a swing against it rescans.
    private var scanHeadingX = 0f
    private var scanHeadingZ = 0f
    private var scanHeadingValid = false
    private var lastYawForRate = Float.NaN
    private var lastYawAtMs = 0L
    private var yawRateNow = 0f
    private var missingCenterX = Int.MIN_VALUE
    private var missingCenterZ = Int.MIN_VALUE
    private var missingRadius = -1

    /**
     * World switched (called from the UI thread): only flag it here.
     * The GL thread performs the reset at the next frame start —
     * clearing chunks/drops/monsters from the UI thread while the GL
     * thread iterated them was the start-game crash (v1.13.0).
     */
    @Volatile private var pendingReset = false

    fun markAllDirty() {
        worldToken++
        pendingReset = true
        // World entry re-uploads the atlas (v1.75.0): exit /
        // re-enter and new-world paths must never inherit a
        // transparent or parameter-corrupted atlas image.
        atlasWorldEntryPending = true
    }

    /** GL-thread world reset: frees VBOs instead of leaking them. */
    private fun applyPendingReset() {
        if (!pendingReset) return
        pendingReset = false
        synchronized(dirty) { dirty.clear() }
        for ((_, mesh) in chunks) deleteMeshBuffers(mesh)
        chunks.clear()
        chunkSnapshotDirty = true
        for (d in drops) recycleDrop(d)
        drops.clear()
        flowQueue.clear()
        flowQueued.clear()
        lavaQueue.clear()
        lavaQueued.clear()
        flowBudget = 0
        lavaBudget = 0
        monsters.clear()
        animals.clear()
        villagers.clear()
        spawnedVillages.clear()
        fishing.cancel()
        weather.reset()
        state.weatherKind = 0
        onRainLevel?.invoke(0f)
        genResults.clear()
        genScratch.clear()
        meshResults.clear()
        urgentMeshResults.clear()
        // Far terrain + structure lights are per-world: clearing them
        // here stops the old world's horizon/lights showing through
        // after a world or dimension switch.
        for ((_, far) in farChunks) {
            deleteFarBuffers(far)
        }
        farChunks.clear()
        farSnapshotDirty = true
        farResults.clear()
        farGate.clear()
        farCenterX = Int.MIN_VALUE
        unloadCenterX = Int.MIN_VALUE
        missingScanCooldownUntilMs = 0L
        farScanCooldownUntilMs = 0L
        // Minimap colours are per-world too (v1.27.0): without
        // this the old world's map showed until the player
        // moved, making a new world look like the old map.
        minimapSampleX = Int.MIN_VALUE
        minimapSampleZ = Int.MIN_VALUE
        minimapTimer = 0f
        minimapRow = Minimap.SIZE
        minimapColors.fill(0)
        structureLightCache.clear()
        portalCooldown = 3f
        pendingMeshUploads.clear()
        pendingMeshKeys.clear()
        neighbourRemeshDue.clear()
        meshWaitDue.clear()
        meshWaitEarliestMs = Long.MAX_VALUE
        neighbourEarliestDueMs = Long.MAX_VALUE
        unloadQueueCount = 0
        unloadQueueAt = 0
        farUnloadQueueCount = 0
        farUnloadQueueAt = 0
        genGate.clear()
        meshGate.clear()
        synchronized(meshDirtyAgain) { meshDirtyAgain.clear() }
        missingCenterX = Int.MIN_VALUE
        // Name plates are per-session GL textures: free them on
        // world switch instead of leaking ids (v1.22.0 audit).
        for ((_, cached) in nameTextures) {
            if (cached.second != 0) {
                glIdScratch[0] = cached.second
                GLES30.glDeleteTextures(1, glIdScratch, 0)
            }
        }
        nameTextures.clear()
        remotePhase.clear()
        remotePrev.clear()
        pressedPlates.clear()
        // Minecarts (v1.27.0): a world load replaces the cart set
        // from the save; other resets (dimension, lighting) keep
        // carts, each tagged with its dimension. Riding never
        // survives a reset.
        ride.forceDismount()
        state.ridingCart = false
        state.cartSpeed = 0f
        val pendingCarts = pendingCartsText
        if (pendingCarts != null) {
            pendingCartsText = null
            carts.clear()
            carts.addAll(Rail.decodeCarts(pendingCarts))
            nextCartId = (carts.maxOfOrNull { it.id } ?: 0) + 1
            refreshCartSnapshot()
        }
        // Index-buffer reconciliation (v1.79.0): world
        // reset just deleted every VAO/VBO. If the shared
        // EBO name no longer names a buffer, forget it so
        // the next upload rebuilds instead of binding a
        // dead name into every new VAO.
        if (quadIbo != 0 && !GLES30.glIsBuffer(quadIbo)) {
            DiagLog.add(
                "texevent quadIbo dead after reset id=" +
                    quadIbo + " faces=" + quadIboFaces +
                    ", will rebuild"
            )
            quadIbo = 0
            quadIboFaces = 0
        }
    }

    fun markDirtyAt(x: Int, z: Int) {
        synchronized(dirty) {
            // CHUNK is 16: shifts/masks (v1.41.0).
            val cx = x shr 4
            val cz = z shr 4
            dirty.add(key(cx, cz))
            if ((x and 15) == 0) dirty.add(key(cx - 1, cz))
            if ((x and 15) == 15) dirty.add(key(cx + 1, cz))
            if ((z and 15) == 0) dirty.add(key(cx, cz - 1))
            if ((z and 15) == 15) dirty.add(key(cx, cz + 1))
        }
    }

    /** Torch light reaches into neighbouring chunks: rebuild all nine. */
    private fun markDirtyAround(x: Int, z: Int) {
        synchronized(dirty) {
            val cx = x shr 4
            val cz = z shr 4
            for (dz in -1..1) for (dx in -1..1) {
                dirty.add(key(cx + dx, cz + dz))
            }
        }
    }


    /**
     * Remesh scope for one block edit under true
     * lighting (v4.0.0): emissive blocks light the whole
     * 3x3 ring, opaque edits near a border reshape the
     * neighbour's sky/block falloff, everything else
     * keeps the cheap single-chunk scope.
     */
    private fun markDirtyForLight(x: Int, z: Int, block: Int) {
        val nearBorder = (x and 15) < 4 || (x and 15) > 11 ||
            (z and 15) < 4 || (z and 15) > 11
        if (Lighting.emission(block) > 0 ||
            (state.lightingIndex > 0 && nearBorder &&
                Lighting.isOpaque(block))
        ) {
            markDirtyAround(x, z)
        } else {
            markDirtyAt(x, z)
        }
    }

    /**
     * Neighbour masks for the first-mesh wait
     * (v3.9.0): packed loadedMask | inCircleMask<<4,
     * bit per side W/E/N/S. In-circle judges the
     * neighbour offset against the stream circle,
     * so ring-edge chunks never wait for a neighbour
     * that will not generate.
     */
    private fun neighbourMasks(
        w: World, cx: Int, cz: Int
    ): Int {
        var loaded = 0
        var inCircle = 0
        // W, E, N, S offsets.
        val dxs = Perf.NEIGHBOUR_DX
        val dzs = Perf.NEIGHBOUR_DZ
        for (side in 0..3) {
            val nx = cx + dxs[side]
            val nz = cz + dzs[side]
            if (w.isChunkLoaded(nx, nz)) {
                loaded = loaded or (1 shl side)
            }
            if (ChunkPipeline.inStreamCircle(
                    nx - streamCenterX,
                    nz - streamCenterZ,
                    streamRadius
                )
            ) {
                inCircle = inCircle or (1 shl side)
            }
        }
        return loaded or (inCircle shl 4)
    }

    /** Defer a first mesh until neighbours land. */
    private fun deferMeshWait(k: Long, nowMs: Long) {
        if (meshWaitDue.put(
                k, nowMs + ChunkPipeline.MESH_WAIT_MS
            ) == null
        ) {
            cntMeshWait++
        }
        val due = meshWaitDue[k] ?: return
        if (due < meshWaitEarliestMs) {
            meshWaitEarliestMs = due
        }
    }

    /**
     * A chunk just installed (v3.9.0): any waiting
     * neighbour whose in-circle neighbours are now
     * all present is pulled due immediately, so the
     * wait costs no extra frame once the ring closes.
     */
    private fun pullMeshWaitNeighbours(
        w: World, cx: Int, cz: Int, nowMs: Long
    ) {
        if (meshWaitDue.isEmpty()) return
        val dxs = Perf.NEIGHBOUR_DX
        val dzs = Perf.NEIGHBOUR_DZ
        for (side in 0..3) {
            val nx = cx + dxs[side]
            val nz = cz + dzs[side]
            val k = key(nx, nz)
            if (k !in meshWaitDue) continue
            val masks = neighbourMasks(w, nx, nz)
            val dist = ChunkPipeline.distance(
                nx, nz, streamCenterX, streamCenterZ
            )
            if (!ChunkPipeline.meshShouldWait(
                    dist, urgent = false,
                    loadedMask = masks and 0xF,
                    inCircleMask = (masks shr 4) and 0xF,
                    waitedMs = 0L,
                    hot = ChunkPipeline.isHot(
                        dist,
                        aheadDot(
                            nx - streamCenterX,
                            nz - streamCenterZ
                        )
                    )
                )
            ) {
                meshWaitDue[k] = nowMs
                if (nowMs < meshWaitEarliestMs) {
                    meshWaitEarliestMs = nowMs
                }
            }
        }
    }


    /**
     * Border-hash skip (v3.9.0): true when the
     * installed chunk's touching plane iscell-for-cell
     * identical to the plane this mesh's snapshot
     * captured, so its border faces are already
     * right. [neighbourIndex] is the offset index
     * in markMeshedNeighboursDirty (0=E mesh,
     * 1=W mesh, 2=S mesh, 3=N mesh). A mesh still
     * building, a missing hash, or any difference
     * returns false and the old remesh path runs.
     */
    private fun borderHashUnchanged(
        mesh: ChunkMesh, meshKey: Long,
        installedCx: Int, installedCz: Int,
        neighbourIndex: Int
    ): Boolean {
        val hashes = mesh.borderHashes ?: return false
        if (meshGate.isInFlight(meshKey)) return false
        // Mesh side facing the installed chunk, and
        // the installed plane side facing the mesh.
        val meshSide: Int
        val planeSide: Int
        when (neighbourIndex) {
            0 -> {
                meshSide = ChunkPipeline.SIDE_WEST
                planeSide = ChunkPipeline.SIDE_EAST
            }
            1 -> {
                meshSide = ChunkPipeline.SIDE_EAST
                planeSide = ChunkPipeline.SIDE_WEST
            }
            2 -> {
                meshSide = ChunkPipeline.SIDE_NORTH
                planeSide = ChunkPipeline.SIDE_SOUTH
            }
            else -> {
                meshSide = ChunkPipeline.SIDE_SOUTH
                planeSide = ChunkPipeline.SIDE_NORTH
            }
        }
        val live = state.world.borderPlaneHash(
            installedCx, installedCz, planeSide,
            mesh.snapshotTopY
        ) ?: return false
        if (live != hashes[meshSide]) return false
        cntBorderSkip++
        return true
    }

    /**
     * Remesh meshed neighbours of ([cx], [cz]) whose
     * border faces were culled against the previously
     * missing chunk. Coalesced (v1.81.0, v1.80 log
     * duplicate uploads): near neighbours dirty at
     * once, farther ones go into the due table and a
     * burst of installs around them costs one remesh
     * after the window instead of one per install.
     */
    private fun markMeshedNeighboursDirty(cx: Int, cz: Int) {
        val nowMs = System.currentTimeMillis()
        // Only neighbours whose mesh snapshot predates
        // this install can have border faces culled
        // against the previously missing chunk
        // (v1.86.0). The old shape remeshed every
        // meshed neighbour on every install, so a
        // loading ring rebuilt each chunk several
        // times (device log: repeated meshUpload with
        // dupSkip/coalesced near zero, because each
        // remesh was a fresh submit, not a duplicate).
        // A neighbour still building is covered by
        // meshDirtyAgain via submitMesh's in-flight
        // path, so it is marked too; a neighbour
        // whose snapshot is newer already saw this
        // chunk's data and needs nothing.
        val offsets = Perf.MESHED_NEIGHBOUR_OFFSETS
        var i = 0
        while (i < offsets.size) {
            val nx = cx + offsets[i]
            val nz = cz + offsets[i + 1]
            val k = key(nx, nz)
            val mesh = chunks[k]
            if (mesh != null &&
                (mesh.drawable || mesh.meshedEmpty) &&
                (mesh.snapshotAtMs < nowMs ||
                    meshGate.isInFlight(k)) &&
                !borderHashUnchanged(mesh, k, cx, cz, i / 2)
            ) {
                val dist = ChunkPipeline.distance(
                    nx, nz, streamCenterX, streamCenterZ
                )
                val due = ChunkPipeline.neighbourRemeshDue(
                    nowMs, dist,
                    hot = ChunkPipeline.isHot(
                        dist,
                        aheadDot(
                            nx - streamCenterX,
                            nz - streamCenterZ
                        )
                    )
                )
                if (due == 0L) {
                    synchronized(dirty) { dirty.add(k) }
                } else {
                    if (neighbourRemeshDue.put(k, due) != null) {
                        cntCoalesced++
                    }
                    if (due < neighbourEarliestDueMs) {
                        neighbourEarliestDueMs = due
                    }
                }
            }
            i += 2
        }
    }

    private fun key(cx: Int, cz: Int): Long =
        (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        program = buildProgram(VERT, FRAG, "far")
        programLink = linkStatus(program)
        if (programLink != 1) {
            // Same silent no-op trap as the chunk program
            // (v1.78.0), on the far program (v1.79.0):
            // retry with the plain fragment variant.
            DiagLog.add(
                "texevent farProgram link failed, " +
                    "retrying simple shader"
            )
            program = buildProgram(VERT, FRAG_SIMPLE, "far-simple")
            programLink = linkStatus(program)
        }
        chunkProgram = buildProgram(VERT_CHUNK, FRAG_CHUNK, "chunk")
        chunkProgramLink = linkStatus(chunkProgram)
        chunkProgramSimple = false
        if (chunkProgramLink != 1) {
            // The gradient-sampling chunk shader failed to
            // build on this driver (v1.78.0): an unlinked
            // program makes every chunk draw a no-op and the
            // opaque grey fallback never executes, which is
            // exactly a transparent world with live counters.
            // Retry with the plain-sampling variant.
            DiagLog.add(
                "texevent chunkProgram link failed, " +
                    "retrying simple shader"
            )
            chunkProgram = buildProgram(
                VERT_CHUNK, FRAG_CHUNK_SIMPLE, "chunk-simple"
            )
            chunkProgramLink = linkStatus(chunkProgram)
            chunkProgramSimple = true
        }
        if (chunkProgramLink != 1) {
            // Last resort (v4.0.1): a fragment shader
            // with no shadow sampler, no uCam and no
            // fine-tier block. Losing shadows beats
            // losing the world: an unlinked chunk
            // program draws nothing while counters
            // and frame rate look healthy.
            DiagLog.add(
                "texevent chunkProgram simple link " +
                    "failed, retrying safe shader"
            )
            chunkProgram = buildProgram(
                VERT_CHUNK, FRAG_CHUNK_SAFE, "chunk-safe"
            )
            chunkProgramLink = linkStatus(chunkProgram)
            chunkProgramSimple = true
        }
        // Packed chunk program (v1.85.0): uvec2 vertex
        // decode, same fragment shader as the float
        // chunk program (including the simple retry).
        // A link failure here only disables packing:
        // packBands still runs, but upload falls back
        // per chunk when this program is unusable.
        packedProgram = buildProgram(
            VERT_CHUNK_PACKED, FRAG_CHUNK, "chunk-packed"
        )
        packedProgramLink = linkStatus(packedProgram)
        if (packedProgramLink != 1) {
            DiagLog.add(
                "texevent packedProgram link failed, " +
                    "retrying simple shader"
            )
            packedProgram = buildProgram(
                VERT_CHUNK_PACKED, FRAG_CHUNK_SIMPLE,
                "chunk-packed-simple"
            )
            packedProgramLink = linkStatus(packedProgram)
        }
        if (packedProgramLink != 1) {
            DiagLog.add(
                "texevent packedProgram simple link " +
                    "failed, retrying safe shader"
            )
            packedProgram = buildProgram(
                VERT_CHUNK_PACKED, FRAG_CHUNK_SAFE,
                "chunk-packed-safe"
            )
            packedProgramLink = linkStatus(packedProgram)
        }
        depthProgram = buildProgram(VERT_DEPTH, FRAG_DEPTH, "depth")
        depthProgramLink = linkStatus(depthProgram)
        depthPackedProgram = buildProgram(
            VERT_DEPTH_PACKED, FRAG_DEPTH, "depth-packed"
        )
        depthPackedProgramLink = linkStatus(depthPackedProgram)
        // Shadow FBO/texture belong to the old context
        // generation; drop the ids without deleting and
        // recreate lazily on the next fine-tier frame.
        shadowFbo = 0
        shadowTex = 0
        shadowFailed = false
        lineProgram = buildProgram(LINE_VERT, LINE_FRAG, "line")
        uTex = GLES30.glGetUniformLocation(program, "uTex")
        uMvp = GLES30.glGetUniformLocation(program, "uMvp")
        uBright = GLES30.glGetUniformLocation(program, "uBright")
        uFogColor = GLES30.glGetUniformLocation(program, "uFogColor")
        uFogDensity = GLES30.glGetUniformLocation(program, "uFogDensity")
        uFogStart = GLES30.glGetUniformLocation(program, "uFogStart")
        uFogEnd = GLES30.glGetUniformLocation(program, "uFogEnd")
        uTime = GLES30.glGetUniformLocation(program, "uTime")
        uQuality = GLES30.glGetUniformLocation(program, "uQuality")
        uSunTint = GLES30.glGetUniformLocation(program, "uSunTint")
        uChunkFade = GLES30.glGetUniformLocation(program, "uChunkFade")
        uOpaqueFallback = GLES30.glGetUniformLocation(
            program, "uOpaqueFallback"
        )
        uCam = GLES30.glGetUniformLocation(program, "uCam")
        aPosLoc = GLES30.glGetAttribLocation(program, "aPos")
        aUvLoc = GLES30.glGetAttribLocation(program, "aUv")
        aShadeLoc = GLES30.glGetAttribLocation(program, "aShade")
        cuTex = GLES30.glGetUniformLocation(chunkProgram, "uTex")
        cuMvp = GLES30.glGetUniformLocation(chunkProgram, "uMvp")
        cuBright = GLES30.glGetUniformLocation(chunkProgram, "uBright")
        cuFogColor =
            GLES30.glGetUniformLocation(chunkProgram, "uFogColor")
        cuFogDensity =
            GLES30.glGetUniformLocation(chunkProgram, "uFogDensity")
        cuFogStart =
            GLES30.glGetUniformLocation(chunkProgram, "uFogStart")
        cuFogEnd = GLES30.glGetUniformLocation(chunkProgram, "uFogEnd")
        cuTime = GLES30.glGetUniformLocation(chunkProgram, "uTime")
        cuQuality =
            GLES30.glGetUniformLocation(chunkProgram, "uQuality")
        cuSunTint =
            GLES30.glGetUniformLocation(chunkProgram, "uSunTint")
        cuChunkFade =
            GLES30.glGetUniformLocation(chunkProgram, "uChunkFade")
        cuCam = GLES30.glGetUniformLocation(chunkProgram, "uCam")
        cuAtlas = GLES30.glGetUniformLocation(chunkProgram, "uAtlas")
        cuTileInset =
            GLES30.glGetUniformLocation(chunkProgram, "uTileInset")
        cuOpaqueFallback = GLES30.glGetUniformLocation(
            chunkProgram, "uOpaqueFallback"
        )
        aTileLoc = GLES30.glGetAttribLocation(chunkProgram, "aTile")
        // v1.9.0 fix: these were self-assignments, leaving both locations
        // at -1; every line/point draw (rain, drops, monsters, particles,
        // highlight) silently rendered with an identity MVP and alpha 0.
        lineUMvp = GLES30.glGetUniformLocation(lineProgram, "uMvp")
        uOrigin = GLES30.glGetUniformLocation(program, "uOrigin")
        cuOrigin = GLES30.glGetUniformLocation(chunkProgram, "uOrigin")
        puTex = GLES30.glGetUniformLocation(packedProgram, "uTex")
        puMvp = GLES30.glGetUniformLocation(packedProgram, "uMvp")
        puBright = GLES30.glGetUniformLocation(
            packedProgram, "uBright"
        )
        puFogColor = GLES30.glGetUniformLocation(
            packedProgram, "uFogColor"
        )
        puFogDensity = GLES30.glGetUniformLocation(
            packedProgram, "uFogDensity"
        )
        puFogStart = GLES30.glGetUniformLocation(
            packedProgram, "uFogStart"
        )
        puFogEnd = GLES30.glGetUniformLocation(
            packedProgram, "uFogEnd"
        )
        puTime = GLES30.glGetUniformLocation(packedProgram, "uTime")
        puQuality = GLES30.glGetUniformLocation(
            packedProgram, "uQuality"
        )
        puSunTint = GLES30.glGetUniformLocation(
            packedProgram, "uSunTint"
        )
        puChunkFade = GLES30.glGetUniformLocation(
            packedProgram, "uChunkFade"
        )
        puCam = GLES30.glGetUniformLocation(packedProgram, "uCam")
        puAtlas = GLES30.glGetUniformLocation(
            packedProgram, "uAtlas"
        )
        puTileInset = GLES30.glGetUniformLocation(
            packedProgram, "uTileInset"
        )
        puOpaqueFallback = GLES30.glGetUniformLocation(
            packedProgram, "uOpaqueFallback"
        )
        puOrigin = GLES30.glGetUniformLocation(
            packedProgram, "uOrigin"
        )
        puBandBaseY = GLES30.glGetUniformLocation(
            packedProgram, "uBandBaseY"
        )
        cuShadowMap = GLES30.glGetUniformLocation(
            chunkProgram, "uShadowMap"
        )
        cuLightMvp = GLES30.glGetUniformLocation(
            chunkProgram, "uLightMvp"
        )
        cuShadowStrength = GLES30.glGetUniformLocation(
            chunkProgram, "uShadowStrength"
        )
        cuSunDir = GLES30.glGetUniformLocation(
            chunkProgram, "uSunDir"
        )
        cuSkyColor = GLES30.glGetUniformLocation(
            chunkProgram, "uSkyColor"
        )
        puShadowMap = GLES30.glGetUniformLocation(
            packedProgram, "uShadowMap"
        )
        puLightMvp = GLES30.glGetUniformLocation(
            packedProgram, "uLightMvp"
        )
        puShadowStrength = GLES30.glGetUniformLocation(
            packedProgram, "uShadowStrength"
        )
        puSunDir = GLES30.glGetUniformLocation(
            packedProgram, "uSunDir"
        )
        puSkyColor = GLES30.glGetUniformLocation(
            packedProgram, "uSkyColor"
        )
        duMvp = GLES30.glGetUniformLocation(depthProgram, "uMvp")
        duOrigin = GLES30.glGetUniformLocation(
            depthProgram, "uOrigin"
        )
        dpuMvp = GLES30.glGetUniformLocation(
            depthPackedProgram, "uMvp"
        )
        dpuOrigin = GLES30.glGetUniformLocation(
            depthPackedProgram, "uOrigin"
        )
        dpuBandBaseY = GLES30.glGetUniformLocation(
            depthPackedProgram, "uBandBaseY"
        )
        lineUOrigin = GLES30.glGetUniformLocation(lineProgram, "uOrigin")
        lineUAlpha = GLES30.glGetUniformLocation(lineProgram, "uAlpha")
        lineAPos = GLES30.glGetAttribLocation(lineProgram, "aPos")
        lineAColor = GLES30.glGetAttribLocation(lineProgram, "aColor")
        // Critical uniform locations (v1.79.0): a -1 here
        // means writes silently vanish; for cuAtlas the
        // shader then divides by the default 0 and every
        // chunk uv goes NaN. Name the missing ones.
        val missing = StringBuilder()
        if (uTex < 0) missing.append(" uTex")
        if (uMvp < 0) missing.append(" uMvp")
        if (cuTex < 0) missing.append(" cuTex")
        if (cuMvp < 0) missing.append(" cuMvp")
        if (cuAtlas < 0) missing.append(" cuAtlas")
        if (cuTileInset < 0) missing.append(" cuTileInset")
        if (lineUMvp < 0) missing.append(" lineUMvp")
        if (missing.isNotEmpty()) {
            DiagLog.add(
                "texevent missing uniform locations:" + missing
            )
        }
        surfaceGen++
        DiagLog.add(
            "texevent surface gen=" + surfaceGen +
                " prog=" + program + "/" + programLink +
                " chunkProg=" + chunkProgram + "/" +
                chunkProgramLink +
                " simple=" + if (chunkProgramSimple) 1 else 0
        )
        // Name-plate handles belong to the old surface
        // generation (v1.75.0): drop them without deleting,
        // the context may be new and the ids may now name
        // the atlas or other live textures.
        nameTextures.clear()
        textureId = uploadTexture()
        atlasUploadReason = "surface"
        uploadedStyleVersion = Textures.styleVersion
        uploadedSurfaceGen = surfaceGen
        atlasWorldEntryPending = false
        NativeUi.initOnGlThread(textureId)
        // Surface recreated: old VBO ids are dead. Drop mesh records;
        // streaming remeshes loaded chunks in the background.
        chunks.clear()
        gpuMeshBytes = 0L
        deepDeferredChunks = 0
        deepDeferredFacesResident = 0L
        farChunks.clear()
        chunkSnapshotDirty = true
        farSnapshotDirty = true
        quadIbo = 0
        quadIboFaces = 0
        // Old context generation: retired EBO names are
        // meaningless here and may collide with live
        // objects, so drop the list without deleting.
        retiredIbos.clear()
        unloadCenterX = Int.MIN_VALUE
        missingScanCooldownUntilMs = 0L
        farScanCooldownUntilMs = 0L
        pendingMeshUploads.clear()
        pendingMeshKeys.clear()
        neighbourRemeshDue.clear()
        meshWaitDue.clear()
        meshWaitEarliestMs = Long.MAX_VALUE
        neighbourEarliestDueMs = Long.MAX_VALUE
        unloadQueueCount = 0
        unloadQueueAt = 0
        farUnloadQueueCount = 0
        farUnloadQueueAt = 0
        genResults.clear()
        genScratch.clear()
        meshResults.clear()
        urgentMeshResults.clear()
        farResults.clear()
        genGate.clear()
        meshGate.clear()
        farGate.clear()
        farCenterX = Int.MIN_VALUE
        synchronized(meshDirtyAgain) { meshDirtyAgain.clear() }
        synchronized(dirty) { dirty.clear() }
        missingCenterX = Int.MIN_VALUE
        lastNs = 0L
    }

    private var surfaceAspect = 1f
    private var surfaceWidth = 0
    private var surfaceHeight = 0

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
        GLES30.glViewport(0, 0, width, height)
        val aspect = GlWorldState.sanitizeAspect(width, height)
        surfaceAspect = aspect
        Matrix.perspectiveM(
            proj, 0, 72f, aspect, 0.1f,
            ChunkPipeline.farPlane(state.viewChunks)
        )
        // Native UI coordinates are view pixels; with render-resolution
        // scaling the surface is smaller but the UI space must not move.
        val uiW = if (state.uiWidth > 0) state.uiWidth else width
        val uiH = if (state.uiHeight > 0) state.uiHeight else height
        NativeUi.resize(uiW, uiH, state.uiDensity)
    }

    private var consecutiveFrameErrors = 0

    override fun onDrawFrame(gl: GL10?) {
        // Hotfix guard (v1.19.0): one bad frame must never flash-crash
        // the whole app. Log it, skip the frame, and after repeated
        // failures degrade (native meshing + native UI off) and keep
        // running on the Kotlin paths.
        try {
            drawFrame(gl)
            consecutiveFrameErrors = 0
        } catch (e: Throwable) {
            consecutiveFrameErrors++
            if (consecutiveFrameErrors == 1 ||
                consecutiveFrameErrors % 120 == 0
            ) {
                try {
                    onFrameError?.invoke(e)
                } catch (ignored: Throwable) {
                    // Reporting must never crash either.
                }
            }
            if (consecutiveFrameErrors == 120) {
                state.nativeMeshing = false
                NativeUi.disable()
            }
        }
    }

    /**
     * Re-assert the world-draw GL state (v1.74.0): preview,
     * HUD, panels and surface recreates share this context,
     * and the device log showed draws issued with the world
     * invisible in game while the menu preview was fine.
     * Cheap fixed calls once per frame; the contract values
     * live in [GlWorldState] and are unit tested.
     */
    private fun resetGlWorldState() {
        if (surfaceWidth > 0 && surfaceHeight > 0) {
            GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        }
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_RASTERIZER_DISCARD)
        GLES30.glDisable(GLES30.GL_STENCIL_TEST)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glDisable(GLES30.GL_SAMPLE_ALPHA_TO_COVERAGE)
        GLES30.glDepthRangef(0f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
        GLES30.glColorMask(true, true, true, true)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        // A sampler object bound to unit 0 would override
        // the atlas parameters wholesale (v1.79.0); the
        // world passes never use one, so clear it.
        GLES30.glBindSampler(0, 0)
        GLES30.glFrontFace(GLES30.GL_CCW)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun drawFrame(gl: GL10?) {
        // Frame pacing for the settings cap. The surface itself is vsync
        // driven (high-refresh mode requested by the activity); this only
        // holds back frames when a lower cap is chosen.
        if (lastFrameStartNs != 0L && state.fpsCap > 0) {
            val elapsedMs = (System.nanoTime() - lastFrameStartNs) / 1e6f
            val sleepMs = Perf.paceSleepMs(state.fpsCap, elapsedMs)
            if (sleepMs > 0) {
                try {
                    Thread.sleep(sleepMs)
                } catch (e: InterruptedException) {
                    // Next frame proceeds immediately.
                }
            }
        }
        applyPendingReset()
        if (AtlasTextureState.needsUpload(
                surfaceGen, uploadedSurfaceGen,
                Textures.styleVersion, uploadedStyleVersion,
                textureId, atlasWorldEntryPending
            )
        ) {
            // Atlas lifecycle (v1.75.0): art-style swap, world
            // entry and surface recreate all re-upload the
            // image AND re-assert parameters/mipmaps into the
            // same handle the native UI shares. A missing
            // handle is recreated instead of drawing with 0.
            atlasUploadReason = when {
                textureId == 0 -> "no-handle"
                atlasWorldEntryPending -> "world-entry"
                surfaceGen != uploadedSurfaceGen -> "surface"
                else -> "style"
            }
            if (textureId == 0) {
                textureId = uploadTexture()
                NativeUi.initOnGlThread(textureId)
            } else {
                uploadAtlasImage(textureId)
            }
            DiagLog.add(
                "texevent atlas re-upload reason=" +
                    atlasUploadReason + " id=" + textureId +
                    " style=" + Textures.style + "/" +
                    Textures.styleVersion + " surf=" + surfaceGen
            )
            uploadedStyleVersion = Textures.styleVersion
            uploadedSurfaceGen = surfaceGen
            atlasWorldEntryPending = false
        }
        lastFrameStartNs = System.nanoTime()
        val now = System.nanoTime()
        var dt = if (lastNs == 0L) 0.016f else (now - lastNs) / 1e9f
        lastNs = now
        dt = dt.coerceIn(0.001f, 0.05f)
        // Real rendered FPS (v1.13.0): count drawn frames over a
        // 500ms window. The old 1/dt EMA inflated past the cap
        // (201 shown at a 144 cap) whenever dt hit its 1ms floor.
        if (fpsWindowStartNs == 0L) fpsWindowStartNs = now
        fpsWindowFrames++
        val windowNs = now - fpsWindowStartNs
        if (windowNs >= 500_000_000L) {
            state.fps = fpsWindowFrames * 1e9f / windowNs
            fpsWindowStartNs = now
            fpsWindowFrames = 0
        }

        phaseStartNs = System.nanoTime()
        if (state.playing && !state.frozen) {
            tick(dt)
        } else if (!state.playing) {
            menuAngle += dt * 0.05f
            state.timeOfDay = 0.12f
        }
        phaseUpdateNs = System.nanoTime() - phaseStartNs
        phaseStartNs = System.nanoTime()
        streamChunks()
        phaseStreamNs = System.nanoTime() - phaseStartNs
        phaseStartNs = System.nanoTime()
        if (!state.frozen) {
            updateParticles(dt)
            if (state.playing) {
                tickDrops(dt)
                shedTimer -= dt
                if (shedTimer <= 0f) {
                    shedTimer = Plants.SHED_INTERVAL
                    shedLeaves()
                }
            }
        }

        val sky = skyColor()
        // Underwater view (v1.24.0): eyes below the surface get
        // deep-blue fog with a short view distance instead of the
        // sky-coloured fog that made water look like solid blocks.
        val eyeBlock = state.world.get(
            floor(state.pxD).toInt(), floor(state.eyeY()).toInt(),
            floor(state.pzD).toInt()
        )
        val eyeInWater = state.playing && WaterFlow.isWater(eyeBlock)
        val eyeInLava = state.playing && Fluid.isLava(eyeBlock)
        resetGlWorldState()
        if (eyeInLava) {
            GLES30.glClearColor(0.45f, 0.12f, 0.02f, 1f)
        } else if (eyeInWater) {
            GLES30.glClearColor(0.05f, 0.22f, 0.42f, 1f)
        } else {
            GLES30.glClearColor(sky[0], sky[1], sky[2], 1f)
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        setupCamera()
        // Far plane follows the view-distance setting (v1.16.0).
        // Riding speed feel (v1.27.0): the view widens a little
        // with cart speed, back to normal on foot.
        val fov = GlWorldState.sanitizeFov(
            state.ridingCart, state.cartSpeed
        )
        Matrix.perspectiveM(
            proj, 0, fov, surfaceAspect, 0.1f,
            ChunkPipeline.farPlane(state.viewChunks)
        )
        Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)
        if (!GlWorldState.matrixFinite(mvp)) {
            // Non-finite MVP (v1.79.0): every vertex clips
            // away, draw counters still rise and no
            // fragment fallback can fire. Rebuild from a
            // known-good spawn-orbit camera and log it.
            mvpFallbacks++
            if (mvpFallbacks == 1 || mvpFallbacks % 600 == 0) {
                DiagLog.add(
                    "texevent non-finite MVP, fallback camera" +
                        " count=" + mvpFallbacks +
                        " px=" + state.px + " py=" + state.py +
                        " pz=" + state.pz
                )
            }
            val cx = state.world.spawnX()
            val cz = state.world.spawnZ()
            Matrix.setLookAtM(
                view, 0, cx + 42f, 34f, cz, cx, 18f, cz,
                0f, 1f, 0f
            )
            Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)
        }
        drawSkyObjects(dt)

        // World uniforms go to both textured programs (v1.29.0):
        // [program] draws far terrain / drops / name plates with
        // atlas UVs, [chunkProgram] draws chunk bands with
        // tile-local UVs. Same values, same look.
        val bright = brightness()
        val fogR = if (eyeInLava) 0.45f else if (eyeInWater) 0.05f else sky[0]
        val fogG = if (eyeInLava) 0.12f else if (eyeInWater) 0.22f else sky[1]
        val fogB = if (eyeInLava) 0.02f else if (eyeInWater) 0.42f else sky[2]
        val viewRadius = state.viewChunks.coerceIn(
            ChunkPipeline.MIN_VIEW_CHUNKS, ChunkPipeline.MAX_VIEW_CHUNKS
        )
        val fogDensity = if (eyeInLava) {
            0.09f
        } else if (eyeInWater) {
            0.055f
        } else {
            (0.030f / (viewRadius + 4f))
                .coerceIn(0.0008f, 0.006f) + weather.fogBonus() +
                if (state.world.isDimension) 0.0016f else 0f
        }
        // Fog window synced to view distance (v1.16.0) hides the
        // ungenerated ring beyond the loaded edge at any setting.
        val weatherShrink = weather.fogShrink()
        val fogStart = AtlasTextureState.fogStart(
            if (eyeInWater || eyeInLava) {
                4f
            } else {
                ChunkPipeline.fogStart(viewRadius) * weatherShrink
            }
        )
        val fogEnd = AtlasTextureState.fogEnd(
            fogStart,
            if (eyeInLava) {
                14f
            } else if (eyeInWater) {
                26f
            } else {
                ChunkPipeline.fogEnd(viewRadius) * weatherShrink
            }
        )
        // Fog square once per frame (v1.80.0): the
        // cull loops re-squared it per mesh. Zero when
        // fogEnd <= 0 keeps fogCulledSq identical to
        // the old per-mesh fogCulled verdict.
        val fogEndSq = if (fogEnd > 0f) fogEnd * fogEnd else 0f
        val timeSec =
            (System.nanoTime() / 1_000_000_000.0 % 3600.0).toFloat()
        val eye = cameraPos()
        // Lighting quality (v1.24.0): shader extras only; AO is
        // baked at mesh time. Sun tint warms dawn/dusk, cools night.
        val quality = state.lightingIndex.toFloat()
        var sunR = 1f
        var sunG = 1f
        var sunB = 1f
        if (state.lightingIndex != 0 && !state.world.isDimension) {
            val sunH = sunSin()
            val dawn = max(0f, 1f - abs(sunH) * 3.2f)
            val night = max(0f, -sunH)
            val k = if (state.lightingIndex >= 2) 1f else 0.55f
            // Slight neutral warmth at noon (1.03/1.01/0.98),
            // stronger only near dawn/dusk, cool at night.
            val noon = max(0f, sunH)
            sunR = 1f + noon * 0.03f + dawn * 0.15f * k -
                night * 0.10f * k
            sunG = 1f + noon * 0.01f + dawn * 0.04f * k -
                night * 0.04f * k
            sunB = 1f - noon * 0.02f - dawn * 0.13f * k +
                night * 0.10f * k
        }
        // Fine-tier sun shadow (v4.0.0): strength follows
        // sun height and weather; direction matches the
        // sun billboard. Zero strength skips the depth
        // pass entirely (night, dimension, overcast).
        var shadowStrength = 0f
        var sunDirX = 0f
        var sunDirY = 1f
        var sunDirZ = 0f
        if (state.lightingIndex >= 2 &&
            !state.world.isDimension && !eyeInWater &&
            !eyeInLava
        ) {
            shadowStrength = Lighting.shadowStrength(
                sunSin(), weather.skyDim()
            )
            val sx = sunCos() * 0.55f
            val sy = sunSin()
            val sz = -0.62f
            val inv = 1f / kotlin.math.sqrt(
                sx * sx + sy * sy + sz * sz
            )
            sunDirX = sx * inv
            sunDirY = sy * inv
            sunDirZ = sz * inv
        }
        // Texture binds once, after the horizon disc (v1.31.0);
        // no textured draw happens before that point.
        // True frustum culling (v1.16.0): MVP planes against each
        // chunk's bounding box. The old sphere test (radius 40,
        // centre at player height) kept almost everything, so the
        // GPU drew chunks behind and beside the camera every frame.
        Perf.frustumPlanes(mvp, frustumPlanes)
        refreshSnapshots()
        // Frame-local cull terms (v1.91.0): the resident
        // loop read three @Volatile fields and converted
        // the Double origin to Float eight times per
        // mesh (radius 26: ~6.7k volatile reads and
        // ~17.9k conversions a frame). The stream centre
        // and detail radius do not change mid-frame, so
        // one read each serves the whole cull and the
        // far loop below; verdicts are unchanged.
        val originXf = originX.toFloat()
        val originZf = originZ.toFloat()
        val cullCenterX = streamCenterX
        val cullCenterZ = streamCenterZ
        val cullDetail = detailRadius
        diagDrawCalls = 0
        cntVaoBinds = 0
        diagDrawnFaces = 0
        diagFogCulled = 0
        diagFrustumCulled = 0
        diagDeepCullFaces = 0
        visibleBandCount = 0
        visibleTransCount = 0
        for (mi in 0 until chunkSnapshotCount) {
            val mesh = chunkSnapshot[mi]!!
            if (mesh.opaqueCount == 0 && mesh.transCount == 0) continue
            // Distance once (v1.80.0): the arbitration
            // recomputed the same Chebyshev distance
            // inside fullDrawSkipped for every resident
            // mesh beyond detail, every frame.
            val meshDist = ChunkPipeline.distance(
                mesh.cx, mesh.cz, cullCenterX, cullCenterZ
            )
            // Far arbitration runs after the fog and
            // frustum culls below (v1.90.0, same order
            // as the far loop since v1.80.0): beyond
            // detail is a ring of meshes, and the ones
            // fog/frustum cull anyway used to pay a
            // farChunks hash lookup every frame first.
            // Draw verdicts are unchanged; the fog and
            // frustum counters now also count meshes
            // arbitration would have skipped.
            // Self-heal (v1.72.0): counts present but nothing
            // drawable means dead VAOs / failed upload; flag
            // a remesh immediately instead of showing void
            // (the far fallback covers this chunk meanwhile
            // via live arbitration).
            if (!mesh.drawable && !mesh.needsRemesh) {
                mesh.needsRemesh = true
                synchronized(dirty) {
                    dirty.add(key(mesh.cx, mesh.cz))
                }
            }
            val minX = mesh.cx * World.CHUNK.toFloat()
            val minZ = mesh.cz * World.CHUNK.toFloat()
            // Fog-end culling (v1.31.0): past the fog end the
            // shader's ring term is 1 and the chunk is flat fog
            // colour; the square stream area's corners were
            // drawn every frame for nothing. Underwater keeps
            // drawing (short fog, horizon disc must stay hid).
            if (!eyeInWater &&
                ChunkPipeline.fogCulledSq(
                    nearestChunkDistSq(eye[0], eye[2], minX, minZ),
                    fogEndSq
                )
            ) {
                diagFogCulled++
                if (meshDist > cullDetail) cntCullFarSkip++
                continue
            }
            // Column terms once per mesh (v1.66.0): the
            // whole-mesh test and every band below share
            // the x/z footprint, so the six planes' a*x
            // and c*z products are computed once instead
            // of once per band. Same sums, same verdicts.
            Perf.frustumColumnBothTerms(
                frustumPlanes,
                minX - originXf,
                minZ - originZf,
                minX + World.CHUNK - originXf,
                minZ + World.CHUNK - originZf,
                frustumColumnTerms,
                frustumNearTerms
            )
            if (!Perf.aabbColumnVisible(
                    frustumPlanes, frustumColumnTerms,
                    0f, mesh.topY + 1f
                )
            ) {
                diagFrustumCulled++
                if (meshDist > cullDetail) cntCullFarSkip++
                continue
            }
            // Overlap double-draw arbitration
            // (v1.76.0, moved after fog/frustum in
            // v1.90.0): beyond detail the far mesh
            // already covers this chunk; skip the
            // resident full mesh only when that far
            // mesh is usable right now (live lookup).
            // Far missing/unusable keeps the full
            // mesh drawn.
            if (meshDist > cullDetail) {
                val far = farChunks[key(mesh.cx, mesh.cz)]
                if (ChunkPipeline.fullDrawSkipped(
                        meshDist,
                        cullDetail,
                        far != null && ChunkPipeline.farUsable(
                            far.count, far.vao
                        )
                    )
                ) {
                    continue
                }
            }
            // Fully-inside fast path (v1.83.0): a
            // column wholly inside the frustum needs
            // no per-band AABB tests (every band is a
            // y-slice of it). Deep-band culling below
            // still applies band by band.
            // Near terms already written by the
            // both-terms pass above (v6.151.0).
            val columnFullyInside =
                Perf.aabbColumnFullyInside(
                    frustumPlanes, frustumNearTerms,
                    0f, mesh.topY + 1f
                )
            // Vertical section culling (v1.26.0): each 32-block
            // band tests its own box, so a high camera looking
            // level never draws the low/underground bands and a
            // ground camera never draws the high bands.
            // Index loop (v1.64.0): for-in over the
            // ArrayList allocated an iterator per mesh
            // per frame (hundreds at large radius).
            // While loop (v1.91.0): bands.indices built
            // an IntRange per mesh per frame on top.
            var bi = 0
            while (bi < mesh.bands.size) {
                val band = mesh.bands[bi]
                bi++
                val passMask = Perf.bandPassMask(
                    band.opaqueCount, band.transCount
                )
                if (passMask == 0) continue
                // Deep-band culling (v1.82.0): cave-wall
                // bands wholly below the chunk surface
                // are occluded from above ground; skip
                // them beyond the near radius (near cave
                // interiors and underground play draw
                // everything). See ChunkPipeline.
                if (ChunkPipeline.deepBandCulled(
                        band.deep, meshDist, heightAboveCache
                    )
                ) {
                    diagDeepCullFaces +=
                        (band.opaqueCount + band.transCount) / 6
                    continue
                }
                if (!columnFullyInside &&
                    !Perf.aabbColumnVisible(
                        frustumPlanes, frustumColumnTerms,
                        band.minY, band.maxY
                    )
                ) {
                    continue
                }
                if (passMask and 1 != 0) {
                    if (visibleBandCount ==
                        visibleBandList.size
                    ) {
                        val grown = visibleBandList.size * 2
                        visibleBandMeshes =
                            visibleBandMeshes.copyOf(grown)
                        visibleBandList =
                            visibleBandList.copyOf(grown)
                        visibleBandDist =
                            visibleBandDist.copyOf(grown)
                        sortBandMeshes =
                            sortBandMeshes.copyOf(grown)
                        sortBandList =
                            sortBandList.copyOf(grown)
                    }
                    visibleBandMeshes[visibleBandCount] = mesh
                    visibleBandList[visibleBandCount] = band
                    visibleBandDist[visibleBandCount] =
                        meshDist
                    visibleBandCount++
                }
                if (passMask and 2 != 0) {
                    if (visibleTransCount ==
                        visibleTransList.size
                    ) {
                        val grown =
                            visibleTransList.size * 2
                        visibleTransMeshes =
                            visibleTransMeshes.copyOf(grown)
                        visibleTransList =
                            visibleTransList.copyOf(grown)
                        visibleTransDist =
                            visibleTransDist.copyOf(grown)
                        sortTransMeshes =
                            sortTransMeshes.copyOf(grown)
                        sortTransList =
                            sortTransList.copyOf(grown)
                    }
                    visibleTransMeshes[visibleTransCount] =
                        mesh
                    visibleTransList[visibleTransCount] = band
                    visibleTransDist[visibleTransCount] =
                        meshDist
                    visibleTransCount++
                }
            }
        }
        // Distance-ordered bands (v1.83.0): opaque
        // near-to-far (early-z), translucent
        // far-to-near (blending order). Counting
        // buckets over chunk distance, stable within
        // a ring, scratch reused.
        sortVisibleBands()
        // Sun shadow depth pass (v4.0.0 fine tier): near
        // opaque bands into the shadow FBO. Failure or
        // zero strength leaves strength 0 for this frame
        // and the main pass shades without shadows.
        if (shadowStrength > 0.001f) {
            if (!renderShadowMap(eye, sunDirX, sunDirY, sunDirZ)) {
                shadowStrength = 0f
            }
        }
        lastShadowStrength = shadowStrength
        // Draw order (v1.75.0): horizon disc first, then the
        // atlas bind + parameter re-assert, then each textured
        // program's uniforms immediately before its own draws.
        // No other program runs between a uniform set and the
        // draw that consumes it.
        drawHorizonDisc(sky)
        bindAtlasForWorld()
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)
        GLES30.glUseProgram(program)
        GLES30.glUniform1i(uTex, 0)
        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvp, 0)
        GLES30.glUniform1f(uBright, bright)
        GLES30.glUniform3f(uFogColor, fogR, fogG, fogB)
        GLES30.glUniform1f(uFogDensity, fogDensity)
        GLES30.glUniform1f(uFogStart, fogStart)
        GLES30.glUniform1f(uFogEnd, fogEnd)
        GLES30.glUniform1f(uTime, timeSec)
        GLES30.glUniform3f(
            uCam, eye[0] - originX.toFloat(), eye[1],
            eye[2] - originZ.toFloat()
        )
        GLES30.glUniform3f(
            uOrigin, originX.toFloat(), 0f, originZ.toFloat()
        )
        GLES30.glUniform1f(uQuality, quality)
        GLES30.glUniform3f(uSunTint, sunR, sunG, sunB)
        bandFadeCache = -1f
        // Monotonic clock (v1.79.0): wall-clock jumps
        // must not make chunk fade age negative/huge.
        val nowMs = System.nanoTime() / 1_000_000L
        // Far simplified terrain first (depth-tested, no fade).
        // Uniforms were set once above (v1.31.0): they persist
        // per program, the line program in between does not
        // disturb them, so the old second set was pure waste.
        GLES30.glUseProgram(program)
        // Far terrain is opaque: same grey fallback as the
        // chunk pass (v1.78.0), never discard into void.
        GLES30.glUniform1f(uOpaqueFallback, 1f)
        lastFallbackFar = 1f
        if (farSnapshotCount > 0) {
            GLES30.glUniform1f(uChunkFade, 1f)
            for (fi in 0 until farSnapshotCount) {
                val far = farSnapshot[fi]!!
                if (far.count == 0) continue
                val cx = far.cx
                val cz = far.cz
                // Fog/frustum cull before arbitration
                // (v1.80.0): during large-radius loading
                // thousands of placeholders sit in the
                // snapshot; the old order paid a hash
                // lookup for every one inside the radius
                // before discovering most were off-screen
                // or past the fog. Same verdicts, culled
                // chunks now cost no lookup.
                val minX = cx * World.CHUNK.toFloat()
                val minZ = cz * World.CHUNK.toFloat()
                if (!eyeInWater &&
                    ChunkPipeline.fogCulledSq(
                        nearestChunkDistSq(eye[0], eye[2], minX, minZ),
                        fogEndSq
                    )
                ) {
                    continue
                }
                Perf.frustumColumnTerms(
                    frustumPlanes,
                    minX - originXf,
                    minZ - originZf,
                    minX + World.CHUNK - originXf,
                    minZ + World.CHUNK - originZf,
                    frustumColumnTerms
                )
                if (!Perf.aabbColumnVisible(
                        frustumPlanes, frustumColumnTerms,
                        far.minY, far.maxY
                    )
                ) {
                    continue
                }
                // Far arbitration (v1.80.0): beyond the
                // render radius the far mesh is the
                // smooth horizon; inside it, it is only
                // a placeholder while the full-detail
                // mesh is not drawable yet. A loaded
                // full-detail chunk is never covered
                // (and never z-fights its placeholder).
                val farDist = ChunkPipeline.distance(
                    cx, cz, cullCenterX, cullCenterZ
                )
                if (!ChunkPipeline.farDrawn(
                        farDist, cullDetail,
                        farDist > cullDetail ||
                            chunks[key(cx, cz)]?.drawable ==
                            true
                    )
                ) {
                    continue
                }
                if (far.vao == 0) continue
                // Chunk-local vertices (v1.81.0): restore
                // this chunk's origin through uOrigin
                // (render origin minus chunk origin in
                // Double, precise at any distance).
                GLES30.glUniform3f(
                    uOrigin,
                    ChunkPipeline.chunkOriginUniform(
                        originX, cx
                    ),
                    0f,
                    ChunkPipeline.chunkOriginUniform(
                        originZ, cz
                    )
                )
                GLES30.glBindVertexArray(far.vao)
                cntVaoBinds++
                GLES30.glDrawElements(
                    GLES30.GL_TRIANGLES, far.count,
                    GLES30.GL_UNSIGNED_INT, 0
                )
                diagDrawCalls++
                diagDrawnFaces += far.count / 6
            }
        }
        // Re-bind the atlas immediately before the chunk
        // pass (v1.78.0): nothing between here and the band
        // draws may leave a different texture or parameters
        // bound on unit 0.
        bindAtlasForWorld(reassertParams = false)
        GLES30.glUseProgram(chunkProgram)
        GLES30.glUniform1i(cuTex, 0)
        GLES30.glUniformMatrix4fv(cuMvp, 1, false, mvp, 0)
        GLES30.glUniform1f(cuBright, bright)
        GLES30.glUniform3f(cuFogColor, fogR, fogG, fogB)
        GLES30.glUniform1f(cuFogDensity, fogDensity)
        GLES30.glUniform1f(cuFogStart, fogStart)
        GLES30.glUniform1f(cuFogEnd, fogEnd)
        GLES30.glUniform1f(cuTime, timeSec)
        GLES30.glUniform3f(
            cuCam, eye[0] - originX.toFloat(), eye[1],
            eye[2] - originZ.toFloat()
        )
        GLES30.glUniform3f(
            cuOrigin, originX.toFloat(), 0f, originZ.toFloat()
        )
        GLES30.glUniform1f(cuQuality, quality)
        GLES30.glUniform3f(cuSunTint, sunR, sunG, sunB)
        GLES30.glUniform1i(cuShadowMap, 1)
        GLES30.glUniformMatrix4fv(cuLightMvp, 1, false, lightMvp, 0)
        GLES30.glUniform1f(cuShadowStrength, shadowStrength)
        GLES30.glUniform3f(cuSunDir, sunDirX, sunDirY, sunDirZ)
        GLES30.glUniform3f(cuSkyColor, sky[0], sky[1], sky[2])
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(
            GLES30.GL_TEXTURE_2D,
            if (shadowStrength > 0.001f && !shadowFailed) {
                shadowTex
            } else {
                0
            }
        )
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform2f(
            cuAtlas, Textures.COLS.toFloat(), Textures.ROWS.toFloat()
        )
        // Half-texel inset fractions matching Textures.uv().
        GLES30.glUniform2f(
            cuTileInset,
            0.5f / Textures.TILE,
            Textures.ROWS.toFloat() / (Textures.COLS * Textures.TILE)
        )
        bandFadeCache = -1f
        // Opaque faces must never discard (v1.75.0): if the
        // atlas sample comes back transparent the shader
        // falls back to a shaded grey instead of making the
        // whole world invisible. Translucent pass keeps the
        // cutout discard for glass/leaves.
        GLES30.glUniform1f(cuOpaqueFallback, 1f)
        lastFallbackChunk = 1f
        // Same uniforms on the packed program
        // (v1.85.0), set while it is active, then
        // back to the float chunk program; the band
        // pass switches per chunk format.
        if (packedProgramLink == 1) {
            GLES30.glUseProgram(packedProgram)
            GLES30.glUniform1i(puTex, 0)
            GLES30.glUniformMatrix4fv(puMvp, 1, false, mvp, 0)
            GLES30.glUniform1f(puBright, bright)
            GLES30.glUniform3f(puFogColor, fogR, fogG, fogB)
            GLES30.glUniform1f(puFogDensity, fogDensity)
            GLES30.glUniform1f(puFogStart, fogStart)
            GLES30.glUniform1f(puFogEnd, fogEnd)
            GLES30.glUniform1f(puTime, timeSec)
            GLES30.glUniform3f(
                puCam, eye[0] - originX.toFloat(), eye[1],
                eye[2] - originZ.toFloat()
            )
            GLES30.glUniform3f(
                puOrigin, originX.toFloat(), 0f,
                originZ.toFloat()
            )
            GLES30.glUniform1f(puQuality, quality)
            GLES30.glUniform3f(puSunTint, sunR, sunG, sunB)
            GLES30.glUniform1i(puShadowMap, 1)
            GLES30.glUniformMatrix4fv(
                puLightMvp, 1, false, lightMvp, 0
            )
            GLES30.glUniform1f(puShadowStrength, shadowStrength)
            GLES30.glUniform3f(puSunDir, sunDirX, sunDirY, sunDirZ)
            GLES30.glUniform3f(puSkyColor, sky[0], sky[1], sky[2])
            GLES30.glUniform2f(
                puAtlas, Textures.COLS.toFloat(),
                Textures.ROWS.toFloat()
            )
            GLES30.glUniform2f(
                puTileInset,
                0.5f / Textures.TILE,
                Textures.ROWS.toFloat() /
                    (Textures.COLS * Textures.TILE)
            )
            GLES30.glUniform1f(puOpaqueFallback, 1f)
            bandFadeCachePacked = -1f
            GLES30.glUseProgram(chunkProgram)
        }
        // Tex readback downsample (v1.84.0): the
        // synchronous GL queries are a diagnostic
        // tool, kept whole, but sampled every 5s
        // unless detailed logging or an anomaly
        // asks for the full rate.
        // Synchronous GL readbacks stall the pipeline
        // (drawMax spikes); non-detailed logging only
        // needs them rarely (v1.86.0: 5s -> 30s).
        val texIntervalMs = if (DiagLog.detailed) {
            1000L
        } else {
            30000L
        }
        if (nowMs - snapLastMs >= texIntervalMs) {
            snapLastMs = nowMs
            captureGlSnapshot()
        }
        drawBandPass(trans = false, nowMs)
        GLES30.glUseProgram(chunkProgram)
        GLES30.glUniform1f(cuOpaqueFallback, 0f)
        if (packedProgramLink == 1) {
            GLES30.glUseProgram(packedProgram)
            GLES30.glUniform1f(puOpaqueFallback, 0f)
        }
        lastFallbackChunk = 0f
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        drawBandPass(trans = true, nowMs)
        // Clear visible-list tails (v3.9.0): slots
        // past this frame's counts pinned last
        // frame's meshes/bands after a shrink.
        for (t in 0 until visibleBandCount) {
            visibleBandMeshes[t] = null
            visibleBandList[t] = null
            sortBandMeshes[t] = null
            sortBandList[t] = null
        }
        for (t in 0 until visibleTransCount) {
            visibleTransMeshes[t] = null
            visibleTransList[t] = null
            sortTransMeshes[t] = null
            sortTransList[t] = null
        }
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)

        // Back to the default VAO: entity/HUD draws use client
        // arrays and must never write into a band VAO's state.
        GLES30.glBindVertexArray(0)
        GLES30.glDisableVertexAttribArray(aPosLoc)
        GLES30.glDisableVertexAttribArray(aUvLoc)
        GLES30.glDisableVertexAttribArray(aShadeLoc)
        if (aTileLoc >= 0) GLES30.glDisableVertexAttribArray(aTileLoc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        phaseDrawNs = System.nanoTime() - phaseStartNs
        phaseStartNs = System.nanoTime()
        if (state.playing) state.hit?.let { drawHighlight(it) }
        drawParticles()
        drawPrecipitation(dt)
        drawWindLeaves(dt)
        drawDrops()
        drawBobber()
        drawMonsters()
        drawCarts()
        drawAnimals()
        drawVillagers()
        drawRemotePlayers()
        // HUD last and isolated: no earlier draw error may ever
        // swallow the UI for a frame (v1.25.0).
        try {
            drawNativeUi()
        } catch (e: Throwable) {
            onFrameError?.invoke(e)
        }
        val entityUiNs = System.nanoTime() - phaseStartNs
        frameStats.recordPhases(
            phaseUpdateNs, phaseStreamNs, phaseDrawNs,
            entityUiNs
        )
        frameStats.recordFrame(
            (phaseUpdateNs + phaseStreamNs + phaseDrawNs +
                entityUiNs) / 1e6f
        )
        diagTick(eye)
    }

    // ---- render diagnostic log + watchdog (v1.73.0) -------
    private var diagDrawCalls = 0
    private var diagDrawnFaces = 0
    private var diagFogCulled = 0
    private var diagFrustumCulled = 0
    /** Deep-band faces skipped last frame (v1.82.0). */
    private var diagDeepCullFaces = 0
    private var diagLastLogMs = 0L
    /** Frame profile (v1.80.0): phase checkpoints. */
    private val frameStats = FrameStats()
    private var phaseStartNs = 0L
    private var phaseUpdateNs = 0L
    private var phaseStreamNs = 0L
    private var phaseDrawNs = 0L
    private var diagEmptySinceMs = -1L
    private var watchdogLastResetMs = -1L
    private var watchdogResets = 0

    /**
     * Once a second, record the render counters; when nothing
     * has drawn for a sustained stretch while playing, record
     * an anomaly snapshot and reset streaming state (gates,
     * result queues, scan cursors) so a wedged stream heals
     * itself instead of leaving an invisible world. Existing
     * meshes are kept. Plain int counters per frame, one
     * string per second: no frame-rate cost.
     */
    private fun diagTick(eye: FloatArray) {
        lastVaoBinds = cntVaoBinds
        val nowMs = System.currentTimeMillis()
        if (state.playing && diagDrawnFaces == 0) {
            if (diagEmptySinceMs < 0L) diagEmptySinceMs = nowMs
        } else {
            diagEmptySinceMs = -1L
        }
        val anomaly = DiagLog.isAnomaly(
            state.playing, diagEmptySinceMs, nowMs
        )
        if (anomaly &&
            DiagLog.watchdogReady(watchdogLastResetMs, nowMs)
        ) {
            watchdogLastResetMs = nowMs
            watchdogResets++
            resetStreamingState()
        }
        // Heap ratio refresh (v1.86.0) runs whether
        // or not diagnostics are on: the heap guard
        // reads this cache, and the old shape only
        // refreshed it inside the log block, so with
        // logging off the guard judged a stale 0.
        // Under sustained pressure a bounded GC hint
        // (at most once per 10s, on a worker) drops
        // uncollected garbage out of the ratio; if
        // the ratio stays high afterwards the live
        // set really is large and the heapParts line
        // says what it is made of.
        if (nowMs - heapRatioAtMs >= 1000L) {
            heapRatioAtMs = nowMs
            val runtime = Runtime.getRuntime()
            heapRatioCache =
                ((runtime.totalMemory() -
                    runtime.freeMemory()) / 1048576L)
                    .toFloat() /
                    (runtime.maxMemory() / 1048576L)
                        .coerceAtLeast(1L)
            // Heap tiers (v3.4.0): in-flight caps drop
            // with pressure; critical also drains pure
            // caches (snapshot pool, structure lights)
            // and hints GC sooner. Radius/quality and
            // urgent work are untouched.
            genGate.limit =
                ChunkPipeline.genCap(heapRatioCache)
            meshGate.limit =
                ChunkPipeline.meshCap(heapRatioCache)
            farGate.limit =
                ChunkPipeline.farCap(heapRatioCache)
            if (heapRatioCache >=
                ChunkPipeline.HEAP_CRITICAL_RATIO
            ) {
                SnapshotPool.drain()
                if (structureLightCache.size > 64) {
                    val it =
                        structureLightCache.keys.iterator()
                    var drop =
                        structureLightCache.size - 64
                    while (drop > 0 && it.hasNext()) {
                        it.next(); it.remove(); drop--
                    }
                }
            }
            val gcHintGap = if (heapRatioCache >=
                ChunkPipeline.HEAP_CRITICAL_RATIO
            ) {
                5_000L
            } else {
                10_000L
            }
            if (ChunkPipeline.heapGuardBlocks(
                    heapRatioCache
                ) && nowMs - gcHintAtMs >= gcHintGap
            ) {
                gcHintAtMs = nowMs
                cntGcHints++
                submitChunkTask(999) { System.gc() }
            }
        }
        if (!DiagLog.enabled) return
        if (nowMs - diagLastLogMs < 1000L && !anomaly) return
        diagLastLogMs = nowMs
        var nearDrawable = 0
        var loadedInTarget = 0
        for (mi in 0 until chunkSnapshotCount) {
            val mesh = chunkSnapshot[mi] ?: continue
            if (mesh.drawable) nearDrawable++
            // Honest load progress inside the target
            // radius (v1.80.0): drawable or legitimately
            // empty meshes count as loaded; the target
            // itself never shrinks to fake completion.
            if ((mesh.drawable || mesh.meshedEmpty) &&
                ChunkPipeline.inStreamCircle(
                    mesh.cx - streamCenterX,
                    mesh.cz - streamCenterZ,
                    detailRadius
                )
            ) {
                loadedInTarget++
            }
        }
        detailLoadedNow = loadedInTarget
        detailTotalNow =
            ChunkPipeline.circleChunkCount(detailRadius)
        var farUsable = 0
        for (fi in 0 until farSnapshotCount) {
            val far = farSnapshot[fi]
            if (far != null &&
                ChunkPipeline.farUsable(far.count, far.vao)
            ) {
                farUsable++
            }
        }
        val cal = java.util.Calendar.getInstance()
        val timeText = String.format(
            "%02d:%02d:%02d",
            cal.get(java.util.Calendar.HOUR_OF_DAY),
            cal.get(java.util.Calendar.MINUTE),
            cal.get(java.util.Calendar.SECOND)
        )
        DiagLog.add(
            "shadow faces=" + diagDrawnFaces +
                " draws=" + diagDrawCalls +
                " glErr=" + lastShadowGlError +
                " shadow=" + when {
                    shadowFailed -> "failed"
                    lastShadowStrength > 0.001f -> "on"
                    else -> "off"
                } +
                " strength=" + lastShadowStrength +
                " shadowDraws=" + shadowDrawCalls +
                " chunkLink=" + chunkProgramLink +
                " packedLink=" + packedProgramLink +
                " simple=" + if (chunkProgramSimple) 1 else 0
        )
        DiagLog.add(
            DiagLog.renderLine(
                timeText, state.fps,
                eye[0], eye[1], eye[2],
                state.viewChunks, state.renderChunks,
                detailRadius,
                chunkSnapshotCount, nearDrawable,
                farSnapshotCount, farUsable,
                visibleBandCount + visibleTransCount,
                diagDrawCalls,
                diagDrawnFaces, diagFogCulled,
                diagFrustumCulled,
                genGate.inFlightCount(),
                meshGate.inFlightCount(),
                farGate.inFlightCount(),
                watchdogResets, anomaly,
                state.yaw, state.pitch, surfaceAspect,
                ChunkPipeline.fogEnd(
                    state.viewChunks.coerceIn(
                        ChunkPipeline.MIN_VIEW_CHUNKS,
                        ChunkPipeline.MAX_VIEW_CHUNKS
                    )
                ),
                state.weatherKind,
                detailLoadedNow, detailTotalNow
            )
        )
        val runtime = Runtime.getRuntime()
        val heapUsedMb = (runtime.totalMemory() -
            runtime.freeMemory()) / 1048576L
        // Spike attribution (v1.84.0): a large
        // negative heap delta in the same window as
        // phase-max spikes points at GC; saves/panel
        // separate save-capture and panel-open cost
        // (v1.83 log first seconds: maxes 40-62ms,
        // heap 249 -> 189MB).
        val heapDeltaMb = if (prevHeapUsedMb < 0L) {
            0L
        } else {
            heapUsedMb - prevHeapUsedMb
        }
        prevHeapUsedMb = heapUsedMb
        heapRatioCache = heapUsedMb.toFloat() /
            (runtime.maxMemory() / 1048576L)
                .coerceAtLeast(1L)
        texDiagCounter++
        val texDue = DiagLog.detailed || anomaly ||
            texDiagCounter % 5 == 0
        var texLine: String? = null
        if (texDue) {
            val texStartNs = System.nanoTime()
            texLine = textureDiagLine()
            lastTexReadUs =
                (System.nanoTime() - texStartNs) / 1000L
        }
        // Pending totals in one hand loop (v1.91.0):
        // four sumOf passes over the pending table
        // (iterator + lambda each) fed the perf and
        // heapParts lines every second / five seconds.
        var pendingFloatsK = 0
        var pendingPlanMb = 0L
        var pendingFloatMb = 0L
        var pendingBytesMb = 0L
        // Pending scan hoist (v6.248.0).
        val pendingDiagCount = pendingMeshUploads.size
        var pi = 0
        while (pi < pendingDiagCount) {
            val item = pendingMeshUploads[pi]
            pi++
            pendingFloatsK += item.uploadFloats
            val planBytes = item.plan?.totalBytes?.toLong()
            if (planBytes != null) {
                pendingPlanMb += planBytes
                pendingBytesMb += planBytes
            } else {
                pendingFloatMb += item.uploadFloats.toLong() * 4L
                pendingBytesMb += item.uploadFloats.toLong() * 4L
            }
        }
        pendingFloatsK /= 1000
        pendingPlanMb /= 1048576L
        pendingFloatMb /= 1048576L
        pendingBytesMb /= 1048576L
        DiagLog.add(
            frameStats.perfLine(
                detailLoadedNow, detailTotalNow,
                diagDrawCalls, diagDrawnFaces,
                genGate.inFlightCount(),
                meshGate.inFlightCount(),
                farGate.inFlightCount(),
                heapUsedMb,
                runtime.maxMemory() / 1048576L,
                workerThreads, pendingMeshUploads.size,
                cntGenInstall, cntMeshUpload,
                cntUploadFloats / 1000, cntDupSkip,
                cntCoalesced, cntFarSub, cntFarUp,
                cntFarSkip, cntScanned, cntUnloaded,
                diagDeepCullFaces,
                pendingFloatsK,
                synchronized(dirty) { dirty.size },
                neighbourRemeshDue.size,
                (unloadQueueCount - unloadQueueAt) +
                    (farUnloadQueueCount -
                        farUnloadQueueAt),
                visibleBandCount + visibleTransCount,
                cntDrainCap, pendingFlowWake.size,
                DiagLog.drainSaveEvents(),
                state.panelKind, heapDeltaMb,
                cntUploadFloats * 4 / 1000,
                cntUploadUs, cntUpSliceMax,
                cntSnapBytesK.getAndSet(0),
                cntSnapMaxUs.getAndSet(0),
                cntSnapRetry.getAndSet(0),
                cntScanPasses, lastTexReadUs,
                pendingPlanMb,
                pendingFloatMb,
                lastVaoBinds, cntPackedFallback,
                gpuMeshBytes / 1048576L, cntGuardHits,
                ChunkMesher.packedOomLatches,
                if (ChunkMesher.PACKED_VERTICES &&
                    packedProgramLink == 1
                ) {
                    1
                } else {
                    0
                },
                cntMeshWait, cntWaitReady,
                cntWaitTimeout, cntBorderSkip
            )
        )
        if (texLine != null) DiagLog.add(texLine)
        if (texDue) {
            // Heap composition (v1.86.0): which
            // resident structure owns the heap when
            // it pins near the cap. Voxel sections,
            // edit entries, pending mesh bytes,
            // snapshot pool, explored set, tables.
            // Timed (v1.91.0): statsUs in heapParts is
            // the measured cost of this resident walk,
            // so the single-pass saving is checkable
            // from a returned log instead of estimated.
            val statsStartNs = System.nanoTime()
            val voxelStats = state.world.voxelPackStats()
            val statsUs =
                (System.nanoTime() - statsStartNs) / 1000L
            var farGpuBytes = 0L
            for (far in farChunks.values) {
                farGpuBytes += far.cap.toLong() * 4L
            }
            DiagLog.add(
                "heapParts voxelMB=" +
                    voxelStats[2] / 1048576L +
                    " packedSecs=" + voxelStats[0] +
                    " unpackedSecs=" + voxelStats[1] +
                    " voxelChunks=" +
                    state.world.loadedChunkCount() +
                    " edits=" +
                    state.world.editEntryCount() +
                    " pending=" + pendingMeshUploads.size +
                    " pendingMB=" + pendingBytesMb +
                    " snapPool=" + SnapshotPool.pooledCount() +
                    " explored=" + state.exploredChunks.size +
                    " meshTable=" + chunks.size +
                    " farTable=" + farChunks.size +
                    " neighbourDue=" +
                    neighbourRemeshDue.size +
                    " gcHints=" + cntGcHints +
                    // Heap composition detail (v1.88.0):
                    // far VBO capacity, deferred deep
                    // residency, snapshot-pool bytes and
                    // explored-set estimate, so the next
                    // round attacks the measured owner.
                    " farGpuMB=" + farGpuBytes / 1048576L +
                    " deepDefChunks=" + deepDeferredChunks +
                    " deepDefMB=" +
                    deepDeferredFacesResident *
                    ChunkMesher.PACKED_FACE_BYTES /
                    1048576L +
                    " snapPoolKB=" +
                    SnapshotPool.pooledBytes() / 1024L +
                    " exploredKB=" +
                    state.exploredChunks.size * 48L / 1024L +
                    // Arbitration lookups saved by
                    // cull-first order (v1.90.0).
                    " cullFarSkip=" + cntCullFarSkip +
                    // Resident-stats walk cost (v1.91.0).
                    " statsUs=" + statsUs +
                    // Queue/cache composition (v3.4.0):
                    // in-flight gates, dirty set, log
                    // lines beside the resident owners.
                    " genQ=" + genGate.inFlightCount() +
                    " meshQ=" + meshGate.inFlightCount() +
                    " farQ=" + farGate.inFlightCount() +
                    " dirty=" +
                    synchronized(dirty) { dirty.size } +
                    " logLines=" + DiagLog.lineCount() +
                    // Heap owners (v3.5.0): edit-table
                    // estimate (96B/entry), structure
                    // light cache entries, GPU mesh MB.
                    " editsKB=" +
                    state.world.editEntryCount() * 96L /
                    1024L +
                    " lights=" + structureLightCache.size +
                    " gpuMB=" + gpuMeshBytes / 1048576L +
                    " heapMaxMB=" +
                    Runtime.getRuntime().maxMemory() /
                    1048576L +
                    " heapTier=" + when {
                        heapRatioCache >=
                            ChunkPipeline
                                .HEAP_CRITICAL_RATIO -> 2
                        heapRatioCache >=
                            ChunkPipeline.HEAP_HIGH_RATIO -> 1
                        else -> 0
                    } +
                    " waitDue=" + meshWaitDue.size +
                    " hotSub=" + cntHotSub +
                    " hotUp=" + cntHotUp +
                    " pend=" + pendingMeshUploads.size +
                    " editLagMs=" + editLagMaxMs
            )
        }
        cntGenInstall = 0
        cntMeshUpload = 0
        cntHotSub = 0
        cntHotUp = 0
        cntUploadFloats = 0
        cntDupSkip = 0
        cntCoalesced = 0
        cntMeshWait = 0
        cntWaitReady = 0
        cntWaitTimeout = 0
        cntBorderSkip = 0
        cntFarSub = 0
        cntFarUp = 0
        cntFarSkip = 0
        cntScanned = 0
        cntUnloaded = 0
        cntDrainCap = 0
        cntUploadUs = 0L
        cntUpSliceMax = 0
        cntScanPasses = 0
        cntPackedFallback = 0
        cntGuardHits = 0
        cntCullFarSkip = 0
        // editLagMs is a per-window max (v4.9.0):
        // it used to be a lifetime max, so one early
        // spike made every later perf line report the
        // stale number and device comparisons lie.
        editLagMaxMs = 0L
        if (DiagLog.detailed) {
            DiagLog.detail(
                "entities",
                "animals=" + animals.size +
                    " monsters=" + monsters.size +
                    " drops=" + drops.size +
                    " voxel=" + state.world.loadedChunkCount() +
                    " explored=" + state.exploredChunks.size
            )
        }
    }

    /**
     * Live texture/GL state for the per-second tex line
     * (v1.78.0). Queried once a second on the GL thread;
     * every value is read back from the driver, not cached
     * intent, so a returned log can falsify each suspect:
     * wrong binding, wrong unit, incomplete sampler
     * parameters, stale style/surface generation, unlinked
     * program, missing uniform, fallback never set, or
     * blend/depth/cull/mask/scissor/viewport leakage.
     * Note the binding read here is whatever the HUD left
     * bound at frame end; the atlas id beside it is the
     * handle the world passes bind every frame.
     */
    /** Draw-time GL state, queried once a second. */
    private fun captureGlSnapshot() {
        val iv = IntArray(4)
        GLES30.glGetIntegerv(GLES30.GL_ACTIVE_TEXTURE, iv, 0)
        snapActiveUnit = iv[0] - GLES30.GL_TEXTURE0
        GLES30.glGetIntegerv(GLES30.GL_TEXTURE_BINDING_2D, iv, 0)
        snapBoundId = iv[0]
        snapBlend = GLES30.glIsEnabled(GLES30.GL_BLEND)
        snapDepthTest = GLES30.glIsEnabled(GLES30.GL_DEPTH_TEST)
        snapCull = GLES30.glIsEnabled(GLES30.GL_CULL_FACE)
        snapScissor = GLES30.glIsEnabled(GLES30.GL_SCISSOR_TEST)
        snapRasterDiscard =
            GLES30.glIsEnabled(GLES30.GL_RASTERIZER_DISCARD)
        val bv = BooleanArray(4)
        GLES30.glGetBooleanv(GLES30.GL_COLOR_WRITEMASK, bv, 0)
        var mask = 0
        for (i in 0 until 4) {
            if (bv[i]) mask = mask or (1 shl i)
        }
        snapColorMask = mask
        GLES30.glGetBooleanv(GLES30.GL_DEPTH_WRITEMASK, bv, 0)
        snapDepthMask = bv[0]
        GLES30.glGetIntegerv(GLES30.GL_VIEWPORT, iv, 0)
        snapViewportW = iv[2]
        snapViewportH = iv[3]
        GLES30.glGetIntegerv(
            GLES30.GL_FRAMEBUFFER_BINDING, iv, 0
        )
        snapFramebuffer = iv[0]
        GLES30.glGetIntegerv(GLES30.GL_SAMPLER_BINDING, iv, 0)
        snapSampler = iv[0]
        GLES30.glGetIntegerv(GLES30.GL_DEPTH_FUNC, iv, 0)
        snapDepthFunc = iv[0]
        GLES30.glGetIntegerv(GLES30.GL_CURRENT_PROGRAM, iv, 0)
        snapCurrentProgram = iv[0]
        snapGlError = GLES30.glGetError()
    }

    private fun textureDiagLine(): String {
        val iv = IntArray(4)
        val activeUnit = snapActiveUnit
        val boundId = snapBoundId
        // Sampler parameters of the atlas itself: bind it on
        // unit 0, read back, leave it bound (the next frame
        // re-binds anyway).
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glGetTexParameteriv(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MIN_FILTER, iv, 0
        )
        val minFilter = iv[0]
        GLES30.glGetTexParameteriv(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MAG_FILTER, iv, 0
        )
        val magFilter = iv[0]
        GLES30.glGetTexParameteriv(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_S, iv, 0
        )
        val wrapS = iv[0]
        GLES30.glGetTexParameteriv(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_T, iv, 0
        )
        val wrapT = iv[0]
        GLES30.glGetTexParameteriv(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_BASE_LEVEL, iv, 0
        )
        val baseLevel = iv[0]
        GLES30.glGetTexParameteriv(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MAX_LEVEL, iv, 0
        )
        val maxLevel = iv[0]
        // Atlas-size uniform value the driver actually
        // holds for the chunk program (v1.79.0).
        val fv = FloatArray(2)
        if (cuAtlas >= 0) {
            GLES30.glGetUniformfv(chunkProgram, cuAtlas, fv, 0)
        }
        // Shared index buffer truth (v1.79.0): name,
        // glIsBuffer and byte size read back once a
        // second. A dead/empty EBO here is the
        // transparent-world signature.
        val iboIsBuffer = quadIbo != 0 &&
            GLES30.glIsBuffer(quadIbo)
        var iboBytes = -1
        if (iboIsBuffer) {
            GLES30.glBindVertexArray(0)
            GLES30.glBindBuffer(
                GLES30.GL_ELEMENT_ARRAY_BUFFER, quadIbo
            )
            GLES30.glGetBufferParameteriv(
                GLES30.GL_ELEMENT_ARRAY_BUFFER,
                GLES30.GL_BUFFER_SIZE, iv, 0
            )
            iboBytes = iv[0]
            GLES30.glBindBuffer(
                GLES30.GL_ELEMENT_ARRAY_BUFFER, 0
            )
        }
        return DiagLog.textureLine(
            textureId, boundId, activeUnit,
            minFilter, magFilter, wrapS, wrapT,
            Textures.style, Textures.styleVersion,
            surfaceGen, uploadedSurfaceGen,
            atlasUploadCount, atlasUploadReason,
            program, programLink,
            chunkProgram, chunkProgramLink,
            uTex, cuTex, uOpaqueFallback, cuOpaqueFallback,
            lastFallbackFar, lastFallbackChunk,
            snapBlend, snapDepthTest, snapDepthMask,
            snapCull, snapColorMask, snapScissor,
            snapViewportW, snapViewportH,
            snapRasterDiscard, snapGlError,
            state.playing, state.panelKind,
            baseLevel, maxLevel,
            snapFramebuffer, snapSampler,
            snapDepthFunc, snapCurrentProgram,
            fv[0], fv[1],
            GlWorldState.matrixFinite(mvp),
            state.px.isFinite() && state.py.isFinite() &&
                state.pz.isFinite(),
            quadIbo, iboIsBuffer, iboBytes,
            quadIboFaces, retiredIbos.size
        )
    }

    /** Watchdog: un-wedge streaming without dropping meshes. */
    private fun resetStreamingState() {
        genGate.clear()
        meshGate.clear()
        farGate.clear()
        genResults.clear()
        genScratch.clear()
        meshResults.clear()
        urgentMeshResults.clear()
        farResults.clear()
        pendingMeshUploads.clear()
        pendingMeshKeys.clear()
        neighbourRemeshDue.clear()
        meshWaitDue.clear()
        meshWaitEarliestMs = Long.MAX_VALUE
        neighbourEarliestDueMs = Long.MAX_VALUE
        unloadQueueCount = 0
        unloadQueueAt = 0
        farUnloadQueueCount = 0
        farUnloadQueueAt = 0
        missingScanCooldownUntilMs = 0L
        missingScanCursor = 0
        missingCycleSubmitted = false
        farScanCooldownUntilMs = 0L
        farScanCursor = 0
        farCycleSubmitted = false
        unloadCenterX = Int.MIN_VALUE
        unloadCenterZ = Int.MIN_VALUE
        chunkSnapshotDirty = true
        farSnapshotDirty = true
        DiagLog.detail(
            "watchdog", "streaming reset #" + watchdogResets
        )
    }

    /** Last chunk fade uniform sent this frame (v1.35.0). */
    private var bandFadeCache = -1f
    private var bandFadeCachePacked = -1f

    /**
     * Bucket-sort visible bands by chunk distance
     * (v1.83.0): opaque ascending, translucent
     * descending. Scatter is stable, so bands of one
     * chunk (same distance, same mesh) stay adjacent
     * and the per-mesh origin/fade uniform caching
     * in [drawBandPass] still hits.
     */
    private fun sortVisibleBands() {
        if (visibleBandCount > 1) {
            Perf.bucketOffsets(
                visibleBandDist, visibleBandCount,
                64, bucketOffsetScratch
            )
            for (b in 0 until 64) {
                bucketCursorScratch[b] =
                    bucketOffsetScratch[b]
            }
            for (i in 0 until visibleBandCount) {
                val d = visibleBandDist[i]
                    .coerceIn(0, 63)
                val at = bucketCursorScratch[d]++
                sortBandMeshes[at] = visibleBandMeshes[i]
                sortBandList[at] = visibleBandList[i]
            }
            // Swap instead of copy-back (v1.88.0):
            // scatter target and source are the same
            // size (grown together at cull time) and
            // next frame's cull overwrites from 0.
            val tmpMeshes = visibleBandMeshes
            visibleBandMeshes = sortBandMeshes
            sortBandMeshes = tmpMeshes
            val tmpList = visibleBandList
            visibleBandList = sortBandList
            sortBandList = tmpList
        }
        if (visibleTransCount > 1) {
            Perf.bucketOffsets(
                visibleTransDist, visibleTransCount,
                64, bucketOffsetScratch
            )
            // Descending: bucket 63 first. Cursors
            // start at each bucket's end in the
            // reversed layout.
            var acc = 0
            for (b in 63 downTo 0) {
                bucketCursorScratch[b] = acc
                acc += bucketOffsetScratch[b + 1] -
                    bucketOffsetScratch[b]
            }
            for (i in 0 until visibleTransCount) {
                val d = visibleTransDist[i]
                    .coerceIn(0, 63)
                val at = bucketCursorScratch[d]++
                sortTransMeshes[at] =
                    visibleTransMeshes[i]
                sortTransList[at] = visibleTransList[i]
            }
            val tmpTransMeshes = visibleTransMeshes
            visibleTransMeshes = sortTransMeshes
            sortTransMeshes = tmpTransMeshes
            val tmpTransList = visibleTransList
            visibleTransList = sortTransList
            sortTransList = tmpTransList
        }
    }

    /**
     * Create the shadow depth FBO once (v4.0.0 fine
     * tier). Any failure latches shadows off for the
     * surface generation instead of risking the frame.
     */
    private fun ensureShadowFbo(): Boolean {
        if (shadowFbo != 0 && shadowTex != 0) return true
        if (shadowFailed) return false
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        shadowTex = ids[0]
        if (shadowTex == 0) {
            shadowFailed = true
            return false
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE
        )
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0,
            GLES30.GL_DEPTH_COMPONENT24,
            Lighting.SHADOW_MAP_SIZE, Lighting.SHADOW_MAP_SIZE,
            0, GLES30.GL_DEPTH_COMPONENT,
            GLES30.GL_UNSIGNED_INT, null
        )
        GLES30.glGenFramebuffers(1, ids, 0)
        shadowFbo = ids[0]
        GLES30.glBindFramebuffer(
            GLES30.GL_FRAMEBUFFER, shadowFbo
        )
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_TEXTURE_2D, shadowTex, 0
        )
        // Depth-only FBO (v4.0.1): with no colour
        // attachment the draw/read buffers must be
        // declared NONE, or strict drivers report
        // the framebuffer incomplete.
        glIdScratch[0] = GLES30.GL_NONE
        GLES30.glDrawBuffers(1, glIdScratch, 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)
        val complete = GLES30.glCheckFramebufferStatus(
            GLES30.GL_FRAMEBUFFER
        ) == GLES30.GL_FRAMEBUFFER_COMPLETE
        val fboErr = GLES30.glGetError()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        if (!complete || shadowFbo == 0 ||
            fboErr != GLES30.GL_NO_ERROR
        ) {
            DiagLog.add(
                "texevent shadow FBO incomplete, shadows off"
            )
            shadowFailed = true
            shadowFbo = 0
            return false
        }
        DiagLog.add("texevent shadow FBO ready")
        return true
    }

    /**
     * Sun shadow depth pass (v4.0.0 fine tier): resident
     * opaque bands within five chunks of the stream
     * centre drawn from the sun into the depth FBO.
     * Casters come from the resident snapshot, not the
     * camera-visible list, so shadows do not pop when
     * turning. Restores viewport/FBO/blend state for the
     * main pass. Returns false when shadows are unusable
     * this frame (caller zeroes the strength).
     */
    private fun renderShadowMap(
        eye: FloatArray,
        sunDirX: Float, sunDirY: Float, sunDirZ: Float
    ): Boolean {
        if (depthProgramLink != 1 &&
            depthPackedProgramLink != 1
        ) {
            return false
        }
        if (!ensureShadowFbo()) return false
        val cx = eye[0] - originX.toFloat()
        val cy = eye[1]
        val cz = eye[2] - originZ.toFloat()
        val dist = 190f
        Matrix.setLookAtM(
            lightView, 0,
            cx + sunDirX * dist, cy + sunDirY * dist,
            cz + sunDirZ * dist,
            cx, cy, cz,
            0f, 1f, 0f
        )
        val r = Lighting.SHADOW_RADIUS
        Matrix.orthoM(
            lightProj, 0, -r, r, -r, r, 20f, 380f
        )
        Matrix.multiplyMM(lightMvp, 0, lightProj, 0, lightView, 0)
        GLES30.glBindFramebuffer(
            GLES30.GL_FRAMEBUFFER, shadowFbo
        )
        GLES30.glViewport(
            0, 0,
            Lighting.SHADOW_MAP_SIZE, Lighting.SHADOW_MAP_SIZE
        )
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glColorMask(false, false, false, false)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(2f, 4f)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        shadowDrawCalls = 0
        var currentPacked: Boolean? = null
        var originMesh: ChunkMesh? = null
        var bandBaseYCache = Float.NaN
        var boundVao = -1
        for (mi in 0 until chunkSnapshotCount) {
            val mesh = chunkSnapshot[mi] ?: continue
            if (mesh.opaqueCount == 0 || !mesh.drawable) continue
            if (ChunkPipeline.distance(
                    mesh.cx, mesh.cz,
                    streamCenterX, streamCenterZ
                ) > 5
            ) {
                continue
            }
            val packed = mesh.packed
            if (packed && depthPackedProgramLink != 1) continue
            if (!packed && depthProgramLink != 1) continue
            if (currentPacked != packed) {
                currentPacked = packed
                GLES30.glUseProgram(
                    if (packed) depthPackedProgram else depthProgram
                )
                GLES30.glUniformMatrix4fv(
                    if (packed) dpuMvp else duMvp,
                    1, false, lightMvp, 0
                )
                originMesh = null
                bandBaseYCache = Float.NaN
            }
            if (mesh !== originMesh) {
                originMesh = mesh
                GLES30.glUniform3f(
                    if (packed) dpuOrigin else duOrigin,
                    ChunkPipeline.chunkOriginUniform(
                        originX, mesh.cx
                    ),
                    0f,
                    ChunkPipeline.chunkOriginUniform(
                        originZ, mesh.cz
                    )
                )
            }
            // Count hoist (v6.236.0): no indices range
            // per chunk in the shadow pass, and the
            // group count is read once per chunk.
            val shadowBandCount = mesh.bands.size
            val shadowGroupCount = mesh.groups.size
            var bi = 0
            while (bi < shadowBandCount) {
                val band = mesh.bands[bi]
                bi++
                if (band.opaqueCount == 0 || band.deep) continue
                val vao: Int
                val indexOffset: Int
                if (packed) {
                    if (band.group >= shadowGroupCount) continue
                    vao = mesh.groups[band.group].vao
                    indexOffset = band.opaqueIndexOffset
                    if (band.minY != bandBaseYCache) {
                        bandBaseYCache = band.minY
                        GLES30.glUniform1f(
                            dpuBandBaseY, band.minY
                        )
                    }
                } else {
                    vao = band.opaqueVao
                    indexOffset = 0
                }
                if (vao == 0) continue
                if (vao != boundVao) {
                    boundVao = vao
                    GLES30.glBindVertexArray(vao)
                }
                GLES30.glDrawElements(
                    GLES30.GL_TRIANGLES, band.opaqueCount,
                    if (packed) {
                        GLES30.GL_UNSIGNED_SHORT
                    } else {
                        GLES30.GL_UNSIGNED_INT
                    },
                    indexOffset
                )
                shadowDrawCalls++
            }
        }
        // Full state restore (v4.0.1): nothing the
        // depth pass touched may leak into the main
        // pass -- FBO, viewport, VAO/EBO, program,
        // texture unit, blend, depth, colour mask
        // and polygon offset all return to the
        // world-draw contract values.
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(
            GLES30.GL_ELEMENT_ARRAY_BUFFER, 0
        )
        GLES30.glUseProgram(0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindSampler(1, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glColorMask(true, true, true, true)
        GLES30.glDepthMask(true)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        if (surfaceWidth > 0 && surfaceHeight > 0) {
            GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        }
        val err = GLES30.glGetError()
        lastShadowGlError = err
        if (err != GLES30.GL_NO_ERROR) {
            // Latch shadows off for this surface
            // generation; the caller zeroes the
            // strength and the world shades without
            // shadows instead of risking the frame.
            DiagLog.add(
                "texevent shadow pass glErr=" + err +
                    ", shadows off"
            )
            shadowFailed = true
            return false
        }
        return true
    }

    /** One visible-band pass: bind + indexed draw per band. */
    private fun drawBandPass(trans: Boolean, nowMs: Long) {
        // Bands are grouped by mesh in both passes, so the
        // fade-in value repeats per band (v1.37.0): compute it
        // once per mesh instead of a division per band per pass.
        var fadeMesh: ChunkMesh? = null
        var fadeValue = 1f
        // Chunk-local vertices (v1.81.0): bands are
        // grouped by mesh, so the per-chunk origin
        // uniform is set once per mesh, not per band.
        var originMesh: ChunkMesh? = null
        // Packed vs float chunks (v1.85.0) draw with
        // different programs; switch only on change.
        // Fallback chunks are rare (oversize band or
        // packing disabled), so switches stay near
        // zero in the common case. Uniforms for both
        // programs were set before the pass.
        var currentPacked: Boolean? = null
        var bandBaseYCache = Float.NaN
        // VAO bind cache (v1.86.0): packed bands of
        // one chunk share a group VAO and sit
        // adjacent in the sorted list, so most binds
        // re-bound the VAO already bound -- a fixed
        // per-band cost inside the 5.4ms draw mean
        // at low face counts.
        var boundVao = -1
        // Own list only (v1.80.0): opaque and
        // translucent bands were split at cull time.
        val bandTotal = if (trans) {
            visibleTransCount
        } else {
            visibleBandCount
        }
        for (i in 0 until bandTotal) {
            val band = if (trans) {
                visibleTransList[i]!!
            } else {
                visibleBandList[i]!!
            }
            val count = if (trans) {
                band.transCount
            } else {
                band.opaqueCount
            }
            if (count == 0) continue
            val mesh = if (trans) {
                visibleTransMeshes[i]!!
            } else {
                visibleBandMeshes[i]!!
            }
            val packed = mesh.packed
            val vao: Int
            val indexOffset: Int
            if (packed) {
                if (band.group >= mesh.groups.size) continue
                vao = mesh.groups[band.group].vao
                indexOffset = if (trans) {
                    band.transIndexOffset
                } else {
                    band.opaqueIndexOffset
                }
            } else {
                vao = if (trans) band.transVao else band.opaqueVao
                indexOffset = 0
            }
            if (vao == 0) continue
            if (currentPacked != packed) {
                currentPacked = packed
                GLES30.glUseProgram(
                    if (packed) packedProgram else chunkProgram
                )
                // Origin/fade caches are per program.
                originMesh = null
            }
            if (mesh !== fadeMesh) {
                fadeMesh = mesh
                fadeValue = chunkFade(mesh, nowMs)
            }
            if (mesh !== originMesh) {
                originMesh = mesh
                GLES30.glUniform3f(
                    if (packed) puOrigin else cuOrigin,
                    ChunkPipeline.chunkOriginUniform(
                        originX, mesh.cx
                    ),
                    0f,
                    ChunkPipeline.chunkOriginUniform(
                        originZ, mesh.cz
                    )
                )
            }
            val fade = fadeValue
            if (packed) {
                if (fade != bandFadeCachePacked) {
                    GLES30.glUniform1f(puChunkFade, fade)
                    bandFadeCachePacked = fade
                }
                if (band.minY != bandBaseYCache) {
                    bandBaseYCache = band.minY
                    GLES30.glUniform1f(puBandBaseY, band.minY)
                }
            } else if (fade != bandFadeCache) {
                GLES30.glUniform1f(cuChunkFade, fade)
                bandFadeCache = fade
            }
            if (vao != boundVao) {
                boundVao = vao
                GLES30.glBindVertexArray(vao)
                cntVaoBinds++
            }
            GLES30.glDrawElements(
                GLES30.GL_TRIANGLES, count,
                if (packed) {
                    GLES30.GL_UNSIGNED_SHORT
                } else {
                    GLES30.GL_UNSIGNED_INT
                },
                indexOffset
            )
            diagDrawCalls++
            diagDrawnFaces += count / 6
        }
    }

    /**
     * Fog-coloured ground disc far below the terrain: ungenerated
     * distance reads as hazy land/water instead of open sky void.
     */
    private fun drawHorizonDisc(sky: FloatArray) {
        val eye = cameraPos()
        val cy = state.world.seaLevel - 0.6f
        val radius = max(
            260f,
            state.viewChunks.coerceIn(
                ChunkPipeline.MIN_VIEW_CHUNKS,
                ChunkPipeline.MAX_VIEW_CHUNKS
            ) * World.CHUNK + 120f
        )
        val segments = 40
        val data = horizonData
        data.clear()
        val r = sky[0] * 0.82f + 0.10f
        val g = sky[1] * 0.86f + 0.12f
        val b = sky[2] * 0.90f + 0.08f
        for (seg in 0 until segments) {
            // Static unit-circle table (v1.33.0): was ~160 trig
            // calls every frame for fixed segment angles.
            data.add(eye[0]); data.add(cy); data.add(eye[2])
            data.add(r); data.add(g); data.add(b)
            data.add(eye[0] + Perf.HORIZON_COS[seg] * radius)
            data.add(cy)
            data.add(eye[2] + Perf.HORIZON_SIN[seg] * radius)
            data.add(r); data.add(g); data.add(b)
            data.add(eye[0] + Perf.HORIZON_COS[seg + 1] * radius)
            data.add(cy)
            data.add(eye[2] + Perf.HORIZON_SIN[seg + 1] * radius)
            data.add(r); data.add(g); data.add(b)
        }
        GLES30.glUseProgram(lineProgram)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        drawColored(data.arr, GLES30.GL_TRIANGLES, 0.85f, count = data.size)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** C++ HUD / main menu, drawn over the world in the same GL context. */
    private fun drawNativeUi() {
        if (!NativeUi.ready) return
        try {
            NativeUi.applyPendingPanelOnGlThread()
            if (state.panelKind != 0) {
                NativeUi.nativePanelDraw()
                return
            }
            if (state.playing) {
                // 10 usable + backpack key cell (v6.82.0).
                val usable = min(state.hotbar.size, 10)
                val n = usable + 1
                for (i in 0 until usable) {
                    val count = BagSlots.slotCount(
                        state.hotbar, i,
                        state.inventory.count(state.hotbar[i])
                    )
                    // Empty is empty (v6.84.0): survival
                    // count-0 slots show nothing, no x0.
                    hudItems[i] = BagSlots.displayItem(
                        state.hotbar[i], count,
                        state.inventory.creative
                    )
                    hudCounts[i] = count
                }
                hudItems[usable] = -2 // backpack key
                hudCounts[usable] = 0
                val items = if (n == hudItems.size) hudItems else hudItems.copyOf(n)
                val counts = if (n == hudCounts.size) hudCounts else hudCounts.copyOf(n)
                for (i in 0 until usable) {
                    hudDurability[i] =
                        state.durability.fraction(state.hotbar[i])
                }
                hudDurability[usable] = -1f
                val durs = if (n == hudDurability.size) {
                    hudDurability
                } else {
                    hudDurability.copyOf(n)
                }
                updateMinimapCache()
                val markerX = if (state.hasRespawn) {
                    state.respawnX
                } else {
                    state.world.spawnX()
                }
                val markerZ = if (state.hasRespawn) {
                    state.respawnZ
                } else {
                    state.world.spawnZ()
                }
                var mask = 0
                if (state.jumpHeld) mask = mask or 1
                if (state.digHeld) mask = mask or 2
                if (state.placeHeld) mask = mask or 4
                if (state.downHeld) mask = mask or 8
                NativeUi.nativeDrawHud(
                    state.fly, state.selected, state.inventory.creative,
                    state.joyX, state.joyForward, state.sprintHeld, mask,
                    state.joyScale, state.joyAlpha, items, counts,
                    state.health, state.air, state.hurtFlash,
                    durs, minimapColors,
                    if (state.showMinimap) state.minimapMode else 0,
                    state.yaw, (markerX - state.pxD).toFloat(),
                    (markerZ - state.pzD).toFloat(),
                    state.sleepFade, Hunger.displayPoints(state.hunger),
                    state.buttonScale,
                    HudLayout.idleAlpha(
                        (System.currentTimeMillis() - state.lastTouchMs) / 1000f
                    ),
                    state.hudLayout,
                    if (state.inventory.creative) {
                        -1
                    } else {
                        state.experience.level
                    },
                    state.experience.fraction()
                )
            } else {
                NativeUi.nativeDrawMenu(state.hasSaveUi)
            }
        } catch (e: Throwable) {
            // Native UI failure must never take the game down.
        }
    }

    /** Squared XZ distance from eye to a chunk box's nearest
     *  point (v1.31.0 fog culling). */
    private inline fun nearestChunkDistSq(
        eyeX: Float, eyeZ: Float, minX: Float, minZ: Float
    ): Float {
        val dx = when {
            eyeX < minX -> minX - eyeX
            eyeX > minX + World.CHUNK -> eyeX - (minX + World.CHUNK)
            else -> 0f
        }
        val dz = when {
            eyeZ < minZ -> minZ - eyeZ
            eyeZ > minZ + World.CHUNK -> eyeZ - (minZ + World.CHUNK)
            else -> 0f
        }
        return dx * dx + dz * dz
    }

    /** 0..1 fade-in for freshly uploaded chunks (0.4s, v1.13.0). */
    private inline fun chunkFade(mesh: ChunkMesh, nowMs: Long): Float {
        if (mesh.uploadedAtMs == 0L) return 1f
        // Settled meshes (v1.88.0): almost every
        // resident chunk finished fading long ago;
        // skip the division per mesh per pass.
        if (nowMs - mesh.uploadedAtMs >= 400L) return 1f
        return ((nowMs - mesh.uploadedAtMs) / 400f).coerceIn(0f, 1f)
    }

    /**
     * Grow the shared quad index buffer to cover [faces].
     *
     * Scratch-alias bug (fixed v1.79.0, the transparent-
     * world root cause): this used `val ids = glIdScratch`,
     * the same IntArray the old-buffer delete wrote into.
     * Growth generated the new EBO into ids[0], then
     * `glIdScratch[0] = quadIbo` overwrote it with the old
     * id, the delete removed the old buffer, and finally
     * `quadIbo = ids[0]` read back the just-deleted old
     * name while quadIboFaces rose, so it never rebuilt.
     * The new EBO leaked unnamed; once a world reset
     * deleted every VAO/VBO, all new chunk/far VAOs bound
     * a dead name/empty EBO and glDrawElements produced
     * zero fragments while CPU face counters kept rising
     * (preview visible, first entry partial, re-entry and
     * new worlds fully transparent, grey fallback never
     * reached because no fragment is ever shaded).
     * Independent ids array, new id captured in a val,
     * and the superseded EBO is retired, not deleted,
     * until the surface generation ends.
     */
    private fun ensureQuadIndexBuffer(faces: Int) {
        if (faces <= quadIboFaces && quadIbo != 0) return
        val target = max(faces, max(4096, quadIboFaces * 2))
        val pattern = ChunkMesher.indexPattern(target)
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        val newId = ids[0]
        if (newId == 0) return
        val buf = java.nio.ByteBuffer
            .allocateDirect(pattern.size * 4)
            .order(ByteOrder.nativeOrder()).asIntBuffer()
        buf.put(pattern).position(0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, newId)
        GLES30.glBufferData(
            GLES30.GL_ELEMENT_ARRAY_BUFFER, pattern.size * 4, buf,
            GLES30.GL_STATIC_DRAW
        )
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
        val previous = quadIbo
        if (previous != 0) retiredIbos.add(previous)
        quadIbo = newId
        quadIboFaces = target
        DiagLog.add(
            "texevent quadIbo grow id=" + newId +
                " faces=" + target + " retired=" +
                retiredIbos.size
        )
    }

    /**
     * Reuse a band VAO when nothing it captured changed
     * (v1.31.0): same VBO (sub-data upload) and same shared
     * index buffer means identical attribute state, so the
     * delete+recreate per remesh was pure GL churn. A regrown
     * index buffer forces a rebuild, as does a new VBO.
     */
    private fun reuseOrMakeVao(
        oldVao: Int, oldIbo: Int, vbo: Int, faces: Int,
        chunkFormat: Boolean = false
    ): Int {
        if (faces <= 0 || vbo == 0) {
            deleteVao(oldVao)
            return 0
        }
        ensureQuadIndexBuffer(faces)
        if (oldVao != 0 && oldIbo == quadIbo && quadIbo != 0) {
            return oldVao
        }
        deleteVao(oldVao)
        return makeIndexedVao(vbo, faces, chunkFormat)
    }

    /**
     * Build a VAO for one indexed vertex buffer (v1.28.0):
     * attribute pointers + shared index buffer captured once,
     * so drawing is bind + drawElements. Returns 0 on failure
     * or empty input; the band then simply does not draw and
     * the missing-scan self-heal rebuilds it.
     */
    private fun makeIndexedVao(
        vbo: Int, faces: Int, chunkFormat: Boolean = false
    ): Int {
        if (vbo == 0 || faces <= 0) return 0
        ensureQuadIndexBuffer(faces)
        if (quadIbo == 0) return 0
        // Independent array (v1.79.0 alias audit): never
        // hold a generated name in shared scratch.
        val ids = IntArray(1)
        GLES30.glGenVertexArrays(1, ids, 0)
        if (ids[0] == 0) return 0
        val vao = ids[0]
        // Chunk bands: 7 floats/vertex with tile index (v1.29.0);
        // far terrain: 6 floats/vertex atlas UV.
        val stride = if (chunkFormat) 28 else 24
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glEnableVertexAttribArray(aPosLoc)
        GLES30.glVertexAttribPointer(
            aPosLoc, 3, GLES30.GL_FLOAT, false, stride, 0
        )
        GLES30.glEnableVertexAttribArray(aUvLoc)
        GLES30.glVertexAttribPointer(
            aUvLoc, 2, GLES30.GL_FLOAT, false, stride, 12
        )
        GLES30.glEnableVertexAttribArray(aShadeLoc)
        GLES30.glVertexAttribPointer(
            aShadeLoc, 1, GLES30.GL_FLOAT, false, stride, 20
        )
        if (chunkFormat && aTileLoc >= 0) {
            GLES30.glEnableVertexAttribArray(aTileLoc)
            GLES30.glVertexAttribPointer(
                aTileLoc, 1, GLES30.GL_FLOAT, false, stride, 24
            )
        }
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, quadIbo)
        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return vao
    }

    private fun deleteVao(vao: Int) {
        if (vao != 0) {
            glIdScratch[0] = vao
            GLES30.glDeleteVertexArrays(1, glIdScratch, 0)
        }
    }

    private fun deleteFarBuffers(far: FarMesh) {
        deleteVao(far.vao)
        far.vao = 0
        far.vaoIbo = 0
        if (far.vbo != 0) {
            glIdScratch[0] = far.vbo
            GLES30.glDeleteBuffers(1, glIdScratch, 0)
            far.vbo = 0
        }
        far.count = 0
    }

    /** Eye position into [eyeScratch]; read immediately, do not retain. */
    private fun cameraPos(): FloatArray {
        if (state.playing) {
            // Position sanitized like yaw/pitch (v1.79.0):
            // a non-finite saved/physics position must not
            // poison the MVP and erase the world.
            eyeScratch[0] = GlWorldState.sanitizeCoord(
                state.px, state.world.spawnX()
            )
            eyeScratch[1] = GlWorldState.sanitizeCoord(
                state.eyeY(), state.world.seaLevel + 12f
            )
            eyeScratch[2] = GlWorldState.sanitizeCoord(
                state.pz, state.world.spawnZ()
            )
        } else {
            val cx = state.world.spawnX()
            val cz = state.world.spawnZ()
            eyeScratch[0] = cx + cos(menuAngle) * 42f
            eyeScratch[1] = 34f
            eyeScratch[2] = cz + sin(menuAngle) * 42f
        }
        return eyeScratch
    }

    private fun setupCamera() {
        if (state.playing) {
            // Finite, clamped look angles (v1.74.0): a bad
            // saved yaw/pitch made the MVP non-finite, so
            // draws were issued but nothing rasterized,
            // while the menu preview camera stayed fine.
            val pitch = GlWorldState.sanitizePitch(state.pitch)
            val yaw = GlWorldState.sanitizeYaw(state.yaw)
            Matrix.setIdentityM(view, 0)
            Matrix.rotateM(view, 0, -Math.toDegrees(pitch.toDouble()).toFloat(), 1f, 0f, 0f)
            Matrix.rotateM(view, 0, Math.toDegrees(yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            // Camera-relative view (v1.80.0): translate
            // by eye-minus-origin (a few hundred blocks
            // at most) instead of the absolute eye, so
            // the MVP stays precise at any distance.
            originX = ChunkPipeline.renderOrigin(
                if (state.pxD.isFinite()) state.pxD
                else state.world.spawnX().toDouble()
            )
            originZ = ChunkPipeline.renderOrigin(
                if (state.pzD.isFinite()) state.pzD
                else state.world.spawnZ().toDouble()
            )
            Matrix.translateM(
                view, 0,
                -ChunkPipeline.relativeCoord(
                    if (state.pxD.isFinite()) state.pxD
                    else state.world.spawnX().toDouble()
                ),
                -GlWorldState.sanitizeCoord(
                    state.eyeY(), state.world.seaLevel + 12f
                ),
                -ChunkPipeline.relativeCoord(
                    if (state.pzD.isFinite()) state.pzD
                    else state.world.spawnZ().toDouble()
                )
            )
        } else {
            originX = ChunkPipeline.renderOrigin(
                state.world.spawnX().toDouble()
            )
            originZ = ChunkPipeline.renderOrigin(
                state.world.spawnZ().toDouble()
            )
            val eye = cameraPos()
            Matrix.setLookAtM(
                view, 0,
                eye[0] - originX.toFloat(), eye[1],
                eye[2] - originZ.toFloat(),
                state.world.spawnX() - originX.toFloat(), 18f,
                state.world.spawnZ() - originZ.toFloat(),
                0f, 1f, 0f
            )
        }
    }

    // ---- day / night ---------------------------------------------------

    // Sun trig cache (v1.43.0): sin/cos of the day angle were
    // recomputed by daylight, sky colour, the sun tint,
    // weather, stars and the sun/moon billboards — about six
    // sin calls a frame for one value that only changes when
    // timeOfDay does. Same floats, computed once per value.
    private var sunCacheTime = Float.NaN
    private var sunSinCache = 0f
    private var sunCosCache = 1f

    private fun refreshSunCache() {
        // Non-finite time would NaN the sky/brightness
        // and dye every fragment NaN (v1.79.0).
        val t = if (state.timeOfDay.isFinite()) {
            state.timeOfDay
        } else {
            0.12f
        }
        if (t != sunCacheTime) {
            sunCacheTime = t
            val angle = t * Math.PI.toFloat() * 2f
            sunSinCache = sin(angle)
            sunCosCache = cos(angle)
        }
    }

    private inline fun sunSin(): Float {
        refreshSunCache()
        return sunSinCache
    }

    private inline fun sunCos(): Float {
        refreshSunCache()
        return sunCosCache
    }

    private inline fun daylight(): Float {
        // timeOfDay: 0 sunrise, 0.25 noon, 0.5 sunset, 0.75 midnight
        val s = sunSin()
        return ((s + 0.25f) / 1.1f).coerceIn(0f, 1f)
    }

    private inline fun brightness(): Float =
        if (state.world.isDimension) {
            // Star-sand dimension: permanent violet dusk (v1.20.0).
            0.66f
        } else {
            // Exposure calibration (v1.25.0): midday lifted from
            // 1.00 to ~1.12 at the default tier, night floor a
            // touch higher, weather dimming softened.
            (0.52f + 0.60f * daylight()) *
                (0.78f + 0.22f * weather.skyDim()) *
                Perf.brightnessFactor(state.brightnessIndex)
        }

    private fun skyColor(): FloatArray {
        if (state.world.isDimension) {
            skyScratch[0] = 0.30f
            skyScratch[1] = 0.14f
            skyScratch[2] = 0.34f
            return skyScratch
        }
        val d = daylight()
        val s = sunSin()
        val dawn = max(0f, 1f - abs(s) * 3.2f) // warm band near sunrise/sunset
        // Neutral-warm noon sky (v1.25.0): less blue dominance,
        // brighter horizon; dawn band unchanged in spirit.
        var r = 0.04f + d * 0.54f + dawn * 0.32f
        var g = 0.06f + d * 0.68f + dawn * 0.12f
        var b = 0.13f + d * 0.77f - dawn * 0.10f
        // Weather greys and dims the sky (rain more than snow).
        val dim = weather.skyDim()
        val grey = (r + g + b) / 3f
        val mixAmt = (1f - dim) * 0.8f
        r = (r + (grey - r) * mixAmt) * dim
        g = (g + (grey - g) * mixAmt) * dim
        b = (b + (grey - b) * mixAmt) * dim
        // Lightning flash brightens the whole sky briefly.
        val fl = weather.flash * 0.55f
        skyScratch[0] = min(1f, r + fl)
        skyScratch[1] = min(1f, g + fl)
        skyScratch[2] = min(1f, b + fl * 1.1f)
        return skyScratch
    }

    // ---- gameplay tick ---------------------------------------------------

    private fun tick(dt: Float) {
        // Survival never flies (v1.17.0): switching modes or loading
        // an old save with flight on lands the player safely.
        if (!state.inventory.creative && state.fly) {
            state.fly = false
            fallProtectTimer = 3f
            onToast?.invoke("生存模式不能飞行，已落地")
        }
        if (fallProtectTimer > 0f) fallProtectTimer -= dt
        processPendingDrop()
        drainRemoteEdits()
        // Deferred death (v1.13.0): hurtPlayer can run inside the
        // monster iterator; clearing monsters there crashed with
        // ConcurrentModificationException on the next it.next().
        // Respawn is processed here, outside every iteration.
        if (pendingDeath) {
            pendingDeath = false
            processDeath()
        }
        val timeBefore = state.timeOfDay
        state.timeOfDay = (state.timeOfDay + dt / 600f) % 1f
        // Dawn restock (v1.18.0): crossing sunrise (or sleeping
        // through the night) refills every villager's trade stock.
        if (prevTimeOfDay >= 0f &&
            ((timeBefore < 0.02f && state.timeOfDay >= 0.02f) ||
                state.timeOfDay < timeBefore - 0.5f)
        ) {
            state.villagerBook.restockAll()
        }
        prevTimeOfDay = state.timeOfDay
        if (minimapTimer > 0f) minimapTimer -= dt
        if (hungryToastTimer > 0f) hungryToastTimer -= dt
        if (state.sleepFade > 0f) {
            state.sleepFade = max(0f, state.sleepFade - dt * 1.4f)
        }
        val w = state.world
        // Immersion at feet/waist/eye (v4.3.0): the old
        // feet-only check flickered off while floating
        // at the surface, so dive control fought gravity
        // and the player auto-floated instead of diving.
        val feetBlock = w.get(
            floor(state.pxD).toInt(), floor(state.py + 0.4f).toInt(),
            floor(state.pzD).toInt()
        )
        val waistBlock = w.get(
            floor(state.pxD).toInt(), floor(state.py + 1.0f).toInt(),
            floor(state.pzD).toInt()
        )
        val eyeBlock = w.get(
            floor(state.pxD).toInt(), floor(state.eyeY()).toInt(),
            floor(state.pzD).toInt()
        )
        val inLava = Fluid.isLava(feetBlock) ||
            Fluid.isLava(waistBlock) || Fluid.isLava(eyeBlock)
        val inWater = Fluid.isFluid(feetBlock) ||
            Fluid.isFluid(waistBlock) || Fluid.isFluid(eyeBlock)
        val fluidKind = Fluid.kindOf(feetBlock)
            ?: Fluid.kindOf(waistBlock)
            ?: Fluid.kindOf(eyeBlock)
        if (portalCooldown > 0f) portalCooldown -= dt
        // Lava burns (v1.20.0): steady ticks while standing in it,
        // creative immune; buoyancy above still lets you climb out.
        if (inLava && !state.inventory.creative) {
            lavaTimer -= dt
            if (lavaTimer <= 0f) {
                lavaTimer = Survival.LAVA_TICK_SECONDS
                hurtCooldown = 0f
                hurtPlayer(
                    Survival.LAVA_DAMAGE, state.pxD, state.pzD + 0.1
                )
                onToast?.invoke("熔岩烫伤！快上岸")
            }
        } else {
            lavaTimer = 0f
        }

        val canSprint = Hunger.canSprint(
            state.hunger, state.inventory.creative
        )
        val sprinting = state.sprintHeld && canSprint
        if (state.sprintHeld && !canSprint && !state.fly &&
            hungryToastTimer <= 0f
        ) {
            hungryToastTimer = 6f
            onToast?.invoke("太饿了，跑不动，吃点东西吧")
        }
        val speed = when {
            state.fly -> if (state.sprintHeld) 17f else 11f
            inLava -> 3.4f * Fluid.dragFactor(Fluid.Kind.LAVA)
            inWater -> if (sprinting) 5.4f else 4.2f
            sprinting -> 8.4f
            else -> 5.4f
        }
        val fx = sin(state.yaw)
        val fz = -cos(state.yaw)
        val rx = cos(state.yaw)
        val rz = sin(state.yaw)
        var wishX = fx * state.joyForward + rx * state.joyX
        var wishZ = fz * state.joyForward + rz * state.joyX
        val len = kotlin.math.sqrt(wishX * wishX + wishZ * wishZ)
        if (len > 1f) { wishX /= len; wishZ /= len }
        state.vx = wishX * speed + knockX
        state.vz = wishZ * speed + knockZ
        // Current push (v3.7.0): flowing fluid carries the
        // player downstream; still source water does not.
        if (inWater && !state.fly && fluidKind != null) {
            Fluid.flowVector(
                floor(state.pxD).toInt(),
                floor(state.py + 0.4f).toInt(),
                floor(state.pzD).toInt(),
                { gx, gy, gz -> w.get(gx, gy, gz) },
                flowPush
            )
            state.vx += flowPush[0]
            state.vz += flowPush[2]
        }
        knockX *= max(0f, 1f - dt * 7f)
        knockZ *= max(0f, 1f - dt * 7f)

        // Minecarts (v1.27.0): carts move first; a rider then
        // sits on the cart instead of walking. Jump dismounts.
        if (rideCooldown > 0f) rideCooldown -= dt
        tickCarts(dt, wishX, wishZ)
        val rideCart = ridingCart()
        if (ride.riding && rideCart == null) {
            ride.forceDismount()
        }
        state.ridingCart = ride.riding
        state.cartSpeed = rideCart?.speed() ?: 0f
        if (ride.riding && rideCart != null) {
            if (state.jumpHeld && rideCooldown <= 0f) {
                dismountCart(hop = true)
            } else {
                state.pxD = rideCart.xD
                state.py = rideCart.y + 0.55f
                state.pzD = rideCart.zD
                state.vx = rideCart.vx
                state.vz = rideCart.vz
                state.vy = 0f
                state.onGround = true
                knockX = 0f
                knockZ = 0f
            }
        }
        val ridingNow = ride.riding

        if (ridingNow) {
            state.vy = 0f
        } else if (state.fly) {
            state.vy = when {
                inWater && state.downHeld && !state.jumpHeld -> -3.6f
                inWater && state.jumpHeld && !state.downHeld -> 4.4f
                state.jumpHeld -> 8.5f
                state.downHeld -> -8.5f
                else -> 0f
            }
        } else if (inWater) {
            // Swim control (v1.24.0): hold down to dive, hold jump
            // to rise, neither drifts up to float. The old buoyancy
            // always pushed up, so diving was impossible.
            val headInWater = w.get(
                floor(state.pxD).toInt(), floor(state.eyeY()).toInt(), floor(state.pzD).toInt()
            ).let { Fluid.isFluid(it) }
            val targetVy = Fluid.buoyancyVy(
                fluidKind ?: Fluid.Kind.WATER,
                state.downHeld, state.jumpHeld, headInWater
            )
            val vyRate = if (state.downHeld) 9f else 6f
            state.vy += (targetVy - state.vy) *
                min(1f, dt * vyRate)
            state.vy = state.vy.coerceIn(-4.2f, 4.4f)
        } else {
            state.vy -= Movement.GRAVITY * dt
            if (state.vy < -44f) state.vy = -44f
            if (state.jumpHeld && state.onGround) {
                // Apex about 1.25 blocks: up one block, never two (v1.9.0).
                jumpStartY = state.py
                state.vy = Movement.JUMP_VELOCITY
                state.onGround = false
                onJump?.invoke()
            }
        }
        if (inWater && !wasInWater && state.vy < -2f) onSplash?.invoke()
        wasInWater = inWater

        if (!ridingNow) {
            moveAxis(0, state.vx * dt, inWater)
            moveAxis(2, state.vz * dt, inWater)
            state.onGround = false
            moveAxis(1, state.vy * dt, inWater)
        }
        if (state.py < 1f) { // safety net: back to spawn, never stuck forever
            state.px = w.spawnX()
            state.pz = w.spawnZ()
            state.py = w.spawnY()
            state.vy = 0f
        }
        // Footsteps while walking on the ground.
        val moving = abs(state.vx) + abs(state.vz) > 0.8f
        if (state.onGround && moving && !state.fly && !ridingNow) {
            stepTimer -= dt * if (state.sprintHeld) 1.5f else 1f
            if (stepTimer <= 0f) {
                stepTimer = 0.38f
                onStep?.invoke(
                    w.get(
                        floor(state.pxD).toInt(),
                        floor(state.py - 0.5f).toInt(),
                        floor(state.pzD).toInt()
                    )
                )
            }
        }
        tickSurvival(dt, inWater)
        if (!w.isDimension) {
            tickWeather(dt)
            tickAnimals(dt)
            tickVillagers(dt)
            tickWaterfall(dt)
        } else {
            if (state.weatherKind != 0) {
                state.weatherKind = 0
                onRainLevel?.invoke(0f)
            }
            // Dimension still reports ambience context
            // (v4.1.0): cave loop + ducked music there.
            rainReportTimer -= dt
            if (rainReportTimer <= 0f) {
                rainReportTimer = 0.7f
                onAmbience?.invoke(
                    lastBiome,
                    Survival.isNight(state.timeOfDay),
                    false, false, true, 0, state.playing
                )
            }
        }
        tickWaterFlow(dt)
        tickFarming(dt)
        tickSignalPlates(dt)
        tickFishing(dt)

        state.lookDirInto(dirScratch)
        val dir = dirScratch
        val hit = w.raycastD(state.pxD, state.eyeY().toDouble(), state.pzD, dir[0], dir[1], dir[2], 7f)
        state.hit = hit
        tickAttack(dt, hit)
        tickDig(dt, hit)
        tickPlace(dt, hit)
        // Star gate (v1.20.0): walking into the portal sheet asks the
        // activity to swap worlds. Cooldown stops bounce-back; the
        // swap itself runs on the UI thread like a save load.
        if (portalCooldown <= 0f) {
            val bodyBlock = w.get(
                floor(state.pxD).toInt(), floor(state.py + 0.9f).toInt(),
                floor(state.pzD).toInt()
            )
            if (Blocks.isStarGate(bodyBlock)) {
                portalCooldown = 3f
                state.sleepFade = 1f
                spawnParticles(
                    floor(state.pxD).toInt(), floor(state.py + 1f).toInt(),
                    floor(state.pzD).toInt(), Blocks.STAR_GATE, 30
                )
                onPortal?.invoke()
            }
        }
    }

    // ---- survival: health, drowning, monsters ---------------------------

    private fun hurtPlayer(damage: Int, fromX: Double, fromZ: Double) {
        if (damage <= 0 || state.inventory.creative) return
        if (hurtCooldown > 0f) return
        hurtCooldown = 0.5f
        sinceHurt = 0f
        regenTimer = 0f
        state.health = max(0, state.health - damage)
        state.hurtFlash = 1f
        val dx = (state.pxD - fromX).toFloat()
        val dz = (state.pzD - fromZ).toFloat()
        val len = kotlin.math.sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
        knockX = dx / len * 6f
        knockZ = dz / len * 6f
        onHurt?.invoke()
        if (state.health <= 0 && !pendingDeath) {
            // Defer to tick() head: never teleport/clear monsters
            // from inside an iterator (death-respawn crash, v1.13.0).
            pendingDeath = true
            state.health = Survival.MAX_HEALTH
        }
    }

    /** Death respawn, run only from tick() head (no active iterators). */
    private fun processDeath() {
        val w = state.world
        val bedOk = state.hasRespawn &&
            state.respawnXD.isFinite() && state.respawnY.isFinite() &&
            state.respawnZD.isFinite() &&
            w.get(
                floor(state.respawnXD).toInt(),
                floor(state.respawnY - 1f).toInt(),
                floor(state.respawnZD).toInt()
            ).let { Blocks.isBed(it) }
        if (bedOk) {
            state.pxD = state.respawnXD
            state.py = state.respawnY
            state.pzD = state.respawnZD
        } else {
            state.px = w.spawnX()
            state.pz = w.spawnZ()
            state.py = w.spawnY()
        }
        state.vx = 0f; state.vy = 0f; state.vz = 0f
        knockX = 0f; knockZ = 0f
        state.health = Survival.MAX_HEALTH
        ride.forceDismount()
        state.ridingCart = false
        state.cartSpeed = 0f
        // Death keeps the level, halves progress (v1.19.0).
        state.experience.onDeath()
        state.hunger = max(state.hunger, Hunger.MAX * 0.5f)
        state.air = 1f
        airLeft = Survival.AIR_SECONDS
        hurtCooldown = 2f
        fishing.cancel()
        monsters.clear()
        onDeath?.invoke()
    }

    private fun tickSurvival(dt: Float, inWater: Boolean) {
        val creative = state.inventory.creative
        if (state.hurtFlash > 0f) {
            state.hurtFlash = max(0f, state.hurtFlash - dt * 2.2f)
        }
        hurtCooldown = max(0f, hurtCooldown - dt)
        attackCooldown = max(0f, attackCooldown - dt)
        sinceHurt += dt

        // Fall damage by accumulated distance (v6.79.0):
        // downward travel while airborne counts, upward
        // jump travel does not; water/flight reset it.
        if (prevPyForFall.isNaN()) prevPyForFall = state.py
        if (!state.onGround && !inWater && !state.fly) {
            val dropped = prevPyForFall - state.py
            if (dropped > 0f) fallDistance += dropped
        }
        if (!wasOnGround && state.onGround && !inWater && !state.fly &&
            fallProtectTimer <= 0f
        ) {
            val below = state.world.get(
                floor(state.pxD).toInt(),
                floor(state.py - 0.5f).toInt(),
                floor(state.pzD).toInt()
            )
            val damage = Survival.fallDamageForDistance(
                fallDistance, Blocks.isBed(below)
            )
            if (damage > 0) hurtPlayer(damage, state.pxD, state.pzD + 0.1)
        }
        if (state.onGround || inWater || state.fly) {
            fallDistance = 0f
        }
        prevPyForFall = state.py
        wasOnGround = state.onGround
        prevVy = state.vy

        if (creative) {
            state.health = Survival.MAX_HEALTH
            state.hunger = Hunger.MAX
            state.air = 1f
            airLeft = Survival.AIR_SECONDS
            if (monsters.isNotEmpty()) monsters.clear()
            return
        }

        // Hunger: passive + sprinting costs (creative handled above).
        var hungerCost = Hunger.PASSIVE_COST_PER_SECOND * dt
        val movingFast = state.sprintHeld &&
            Hunger.canSprint(state.hunger, false) && !state.fly &&
            (abs(state.vx) + abs(state.vz) > 1f)
        if (movingFast) hungerCost += Hunger.SPRINT_COST_PER_SECOND * dt
        state.hunger = (state.hunger - hungerCost).coerceAtLeast(0f)
        // Starving (user rule v6.79.0): at/below 3
        // drumsticks, very slow drain, stops at 1 heart.
        if (Hunger.isStarving(state.hunger) &&
            state.health > Hunger.STARVE_FLOOR_HEALTH
        ) {
            starveTimer += dt
            if (starveTimer >= Hunger.STARVE_TICK_SECONDS) {
                starveTimer = 0f
                state.health = Hunger.starveHealth(state.health)
                state.hurtFlash = 0.7f
                onHurt?.invoke()
            }
        } else {
            starveTimer = 0f
        }

        // Drowning: air drains with the head underwater.
        val headInWater = WaterFlow.isWater(
            state.world.get(
                floor(state.pxD).toInt(), floor(state.eyeY()).toInt(),
                floor(state.pzD).toInt()
            )
        )
        if (headInWater) {
            // 潜息 (v1.34.0): held tool slows air drain.
            airLeft -= dt * Enchants.breathDrainFactor(heldItem())
            if (airLeft <= 0f) {
                airLeft = 0f
                drownTimer -= dt
                if (drownTimer <= 0f) {
                    drownTimer = Survival.DROWN_TICK_SECONDS
                    hurtCooldown = 0f
                    hurtPlayer(
                        Survival.DROWN_DAMAGE, state.pxD, state.pzD + 0.1
                    )
                }
            }
        } else {
            airLeft = min(Survival.AIR_SECONDS, airLeft + dt * 4f)
            drownTimer = 0f
        }
        state.air = (airLeft / Survival.AIR_SECONDS).coerceIn(0f, 1f)

        // Slow regeneration once quiet and well fed; costs hunger.
        if ((state.health >= 1 && state.health < Survival.MAX_HEALTH) &&
            sinceHurt > Survival.REGEN_DELAY_SECONDS &&
            Hunger.canRegen(state.hunger, false)
        ) {
            regenTimer += dt
            if (regenTimer >= Survival.REGEN_INTERVAL_SECONDS) {
                regenTimer = 0f
                state.health += 1
                state.hunger = (state.hunger - Hunger.REGEN_COST)
                    .coerceAtLeast(0f)
            }
        }

        // Hot-spring soak (v4.3.0): standing in a
        // spring pool heals 1 point every 2 seconds,
        // no hunger cost. Checked only while hurt.
        val inSpring = if (
            (state.health >= 1 && state.health < Survival.MAX_HEALTH) &&
            state.world.generatorVersion >= 17 &&
            !state.world.isDimension &&
            WaterFlow.isWater(
                state.world.get(
                    floor(state.pxD).toInt(),
                    floor(state.py).toInt(),
                    floor(state.pzD).toInt()
                )
            )
        ) {
            val site = state.world.siteNear(
                floor(state.pxD).toInt(),
                floor(state.pzD).toInt(), 12
            )
            site != null &&
                site[4] == ExpeditionSites.SPRING &&
                state.py >= site[1] - 2f &&
                state.py <= site[1] + 3f
        } else {
            false
        }
        if (inSpring) {
            springTimer += dt
            if (springTimer >=
                Survival.SPRING_HEAL_INTERVAL_SECONDS
            ) {
                springTimer = 0f
                state.health =
                    Survival.springHealedHealth(state.health)
            }
        } else {
            springTimer = 0f
        }

        tickMonsters(dt)
    }

    private var guardSpawnTimer = 0f

    /**
     * Mansion guards (v1.86.0): when the player is within
     * 72 blocks of a manor, its living guards spawn at
     * their floor anchors (bounded by the monster cap,
     * killed guards stay dead via the persisted mask).
     * Anchors inside unloaded chunks or on top of the
     * player wait for a later pass.
     */
    private fun tickMansionGuards(dt: Float) {
        val w = state.world
        if (w.isDimension || w.generatorVersion < 14) return
        guardSpawnTimer -= dt
        if (guardSpawnTimer > 0f) return
        guardSpawnTimer = 1.5f
        val mansion = w.mansionNear(
            floor(state.pxD).toInt(), floor(state.pzD).toInt(), 72
        ) ?: return
        val key = MansionState.key(mansion[0], mansion[2])
        val killed = synchronized(state.mansionLock) {
            state.mansionEntries[key] ?: 0
        }
        val plan = Mansion.plan(mansion[4])
        for ((index, anchor) in plan.guards.withIndex()) {
            if (monsters.size >= Survival.MAX_MONSTERS) return
            if (killed and (1 shl index) != 0) continue
            if (monsters.any {
                    it.guard && it.guardKey == key &&
                        it.guardIndex == index
                }
            ) {
                continue
            }
            val off = Mansion.localToOffset(
                anchor[0], anchor[1], mansion[3]
            )
            val ax = mansion[0] + off[0]
            val az = mansion[2] + off[1]
            val ay = mansion[1] + anchor[2]
            if (!w.isChunkLoaded(
                    w.chunkXOf(ax), w.chunkZOf(az)
                )
            ) {
                continue
            }
            val pdx = ax + 0.5f - state.px
            val pdz = az + 0.5f - state.pz
            if (pdx * pdx + pdz * pdz < 64f) continue
            if (Blocks.isSolid(w.get(ax, ay, az)) ||
                Blocks.isSolid(w.get(ax, ay + 1, az)) ||
                !Blocks.isSolid(w.get(ax, ay - 1, az))
            ) {
                continue
            }
            val guard = Monster(
                ax + 0.5f, ay + 0.01f, az + 0.5f,
                if (index % 3 == 2) 1 else 0
            )
            guard.guard = true
            guard.guardKey = key
            guard.guardIndex = index
            guard.anchorX = ax + 0.5f
            guard.anchorY = ay.toFloat()
            guard.anchorZ = az + 0.5f
            monsters.add(guard)
        }
    }

    private var towerGuardTimer = 0f
    private val separationScratch = FloatArray(2)

    /**
     * Watchtower guards (v4.2.0): two watchers per tower
     * (door yard + platform), spawned when the player is
     * within 64 blocks; killed guards stay dead via the
     * shared persisted mask (bits 16/17, above the
     * mansion guard bits, so the two never collide).
     */
    private fun tickTowerGuards(dt: Float) {
        val w = state.world
        if (w.isDimension || w.generatorVersion < 16) return
        towerGuardTimer -= dt
        if (towerGuardTimer > 0f) return
        towerGuardTimer = 1.5f
        val tower = w.towerNear(
            floor(state.pxD).toInt(), floor(state.pzD).toInt(), 64
        ) ?: return
        val key = MansionState.key(tower[0], tower[2])
        val killed = synchronized(state.mansionLock) {
            state.mansionEntries[key] ?: 0
        }
        for ((index, anchor) in Watchtower.GUARDS.withIndex()) {
            val guardIndex = 16 + index
            if (monsters.size >= Survival.MAX_MONSTERS) return
            if (killed and (1 shl guardIndex) != 0) continue
            if (monsters.any {
                    it.guard && it.guardKey == key &&
                        it.guardIndex == guardIndex
                }
            ) {
                continue
            }
            val off = Watchtower.localToOffset(
                anchor[0], anchor[1], tower[3]
            )
            val ax = tower[0] + off[0]
            val az = tower[2] + off[1]
            val ay = tower[1] + anchor[2]
            if (!w.isChunkLoaded(
                    w.chunkXOf(ax), w.chunkZOf(az)
                )
            ) {
                continue
            }
            val pdx = ax + 0.5f - state.px
            val pdz = az + 0.5f - state.pz
            if (pdx * pdx + pdz * pdz < 36f) continue
            if (Blocks.isSolid(w.get(ax, ay, az)) ||
                Blocks.isSolid(w.get(ax, ay + 1, az)) ||
                !Blocks.isSolid(w.get(ax, ay - 1, az))
            ) {
                continue
            }
            val guard = Monster(
                ax + 0.5f, ay + 0.01f, az + 0.5f, 3
            )
            guard.guard = true
            guard.guardKey = key
            guard.guardIndex = guardIndex
            guard.anchorX = ax + 0.5f
            guard.anchorY = ay.toFloat()
            guard.anchorZ = az + 0.5f
            monsters.add(guard)
        }
    }

    private fun tickMonsters(dt: Float) {
        val w = state.world
        if (!TemplateIsolation.entities(w)) {
            if (monsters.isNotEmpty()) monsters.clear()
            return
        }
        // Creative mode: no monsters at all (v1.9.0).
        if (state.inventory.creative) {
            monsters.clear()
            return
        }
        // Spawn at night on the surface, in the player's front half so
        // a monster is seen coming instead of hitting from behind.
        monsterSpawnTimer -= dt
        tickMansionGuards(dt)
        tickTowerGuards(dt)
        val spawnWindow = if (w.isDimension) {
            true // ember beasts roam the dusk all day (v1.20.0)
        } else {
            Survival.isNight(state.timeOfDay)
        }
        if (spawnWindow &&
            monsters.size < Survival.MAX_MONSTERS &&
            monsterSpawnTimer <= 0f
        ) {
            monsterSpawnTimer = Survival.MONSTER_SPAWN_INTERVAL
            // Several candidate points per attempt (v1.25.0 density):
            // first valid ground wins, so rough terrain no longer
            // starves the night of monsters.
            var spawned = false
            for (attempt in 0 until Survival.MONSTER_SPAWN_CANDIDATES) {
                if (spawned) break
            val spread = (rnd.nextFloat() - 0.5f) * 2.4f
            val angle = state.yaw + spread
            val dist = 12f + rnd.nextFloat() * 12f
            val mx = floor(state.px + sin(angle) * dist).toInt()
            val mz = floor(state.pz - cos(angle) * dist).toInt()
            if (w.isChunkLoaded(w.chunkXOf(mx), w.chunkZOf(mz))) {
                val groundY = w.heightAt(mx, mz)
                val surface = w.get(mx, groundY, mz)
                // Arrival platform stays safe: no ember beasts near it.
                val spawn = if (w.isDimension) w.spawnBlock() else null
                val nearPlatform = spawn != null &&
                    (mx - spawn[0]) * (mx - spawn[0]) +
                    (mz - spawn[2]) * (mz - spawn[2]) <
                    Survival.EMBER_BEAST_SAFE_RADIUS *
                    Survival.EMBER_BEAST_SAFE_RADIUS
                if (groundY > w.seaLevel && Blocks.isSolid(surface) &&
                    surface != Blocks.WATER && !nearPlatform &&
                    abs(groundY - state.py) < 7f
                ) {
                    val kind = when {
                        w.isDimension -> 2
                        rnd.nextFloat() < 0.12f -> 3
                        rnd.nextFloat() < 0.35f -> 1
                        else -> 0
                    }
                    monsters.add(
                        Monster(mx + 0.5f, groundY + 1.01f, mz + 0.5f, kind)
                    )
                    spawned = true
                }
            }
            }
        }

        val it = monsters.iterator()
        while (it.hasNext()) {
            val m = it.next()
            m.flash = max(0f, m.flash - dt * 5f)
            m.attackCd = max(0f, m.attackCd - dt)
            m.dashCd = max(0f, m.dashCd - dt)
            m.dashTimer = max(0f, m.dashTimer - dt)
            m.retreatTimer = max(0f, m.retreatTimer - dt)
            // Double subtraction (v6.124.0): Float
            // quantizes chase/attack distance to
            // whole blocks near 10M.
            val dx = (state.pxD - m.xD).toFloat()
            val dz = (state.pzD - m.zD).toFloat()
            val distSq = dx * dx + dz * dz
            val despawn = if (m.guard) 96f else 56f
            if (distSq > despawn * despawn) {
                it.remove()
                continue
            }
            if (!m.guard && !w.isDimension &&
                Survival.isDaytime(state.timeOfDay)
            ) {
                // Daylight burns night monsters away.
                m.health -= (dt * 6f).toInt().coerceAtLeast(0)
                if (rnd.nextFloat() < dt * 8f) {
                    spawnParticles(
                        floor(m.x).toInt(), floor(m.y + 1f).toInt(),
                        floor(m.z).toInt(), Blocks.COAL, 4
                    )
                }
                if (m.health <= 0) {
                    spawnParticles(
                        floor(m.x).toInt(), floor(m.y + 1f).toInt(),
                        floor(m.z).toInt(), Blocks.COAL, 18
                    )
                    it.remove()
                    continue
                }
            }
            val dist = kotlin.math.sqrt(distSq).coerceAtLeast(0.01f)
            m.facing = kotlin.math.atan2(dx, dz)
            if (m.guard && dist > 24f) {
                // Patrol: drift back to the anchor point
                // instead of chasing across the manor.
                val ax = m.anchorX - m.x
                val az = m.anchorZ - m.z
                val ad = kotlin.math.sqrt(ax * ax + az * az)
                if (ad > 1.2f) {
                    var gx = ax / ad * Survival.MONSTER_SPEED *
                        0.6f * dt
                    var gz = az / ad * Survival.MONSTER_SPEED *
                        0.6f * dt
                    val ox = m.xD
                    val oz = m.zD
                    m.xD += gx.toDouble()
                    if (monsterCollides(m)) {
                        m.xD = ox
                        if (m.onGround) m.vy = 8.6f
                    }
                    m.zD += gz.toDouble()
                    if (monsterCollides(m)) {
                        m.zD = oz
                        if (m.onGround) m.vy = 8.6f
                    }
                    m.walkPhase += dt * 6f
                }
                m.vy -= 26f * dt
                if (m.vy < -40f) m.vy = -40f
                val oy = m.y
                m.y += m.vy * dt
                m.onGround = false
                if (monsterCollides(m)) {
                    m.y = oy
                    if (m.vy < 0f) m.onGround = true
                    m.vy = 0f
                }
                continue
            }
            var moveX = 0f
            var moveZ = 0f
            if (m.kind == 1) {
                // Jumper: pause on the ground, then leap at the player.
                m.hopCd -= dt
                if (m.onGround) {
                    m.vx = 0f
                    m.vz = 0f
                    if (m.hopCd <= 0f && dist > 0.9f) {
                        val v = Survival.hopVelocity(dx, dz)
                        m.vx = v[0]
                        m.vz = v[1]
                        m.vy = Survival.JUMPER_HOP_VY
                        m.onGround = false
                        m.hopCd = Survival.JUMPER_HOP_PAUSE
                        m.walkPhase += 1.2f
                    }
                }
                moveX = m.vx * dt
                moveZ = m.vz * dt
            } else if (m.kind == 3 && dist > 1.1f) {
                // Watcher (v4.2.0): orbit at mid range,
                // dash in from 6..10, retreat once when
                // badly hurt, otherwise chase.
                val healthFraction = m.health.toFloat() /
                    Survival.WATCHER_MAX_HEALTH
                if (!m.retreated &&
                    healthFraction <=
                    CombatAi.RETREAT_HEALTH_FRACTION &&
                    dist < CombatAi.ORBIT_MAX
                ) {
                    m.retreated = true
                    m.retreatTimer = 1.2f
                }
                val mode = CombatAi.watcherMode(
                    dist, healthFraction, m.dashCd,
                    m.retreatTimer
                )
                if (mode == CombatAi.Mode.DASH &&
                    m.dashTimer <= 0f
                ) {
                    m.dashTimer = 0.38f
                    m.dashCd = Survival.WATCHER_DASH_COOLDOWN
                    onMonsterWarn?.invoke()
                }
                val speed = Survival.WATCHER_SPEED
                when {
                    m.dashTimer > 0f -> {
                        moveX = dx / dist *
                            Survival.WATCHER_DASH_SPEED * dt
                        moveZ = dz / dist *
                            Survival.WATCHER_DASH_SPEED * dt
                    }
                    mode == CombatAi.Mode.ORBIT -> {
                        val sign = CombatAi.orbitSign(m.orbitSeed)
                        val inward = if (dist > 4.5f) {
                            0.45f
                        } else {
                            0f
                        }
                        moveX = (-dz / dist * sign * 0.85f +
                            dx / dist * inward) * speed * dt
                        moveZ = (dx / dist * sign * 0.85f +
                            dz / dist * inward) * speed * dt
                    }
                    mode == CombatAi.Mode.RETREAT -> {
                        moveX = -dx / dist * speed * 1.1f * dt
                        moveZ = -dz / dist * speed * 1.1f * dt
                    }
                    else -> {
                        moveX = dx / dist * speed * dt
                        moveZ = dz / dist * speed * dt
                    }
                }
                m.walkPhase += dt * 10f
            } else if (dist > 1.1f) {
                // Night shade / ember beast: chase; hop when blocked.
                val speed = if (m.kind == 2) {
                    Survival.EMBER_BEAST_SPEED
                } else {
                    Survival.MONSTER_SPEED
                }
                moveX = dx / dist * speed * dt
                moveZ = dz / dist * speed * dt
                m.walkPhase += dt * 9f
            }
            // Separation (v4.2.0): pack members push apart
            // instead of stacking into one body.
            for (other in monsters) {
                if (other === m) continue
                CombatAi.separationInto(
                    m.x - other.x, m.z - other.z,
                    separationScratch
                )
                moveX += separationScratch[0] * dt
                moveZ += separationScratch[1] * dt
            }
            m.vy -= 26f * dt
            if (m.vy < -40f) m.vy = -40f
            val oldX = m.xD
            val oldZ = m.zD
            m.xD += moveX.toDouble()
            if (monsterCollides(m)) {
                m.xD = oldX
                if (m.onGround) m.vy = 8.6f
            }
            m.zD += moveZ.toDouble()
            if (monsterCollides(m)) {
                m.zD = oldZ
                if (m.onGround) m.vy = 8.6f
            }
            val oldY = m.y
            m.y += m.vy * dt
            m.onGround = false
            if (monsterCollides(m)) {
                m.y = oldY
                if (m.vy < 0f) m.onGround = true
                m.vy = 0f
            }
            if (m.y < 1f) {
                it.remove()
                continue
            }
            // Attack with a visible/audible wind-up first (v1.9.0):
            // arms raise, eyes flare, a warning growl plays, and only
            // then does damage land if the player is still in reach.
            val dy = (state.py + 0.9f) - (m.y + 0.9f)
            if (m.windup > 0f) {
                m.windup -= dt
                if (m.windup <= 0f) {
                    m.attackCd = Survival.MONSTER_ATTACK_COOLDOWN
                    if (dist < 2.1f && abs(dy) < 1.9f) {
                        hurtPlayer(
                            when (m.kind) {
                                1 -> Survival.JUMPER_DAMAGE
                                2 -> Survival.EMBER_BEAST_DAMAGE
                                3 -> Survival.WATCHER_DAMAGE
                                else -> Survival.MONSTER_DAMAGE
                            },
                            m.xD, m.zD
                        )
                    }
                }
            } else if (dist < 1.7f && abs(dy) < 1.8f && m.attackCd <= 0f) {
                m.windup = Survival.MONSTER_WINDUP_SECONDS
                onMonsterWarn?.invoke()
            }
        }
    }

    private fun monsterCollides(m: Monster): Boolean {
        val half = 0.34f
        val minX = floor(m.x - half).toInt()
        val maxX = floor(m.x + half).toInt()
        val minY = floor(m.y).toInt()
        val maxY = floor(m.y + 1.7f).toInt()
        val minZ = floor(m.z - half).toInt()
        val maxZ = floor(m.z + half).toInt()
        for (y in minY..maxY) for (z in minZ..maxZ) for (x in minX..maxX) {
            if (!state.world.solidAt(x, y, z)) continue
            val overlapX = x + 1 > m.x - half && x < m.x + half
            val overlapY = y + 1 > m.y && y < m.y + 1.7f
            val overlapZ = z + 1 > m.z - half && z < m.z + half
            if (overlapX && overlapY && overlapZ) return true
        }
        return false
    }

    /** Nearest monster along the look ray, or null. */
    private fun aimedMonster(dir: FloatArray): Monster? {
        var best: Monster? = null
        var bestT = 4.6f
        for (m in monsters) {
            // Double subtraction (v6.125.0): aim
            // tolerance is sub-block, Float broke
            // it near 10M.
            val cx = (m.xD - state.pxD).toFloat()
            val cy = (m.y + 0.95f) - state.eyeY()
            val cz = (m.zD - state.pzD).toFloat()
            val t = cx * dir[0] + cy * dir[1] + cz * dir[2]
            if (t < 0.4f || t > bestT) continue
            val px = cx - dir[0] * t
            val py = cy - dir[1] * t
            val pz = cz - dir[2] * t
            val perpSq = px * px + py * py + pz * pz
            if (perpSq < 0.75f * 0.75f) {
                best = m
                bestT = t
            }
        }
        return best
    }

    private fun tickAttack(dt: Float, hit: Hit?) {
        if (!state.digHeld || attackCooldown > 0f) return
        state.lookDirInto(lookDirScratch)
        val dir = lookDirScratch
        if (attackAnimal(dir, hit)) return
        val m = aimedMonster(dir) ?: return
        // A block much closer than the monster blocks the swing.
        val mdx = (m.xD - state.pxD).toFloat()
        val mdz = (m.zD - state.pzD).toFloat()
        val mDist = kotlin.math.sqrt(mdx * mdx + mdz * mdz)
        if (hit != null && hit.dist < mDist - 0.6f) return
        attackCooldown = 0.38f
        val heldItem = state.hotbar[state.selected.coerceIn(0, state.hotbar.size - 1)]
        m.health -= Survival.attackDamage(heldItem)
        wearHeldTool()
        m.flash = 1f
        // Knock the monster back.
        val dx = mdx
        val dz = mdz
        val len = kotlin.math.sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
        val nx = m.xD + (dx / len * 0.7f).toDouble()
        val nz = m.zD + (dz / len * 0.7f).toDouble()
        val oldX = m.xD
        val oldZ = m.zD
        m.xD = nx
        if (monsterCollides(m)) m.xD = oldX
        m.zD = nz
        if (monsterCollides(m)) m.zD = oldZ
        m.vy = max(m.vy, 3.2f)
        onMonsterHit?.invoke()
        spawnParticles(
            floor(m.x).toInt(), floor(m.y + 1f).toInt(),
            floor(m.z).toInt(), Blocks.CRYSTAL, 8
        )
        if (m.health <= 0) {
            monsters.remove(m)
            if (m.guard && m.guardIndex >= 0) {
                synchronized(state.mansionLock) {
                    val mask = state.mansionEntries[m.guardKey]
                        ?: 0
                    // Kill refreshes recency (v6.121.0).
                    MansionState.touch(
                        state.mansionEntries, m.guardKey,
                        mask or (1 shl m.guardIndex)
                    )
                }
            }
            spawnParticles(
                floor(m.x).toInt(), floor(m.y + 1f).toInt(),
                floor(m.z).toInt(), Blocks.CRYSTAL, 26
            )
            val loot = if (m.kind == 3) {
                if (rnd.nextFloat() < 0.6f) {
                    Items.IRON_INGOT
                } else {
                    Blocks.GOLD.toInt()
                }
            } else if (m.kind == 2) {
                if (rnd.nextFloat() < 0.7f) {
                    Items.EMBER_CRYSTAL
                } else {
                    Blocks.STAR_SAND.toInt()
                }
            } else if (m.kind == 1) {
                if (rnd.nextBoolean()) Items.BERRY else Items.STICK
            } else {
                when (rnd.nextInt(3)) {
                    0 -> Blocks.COAL.toInt()
                    1 -> Blocks.GOLD.toInt()
                    else -> Items.STICK
                }
            }
            addDrop(
                obtainDrop(m.xD, m.y + 0.6f, m.zD, 0f, 3.4f, 0f, loot)
            )
            onMonsterDie?.invoke()
            gainXp(
                when (m.kind) {
                    1 -> Experience.XP_JUMPER
                    2 -> Experience.XP_EMBER_BEAST
                    3 -> Experience.XP_WATCHER
                    else -> Experience.XP_MONSTER
                }
            )
        }
    }

    /** Gain experience (survival only); level-up toast/sound/particles. */
    private fun gainXp(amount: Int) {
        if (amount <= 0 || state.inventory.creative) return
        val gained = state.experience.gain(amount)
        if (gained > 0) {
            onToast?.invoke("升级！现在 " + state.experience.level + " 级")
            onLevelUp?.invoke(state.experience.level)
            spawnParticles(
                floor(state.pxD).toInt(), floor(state.py + 1f).toInt(),
                floor(state.pzD).toInt(), Blocks.CRYSTAL, 30
            )
        }
        onEdit?.invoke()
    }


    // ---- weather + passive animals (v1.4.0) ------------------------------

    private fun tickWeather(dt: Float) {
        val w = state.world
        val bx = floor(state.pxD).toInt()
        val bz = floor(state.pzD).toInt()
        if (biomeCacheWorld !== w || bx != biomeCacheX ||
            bz != biomeCacheZ
        ) {
            biomeCacheWorld = w
            biomeCacheX = bx
            biomeCacheZ = bz
            lastBiome = w.biomeAt(bx, bz)
        }
        val biome = lastBiome
        val kind = weather.tick(
            dt, biome, state.weatherEnabled, daylight()
        )
        state.weatherKind = kind.ordinal
        if (weather.consumeThunder()) onThunder?.invoke()
        tickSnowCover(dt, kind)
        rainReportTimer -= dt
        if (rainReportTimer <= 0f) {
            rainReportTimer = 0.7f
            onRainLevel?.invoke(weather.rainLevel())
            val eyeBlock = w.get(
                bx, floor(state.eyeY()).toInt(), bz
            )
            onAmbience?.invoke(
                biome,
                Survival.isNight(state.timeOfDay),
                state.eyeY() < w.terrainHeight(bx, bz) - 8,
                WaterFlow.isWater(eyeBlock),
                w.isDimension,
                state.weatherKind,
                state.playing
            )
        }
    }

    /**
     * Budgeted snow settle/melt around the player (v1.25.0):
     * 24 sampled columns twice a second, only true changes edit
     * (so saves/LAN stay in sync), canopies included via topBlock.
     */
    private fun tickSnowCover(dt: Float, kind: WeatherSystem.Kind) {
        if (!state.playing || state.world.isDimension) return
        snowCoverTimer -= dt
        if (snowCoverTimer > 0f) return
        snowCoverTimer = SnowCover.TICK_SECONDS
        val w = state.world
        val snowing = kind == WeatherSystem.Kind.SNOW &&
            weather.intensity > 0.15f
        val melting = kind == WeatherSystem.Kind.CLEAR &&
            !Survival.isNight(state.timeOfDay)
        if (!snowing && !melting) return
        repeat(SnowCover.SAMPLES_PER_TICK) {
            val x = floor(state.pxD).toInt() +
                rnd.nextInt(SnowCover.RADIUS * 2 + 1) - SnowCover.RADIUS
            val z = floor(state.pzD).toInt() +
                rnd.nextInt(SnowCover.RADIUS * 2 + 1) - SnowCover.RADIUS
            if (!w.isChunkLoaded(w.chunkXOf(x), w.chunkZOf(z))) {
                return@repeat
            }
            if (snowing && !SnowCover.canSettle(w.biomeAt(x, z))) {
                return@repeat
            }
            val topY = w.topYAt(x, z)
            if (topY < 1) return@repeat
            val top = w.get(x, topY, z)
            val below = w.get(x, topY - 1, z)
            if (snowing) {
                // Thicken existing layer, or settle on the surface.
                val thicken = SnowCover.settle(top, below)
                if (thicken != null && top == Blocks.SNOW_LAYER) {
                    editBlock(x, topY, z, thicken)
                    markDirtyAt(x, z)
                } else {
                    val fresh = SnowCover.settle(Blocks.AIR, top)
                    if (fresh != null && topY + 1 < World.HEIGHT) {
                        editBlock(x, topY + 1, z, fresh)
                        markDirtyAt(x, z)
                    }
                }
            } else {
                val melted = SnowCover.melt(top, below)
                if (melted != null) {
                    editBlock(x, topY, z, melted)
                    markDirtyAt(x, z)
                }
            }
        }
    }

    private fun drawPrecipitation(dt: Float) {
        val kind = weather.kind
        // Fog draws mist via the wind-leaf pool, never rain
        // streaks (v1.33.0: fog used to draw 1600 rain streaks).
        if (!WeatherSystem.drawsPrecipitation(kind) ||
            weather.intensity <= 0.02f
        ) {
            return
        }
        if (!state.playing) return
        // Dense, bright, camera-facing streaks/flakes (v1.9.0): the old
        // 1px lines at low alpha were effectively invisible in daylight.
        val maxCount = 1600
        val range = 30f
        if (!precipInit) {
            precipInit = true
            for (i in 0 until maxCount) {
                precip[i * 4] = (rnd.nextFloat() - 0.5f) * range
                precip[i * 4 + 1] = rnd.nextFloat() * 24f
                precip[i * 4 + 2] = (rnd.nextFloat() - 0.5f) * range
                precip[i * 4 + 3] = 0.75f + rnd.nextFloat() * 0.5f
            }
        }
        val snow = kind == WeatherSystem.Kind.SNOW
        val count = (maxCount * weather.intensity).toInt()
            .coerceIn(1, maxCount)
        val fall = if (snow) 2.8f else 24f
        // Wind-blown precipitation (v1.32.0): slant follows wind.
        val driftScale = if (snow) 2.2f else 5.5f
        val driftX = weather.windX * weather.windStrength * driftScale
        val driftZ = weather.windZ * weather.windStrength * driftScale
        // Camera right vector for billboarding each streak/flake.
        val rx = cos(state.yaw)
        val rz = sin(state.yaw)
        // Frame-constant particle shape (v1.58.0): size,
        // colour, slant and the four corner offsets are the
        // same for every drop, yet the loop recomputed them
        // per particle (1600 at full rain). Values identical.
        val halfRange = range / 2f
        val halfW = if (snow) 0.055f else 0.022f
        val halfH = if (snow) 0.055f else 0.42f
        val pr = if (snow) 0.98f else 0.72f
        val pg = if (snow) 0.99f else 0.82f
        val slant = if (snow) 0f else -0.08f
        val cornerX0 = QUAD_X_SIGN[0] * halfW
        val cornerX1 = QUAD_X_SIGN[1] * halfW
        val cornerX2 = QUAD_X_SIGN[2] * halfW + slant
        val cornerX3 = QUAD_X_SIGN[3] * halfW + slant
        val cornerY0 = QUAD_Y_SIGN[0] * halfH
        val cornerY1 = QUAD_Y_SIGN[1] * halfH
        val cornerY2 = QUAD_Y_SIGN[2] * halfH
        val cornerY3 = QUAD_Y_SIGN[3] * halfH
        // Camera-right corner offsets are frame constants
        // too (v1.66.0): rx/rz times the four corners ran
        // eight multiplies per drop (1600 at full rain).
        // Same products, computed once.
        val offX0 = rx * cornerX0
        val offX1 = rx * cornerX1
        val offX2 = rx * cornerX2
        val offX3 = rx * cornerX3
        val offZ0 = rz * cornerX0
        val offZ1 = rz * cornerX1
        val offZ2 = rz * cornerX2
        val offZ3 = rz * cornerX3
        // Frame-constant step (v6.220.0): fall/drift times
        // dt ran per drop (1600 at full rain); hoist once
        // and walk the pool by stride instead of i * 4.
        val fallDt = fall * dt
        val driftXDt = driftX * dt
        val driftZDt = driftZ * dt
        var o = 0
        var base = 0
        for (i in 0 until count) {
            var y = precip[base + 1] - fallDt * precip[base + 3]
            var x = precip[base] + driftXDt
            var z = precip[base + 2] + driftZDt
            if (y < -2f) {
                y = 22f
                x = (rnd.nextFloat() - 0.5f) * range
                z = (rnd.nextFloat() - 0.5f) * range
            }
            if (x > halfRange) x = -halfRange
            if (x < -halfRange) x = halfRange
            if (z > halfRange) z = -halfRange
            if (z < -halfRange) z = halfRange
            precip[base] = x
            precip[base + 1] = y
            precip[base + 2] = z
            base += 4
            val wx = state.px + x
            val wy = state.py + y
            val wz = state.pz + z
            // Four indexed corners (v1.43.0): BL, BR, TR, TL;
            // the shared index pattern expands them to the
            // exact two triangles the six-corner form drew.
            // Top corners take the rain slant (in cornerX2/3).
            precipData[o++] = wx + offX0
            precipData[o++] = wy + cornerY0
            precipData[o++] = wz + offZ0
            precipData[o++] = pr
            precipData[o++] = pg
            precipData[o++] = 1f
            precipData[o++] = wx + offX1
            precipData[o++] = wy + cornerY1
            precipData[o++] = wz + offZ1
            precipData[o++] = pr
            precipData[o++] = pg
            precipData[o++] = 1f
            precipData[o++] = wx + offX2
            precipData[o++] = wy + cornerY2
            precipData[o++] = wz + offZ2
            precipData[o++] = pr
            precipData[o++] = pg
            precipData[o++] = 1f
            precipData[o++] = wx + offX3
            precipData[o++] = wy + cornerY3
            precipData[o++] = wz + offZ3
            precipData[o++] = pr
            precipData[o++] = pg
            precipData[o++] = 1f
        }
        GLES30.glUseProgram(lineProgram)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        drawColoredIndexed(
            precipData,
            (if (snow) 0.9f else 0.62f) * weather.intensity, o
        )
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun animalCollides(a: Animal): Boolean {
        val half = 0.32f
        val height = if (a.kind == Animals.SHEEP) 0.95f else 0.62f
        val minX = floor(a.x - half).toInt()
        val maxX = floor(a.x + half).toInt()
        val minY = floor(a.y).toInt()
        val maxY = floor(a.y + height).toInt()
        val minZ = floor(a.z - half).toInt()
        val maxZ = floor(a.z + half).toInt()
        for (y in minY..maxY) for (z in minZ..maxZ) for (x in minX..maxX) {
            if (!state.world.solidAt(x, y, z)) continue
            val overlapX = x + 1 > a.x - half && x < a.x + half
            val overlapY = y + 1 > a.y && y < a.y + height
            val overlapZ = z + 1 > a.z - half && z < a.z + half
            if (overlapX && overlapY && overlapZ) return true
        }
        return false
    }

    private fun tickAnimals(dt: Float) {
        val w = state.world
        if (!TemplateIsolation.entities(w)) {
            if (animals.isNotEmpty()) animals.clear()
            return
        }
        animalSpawnTimer -= dt
        if (Animals.spawnWindow(state.timeOfDay) &&
            animals.size < Animals.MAX_ANIMALS && animalSpawnTimer <= 0f
        ) {
            animalSpawnTimer = Animals.SPAWN_INTERVAL_SECONDS
            // Ring candidates + small herds (v1.25.0 density):
            // several tries around the player, first valid ground
            // wins, then 1-3 of the biome's kind appear together.
            var spawned = false
            for (attempt in 0 until Animals.SPAWN_CANDIDATES) {
                if (spawned) break
                val angle = rnd.nextFloat() * Math.PI.toFloat() * 2f
                val dist = Animals.SPAWN_RING_MIN + rnd.nextFloat() *
                    (Animals.SPAWN_RING_MAX - Animals.SPAWN_RING_MIN)
                val mx = floor(state.px + cos(angle) * dist).toInt()
                val mz = floor(state.pz + sin(angle) * dist).toInt()
                if (!w.isChunkLoaded(w.chunkXOf(mx), w.chunkZOf(mz))) {
                    continue
                }
                val biome = w.biomeAt(mx, mz)
                if (!Animals.canSpawnIn(biome)) continue
                // Reef fish (v1.38.0): spawn as a school in open
                // water just under the surface, never on land.
                if (biome == Survival.Biome.REEF) {
                    val fishY = w.seaLevel - 1
                    if (!Animals.fishWaterOk(
                            w.get(mx, fishY, mz),
                            w.get(mx, fishY - 1, mz)
                        )
                    ) {
                        continue
                    }
                    val reefKind = Animals.kindFor(
                        biome, rnd.nextFloat()
                    )
                    val school = Animals.herdSize(
                        reefKind, rnd.nextFloat()
                    )
                    for (n in 0 until school) {
                        if (animals.size >= Animals.MAX_ANIMALS) break
                        val hx = mx + (n % 3) - 1
                        val hz = mz + (n / 3) * 2 - 1
                        if (!Animals.fishWaterOk(
                                w.get(hx, fishY, hz),
                                w.get(hx, fishY - 1, hz)
                            )
                        ) {
                            continue
                        }
                        val fish = Animal(
                            hx + 0.5f, fishY + 0.35f, hz + 0.5f,
                            reefKind
                        )
                        fish.variant = rnd.nextInt(3)
                        fish.dirX = sin(n * 1.7f)
                        fish.dirZ = cos(n * 1.7f)
                        fish.facing =
                            kotlin.math.atan2(fish.dirX, fish.dirZ)
                        animals.add(fish)
                    }
                    spawned = true
                    continue
                }
                val groundY = w.heightAt(mx, mz)
                val surface = w.get(mx, groundY, mz)
                val groundOk = groundY >= w.seaLevel && (
                    surface == Blocks.GRASS ||
                        surface == Blocks.JUNGLE_GRASS ||
                        surface == Blocks.RAIN_GRASS ||
                        surface == Blocks.MYCELIUM ||
                        surface == Blocks.SAND ||
                        surface == Blocks.SNOW ||
                        surface == Blocks.DIRT ||
                        surface == Blocks.GRAVEL ||
                        surface == Blocks.STONE ||
                        surface == Blocks.MANGROVE_ROOT ||
                        // Volcano ground for the lava beast.
                        surface == Blocks.BASALT ||
                        surface == Blocks.EMBER_ROCK
                    )
                if (!groundOk) continue
                val kind = Animals.kindFor(biome, rnd.nextFloat())
                val herd = Animals.herdSize(kind, rnd.nextFloat())
                for (n in 0 until herd) {
                    if (animals.size >= Animals.MAX_ANIMALS) break
                    val hx = mx + (n % 2) * 2 - 1
                    val hz = mz + (n / 2) * 2 - 1
                    val hy = if (n == 0) {
                        groundY
                    } else {
                        w.heightAt(hx, hz)
                    }
                    if (hy < w.seaLevel) continue
                    animals.add(
                        Animal(hx + 0.5f, hy + 1.01f, hz + 0.5f, kind)
                    )
                }
                spawned = true
            }
        }
        animalTickFlip = !animalTickFlip
        val it = animals.iterator()
        var animalIndex = 0
        while (it.hasNext()) {
            val a = it.next()
            animalIndex++
            a.flash = max(0f, a.flash - dt * 5f)
            val dx = (state.pxD - a.xD).toFloat()
            val dz = (state.pzD - a.zD).toFloat()
            val distSq = dx * dx + dz * dz
            if (distSq > Animals.DESPAWN_RADIUS * Animals.DESPAWN_RADIUS) {
                it.remove()
                continue
            }
            // Frame budget (v1.27.0): far animals think and
            // collide on alternate frames (double dt keeps
            // speed), near animals every frame.
            val far = distSq >
                Animals.FAR_TICK_RADIUS * Animals.FAR_TICK_RADIUS
            if (far && (animalIndex % 2 == 0) != animalTickFlip) {
                continue
            }
            val adt = if (far) dt * 2f else dt
            var moveX = 0f
            var moveZ = 0f
            if (a.fleeTimer > 0f) {
                a.fleeTimer -= adt
                val fleeSpeed = Animals.fleeSpeed(a.kind)
                moveX = a.fleeX * fleeSpeed * adt
                moveZ = a.fleeZ * fleeSpeed * adt
                // Facing set when the flee direction was
                // assigned (v1.43.0): atan2 ran per animal
                // per tick for a value that never changed.
                a.walkPhase += adt * 13f
                a.grazeTimer = 0f
            } else {
                a.wanderTimer -= adt
                if (a.wanderTimer <= 0f) {
                    a.wanderTimer = 2f + rnd.nextFloat() * 3.5f
                    if (rnd.nextFloat() < 0.35f) {
                        a.dirX = 0f; a.dirZ = 0f
                        a.grazeTimer = a.wanderTimer // head down, graze/peck
                    } else {
                        val ang = rnd.nextFloat() * Math.PI.toFloat() * 2f
                        a.dirX = sin(ang); a.dirZ = cos(ang)
                        a.facing = kotlin.math.atan2(a.dirX, a.dirZ)
                        a.grazeTimer = 0f
                    }
                }
                if (a.grazeTimer > 0f) a.grazeTimer -= adt
                // Frogs hop, parrots flutter up and settle
                // (v1.24.0). Table lookup (v1.68.0): was a
                // sixteen-way or-chain plus a when, walked
                // for every animal every tick; hopVy is 0f
                // for kinds that never hop and the old
                // launch speed otherwise, value for value.
                val hopVy = Animals.hopVy(a.kind)
                if (hopVy != 0f && a.onGround) {
                    a.hopTimer -= adt
                    if (a.hopTimer <= 0f) {
                        a.hopTimer = 0.9f + rnd.nextFloat() * 1.6f
                        a.vy = hopVy
                    }
                }
                val wanderSpeed = Animals.wanderSpeed(a.kind)
                moveX = a.dirX * wanderSpeed * adt
                moveZ = a.dirZ * wanderSpeed * adt
                if (a.dirX != 0f || a.dirZ != 0f) {
                    a.walkPhase += adt * 7f
                }
            }
            // Bird flight (v4.4.0): perch, takeoff climb,
            // circling at cruise height, landing descent.
            // Ground clearance and collision unstick keep
            // birds out of the ground and out of trees.
            val flyer = Animals.isFlyer(a.kind) ||
                Animals.isFlutterer(a.kind)
            var airborne = false
            if (flyer) {
                val flutter = Animals.isFlutterer(a.kind)
                if (a.fleeTimer > 0f &&
                    a.flightState == BirdFlight.PERCH
                ) {
                    a.flightState = BirdFlight.TAKEOFF
                    a.flightTimer = BirdFlight.stateSeconds(
                        BirdFlight.TAKEOFF, flutter, 0.5f
                    )
                }
                a.flightTimer -= adt
                val groundY = w.terrainHeight(
                    floor(a.x).toInt(), floor(a.z).toInt()
                ).toFloat()
                if (a.flightTimer <= 0f) {
                    a.flightState = BirdFlight.nextState(
                        a.flightState, flutter
                    )
                    a.flightTimer = BirdFlight.stateSeconds(
                        a.flightState, flutter, rnd.nextFloat()
                    )
                    if (a.flightState == BirdFlight.CIRCLE) {
                        val rad = 13f + rnd.nextFloat() * 8f
                        a.circleX = a.x + cos(a.facing) * rad
                        a.circleZ = a.z - sin(a.facing) * rad
                        a.cruiseY = groundY +
                            Animals.cruiseHeight(a.kind)
                    }
                    if (a.flightState == BirdFlight.TAKEOFF) {
                        a.cruiseY = groundY +
                            Animals.cruiseHeight(a.kind)
                    }
                }
                if (a.flightState != BirdFlight.PERCH) {
                    airborne = true
                    a.grazeTimer = 0f
                    val speed = Animals.flightSpeed(a.kind)
                    if (a.flightState == BirdFlight.CIRCLE) {
                        // Tangent around the circle centre,
                        // steered back to the ring radius.
                        val toCx = a.circleX - a.x
                        val toCz = a.circleZ - a.z
                        val distC = kotlin.math.sqrt(
                            toCx * toCx + toCz * toCz
                        ).coerceAtLeast(0.1f)
                        val ring = 16f
                        val radial = ((distC - ring) / ring)
                            .coerceIn(-0.7f, 0.7f)
                        var dirX = -toCz / distC +
                            toCx / distC * radial
                        var dirZ = toCx / distC +
                            toCz / distC * radial
                        val dl = kotlin.math.sqrt(
                            dirX * dirX + dirZ * dirZ
                        ).coerceAtLeast(0.1f)
                        dirX /= dl; dirZ /= dl
                        a.dirX = dirX; a.dirZ = dirZ
                        a.facing = kotlin.math.atan2(dirX, dirZ)
                        // Cruise follows terrain so hills
                        // never clip the circle.
                        val wantCruise = groundY +
                            Animals.cruiseHeight(a.kind)
                        if (wantCruise > a.cruiseY) {
                            a.cruiseY = wantCruise
                        }
                    } else if (a.dirX == 0f && a.dirZ == 0f) {
                        a.dirX = sin(a.facing)
                        a.dirZ = cos(a.facing)
                    }
                    moveX = a.dirX * speed * adt
                    moveZ = a.dirZ * speed * adt
                    val targetY = when (a.flightState) {
                        BirdFlight.LAND -> groundY + 0.05f
                        else -> a.cruiseY
                    }
                    a.vy = BirdFlight.verticalSpeed(
                        a.flightState, a.y, targetY, groundY
                    )
                    a.walkPhase += adt * 11f *
                        BirdFlight.wingRate(a.flightState)
                    if (a.flightState == BirdFlight.LAND &&
                        a.onGround
                    ) {
                        a.flightState = BirdFlight.PERCH
                        a.flightTimer = BirdFlight.stateSeconds(
                            BirdFlight.PERCH, flutter,
                            rnd.nextFloat()
                        )
                        airborne = false
                    }
                }
            }
            // Reef fish swim (v1.38.0): in water they hold depth
            // with a gentle bob instead of falling; out of water
            // they flop under normal gravity.
            // One cell read (v1.39.0): the same water cell was
            // fetched twice per fish per tick.
            val swimCell = if (Animals.isSwimmer(a.kind)) {
                w.get(
                    floor(a.x).toInt(), floor(a.y + 0.3f).toInt(),
                    floor(a.z).toInt()
                )
            } else {
                Blocks.AIR
            }
            val swimming = swimCell == Blocks.WATER ||
                WaterFlow.isFlowing(swimCell)
            if (swimming) {
                a.walkPhase += adt * 9f
                val bob = sin(a.walkPhase * 0.45f) * 0.55f
                a.vy += (bob - a.vy) * min(1f, adt * 3.5f)
                // Keep the school below the surface skin.
                if (a.y > state.world.seaLevel - 0.25f && a.vy > 0f) a.vy = 0f
            } else if (!airborne) {
                a.vy -= 26f * adt
                if (a.vy < -40f) a.vy = -40f
            }
            // Songbirds glide down instead of dropping (v1.32.0);
            // reed herons (v1.42.0) and canyon swifts (v1.44.0)
            // glide down the same way.
            if ((a.kind == Animals.BIRD ||
                    a.kind == Animals.REED_HERON ||
                    a.kind == Animals.CANYON_SWIFT) && a.vy < -2.4f
            ) a.vy = -2.4f
            val oldX = a.xD
            val oldZ = a.zD
            a.xD += moveX.toDouble()
            if (animalCollides(a)) {
                a.xD = oldX
                if (airborne) {
                    // Tree/wall unstick: climb and turn.
                    a.vy = maxOf(
                        a.vy, BirdFlight.unstickVy(a.flightState)
                    )
                    a.facing += 1.25f
                    a.dirX = sin(a.facing)
                    a.dirZ = cos(a.facing)
                } else if (a.onGround) a.vy = 8.2f
            }
            a.zD += moveZ.toDouble()
            if (animalCollides(a)) {
                a.zD = oldZ
                if (airborne) {
                    a.vy = maxOf(
                        a.vy, BirdFlight.unstickVy(a.flightState)
                    )
                    a.facing -= 1.25f
                    a.dirX = sin(a.facing)
                    a.dirZ = cos(a.facing)
                } else if (a.onGround) a.vy = 8.2f
            }
            val oldY = a.y
            a.y += a.vy * adt
            a.onGround = false
            if (animalCollides(a)) {
                a.y = oldY
                if (a.vy < 0f) a.onGround = true
                a.vy = 0f
            }
            if (a.y < 1f) it.remove()
        }
    }

    /** Hit an aimed animal; returns true when a swing landed. */
    private fun attackAnimal(dir: FloatArray, hit: Hit?): Boolean {
        var best: Animal? = null
        var bestT = 4.6f
        for (a in animals) {
            val cx = (a.xD - state.pxD).toFloat()
            val cy = (a.y + 0.5f) - state.eyeY()
            val cz = (a.zD - state.pzD).toFloat()
            val t = cx * dir[0] + cy * dir[1] + cz * dir[2]
            if (t < 0.4f || t > bestT) continue
            val px = cx - dir[0] * t
            val py = cy - dir[1] * t
            val pz = cz - dir[2] * t
            if (px * px + py * py + pz * pz < 0.75f * 0.75f) {
                best = a
                bestT = t
            }
        }
        val a = best ?: return false
        val adx = (a.xD - state.pxD).toFloat()
        val adz = (a.zD - state.pzD).toFloat()
        val dist = kotlin.math.sqrt(adx * adx + adz * adz)
        if (hit != null && hit.dist < dist - 0.6f) return false
        attackCooldown = 0.38f
        val held = state.hotbar[state.selected.coerceIn(0, state.hotbar.size - 1)]
        a.health -= Survival.attackDamage(held)
        wearHeldTool()
        a.flash = 1f
        val flee = Animals.fleeDirection(adx, adz, 0f, 0f)
        a.fleeX = flee[0]
        a.fleeZ = flee[1]
        a.facing = kotlin.math.atan2(a.fleeX, a.fleeZ)
        a.fleeTimer = Animals.FLEE_SECONDS
        a.vy = max(a.vy, 3.4f)
        onMonsterHit?.invoke()
        spawnParticles(
            floor(a.x).toInt(), floor(a.y + 0.6f).toInt(),
            floor(a.z).toInt(), Blocks.WOOL, 7
        )
        if (a.health <= 0) {
            animals.remove(a)
            addDrop(
                obtainDrop(a.xD, a.y + 0.5f, a.zD, 0f, 3.4f, 0f, Animals.lootFor(a.kind))
            )
            onMonsterDie?.invoke()
        }
        return true
    }

    // ---- village villagers (v1.15.0) ----------------------------------

    private fun villagerCollides(v: VillagerEnt): Boolean {
        val half = 0.32f
        val height = 1.8f
        val minX = floor(v.x - half).toInt()
        val maxX = floor(v.x + half).toInt()
        val minY = floor(v.y).toInt()
        val maxY = floor(v.y + height).toInt()
        val minZ = floor(v.z - half).toInt()
        val maxZ = floor(v.z + half).toInt()
        for (y in minY..maxY) for (z in minZ..maxZ) for (x in minX..maxX) {
            if (!state.world.solidAt(x, y, z)) continue
            val overlapX = x + 1 > v.x - half && x < v.x + half
            val overlapY = y + 1 > v.y && y < v.y + height
            val overlapZ = z + 1 > v.z - half && z < v.z + half
            if (overlapX && overlapY && overlapZ) return true
        }
        return false
    }

    private fun tickVillagers(dt: Float) {
        val w = state.world
        if (!TemplateIsolation.entities(w)) {
            if (villagers.isNotEmpty()) villagers.clear()
            return
        }
        villagerScanTimer -= dt
        if (villagerScanTimer <= 0f) {
            villagerScanTimer = 2f
            // Spawn a village's four residents when the player is
            // near; identity is seed-deterministic (see Villagers).
            val rx0 = Math.floorDiv(floor(state.pxD).toInt() - 80, 160)
            val rx1 = Math.floorDiv(floor(state.pxD).toInt() + 80, 160)
            val rz0 = Math.floorDiv(floor(state.pzD).toInt() - 80, 160)
            val rz1 = Math.floorDiv(floor(state.pzD).toInt() + 80, 160)
            for (rz in rz0..rz1) for (rx in rx0..rx1) {
                val center = w.villageCenter(rx, rz) ?: continue
                val key = (center[0].toLong() shl 32) or
                    (center[2].toLong() and 0xFFFFFFFFL)
                if (key in spawnedVillages) continue
                val dx = state.px - center[0]
                val dz = state.pz - center[2]
                if (dx * dx + dz * dz > 72f * 72f) continue
                if (!w.isChunkLoaded(
                        w.chunkXOf(center[0]), w.chunkZOf(center[2])
                    )
                ) continue
                val houses = w.villageHouses(center)
                if (houses.isEmpty()) continue
                spawnedVillages.add(key)
                val phase = Villagers.phaseAt(state.timeOfDay)
                for (i in 0 until Villagers.PER_VILLAGE) {
                    val house = houses[i % houses.size]
                    val door = w.houseDoorInfo(center, house)
                    // Home spot: in front of the house, toward the
                    // campfire at the village centre.
                    var hx = (center[0] - house[0]).toFloat()
                    var hz = (center[2] - house[2]).toFloat()
                    val len = kotlin.math.sqrt(hx * hx + hz * hz)
                        .coerceAtLeast(1f)
                    hx = house[0] + hx / len * 4.5f
                    hz = house[2] + hz / len * 4.5f
                    val gy = w.heightAt(floor(hx).toInt(), floor(hz).toInt())
                    val ent = VillagerEnt(
                        hx + 0.5f, gy + 1.01f, hz + 0.5f,
                        hx + 0.5f, hz + 0.5f,
                        center[0], center[2],
                        Villagers.professionFor(center[0], center[2], i),
                        Villagers.nameFor(center[0], center[2], i),
                        i, door[0], door[1], door[2], door[3]
                    )
                    if (phase == Villagers.Phase.AT_HOME) {
                        // Arriving at night: they are already indoors.
                        ent.x = ent.insideX
                        ent.z = ent.insideZ
                        ent.y = ent.baseY + 1.01f
                        ent.route = Villagers.Route.INSIDE
                    }
                    villagers.add(ent)
                }
            }
        }
        val phase = Villagers.phaseAt(state.timeOfDay)
        var villagerRemoved = false
        val it = villagers.iterator()
        while (it.hasNext()) {
            val v = it.next()
            val pdx = (state.pxD - v.xD).toFloat()
            val pdz = (state.pzD - v.zD).toFloat()
            if (pdx * pdx + pdz * pdz > 92f * 92f) {
                it.remove()
                villagerRemoved = true
                continue
            }
            v.retargetTimer -= dt
            // Route leg target (v1.18.0): door legs walk the real
            // door hole; wander legs roam the village by day.
            // Scalar leg target (v1.31.0): was a FloatArray
            // allocation per villager per frame.
            var legX = 0f
            var legZ = 0f
            var hasLeg = true
            when (v.route) {
                Villagers.Route.TO_DOOR_OUT,
                Villagers.Route.EXIT -> {
                    legX = v.doorOutX
                    legZ = v.doorOutZ
                }
                Villagers.Route.ENTER,
                Villagers.Route.TO_DOOR_IN -> {
                    legX = v.insideX
                    legZ = v.insideZ
                }
                else -> hasLeg = false
            }
            val reached = if (hasLeg) {
                val dx = legX - v.x
                val dz = legZ - v.z
                dx * dx + dz * dz < 0.65f * 0.65f
            } else {
                false
            }
            val newRoute = Villagers.nextRoute(v.route, phase, reached)
            if (newRoute != v.route) {
                v.route = newRoute
                v.stuckTimer = 0f
                // Close the door behind them once fully in or out.
                if (newRoute == Villagers.Route.INSIDE ||
                    newRoute == Villagers.Route.WANDER
                ) {
                    setVillagerDoor(v, open = false)
                }
            }
            when (v.route) {
                Villagers.Route.WANDER -> {
                    val tdx = v.targetX - v.x
                    val tdz = v.targetZ - v.z
                    if (v.retargetTimer <= 0f ||
                        tdx * tdx + tdz * tdz < 1.2f
                    ) {
                        v.retargetTimer = 4f + rnd.nextFloat() * 5f
                        if (rnd.nextFloat() < 0.3f) {
                            v.targetX = v.x
                            v.targetZ = v.z
                        } else {
                            val ang = rnd.nextFloat() *
                                Math.PI.toFloat() * 2f
                            val rad = 4f + rnd.nextFloat() * 10f
                            v.targetX = v.centerX + cos(ang) * rad
                            v.targetZ = v.centerZ + sin(ang) * rad
                        }
                    }
                }
                Villagers.Route.TO_DOOR_OUT, Villagers.Route.EXIT -> {
                    v.targetX = v.doorOutX
                    v.targetZ = v.doorOutZ
                }
                Villagers.Route.ENTER, Villagers.Route.TO_DOOR_IN -> {
                    v.targetX = v.insideX
                    v.targetZ = v.insideZ
                }
                Villagers.Route.INSIDE -> {
                    v.targetX = v.insideX
                    v.targetZ = v.insideZ
                }
            }
            // Open the door when a crossing leg gets close to it.
            if (v.route == Villagers.Route.ENTER ||
                v.route == Villagers.Route.EXIT
            ) {
                val ddx = v.doorX + 0.5f - v.x
                val ddz = v.doorZ + 0.5f - v.z
                if (ddx * ddx + ddz * ddz < 2.2f * 2.2f) {
                    setVillagerDoor(v, open = true)
                }
            }
            var moveX = 0f
            var moveZ = 0f
            val playerNear = pdx * pdx + pdz * pdz < 3.2f * 3.2f
            val distToTarget = kotlin.math.sqrt(
                (v.targetX - v.x) * (v.targetX - v.x) +
                    (v.targetZ - v.z) * (v.targetZ - v.z)
            )
            if (playerNear && v.route == Villagers.Route.WANDER) {
                // Stop and look at the visitor.
                v.facing = kotlin.math.atan2(pdx, pdz)
            } else if (v.route == Villagers.Route.INSIDE &&
                distToTarget <= 0.55f
            ) {
                // Night indoors: stand and face the room.
                v.facing = kotlin.math.atan2(-v.outX, -v.outZ)
            } else {
                val tdx = v.targetX - v.x
                val tdz = v.targetZ - v.z
                if (distToTarget > 0.55f) {
                    val speed = if (v.route == Villagers.Route.WANDER) {
                        1.7f
                    } else {
                        2.4f
                    }
                    moveX = tdx / distToTarget * speed * dt
                    moveZ = tdz / distToTarget * speed * dt
                    v.facing = kotlin.math.atan2(tdx, tdz)
                    v.walkPhase += dt * 8f
                }
            }
            // Stuck fallback (simplified routing, stated plainly):
            // blocked by player building for 6s on a door leg means
            // teleport to that leg's target instead of squeezing
            // through walls.
            v.stuckCheckTimer += dt
            if (v.stuckCheckTimer >= 0.5f) {
                val movedX = v.x - v.stuckCheckX
                val movedZ = v.z - v.stuckCheckZ
                val trying = distToTarget > 0.8f &&
                    v.route != Villagers.Route.WANDER &&
                    v.route != Villagers.Route.INSIDE
                if (trying && movedX * movedX + movedZ * movedZ < 0.01f) {
                    v.stuckTimer += v.stuckCheckTimer
                } else {
                    v.stuckTimer = 0f
                }
                v.stuckCheckX = v.x
                v.stuckCheckZ = v.z
                v.stuckCheckTimer = 0f
                if (v.stuckTimer >= 6f) {
                    v.x = v.targetX
                    v.z = v.targetZ
                    v.y = if (v.route == Villagers.Route.ENTER ||
                        v.route == Villagers.Route.TO_DOOR_IN
                    ) {
                        v.baseY + 1.01f
                    } else {
                        w.heightAt(
                            floor(v.x).toInt(), floor(v.z).toInt()
                        ) + 1.01f
                    }
                    v.vy = 0f
                    v.stuckTimer = 0f
                }
            }
            v.vy -= 26f * dt
            if (v.vy < -40f) v.vy = -40f
            val oldX = v.xD
            val oldZ = v.zD
            v.xD += moveX.toDouble()
            if (villagerCollides(v)) {
                v.xD = oldX
                if (v.onGround) v.vy = 8.2f
            }
            v.zD += moveZ.toDouble()
            if (villagerCollides(v)) {
                v.zD = oldZ
                if (v.onGround) v.vy = 8.2f
            }
            val oldY = v.y
            v.y += v.vy * dt
            v.onGround = false
            if (villagerCollides(v)) {
                v.y = oldY
                if (v.vy < 0f) v.onGround = true
                v.vy = 0f
            }
            if (v.y < 1f) {
                it.remove()
                villagerRemoved = true
            }
        }
        // Forget villages whose residents all despawned, so coming
        // back later respawns the same four people. Only on a
        // frame where someone actually left (v1.31.0): this
        // built a HashSet every frame a village was spawned.
        if (villagerRemoved && spawnedVillages.isNotEmpty()) {
            val alive = HashSet<Long>()
            for (v in villagers) {
                alive.add(
                    (v.centerX.toLong() shl 32) or
                        (v.centerZ.toLong() and 0xFFFFFFFFL)
                )
            }
            spawnedVillages.retainAll(alive)
        }
    }

    /** Open/close a villager's house door (both halves). */
    private fun setVillagerDoor(v: VillagerEnt, open: Boolean) {
        val w = state.world
        var changed = false
        for (dy in 1..2) {
            val b = w.get(v.doorX, v.baseY + dy, v.doorZ)
            if (Blocks.isDoor(b) && Blocks.isDoorOpen(b) != open) {
                w.set(v.doorX, v.baseY + dy, v.doorZ, Blocks.toggledDoor(b))
                changed = true
            }
        }
        // Only dirty the mesh when the door really moved: this is
        // called every frame while a villager crosses (priority
        // rule: no per-frame remesh churn).
        if (changed) markDirtyAt(v.doorX, v.doorZ)
    }

    /**
     * Waterfall splash + loop level (v1.18.0): fixed particle pool
     * reuse, only within 48 blocks of a pool whose curtain still
     * stands (a dug-away fall goes quiet).
     */
    private fun tickWaterfall(dt: Float) {
        waterfallScanTimer -= dt
        if (waterfallScanTimer <= 0f) {
            waterfallScanTimer = 1.5f
            nearestFall = state.world.waterfallSitesNear(
                state.px, state.pz, WaterfallFx.AUDIBLE_RADIUS
            ).minByOrNull { site ->
                val dx = site[0] + site[3] * 2 - state.px
                val dz = site[2] + site[4] * 2 - state.pz
                dx * dx + dz * dz
            }
        }
        val site = nearestFall
        if (site == null) {
            reportWaterfallLevel(0f, dt)
            return
        }
        val poolX = site[0] + site[3] * 2
        val poolZ = site[2] + site[4] * 2
        val poolY = max(site[5] + 1, state.world.seaLevel)
        val dx = poolX + 0.5f - state.px
        val dz = poolZ + 0.5f - state.pz
        val dist = kotlin.math.sqrt(dx * dx + dz * dz)
        val curtainX = site[0] + site[3]
        val curtainZ = site[2] + site[4]
        val curtainY = (site[1] + max(site[5], state.world.seaLevel)) / 2
        val standing = state.world.get(curtainX, curtainY, curtainZ) ==
            Blocks.WATERFALL
        if (!standing || dist >= WaterfallFx.AUDIBLE_RADIUS) {
            reportWaterfallLevel(0f, dt)
            return
        }
        reportWaterfallLevel(WaterfallFx.levelForDistance(dist), dt)
        waterfallTimer -= dt
        if (waterfallTimer <= 0f) {
            waterfallTimer = 0.12f
            spawnParticles(poolX, poolY, poolZ, Blocks.WATER, 6)
        }
    }

    /**
     * Waterfall level reporting throttled to twice a second and
     * only on real change, like the rain loop: the sound side runs
     * on an executor and must not be fed every frame.
     */
    private fun reportWaterfallLevel(level: Float, dt: Float) {
        waterfallReportTimer -= dt
        if (waterfallReportTimer > 0f &&
            kotlin.math.abs(level - waterfallReportedLevel) < 0.05f
        ) {
            return
        }
        waterfallReportTimer = 0.5f
        waterfallReportedLevel = level
        onWaterfallLevel?.invoke(level)
    }

    /** Talk/trade with the aimed villager; true when one was aimed at. */
    private fun talkToVillager(hit: Hit?): Boolean {
        if (villagers.isEmpty()) return false
        state.lookDirInto(lookDirScratch)
        val dir = lookDirScratch
        var best: VillagerEnt? = null
        var bestT = 4.6f
        for (v in villagers) {
            val cx = v.x - state.px
            val cy = (v.y + 0.95f) - state.eyeY()
            val cz = v.z - state.pz
            val t = cx * dir[0] + cy * dir[1] + cz * dir[2]
            if (t < 0.4f || t > bestT) continue
            val px = cx - dir[0] * t
            val py = cy - dir[1] * t
            val pz = cz - dir[2] * t
            if (px * px + py * py + pz * pz < 0.8f * 0.8f) {
                best = v
                bestT = t
            }
        }
        val v = best ?: return false
        val dist = kotlin.math.sqrt(
            (v.x - state.px) * (v.x - state.px) +
                (v.z - state.pz) * (v.z - state.pz)
        )
        if (hit != null && hit.dist < dist - 0.6f) return false
        placeCooldown = 1.0f
        v.facing = kotlin.math.atan2(state.px - v.x, state.pz - v.z)
        val line = Villagers.lineFor(
            v.profession, state.timeOfDay, v.talkCount
        )
        v.talkCount++
        val who = v.name + "·" +
            Villagers.PROFESSION_NAMES[v.profession]
        val book = state.villagerBook.stateFor(
            v.centerX, v.centerZ, v.index
        )
        val tier = Villagers.applyTrade(
            state.inventory, v.profession, book
        )
        if (tier >= 0) {
            val trade = Villagers.tradesFor(v.profession)[tier]
            onPickup?.invoke(trade.getItem)
            // Trading teaches (v1.34.0); before the toast so a
            // level-up message does not hide the trade result.
            gainXp(Experience.XP_TRADE)
            onToast?.invoke(
                who + "：" + line + "\n交易 " +
                    trade.describe(
                        Villagers.costFor(
                            v.profession, tier, book.affection - 1
                        )
                    ) + "，成交了（好感 " + book.affection +
                    "，这档今日还剩 " + book.stock[tier] + " 次" +
                    (if (state.inventory.creative) {
                        ""
                    } else {
                        "，经验 +" + Experience.XP_TRADE
                    }) + "）"
            )
            onEdit?.invoke()
        } else {
            // Nothing settled: say whether it is stock or materials,
            // and quote the cheapest unlocked in-stock tier.
            val quoteTier = (0 until Villagers.TIERS).firstOrNull { t ->
                Villagers.tierUnlocked(t, book.affection) &&
                    book.stock[t] > 0
            }
            if (quoteTier == null) {
                onToast?.invoke(
                    who + "：" + line +
                        "\n今天的货都换完了，明早补货再来吧（好感 " +
                        book.affection + "）"
                )
            } else {
                val trade = Villagers.tradesFor(v.profession)[quoteTier]
                val toNext = Villagers.affectionToNextTier(
                    book.affection
                )
                onToast?.invoke(
                    who + "：" + line + "\n交易 " +
                        trade.describe(
                            Villagers.costFor(
                                v.profession, quoteTier, book.affection
                            )
                        ) + "（材料不够，好感 " + book.affection +
                        (if (toNext > 0) {
                            "，再涨 " + toNext + " 点好感解锁新货"
                        } else {
                            ""
                        }) + "）"
                )
            }
        }
        return true
    }

    private fun drawVillagers() {
        if (villagers.isEmpty()) return
        dropData.clear()
        val data = dropData
        // Count hoist (v6.232.0): no indices range.
        var vi = 0
        val villagerCount = villagers.size
        while (vi < villagerCount) {
            val v = villagers[vi++]
            val erx = (v.xD - originX).toFloat()
            val erz = (v.zD - originZ).toFloat()
            if (!entityVisible(erx, v.y, erz)) continue
            val swing = sin(v.walkPhase) * 0.14f
            // Profession colours: farmer green + straw hat,
            // woodcutter russet, fisher blue, mason grey.
            val shirt = VILLAGER_SHIRTS[v.profession.coerceIn(0, 3)]
            val pants = VILLAGER_PANTS[v.profession.coerceIn(0, 3)]
            // Legs, torso, arms, head, eyes, hat/hair.
            emitBox(data, erx, v.y, erz, v.facing, -0.14f, 0.36f, swing,
                0.13f, 0.36f, 0.15f, pants[0], pants[1], pants[2])
            emitBox(data, erx, v.y, erz, v.facing, 0.14f, 0.36f, -swing,
                0.13f, 0.36f, 0.15f, pants[0], pants[1], pants[2])
            emitBox(data, erx, v.y, erz, v.facing, 0f, 1.04f, 0f,
                0.30f, 0.34f, 0.18f, shirt[0], shirt[1], shirt[2])
            emitBox(data, erx, v.y, erz, v.facing, -0.40f, 1.02f, -swing,
                0.10f, 0.32f, 0.12f, shirt[0] * 0.9f, shirt[1] * 0.9f,
                shirt[2] * 0.9f)
            emitBox(data, erx, v.y, erz, v.facing, 0.40f, 1.02f, swing,
                0.10f, 0.32f, 0.12f, shirt[0] * 0.9f, shirt[1] * 0.9f,
                shirt[2] * 0.9f)
            emitBox(data, erx, v.y, erz, v.facing, 0f, 1.60f, 0f,
                0.24f, 0.24f, 0.23f, 0.92f, 0.72f, 0.56f)
            emitBox(data, erx, v.y, erz, v.facing, -0.10f, 1.63f, 0.24f,
                0.045f, 0.06f, 0.02f, 0.10f, 0.10f, 0.12f)
            emitBox(data, erx, v.y, erz, v.facing, 0.10f, 1.63f, 0.24f,
                0.045f, 0.06f, 0.02f, 0.10f, 0.10f, 0.12f)
            emitBox(data, erx, v.y, erz, v.facing, 0f, 1.50f, 0.24f,
                0.09f, 0.03f, 0.02f, 0.55f, 0.34f, 0.26f)
            if (v.profession == Villagers.FARMER) {
                // Wide straw hat.
                emitBox(data, erx, v.y, erz, v.facing, 0f, 1.86f, 0f,
                    0.38f, 0.045f, 0.38f, 0.90f, 0.76f, 0.42f)
                emitBox(data, erx, v.y, erz, v.facing, 0f, 1.94f, 0f,
                    0.22f, 0.09f, 0.22f, 0.84f, 0.68f, 0.36f)
            } else {
                // Hair cap in a profession tint.
                emitBox(data, erx, v.y, erz, v.facing, 0f, 1.87f, -0.02f,
                    0.25f, 0.07f, 0.24f,
                    if (v.profession == Villagers.WOODCUTTER) 0.36f else 0.20f,
                    if (v.profession == Villagers.WOODCUTTER) 0.22f else 0.16f,
                    if (v.profession == Villagers.WOODCUTTER) 0.14f else 0.24f)
            }
        }
        GLES30.glUseProgram(lineProgram)
        drawColoredIndexed(
            data.arr, 1f, data.size, relative = true
        )
    }

    private fun drawAnimals() {
        if (animals.isEmpty()) return
        dropData.clear()
        val data = dropData
        // Count hoist (v6.232.0): no indices range,
        // draw radius squared once per frame.
        var ai = 0
        val animalCount = animals.size
        val animalDrawSq =
            Animals.DRAW_RADIUS * Animals.DRAW_RADIUS
        while (ai < animalCount) {
            val a = animals[ai++]
            val erx = (a.xD - originX).toFloat()
            val erz = (a.zD - originZ).toFloat()
            val adx = state.px - a.x
            val adz = state.pz - a.z
            if (adx * adx + adz * adz > animalDrawSq) {
                continue
            }
            if (!entityVisible(erx, a.y, erz)) continue
            val flash = a.flash
            val swing = sin(a.walkPhase) * 0.12f
            val graze = if (a.grazeTimer > 0f) 0.22f else 0f
            // Front face (v4.4.0): eyes, nose/beak/muzzle
            // and mouth per species, over the body model.
            run {
                val f = Animals.faceFor(a.kind)
                val hy = f.headY - graze
                val hz = f.headZ
                for (side in -1..1 step 2) {
                    emitBox(data, erx, a.y, erz, a.facing,
                        side * f.eyeDx, hy + f.eyeSize * 0.6f, hz,
                        f.eyeSize, f.eyeSize, 0.025f,
                        0.97f, 0.97f, 0.95f)
                    emitBox(data, erx, a.y, erz, a.facing,
                        side * f.eyeDx, hy + f.eyeSize * 0.6f,
                        hz + 0.02f,
                        f.eyeSize * 0.55f, f.eyeSize * 0.55f,
                        0.02f, f.eyeR, f.eyeG, f.eyeB)
                }
                emitBox(data, erx, a.y, erz, a.facing,
                    0f, hy - f.noseH * 0.4f, hz + f.muzzle * 0.5f,
                    f.noseW, f.noseH, f.muzzle,
                    mixFlash(f.noseR, flash),
                    mixFlash(f.noseG, flash),
                    mixFlash(f.noseB, flash))
                emitBox(data, erx, a.y, erz, a.facing,
                    0f, hy - f.noseH * 1.5f, hz + 0.01f,
                    f.headHalfW * 0.62f, 0.022f, 0.02f,
                    0.18f, 0.13f, 0.12f)
            }
            if (a.kind == Animals.SHEEP) {
                // Fluffy white body, dark face, four legs.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.62f, 0f,
                    0.36f, 0.30f, 0.46f, mixFlash(0.93f, flash), mixFlash(0.91f, flash), mixFlash(0.85f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.72f - graze, 0.52f,
                    0.20f, 0.20f, 0.18f, mixFlash(0.30f, flash), mixFlash(0.26f, flash), mixFlash(0.24f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.92f - graze, 0.48f,
                    0.22f, 0.09f, 0.16f, mixFlash(0.95f, flash), mixFlash(0.93f, flash), mixFlash(0.87f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.10f, 0.76f - graze, 0.71f,
                    0.045f, 0.045f, 0.02f, 0.08f, 0.08f, 0.10f)
                emitBox(data, erx, a.y, erz, a.facing, 0.10f, 0.76f - graze, 0.71f,
                    0.045f, 0.045f, 0.02f, 0.08f, 0.08f, 0.10f)
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.22f else 0.22f
                    val lz = if (leg < 2) 0.30f else -0.30f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.17f, lz + ph,
                        0.09f, 0.17f, 0.09f, mixFlash(0.32f, flash), mixFlash(0.28f, flash), mixFlash(0.26f, flash))
                }
            } else if (a.kind == Animals.PARROT) {
                // Parrot: scarlet body, blue wing, long tail, pale beak.
                val flap = sin(a.walkPhase * 2.2f) *
                    BirdFlight.wingAmp(a.flightState)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f, 0f,
                    0.20f, 0.26f, 0.26f, mixFlash(0.85f, flash), mixFlash(0.20f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.62f - graze, 0.20f,
                    0.16f, 0.16f, 0.16f, mixFlash(0.90f, flash), mixFlash(0.24f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.58f - graze, 0.40f,
                    0.07f, 0.06f, 0.09f, mixFlash(0.95f, flash), mixFlash(0.88f, flash), mixFlash(0.72f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.24f, 0.42f + flap, -0.02f,
                    0.05f, 0.20f, 0.30f, mixFlash(0.16f, flash), mixFlash(0.36f, flash), mixFlash(0.85f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.24f, 0.42f - flap, -0.02f,
                    0.05f, 0.20f, 0.30f, mixFlash(0.16f, flash), mixFlash(0.36f, flash), mixFlash(0.85f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.22f, -0.44f,
                    0.08f, 0.05f, 0.34f, mixFlash(0.90f, flash), mixFlash(0.62f, flash), mixFlash(0.14f, flash))
            } else if (a.kind == Animals.FROG) {
                // Frog: squat green body, eye bumps, folded legs.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.20f, 0f,
                    0.30f, 0.18f, 0.34f, mixFlash(0.24f, flash), mixFlash(0.62f, flash), mixFlash(0.26f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, 0.26f,
                    0.24f, 0.12f, 0.14f, mixFlash(0.30f, flash), mixFlash(0.70f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 0.44f, 0.28f,
                    0.07f, 0.07f, 0.07f, mixFlash(0.95f, flash), mixFlash(0.80f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 0.44f, 0.28f,
                    0.07f, 0.07f, 0.07f, mixFlash(0.95f, flash), mixFlash(0.80f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.34f, 0.12f, -0.18f,
                    0.10f, 0.12f, 0.26f, mixFlash(0.20f, flash), mixFlash(0.54f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.34f, 0.12f, -0.18f,
                    0.10f, 0.12f, 0.26f, mixFlash(0.20f, flash), mixFlash(0.54f, flash), mixFlash(0.22f, flash))
            } else if (a.kind == Animals.RABBIT) {
                // Rabbit: tan body, long ears, white tail puff.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.26f, 0f,
                    0.24f, 0.22f, 0.34f, mixFlash(0.78f, flash), mixFlash(0.66f, flash), mixFlash(0.50f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.46f - graze, 0.34f,
                    0.17f, 0.17f, 0.17f, mixFlash(0.82f, flash), mixFlash(0.70f, flash), mixFlash(0.54f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.07f, 0.72f - graze, 0.30f,
                    0.05f, 0.22f, 0.05f, mixFlash(0.80f, flash), mixFlash(0.68f, flash), mixFlash(0.52f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.07f, 0.72f - graze, 0.30f,
                    0.05f, 0.22f, 0.05f, mixFlash(0.80f, flash), mixFlash(0.68f, flash), mixFlash(0.52f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.32f, -0.40f,
                    0.12f, 0.12f, 0.10f, mixFlash(0.96f, flash), mixFlash(0.94f, flash), mixFlash(0.90f, flash))
            } else if (a.kind == Animals.CRAB) {
                // Crab: wide red shell, claws, side legs.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.20f, 0f,
                    0.42f, 0.16f, 0.30f, mixFlash(0.82f, flash), mixFlash(0.30f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.34f, 0.24f, 0.30f,
                    0.14f, 0.12f, 0.16f, mixFlash(0.88f, flash), mixFlash(0.36f, flash), mixFlash(0.24f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.34f, 0.24f, 0.30f,
                    0.14f, 0.12f, 0.16f, mixFlash(0.88f, flash), mixFlash(0.36f, flash), mixFlash(0.24f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.50f, 0.10f, -0.05f,
                    0.16f, 0.06f, 0.08f, mixFlash(0.74f, flash), mixFlash(0.26f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.50f, 0.10f, -0.05f,
                    0.16f, 0.06f, 0.08f, mixFlash(0.74f, flash), mixFlash(0.26f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.10f, 0.38f, 0.22f,
                    0.05f, 0.10f, 0.05f, mixFlash(0.15f, flash), mixFlash(0.12f, flash), mixFlash(0.12f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.10f, 0.38f, 0.22f,
                    0.05f, 0.10f, 0.05f, mixFlash(0.15f, flash), mixFlash(0.12f, flash), mixFlash(0.12f, flash))
            } else if (a.kind == Animals.GOAT) {
                // Goat: grey body, beard, curved horns, thin legs.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.58f, 0f,
                    0.32f, 0.30f, 0.46f, mixFlash(0.78f, flash), mixFlash(0.76f, flash), mixFlash(0.72f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.74f - graze, 0.52f,
                    0.18f, 0.22f, 0.20f, mixFlash(0.72f, flash), mixFlash(0.69f, flash), mixFlash(0.64f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f - graze, 0.56f,
                    0.08f, 0.16f, 0.06f, mixFlash(0.60f, flash), mixFlash(0.57f, flash), mixFlash(0.52f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.14f, 0.92f - graze, 0.44f,
                    0.06f, 0.16f, 0.14f, mixFlash(0.52f, flash), mixFlash(0.46f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.14f, 0.92f - graze, 0.44f,
                    0.06f, 0.16f, 0.14f, mixFlash(0.52f, flash), mixFlash(0.46f, flash), mixFlash(0.38f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.18f else 0.18f
                    val lz = if (leg < 2) 0.30f else -0.30f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.17f, lz + ph,
                        0.08f, 0.17f, 0.08f, mixFlash(0.55f, flash), mixFlash(0.52f, flash), mixFlash(0.48f, flash))
                }
            } else if (a.kind == Animals.BIRD) {
                // Songbird: sky-blue body, cream belly, flutter wings.
                val flap = sin(a.walkPhase * 3.0f) *
                    BirdFlight.wingAmp(a.flightState)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, 0f,
                    0.16f, 0.18f, 0.24f, mixFlash(0.36f, flash), mixFlash(0.62f, flash), mixFlash(0.92f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.20f, 0.06f,
                    0.14f, 0.10f, 0.18f, mixFlash(0.97f, flash), mixFlash(0.94f, flash), mixFlash(0.84f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f - graze, 0.18f,
                    0.14f, 0.14f, 0.14f, mixFlash(0.42f, flash), mixFlash(0.68f, flash), mixFlash(0.96f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f - graze, 0.34f,
                    0.05f, 0.04f, 0.08f, mixFlash(0.96f, flash), mixFlash(0.72f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.20f, 0.36f + flap, -0.02f,
                    0.04f, 0.14f, 0.24f, mixFlash(0.28f, flash), mixFlash(0.50f, flash), mixFlash(0.86f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.20f, 0.36f - flap, -0.02f,
                    0.04f, 0.14f, 0.24f, mixFlash(0.28f, flash), mixFlash(0.50f, flash), mixFlash(0.86f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f, -0.34f,
                    0.10f, 0.04f, 0.20f, mixFlash(0.30f, flash), mixFlash(0.54f, flash), mixFlash(0.90f, flash))
            } else if (a.kind == Animals.LIZARD) {
                // Desert lizard: low sandy body, long tapering tail.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.16f, 0f,
                    0.22f, 0.12f, 0.40f, mixFlash(0.78f, flash), mixFlash(0.64f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.20f, 0.46f,
                    0.16f, 0.11f, 0.16f, mixFlash(0.82f, flash), mixFlash(0.68f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.09f, 0.30f, 0.50f,
                    0.05f, 0.05f, 0.05f, mixFlash(0.16f, flash), mixFlash(0.14f, flash), mixFlash(0.10f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.09f, 0.30f, 0.50f,
                    0.05f, 0.05f, 0.05f, mixFlash(0.16f, flash), mixFlash(0.14f, flash), mixFlash(0.10f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.26f, -0.05f,
                    0.08f, 0.05f, 0.44f, mixFlash(0.62f, flash), mixFlash(0.48f, flash), mixFlash(0.26f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.12f, -0.62f,
                    0.10f, 0.07f, 0.34f, mixFlash(0.74f, flash), mixFlash(0.60f, flash), mixFlash(0.36f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.08f, -0.98f,
                    0.05f, 0.04f, 0.30f, mixFlash(0.70f, flash), mixFlash(0.56f, flash), mixFlash(0.34f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.28f else 0.28f
                    val lz = if (leg < 2) 0.28f else -0.28f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.07f, lz + ph,
                        0.14f, 0.05f, 0.08f, mixFlash(0.68f, flash), mixFlash(0.54f, flash), mixFlash(0.32f, flash))
                }
            } else if (a.kind == Animals.FOX) {
                // Snow fox: white-grey coat, pointed ears, bushy
                // tail with a bright tip, dark legs.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.48f, 0f,
                    0.28f, 0.26f, 0.44f, mixFlash(0.93f, flash), mixFlash(0.94f, flash), mixFlash(0.96f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.62f - graze, 0.48f,
                    0.20f, 0.20f, 0.20f, mixFlash(0.95f, flash), mixFlash(0.95f, flash), mixFlash(0.97f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.54f - graze, 0.70f,
                    0.10f, 0.09f, 0.14f, mixFlash(0.88f, flash), mixFlash(0.89f, flash), mixFlash(0.92f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.56f - graze, 0.86f,
                    0.05f, 0.05f, 0.04f, mixFlash(0.14f, flash), mixFlash(0.14f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.11f, 0.86f - graze, 0.42f,
                    0.06f, 0.14f, 0.06f, mixFlash(0.90f, flash), mixFlash(0.91f, flash), mixFlash(0.94f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.11f, 0.86f - graze, 0.42f,
                    0.06f, 0.14f, 0.06f, mixFlash(0.90f, flash), mixFlash(0.91f, flash), mixFlash(0.94f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f, -0.58f,
                    0.20f, 0.22f, 0.34f, mixFlash(0.90f, flash), mixFlash(0.91f, flash), mixFlash(0.94f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.40f, -0.92f,
                    0.16f, 0.18f, 0.16f, mixFlash(0.99f, flash), mixFlash(0.99f, flash), mixFlash(1f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.16f else 0.16f
                    val lz = if (leg < 2) 0.28f else -0.28f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.15f, lz + ph,
                        0.08f, 0.15f, 0.08f, mixFlash(0.42f, flash), mixFlash(0.44f, flash), mixFlash(0.48f, flash))
                }
            } else if (a.kind == Animals.BAMBOO_BEAR) {
                // Bamboo bear: round white body, black ears, eye
                // patches and limbs, sits to gnaw bamboo.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.42f, 0f,
                    0.38f, 0.36f, 0.42f, mixFlash(0.95f, flash), mixFlash(0.94f, flash), mixFlash(0.90f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.72f - graze, 0.40f,
                    0.30f, 0.28f, 0.28f, mixFlash(0.97f, flash), mixFlash(0.96f, flash), mixFlash(0.93f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.26f, 1.02f - graze, 0.34f,
                    0.11f, 0.11f, 0.08f, mixFlash(0.16f, flash), mixFlash(0.15f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.26f, 1.02f - graze, 0.34f,
                    0.11f, 0.11f, 0.08f, mixFlash(0.16f, flash), mixFlash(0.15f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.14f, 0.78f - graze, 0.66f,
                    0.08f, 0.11f, 0.04f, mixFlash(0.18f, flash), mixFlash(0.17f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.14f, 0.78f - graze, 0.66f,
                    0.08f, 0.11f, 0.04f, mixFlash(0.18f, flash), mixFlash(0.17f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.62f - graze, 0.68f,
                    0.07f, 0.05f, 0.04f, mixFlash(0.20f, flash), mixFlash(0.18f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.44f, 0.44f, 0.18f + swing,
                    0.12f, 0.30f, 0.14f, mixFlash(0.20f, flash), mixFlash(0.19f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.44f, 0.44f, 0.18f - swing,
                    0.12f, 0.30f, 0.14f, mixFlash(0.20f, flash), mixFlash(0.19f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.24f, 0.12f, 0.30f - swing,
                    0.14f, 0.12f, 0.22f, mixFlash(0.22f, flash), mixFlash(0.21f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.24f, 0.12f, 0.30f + swing,
                    0.14f, 0.12f, 0.22f, mixFlash(0.22f, flash), mixFlash(0.21f, flash), mixFlash(0.22f, flash))
            } else if (a.kind == Animals.REEF_FISH) {
                // Reef fish: bright body, white bands, forked tail
                // sweeping side to side; three spawn colours.
                val tail = sin(a.walkPhase * 1.6f) * 0.10f
                val bodyR = when (a.variant) {
                    1 -> 0.24f
                    2 -> 0.96f
                    else -> 0.98f
                }
                val bodyG = when (a.variant) {
                    1 -> 0.58f
                    2 -> 0.48f
                    else -> 0.56f
                }
                val bodyB = when (a.variant) {
                    1 -> 0.94f
                    2 -> 0.72f
                    else -> 0.18f
                }
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, 0.02f,
                    0.13f, 0.20f, 0.34f, mixFlash(bodyR, flash), mixFlash(bodyG, flash), mixFlash(bodyB, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, 0.14f,
                    0.145f, 0.215f, 0.07f, mixFlash(0.98f, flash), mixFlash(0.97f, flash), mixFlash(0.94f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, -0.16f,
                    0.145f, 0.215f, 0.07f, mixFlash(0.98f, flash), mixFlash(0.97f, flash), mixFlash(0.94f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f, -0.02f,
                    0.05f, 0.10f, 0.22f, mixFlash(bodyR * 0.85f, flash), mixFlash(bodyG * 0.85f, flash), mixFlash(bodyB * 0.85f, flash))
                emitBox(data, erx, a.y, erz, a.facing, tail, 0.38f, -0.48f,
                    0.04f, 0.16f, 0.18f, mixFlash(bodyR, flash), mixFlash(bodyG, flash), mixFlash(bodyB, flash))
                emitBox(data, erx, a.y, erz, a.facing, tail, 0.16f, -0.48f,
                    0.04f, 0.14f, 0.18f, mixFlash(bodyR, flash), mixFlash(bodyG, flash), mixFlash(bodyB, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.16f, 0.22f, 0.10f,
                    0.10f, 0.04f, 0.16f, mixFlash(0.98f, flash), mixFlash(0.90f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.16f, 0.22f, 0.10f,
                    0.10f, 0.04f, 0.16f, mixFlash(0.98f, flash), mixFlash(0.90f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.36f, 0.38f,
                    0.10f, 0.08f, 0.06f, mixFlash(0.16f, flash), mixFlash(0.14f, flash), mixFlash(0.16f, flash))
            } else if (a.kind == Animals.LAVA_BEAST) {
                // Ember beast: dark rock hide, glowing orange cracks
                // and belly, stubby horns, heavy slow legs.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f, 0f,
                    0.40f, 0.38f, 0.52f, mixFlash(0.24f, flash), mixFlash(0.22f, flash), mixFlash(0.24f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, 0.06f,
                    0.34f, 0.14f, 0.42f, mixFlash(0.98f, flash), mixFlash(0.44f, flash), mixFlash(0.12f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.20f, 0.78f, -0.10f,
                    0.08f, 0.06f, 0.34f, mixFlash(1f, flash), mixFlash(0.52f, flash), mixFlash(0.14f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.18f, 0.80f, 0.14f,
                    0.07f, 0.06f, 0.26f, mixFlash(1f, flash), mixFlash(0.58f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.62f - graze, 0.58f,
                    0.30f, 0.28f, 0.30f, mixFlash(0.28f, flash), mixFlash(0.25f, flash), mixFlash(0.27f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f - graze, 0.86f,
                    0.18f, 0.14f, 0.12f, mixFlash(0.34f, flash), mixFlash(0.30f, flash), mixFlash(0.32f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 0.68f - graze, 0.90f,
                    0.06f, 0.06f, 0.04f, mixFlash(1f, flash), mixFlash(0.62f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 0.68f - graze, 0.90f,
                    0.06f, 0.06f, 0.04f, mixFlash(1f, flash), mixFlash(0.62f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.30f, 0.88f - graze, 0.48f,
                    0.08f, 0.20f, 0.08f, mixFlash(0.52f, flash), mixFlash(0.48f, flash), mixFlash(0.46f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.30f, 0.88f - graze, 0.48f,
                    0.08f, 0.20f, 0.08f, mixFlash(0.52f, flash), mixFlash(0.48f, flash), mixFlash(0.46f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.26f else 0.26f
                    val lz = if (leg < 2) 0.34f else -0.34f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.16f, lz + ph,
                        0.13f, 0.16f, 0.13f, mixFlash(0.30f, flash), mixFlash(0.27f, flash), mixFlash(0.29f, flash))
                }
            } else if (a.kind == Animals.MAPLE_DEER) {
                // Maple deer: brown body, cream belly, branching
                // antlers tipped with red maple leaves, short tail.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.62f, 0f,
                    0.30f, 0.30f, 0.48f, mixFlash(0.62f, flash), mixFlash(0.44f, flash), mixFlash(0.28f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f, 0.02f,
                    0.26f, 0.12f, 0.42f, mixFlash(0.94f, flash), mixFlash(0.88f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.92f - graze, 0.52f,
                    0.20f, 0.22f, 0.24f, mixFlash(0.66f, flash), mixFlash(0.47f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.82f - graze, 0.72f,
                    0.12f, 0.12f, 0.14f, mixFlash(0.72f, flash), mixFlash(0.53f, flash), mixFlash(0.36f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.84f - graze, 0.86f,
                    0.06f, 0.05f, 0.04f, mixFlash(0.20f, flash), mixFlash(0.14f, flash), mixFlash(0.12f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.20f, 1.06f - graze, 0.44f,
                    0.05f, 0.26f, 0.05f, mixFlash(0.82f, flash), mixFlash(0.72f, flash), mixFlash(0.54f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.20f, 1.06f - graze, 0.44f,
                    0.05f, 0.26f, 0.05f, mixFlash(0.82f, flash), mixFlash(0.72f, flash), mixFlash(0.54f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.28f, 1.22f - graze, 0.40f,
                    0.16f, 0.05f, 0.05f, mixFlash(0.82f, flash), mixFlash(0.72f, flash), mixFlash(0.54f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.28f, 1.22f - graze, 0.40f,
                    0.16f, 0.05f, 0.05f, mixFlash(0.82f, flash), mixFlash(0.72f, flash), mixFlash(0.54f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.34f, 1.30f - graze, 0.40f,
                    0.12f, 0.12f, 0.04f, mixFlash(0.84f, flash), mixFlash(0.30f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.34f, 1.30f - graze, 0.40f,
                    0.12f, 0.12f, 0.04f, mixFlash(0.88f, flash), mixFlash(0.36f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.72f, -0.54f,
                    0.12f, 0.18f, 0.10f, mixFlash(0.94f, flash), mixFlash(0.88f, flash), mixFlash(0.74f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.16f else 0.16f
                    val lz = if (leg < 2) 0.32f else -0.32f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.20f, lz + ph,
                        0.09f, 0.20f, 0.09f, mixFlash(0.52f, flash), mixFlash(0.36f, flash), mixFlash(0.22f, flash))
                }
            } else if (a.kind == Animals.MUSHROOM_BEAST) {
                // Mushroom beast: cream round body under a big
                // red cap with white spots, stubby legs.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.38f, 0f,
                    0.36f, 0.32f, 0.42f, mixFlash(0.95f, flash), mixFlash(0.90f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f - graze, 0.44f,
                    0.26f, 0.24f, 0.24f, mixFlash(0.96f, flash), mixFlash(0.91f, flash), mixFlash(0.80f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.10f, 0.56f - graze, 0.64f,
                    0.06f, 0.08f, 0.04f, mixFlash(0.18f, flash), mixFlash(0.14f, flash), mixFlash(0.12f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.10f, 0.56f - graze, 0.64f,
                    0.06f, 0.08f, 0.04f, mixFlash(0.18f, flash), mixFlash(0.14f, flash), mixFlash(0.12f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.42f - graze, 0.66f,
                    0.10f, 0.06f, 0.04f, mixFlash(0.88f, flash), mixFlash(0.62f, flash), mixFlash(0.52f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.78f, 0.02f,
                    0.52f, 0.16f, 0.56f, mixFlash(0.80f, flash), mixFlash(0.24f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.94f, 0.02f,
                    0.38f, 0.14f, 0.42f, mixFlash(0.86f, flash), mixFlash(0.30f, flash), mixFlash(0.24f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.18f, 1.02f, 0.16f,
                    0.12f, 0.05f, 0.12f, mixFlash(0.98f, flash), mixFlash(0.96f, flash), mixFlash(0.90f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.16f, 1.02f, -0.12f,
                    0.10f, 0.05f, 0.10f, mixFlash(0.98f, flash), mixFlash(0.96f, flash), mixFlash(0.90f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f, -0.48f,
                    0.14f, 0.14f, 0.10f, mixFlash(0.92f, flash), mixFlash(0.86f, flash), mixFlash(0.72f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.20f else 0.20f
                    val lz = if (leg < 2) 0.28f else -0.28f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.11f, lz + ph,
                        0.13f, 0.11f, 0.13f, mixFlash(0.84f, flash), mixFlash(0.76f, flash), mixFlash(0.62f, flash))
                }
            } else if (a.kind == Animals.MARMOT) {
                // Meadow marmot: round brown body, cream belly,
                // short ears and tail; sits up to look around
                // while grazing (graze lifts instead of dipping).
                val sit = graze * 0.9f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f + sit * 0.4f, 0f,
                    0.30f, 0.30f, 0.40f, mixFlash(0.62f, flash), mixFlash(0.48f, flash), mixFlash(0.34f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.26f + sit * 0.4f, 0.10f,
                    0.24f, 0.20f, 0.30f, mixFlash(0.92f, flash), mixFlash(0.84f, flash), mixFlash(0.68f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.62f + sit, 0.30f,
                    0.22f, 0.20f, 0.22f, mixFlash(0.68f, flash), mixFlash(0.53f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.54f + sit, 0.50f,
                    0.14f, 0.10f, 0.10f, mixFlash(0.94f, flash), mixFlash(0.88f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.66f + sit, 0.50f,
                    0.05f, 0.06f, 0.04f, mixFlash(0.16f, flash), mixFlash(0.12f, flash), mixFlash(0.10f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.66f + sit, 0.50f,
                    0.05f, 0.06f, 0.04f, mixFlash(0.16f, flash), mixFlash(0.12f, flash), mixFlash(0.10f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.16f, 0.82f + sit, 0.24f,
                    0.08f, 0.08f, 0.05f, mixFlash(0.50f, flash), mixFlash(0.38f, flash), mixFlash(0.26f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.16f, 0.82f + sit, 0.24f,
                    0.08f, 0.08f, 0.05f, mixFlash(0.50f, flash), mixFlash(0.38f, flash), mixFlash(0.26f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.20f, 0.42f + sit, 0.34f,
                    0.08f, 0.16f, 0.08f, mixFlash(0.54f, flash), mixFlash(0.41f, flash), mixFlash(0.29f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.20f, 0.42f + sit, 0.34f,
                    0.08f, 0.16f, 0.08f, mixFlash(0.54f, flash), mixFlash(0.41f, flash), mixFlash(0.29f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, -0.46f,
                    0.12f, 0.12f, 0.14f, mixFlash(0.46f, flash), mixFlash(0.34f, flash), mixFlash(0.24f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.18f else 0.18f
                    val lz = if (leg < 2) 0.24f else -0.24f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.09f, lz + ph,
                        0.11f, 0.09f, 0.14f, mixFlash(0.50f, flash), mixFlash(0.38f, flash), mixFlash(0.27f, flash))
                }
            } else if (a.kind == Animals.REED_HERON) {
                // Reed heron: white-grey body on stilts, long
                // neck, dagger beak, black crest; dips its head
                // to peck the shallows while grazing.
                val dip = graze * 1.6f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.78f, 0f,
                    0.24f, 0.26f, 0.44f, mixFlash(0.90f, flash), mixFlash(0.92f, flash), mixFlash(0.94f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.20f, 0.82f, -0.04f,
                    0.06f, 0.20f, 0.40f, mixFlash(0.62f, flash), mixFlash(0.70f, flash), mixFlash(0.80f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.20f, 0.82f, -0.04f,
                    0.06f, 0.20f, 0.40f, mixFlash(0.62f, flash), mixFlash(0.70f, flash), mixFlash(0.80f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.02f - dip * 0.5f, 0.34f,
                    0.11f, 0.34f, 0.13f, mixFlash(0.94f, flash), mixFlash(0.95f, flash), mixFlash(0.96f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.24f - dip, 0.44f,
                    0.15f, 0.14f, 0.20f, mixFlash(0.96f, flash), mixFlash(0.97f, flash), mixFlash(0.98f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.20f - dip, 0.72f,
                    0.05f, 0.05f, 0.34f, mixFlash(0.96f, flash), mixFlash(0.62f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.38f - dip, 0.30f,
                    0.06f, 0.10f, 0.22f, mixFlash(0.18f, flash), mixFlash(0.20f, flash), mixFlash(0.26f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 1.28f - dip, 0.52f,
                    0.04f, 0.05f, 0.04f, mixFlash(0.14f, flash), mixFlash(0.14f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 1.28f - dip, 0.52f,
                    0.04f, 0.05f, 0.04f, mixFlash(0.14f, flash), mixFlash(0.14f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.84f, -0.52f,
                    0.16f, 0.08f, 0.22f, mixFlash(0.70f, flash), mixFlash(0.77f, flash), mixFlash(0.86f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.11f, 0.32f, swing * 0.6f,
                    0.045f, 0.32f, 0.045f, mixFlash(0.36f, flash), mixFlash(0.38f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.11f, 0.32f, -swing * 0.6f,
                    0.045f, 0.32f, 0.045f, mixFlash(0.36f, flash), mixFlash(0.38f, flash), mixFlash(0.42f, flash))
            } else if (a.kind == Animals.CANYON_SWIFT) {
                // Canyon swift: slate-blue body, rust throat,
                // cream belly, long swept wings, forked tail;
                // dips its head to peck while grazing.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.36f, 0f,
                    0.20f, 0.18f, 0.36f, mixFlash(0.24f, flash), mixFlash(0.30f, flash), mixFlash(0.44f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.26f, 0.04f,
                    0.16f, 0.08f, 0.28f, mixFlash(0.94f, flash), mixFlash(0.88f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.48f - graze, 0.36f,
                    0.16f, 0.15f, 0.17f, mixFlash(0.28f, flash), mixFlash(0.34f, flash), mixFlash(0.48f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.40f - graze, 0.48f,
                    0.12f, 0.09f, 0.10f, mixFlash(0.78f, flash), mixFlash(0.36f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f - graze, 0.58f,
                    0.05f, 0.04f, 0.10f, mixFlash(0.16f, flash), mixFlash(0.14f, flash), mixFlash(0.14f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.07f, 0.52f - graze, 0.50f,
                    0.04f, 0.05f, 0.04f, mixFlash(0.10f, flash), mixFlash(0.10f, flash), mixFlash(0.12f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.07f, 0.52f - graze, 0.50f,
                    0.04f, 0.05f, 0.04f, mixFlash(0.10f, flash), mixFlash(0.10f, flash), mixFlash(0.12f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.34f, 0.44f, -0.10f,
                    0.30f, 0.05f, 0.20f, mixFlash(0.20f, flash), mixFlash(0.26f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.34f, 0.44f, -0.10f,
                    0.30f, 0.05f, 0.20f, mixFlash(0.20f, flash), mixFlash(0.26f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.10f, 0.36f, -0.48f,
                    0.07f, 0.04f, 0.24f, mixFlash(0.22f, flash), mixFlash(0.28f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.10f, 0.36f, -0.48f,
                    0.07f, 0.04f, 0.24f, mixFlash(0.22f, flash), mixFlash(0.28f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.08f, swing * 0.6f,
                    0.035f, 0.08f, 0.035f, mixFlash(0.36f, flash), mixFlash(0.28f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.08f, -swing * 0.6f,
                    0.035f, 0.08f, 0.035f, mixFlash(0.36f, flash), mixFlash(0.28f, flash), mixFlash(0.20f, flash))
            } else if (a.kind == Animals.STONE_BADGER) {
                // Stone badger: stocky grey body, cream stripe
                // down the back, black face with white brow
                // bands; digs head-down while grazing.
                val dig = graze * 1.4f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.36f, 0f,
                    0.34f, 0.30f, 0.46f, mixFlash(0.46f, flash), mixFlash(0.47f, flash), mixFlash(0.50f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.64f, -0.02f,
                    0.16f, 0.07f, 0.48f, mixFlash(0.92f, flash), mixFlash(0.88f, flash), mixFlash(0.76f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.24f, 0.04f,
                    0.28f, 0.10f, 0.38f, mixFlash(0.30f, flash), mixFlash(0.30f, flash), mixFlash(0.33f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f - dig, 0.46f,
                    0.24f, 0.20f, 0.22f, mixFlash(0.20f, flash), mixFlash(0.20f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f - dig, 0.62f,
                    0.14f, 0.10f, 0.12f, mixFlash(0.88f, flash), mixFlash(0.84f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.09f, 0.54f - dig, 0.54f,
                    0.07f, 0.05f, 0.05f, mixFlash(0.95f, flash), mixFlash(0.94f, flash), mixFlash(0.90f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.09f, 0.54f - dig, 0.54f,
                    0.07f, 0.05f, 0.05f, mixFlash(0.95f, flash), mixFlash(0.94f, flash), mixFlash(0.90f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.46f - dig, 0.58f,
                    0.04f, 0.05f, 0.04f, mixFlash(0.08f, flash), mixFlash(0.08f, flash), mixFlash(0.09f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.46f - dig, 0.58f,
                    0.04f, 0.05f, 0.04f, mixFlash(0.08f, flash), mixFlash(0.08f, flash), mixFlash(0.09f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.18f, 0.62f - dig, 0.36f,
                    0.09f, 0.09f, 0.05f, mixFlash(0.34f, flash), mixFlash(0.34f, flash), mixFlash(0.37f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.18f, 0.62f - dig, 0.36f,
                    0.09f, 0.09f, 0.05f, mixFlash(0.34f, flash), mixFlash(0.34f, flash), mixFlash(0.37f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.36f, -0.52f,
                    0.14f, 0.12f, 0.14f, mixFlash(0.40f, flash), mixFlash(0.40f, flash), mixFlash(0.43f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.20f else 0.20f
                    val lz = if (leg < 2) 0.30f else -0.30f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.10f, lz + ph,
                        0.13f, 0.10f, 0.15f, mixFlash(0.26f, flash), mixFlash(0.26f, flash), mixFlash(0.28f, flash))
                }
            } else if (a.kind == Animals.MANGROVE_OTTER) {
                // Mangrove otter: sleek brown body, cream
                // belly and muzzle, round ears, long tapered
                // tail; dips its head to forage among roots.
                val dip = graze * 1.2f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f, 0f,
                    0.28f, 0.24f, 0.46f, mixFlash(0.42f, flash), mixFlash(0.30f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.22f, 0.06f,
                    0.20f, 0.12f, 0.36f, mixFlash(0.92f, flash), mixFlash(0.84f, flash), mixFlash(0.68f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f - dip, 0.46f,
                    0.24f, 0.20f, 0.22f, mixFlash(0.46f, flash), mixFlash(0.33f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f - dip, 0.62f,
                    0.16f, 0.11f, 0.12f, mixFlash(0.92f, flash), mixFlash(0.84f, flash), mixFlash(0.68f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f - dip, 0.70f,
                    0.07f, 0.05f, 0.05f, mixFlash(0.16f, flash), mixFlash(0.12f, flash), mixFlash(0.10f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.14f, 0.66f - dip, 0.40f,
                    0.09f, 0.09f, 0.05f, mixFlash(0.36f, flash), mixFlash(0.25f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.14f, 0.66f - dip, 0.40f,
                    0.09f, 0.09f, 0.05f, mixFlash(0.36f, flash), mixFlash(0.25f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.58f - dip, 0.58f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.07f, 0.07f)
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.58f - dip, 0.58f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.07f, 0.07f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, -0.58f,
                    0.11f, 0.11f, 0.34f, mixFlash(0.38f, flash), mixFlash(0.27f, flash), mixFlash(0.18f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.16f else 0.16f
                    val lz = if (leg < 2) 0.28f else -0.28f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.09f, lz + ph,
                        0.11f, 0.09f, 0.13f, mixFlash(0.32f, flash), mixFlash(0.22f, flash), mixFlash(0.15f, flash))
                }
            } else if (a.kind == Animals.OASIS_JERBOA) {
                // Oasis jerboa: sandy body, cream belly, big
                // ears, long hind legs and a thin tail ending
                // in a dark tuft; dips its head to nibble.
                val dip = graze * 1.1f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f, 0f,
                    0.22f, 0.24f, 0.30f, mixFlash(0.86f, flash), mixFlash(0.68f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.24f, 0.06f,
                    0.15f, 0.12f, 0.22f, mixFlash(0.97f, flash), mixFlash(0.92f, flash), mixFlash(0.80f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.56f - dip, 0.30f,
                    0.20f, 0.18f, 0.20f, mixFlash(0.89f, flash), mixFlash(0.72f, flash), mixFlash(0.46f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f - dip, 0.46f,
                    0.11f, 0.09f, 0.10f, mixFlash(0.97f, flash), mixFlash(0.92f, flash), mixFlash(0.80f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.11f, 0.82f - dip, 0.24f,
                    0.07f, 0.20f, 0.05f, mixFlash(0.82f, flash), mixFlash(0.60f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.11f, 0.82f - dip, 0.24f,
                    0.07f, 0.20f, 0.05f, mixFlash(0.82f, flash), mixFlash(0.60f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.11f, 0.82f - dip, 0.27f,
                    0.04f, 0.14f, 0.03f, mixFlash(0.96f, flash), mixFlash(0.76f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.11f, 0.82f - dip, 0.27f,
                    0.04f, 0.14f, 0.03f, mixFlash(0.96f, flash), mixFlash(0.76f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.07f, 0.60f - dip, 0.41f,
                    0.045f, 0.045f, 0.04f, 0.09f, 0.07f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, 0.07f, 0.60f - dip, 0.41f,
                    0.045f, 0.045f, 0.04f, 0.09f, 0.07f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, -0.10f, 0.40f - dip, 0.38f,
                    0.05f, 0.12f, 0.05f, mixFlash(0.80f, flash), mixFlash(0.60f, flash), mixFlash(0.36f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.10f, 0.40f - dip, 0.38f,
                    0.05f, 0.12f, 0.05f, mixFlash(0.80f, flash), mixFlash(0.60f, flash), mixFlash(0.36f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.26f, -0.44f,
                    0.04f, 0.04f, 0.34f, mixFlash(0.84f, flash), mixFlash(0.64f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, -0.66f,
                    0.08f, 0.10f, 0.12f, mixFlash(0.24f, flash), mixFlash(0.18f, flash), mixFlash(0.14f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 0.14f, -0.10f + swing,
                    0.08f, 0.14f, 0.24f, mixFlash(0.82f, flash), mixFlash(0.62f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 0.14f, -0.10f - swing,
                    0.08f, 0.14f, 0.24f, mixFlash(0.82f, flash), mixFlash(0.62f, flash), mixFlash(0.38f, flash))
            } else if (a.kind == Animals.CHERRY_HEDGEHOG) {
                // Cherry hedgehog: cream face and belly under a
                // dome of pink-brown spines with pale petal
                // flecks; dips its head to root in fallen petals.
                val dip = graze * 1.0f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, -0.04f,
                    0.34f, 0.26f, 0.42f, mixFlash(0.62f, flash), mixFlash(0.42f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f, -0.10f,
                    0.28f, 0.12f, 0.34f, mixFlash(0.74f, flash), mixFlash(0.52f, flash), mixFlash(0.50f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.14f, 0.58f, -0.22f,
                    0.10f, 0.08f, 0.12f, mixFlash(0.96f, flash), mixFlash(0.76f, flash), mixFlash(0.82f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.12f, 0.60f, -0.02f,
                    0.10f, 0.08f, 0.12f, mixFlash(0.97f, flash), mixFlash(0.80f, flash), mixFlash(0.85f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.58f, 0.12f,
                    0.09f, 0.07f, 0.10f, mixFlash(0.95f, flash), mixFlash(0.72f, flash), mixFlash(0.80f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.20f, 0.08f,
                    0.24f, 0.12f, 0.30f, mixFlash(0.95f, flash), mixFlash(0.88f, flash), mixFlash(0.76f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f - dip, 0.36f,
                    0.22f, 0.18f, 0.20f, mixFlash(0.96f, flash), mixFlash(0.89f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.28f - dip, 0.52f,
                    0.11f, 0.09f, 0.12f, mixFlash(0.92f, flash), mixFlash(0.72f, flash), mixFlash(0.68f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.32f - dip, 0.60f,
                    0.06f, 0.05f, 0.05f, mixFlash(0.20f, flash), mixFlash(0.14f, flash), mixFlash(0.14f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 0.46f - dip, 0.30f,
                    0.07f, 0.07f, 0.04f, mixFlash(0.88f, flash), mixFlash(0.74f, flash), mixFlash(0.66f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 0.46f - dip, 0.30f,
                    0.07f, 0.07f, 0.04f, mixFlash(0.88f, flash), mixFlash(0.74f, flash), mixFlash(0.66f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.07f, 0.40f - dip, 0.47f,
                    0.04f, 0.04f, 0.04f, 0.09f, 0.07f, 0.07f)
                emitBox(data, erx, a.y, erz, a.facing, 0.07f, 0.40f - dip, 0.47f,
                    0.04f, 0.04f, 0.04f, 0.09f, 0.07f, 0.07f)
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.15f else 0.15f
                    val lz = if (leg < 2) 0.22f else -0.24f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.07f, lz + ph,
                        0.09f, 0.07f, 0.11f, mixFlash(0.72f, flash), mixFlash(0.56f, flash), mixFlash(0.48f, flash))
                }
            } else if (a.kind == Animals.GLACIER_PENGUIN) {
                // Glacier penguin: slate-blue back, white belly,
                // orange beak and feet, short flippers; dips its
                // head to peck the ice while grazing.
                val dip = graze * 1.1f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.42f, 0f,
                    0.30f, 0.40f, 0.28f, mixFlash(0.22f, flash), mixFlash(0.30f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.38f, 0.10f,
                    0.22f, 0.34f, 0.10f, mixFlash(0.97f, flash), mixFlash(0.98f, flash), mixFlash(0.99f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.86f - dip, 0.04f,
                    0.26f, 0.22f, 0.24f, mixFlash(0.20f, flash), mixFlash(0.28f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.82f - dip, 0.14f,
                    0.18f, 0.16f, 0.08f, mixFlash(0.97f, flash), mixFlash(0.98f, flash), mixFlash(0.99f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.78f - dip, 0.26f,
                    0.09f, 0.06f, 0.14f, mixFlash(0.96f, flash), mixFlash(0.58f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.07f, 0.90f - dip, 0.19f,
                    0.04f, 0.04f, 0.04f, 0.08f, 0.08f, 0.10f)
                emitBox(data, erx, a.y, erz, a.facing, 0.07f, 0.90f - dip, 0.19f,
                    0.04f, 0.04f, 0.04f, 0.08f, 0.08f, 0.10f)
                emitBox(data, erx, a.y, erz, a.facing, -0.34f, 0.48f, -0.02f,
                    0.07f, 0.30f, 0.16f, mixFlash(0.18f, flash), mixFlash(0.26f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.34f, 0.48f, -0.02f,
                    0.07f, 0.30f, 0.16f, mixFlash(0.18f, flash), mixFlash(0.26f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.14f, -0.20f,
                    0.16f, 0.08f, 0.14f, mixFlash(0.18f, flash), mixFlash(0.26f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.12f, 0.04f, 0.08f + swing * 0.7f,
                    0.11f, 0.04f, 0.20f, mixFlash(0.96f, flash), mixFlash(0.58f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.12f, 0.04f, 0.08f - swing * 0.7f,
                    0.11f, 0.04f, 0.20f, mixFlash(0.96f, flash), mixFlash(0.58f, flash), mixFlash(0.16f, flash))
            } else if (a.kind == Animals.DUNE_FENNEC) {
                // Dune fennec: sandy-gold body, cream belly, two
                // tall ears and a bushy dark-tipped tail; dips
                // its head to sniff the sand while grazing.
                val dip = graze * 1.1f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.36f, 0f,
                    0.26f, 0.24f, 0.42f, mixFlash(0.90f, flash), mixFlash(0.72f, flash), mixFlash(0.44f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.26f, 0.04f,
                    0.18f, 0.12f, 0.30f, mixFlash(0.98f, flash), mixFlash(0.93f, flash), mixFlash(0.80f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.56f - dip, 0.32f,
                    0.24f, 0.20f, 0.22f, mixFlash(0.93f, flash), mixFlash(0.76f, flash), mixFlash(0.48f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f - dip, 0.50f,
                    0.12f, 0.10f, 0.14f, mixFlash(0.98f, flash), mixFlash(0.93f, flash), mixFlash(0.80f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f - dip, 0.58f,
                    0.06f, 0.05f, 0.05f, mixFlash(0.20f, flash), mixFlash(0.14f, flash), mixFlash(0.10f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 0.84f - dip, 0.28f,
                    0.10f, 0.30f, 0.05f, mixFlash(0.88f, flash), mixFlash(0.68f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 0.84f - dip, 0.28f,
                    0.10f, 0.30f, 0.05f, mixFlash(0.88f, flash), mixFlash(0.68f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 0.84f - dip, 0.31f,
                    0.06f, 0.22f, 0.03f, mixFlash(0.97f, flash), mixFlash(0.78f, flash), mixFlash(0.72f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 0.84f - dip, 0.31f,
                    0.06f, 0.22f, 0.03f, mixFlash(0.97f, flash), mixFlash(0.78f, flash), mixFlash(0.72f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.07f, 0.60f - dip, 0.44f,
                    0.045f, 0.045f, 0.04f, 0.09f, 0.07f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, 0.07f, 0.60f - dip, 0.44f,
                    0.045f, 0.045f, 0.04f, 0.09f, 0.07f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.38f, -0.42f,
                    0.14f, 0.14f, 0.36f, mixFlash(0.88f, flash), mixFlash(0.70f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.40f, -0.64f,
                    0.12f, 0.12f, 0.12f, mixFlash(0.30f, flash), mixFlash(0.22f, flash), mixFlash(0.16f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.12f else 0.12f
                    val lz = if (leg < 2) 0.24f else -0.24f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.10f, lz + ph,
                        0.09f, 0.10f, 0.11f, mixFlash(0.84f, flash), mixFlash(0.64f, flash), mixFlash(0.38f, flash))
                }
            } else if (a.kind == Animals.MOSS_SLOTH) {
                // Moss sloth: grey-brown body with a moss-green
                // back, cream face with dark eye bands and long
                // arms; dips its head to nibble leaves.
                val dip = graze * 1.0f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.36f, -0.02f,
                    0.34f, 0.30f, 0.46f, mixFlash(0.52f, flash), mixFlash(0.44f, flash), mixFlash(0.36f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.54f, -0.08f,
                    0.30f, 0.10f, 0.38f, mixFlash(0.36f, flash), mixFlash(0.58f, flash), mixFlash(0.32f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.10f, 0.60f, -0.20f,
                    0.12f, 0.06f, 0.14f, mixFlash(0.46f, flash), mixFlash(0.68f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.10f, 0.60f, 0.02f,
                    0.12f, 0.06f, 0.14f, mixFlash(0.46f, flash), mixFlash(0.68f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f - dip, 0.34f,
                    0.26f, 0.24f, 0.22f, mixFlash(0.94f, flash), mixFlash(0.88f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.56f - dip, 0.44f,
                    0.08f, 0.14f, 0.05f, mixFlash(0.36f, flash), mixFlash(0.28f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.56f - dip, 0.44f,
                    0.08f, 0.14f, 0.05f, mixFlash(0.36f, flash), mixFlash(0.28f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.58f - dip, 0.47f,
                    0.04f, 0.04f, 0.04f, 0.08f, 0.07f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.58f - dip, 0.47f,
                    0.04f, 0.04f, 0.04f, 0.08f, 0.07f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f - dip, 0.46f,
                    0.10f, 0.07f, 0.06f, mixFlash(0.72f, flash), mixFlash(0.58f, flash), mixFlash(0.46f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.24f, 0.28f, 0.18f + swing * 0.6f,
                    0.10f, 0.30f, 0.12f, mixFlash(0.48f, flash), mixFlash(0.40f, flash), mixFlash(0.32f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.24f, 0.28f, 0.18f - swing * 0.6f,
                    0.10f, 0.30f, 0.12f, mixFlash(0.48f, flash), mixFlash(0.40f, flash), mixFlash(0.32f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.16f, 0.10f, -0.26f - swing * 0.6f,
                    0.12f, 0.10f, 0.16f, mixFlash(0.48f, flash), mixFlash(0.40f, flash), mixFlash(0.32f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.16f, 0.10f, -0.26f + swing * 0.6f,
                    0.12f, 0.10f, 0.16f, mixFlash(0.48f, flash), mixFlash(0.40f, flash), mixFlash(0.32f, flash))
            } else if (a.kind == Animals.SNOW_YAK) {
                // Snow yak: dark-brown shaggy skirt, cream face
                // and curved horns; dips its head to nose
                // through snow while grazing.
                val dip = graze * 0.9f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f, -0.02f,
                    0.44f, 0.38f, 0.62f, mixFlash(0.36f, flash), mixFlash(0.26f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.24f, -0.02f,
                    0.48f, 0.26f, 0.66f, mixFlash(0.30f, flash), mixFlash(0.21f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.68f, -0.06f,
                    0.36f, 0.14f, 0.44f, mixFlash(0.94f, flash), mixFlash(0.95f, flash), mixFlash(0.97f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f - dip, 0.40f,
                    0.30f, 0.30f, 0.26f, mixFlash(0.92f, flash), mixFlash(0.86f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.40f - dip, 0.56f,
                    0.18f, 0.14f, 0.10f, mixFlash(0.78f, flash), mixFlash(0.62f, flash), mixFlash(0.52f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.24f, 0.70f - dip, 0.38f,
                    0.18f, 0.06f, 0.08f, mixFlash(0.88f, flash), mixFlash(0.84f, flash), mixFlash(0.76f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.24f, 0.70f - dip, 0.38f,
                    0.18f, 0.06f, 0.08f, mixFlash(0.88f, flash), mixFlash(0.84f, flash), mixFlash(0.76f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.34f, 0.78f - dip, 0.38f,
                    0.06f, 0.16f, 0.08f, mixFlash(0.80f, flash), mixFlash(0.76f, flash), mixFlash(0.68f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.34f, 0.78f - dip, 0.38f,
                    0.06f, 0.16f, 0.08f, mixFlash(0.80f, flash), mixFlash(0.76f, flash), mixFlash(0.68f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.09f, 0.56f - dip, 0.54f,
                    0.045f, 0.045f, 0.04f, 0.09f, 0.07f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, 0.09f, 0.56f - dip, 0.54f,
                    0.045f, 0.045f, 0.04f, 0.09f, 0.07f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f, -0.42f,
                    0.10f, 0.34f, 0.10f, mixFlash(0.30f, flash), mixFlash(0.21f, flash), mixFlash(0.16f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.15f else 0.15f
                    val lz = if (leg < 2) 0.24f else -0.28f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.10f, lz + ph,
                        0.12f, 0.12f, 0.14f, mixFlash(0.28f, flash), mixFlash(0.20f, flash), mixFlash(0.15f, flash))
                }
            } else if (a.kind == Animals.PLAINS_GAZELLE) {
                // Plains gazelle: tan body, white belly, dark
                // side stripe, slim horns and long legs; bounds
                // as it moves, dips its head to graze.
                val dip = graze * 1.0f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f, 0f,
                    0.28f, 0.30f, 0.54f, mixFlash(0.84f, flash), mixFlash(0.64f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.40f, 0.02f,
                    0.24f, 0.14f, 0.44f, mixFlash(0.97f, flash), mixFlash(0.94f, flash), mixFlash(0.88f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.15f, 0.54f, -0.02f,
                    0.03f, 0.10f, 0.42f, mixFlash(0.42f, flash), mixFlash(0.30f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.15f, 0.54f, -0.02f,
                    0.03f, 0.10f, 0.42f, mixFlash(0.42f, flash), mixFlash(0.30f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.78f - dip, 0.34f,
                    0.20f, 0.24f, 0.24f, mixFlash(0.88f, flash), mixFlash(0.68f, flash), mixFlash(0.44f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.70f - dip, 0.52f,
                    0.12f, 0.12f, 0.14f, mixFlash(0.97f, flash), mixFlash(0.94f, flash), mixFlash(0.88f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.72f - dip, 0.60f,
                    0.06f, 0.05f, 0.05f, mixFlash(0.20f, flash), mixFlash(0.14f, flash), mixFlash(0.10f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.06f, 1.04f - dip, 0.30f,
                    0.04f, 0.30f, 0.04f, mixFlash(0.52f, flash), mixFlash(0.42f, flash), mixFlash(0.32f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.06f, 1.04f - dip, 0.30f,
                    0.04f, 0.30f, 0.04f, mixFlash(0.52f, flash), mixFlash(0.42f, flash), mixFlash(0.32f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.14f, 0.86f - dip, 0.30f,
                    0.10f, 0.06f, 0.05f, mixFlash(0.84f, flash), mixFlash(0.64f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.14f, 0.86f - dip, 0.30f,
                    0.10f, 0.06f, 0.05f, mixFlash(0.84f, flash), mixFlash(0.64f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.07f, 0.82f - dip, 0.46f,
                    0.045f, 0.045f, 0.04f, 0.09f, 0.07f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, 0.07f, 0.82f - dip, 0.46f,
                    0.045f, 0.045f, 0.04f, 0.09f, 0.07f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.56f, -0.36f,
                    0.08f, 0.24f, 0.08f, mixFlash(0.42f, flash), mixFlash(0.30f, flash), mixFlash(0.20f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.10f else 0.10f
                    val lz = if (leg < 2) 0.22f else -0.24f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.20f, lz + ph,
                        0.07f, 0.22f, 0.09f, mixFlash(0.80f, flash), mixFlash(0.60f, flash), mixFlash(0.38f, flash))
                }
            } else if (a.kind == Animals.BAMBOO_PANDA) {
                // Bamboo panda: red-brown body, cream face with
                // dark tear marks, ringed bushy tail; dips its
                // head to nibble bamboo leaves while grazing.
                val dip = graze * 1.0f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.38f, -0.02f,
                    0.34f, 0.30f, 0.50f, mixFlash(0.62f, flash), mixFlash(0.34f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.28f, 0.02f,
                    0.26f, 0.16f, 0.38f, mixFlash(0.30f, flash), mixFlash(0.20f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.56f - dip, 0.32f,
                    0.28f, 0.26f, 0.24f, mixFlash(0.96f, flash), mixFlash(0.90f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.48f - dip, 0.50f,
                    0.14f, 0.12f, 0.12f, mixFlash(0.98f, flash), mixFlash(0.93f, flash), mixFlash(0.84f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f - dip, 0.57f,
                    0.07f, 0.06f, 0.05f, mixFlash(0.16f, flash), mixFlash(0.12f, flash), mixFlash(0.10f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.09f, 0.52f - dip, 0.44f,
                    0.06f, 0.16f, 0.04f, mixFlash(0.48f, flash), mixFlash(0.26f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.09f, 0.52f - dip, 0.44f,
                    0.06f, 0.16f, 0.04f, mixFlash(0.48f, flash), mixFlash(0.26f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.09f, 0.60f - dip, 0.45f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, 0.09f, 0.60f - dip, 0.45f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, -0.15f, 0.74f - dip, 0.28f,
                    0.10f, 0.12f, 0.05f, mixFlash(0.96f, flash), mixFlash(0.90f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.15f, 0.74f - dip, 0.28f,
                    0.10f, 0.12f, 0.05f, mixFlash(0.96f, flash), mixFlash(0.90f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.42f, -0.42f,
                    0.16f, 0.16f, 0.34f, mixFlash(0.66f, flash), mixFlash(0.38f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f, -0.52f,
                    0.17f, 0.17f, 0.08f, mixFlash(0.92f, flash), mixFlash(0.74f, flash), mixFlash(0.52f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.46f, -0.66f,
                    0.15f, 0.15f, 0.12f, mixFlash(0.58f, flash), mixFlash(0.32f, flash), mixFlash(0.20f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.12f else 0.12f
                    val lz = if (leg < 2) 0.20f else -0.22f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.10f, lz + ph,
                        0.10f, 0.12f, 0.12f, mixFlash(0.28f, flash), mixFlash(0.19f, flash), mixFlash(0.15f, flash))
                }
            } else if (a.kind == Animals.MUSHROOM_SNAIL) {
                // Mushroom snail: cream soft body, red-brown
                // spiral shell with pale spots, two eye stalks;
                // dips its head to nibble mushrooms.
                val dip = graze * 0.8f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.14f, 0.02f,
                    0.30f, 0.16f, 0.66f, mixFlash(0.94f, flash), mixFlash(0.86f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.06f, 0.04f,
                    0.36f, 0.06f, 0.72f, mixFlash(0.88f, flash), mixFlash(0.79f, flash), mixFlash(0.62f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f - dip, 0.38f,
                    0.22f, 0.20f, 0.22f, mixFlash(0.96f, flash), mixFlash(0.89f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.52f - dip, 0.42f,
                    0.04f, 0.24f, 0.04f, mixFlash(0.94f, flash), mixFlash(0.86f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.52f - dip, 0.42f,
                    0.04f, 0.24f, 0.04f, mixFlash(0.94f, flash), mixFlash(0.86f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.66f - dip, 0.42f,
                    0.07f, 0.07f, 0.07f, 0.10f, 0.08f, 0.08f)
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.66f - dip, 0.42f,
                    0.07f, 0.07f, 0.07f, 0.10f, 0.08f, 0.08f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.42f, -0.14f,
                    0.42f, 0.44f, 0.42f, mixFlash(0.66f, flash), mixFlash(0.34f, flash), mixFlash(0.24f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.48f, -0.14f,
                    0.30f, 0.34f, 0.30f, mixFlash(0.76f, flash), mixFlash(0.42f, flash), mixFlash(0.28f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f, -0.14f,
                    0.18f, 0.24f, 0.18f, mixFlash(0.86f, flash), mixFlash(0.54f, flash), mixFlash(0.34f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.14f, 0.62f, -0.02f,
                    0.10f, 0.06f, 0.10f, mixFlash(0.97f, flash), mixFlash(0.93f, flash), mixFlash(0.84f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.12f, 0.58f, -0.26f,
                    0.10f, 0.06f, 0.10f, mixFlash(0.97f, flash), mixFlash(0.93f, flash), mixFlash(0.84f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.68f, -0.14f,
                    0.10f, 0.06f, 0.10f, mixFlash(0.97f, flash), mixFlash(0.93f, flash), mixFlash(0.84f, flash))
            } else if (a.kind == Animals.MAPLE_SQUIRREL) {
                // Maple squirrel: red-brown body, cream belly,
                // ear tufts and a big bushy tail curving up;
                // bounds as it moves, dips its head to nibble.
                val dip = graze * 1.1f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, 0f,
                    0.24f, 0.24f, 0.38f, mixFlash(0.72f, flash), mixFlash(0.40f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.22f, 0.04f,
                    0.18f, 0.14f, 0.28f, mixFlash(0.97f, flash), mixFlash(0.90f, flash), mixFlash(0.76f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f - dip, 0.28f,
                    0.22f, 0.22f, 0.22f, mixFlash(0.78f, flash), mixFlash(0.46f, flash), mixFlash(0.26f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f - dip, 0.46f,
                    0.12f, 0.10f, 0.12f, mixFlash(0.97f, flash), mixFlash(0.90f, flash), mixFlash(0.76f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.48f - dip, 0.53f,
                    0.06f, 0.05f, 0.05f, mixFlash(0.16f, flash), mixFlash(0.11f, flash), mixFlash(0.09f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.68f - dip, 0.24f,
                    0.07f, 0.18f, 0.05f, mixFlash(0.66f, flash), mixFlash(0.36f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.68f - dip, 0.24f,
                    0.07f, 0.18f, 0.05f, mixFlash(0.66f, flash), mixFlash(0.36f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.07f, 0.54f - dip, 0.40f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, 0.07f, 0.54f - dip, 0.40f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.42f, -0.32f,
                    0.20f, 0.34f, 0.20f, mixFlash(0.80f, flash), mixFlash(0.48f, flash), mixFlash(0.26f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.66f, -0.40f,
                    0.18f, 0.30f, 0.18f, mixFlash(0.86f, flash), mixFlash(0.54f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.88f, -0.34f,
                    0.14f, 0.20f, 0.14f, mixFlash(0.92f, flash), mixFlash(0.62f, flash), mixFlash(0.36f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.09f else 0.09f
                    val lz = if (leg < 2) 0.18f else -0.18f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.08f, lz + ph,
                        0.08f, 0.10f, 0.10f, mixFlash(0.60f, flash), mixFlash(0.33f, flash), mixFlash(0.19f, flash))
                }
            } else if (a.kind == Animals.WETLAND_BEAVER) {
                // Wetland beaver: dark-brown body, cream face,
                // big front teeth and a flat wide tail; dips
                // its head to gnaw reed roots while grazing.
                val dip = graze * 1.0f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.32f, -0.02f,
                    0.36f, 0.30f, 0.52f, mixFlash(0.42f, flash), mixFlash(0.28f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.24f, 0.02f,
                    0.28f, 0.16f, 0.40f, mixFlash(0.34f, flash), mixFlash(0.22f, flash), mixFlash(0.14f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f - dip, 0.34f,
                    0.28f, 0.26f, 0.24f, mixFlash(0.50f, flash), mixFlash(0.34f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.42f - dip, 0.52f,
                    0.18f, 0.14f, 0.12f, mixFlash(0.94f, flash), mixFlash(0.86f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f - dip, 0.58f,
                    0.08f, 0.12f, 0.04f, mixFlash(0.98f, flash), mixFlash(0.96f, flash), mixFlash(0.90f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f - dip, 0.59f,
                    0.07f, 0.06f, 0.05f, mixFlash(0.16f, flash), mixFlash(0.11f, flash), mixFlash(0.09f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.15f, 0.66f - dip, 0.30f,
                    0.09f, 0.10f, 0.05f, mixFlash(0.36f, flash), mixFlash(0.24f, flash), mixFlash(0.15f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.15f, 0.66f - dip, 0.30f,
                    0.09f, 0.10f, 0.05f, mixFlash(0.36f, flash), mixFlash(0.24f, flash), mixFlash(0.15f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.09f, 0.56f - dip, 0.47f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, 0.09f, 0.56f - dip, 0.47f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.10f, -0.52f,
                    0.30f, 0.06f, 0.42f, mixFlash(0.30f, flash), mixFlash(0.20f, flash), mixFlash(0.13f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.14f, -0.58f,
                    0.22f, 0.04f, 0.10f, mixFlash(0.40f, flash), mixFlash(0.28f, flash), mixFlash(0.18f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.13f else 0.13f
                    val lz = if (leg < 2) 0.20f else -0.22f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.09f, lz + ph,
                        0.11f, 0.11f, 0.13f, mixFlash(0.32f, flash), mixFlash(0.21f, flash), mixFlash(0.13f, flash))
                }
            } else if (a.kind == Animals.MANGROVE_MUDSKIPPER) {
                // Mangrove mudskipper: olive body, cream
                // belly, twin eye stalks on top of the head,
                // a teal dorsal sail and pectoral fins it
                // props itself up on; hops, dips to peck mud.
                val dip = graze * 0.9f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.22f, -0.02f,
                    0.26f, 0.20f, 0.52f, mixFlash(0.45f, flash), mixFlash(0.52f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.14f, 0.02f,
                    0.20f, 0.10f, 0.40f, mixFlash(0.94f, flash), mixFlash(0.90f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f - dip, 0.34f,
                    0.28f, 0.22f, 0.24f, mixFlash(0.50f, flash), mixFlash(0.58f, flash), mixFlash(0.34f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.22f - dip, 0.52f,
                    0.20f, 0.10f, 0.10f, mixFlash(0.94f, flash), mixFlash(0.90f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.50f - dip, 0.38f,
                    0.05f, 0.16f, 0.05f, mixFlash(0.45f, flash), mixFlash(0.52f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.50f - dip, 0.38f,
                    0.05f, 0.16f, 0.05f, mixFlash(0.45f, flash), mixFlash(0.52f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.62f - dip, 0.38f,
                    0.08f, 0.08f, 0.08f, 0.10f, 0.09f, 0.08f)
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.62f - dip, 0.38f,
                    0.08f, 0.08f, 0.08f, 0.10f, 0.09f, 0.08f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.40f, -0.10f,
                    0.05f, 0.20f, 0.36f, mixFlash(0.20f, flash), mixFlash(0.62f, flash), mixFlash(0.60f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.48f, -0.10f,
                    0.05f, 0.08f, 0.24f, mixFlash(0.94f, flash), mixFlash(0.72f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.20f, 0.10f, 0.22f + swing,
                    0.14f, 0.06f, 0.20f, mixFlash(0.36f, flash), mixFlash(0.46f, flash), mixFlash(0.26f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.20f, 0.10f, 0.22f - swing,
                    0.14f, 0.06f, 0.20f, mixFlash(0.36f, flash), mixFlash(0.46f, flash), mixFlash(0.26f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.20f, -0.42f,
                    0.20f, 0.16f, 0.22f, mixFlash(0.40f, flash), mixFlash(0.50f, flash), mixFlash(0.28f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.20f, -0.58f,
                    0.05f, 0.24f, 0.14f, mixFlash(0.24f, flash), mixFlash(0.58f, flash), mixFlash(0.54f, flash))
            } else if (a.kind == Animals.STONE_PANGOLIN) {
                // Stone-forest pangolin: overlapping grey-
                // brown scale plates down the back, pointed
                // snout, long dragging tail and stout front
                // claws; shuffles, dips its head to dig.
                val dip = graze * 1.0f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, -0.02f,
                    0.34f, 0.30f, 0.54f, mixFlash(0.52f, flash), mixFlash(0.44f, flash), mixFlash(0.36f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.22f, 0.02f,
                    0.26f, 0.16f, 0.42f, mixFlash(0.78f, flash), mixFlash(0.68f, flash), mixFlash(0.54f, flash))
                for (plate in 0 until 4) {
                    val pz = 0.18f - plate * 0.16f
                    val pw = 0.38f - plate * 0.03f
                    emitBox(data, erx, a.y, erz, a.facing, 0f, 0.48f, pz,
                        pw, 0.10f, 0.18f, mixFlash(0.44f, flash), mixFlash(0.36f, flash), mixFlash(0.28f, flash))
                }
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.36f - dip, 0.38f,
                    0.20f, 0.18f, 0.22f, mixFlash(0.62f, flash), mixFlash(0.52f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f - dip, 0.58f,
                    0.10f, 0.10f, 0.20f, mixFlash(0.72f, flash), mixFlash(0.60f, flash), mixFlash(0.46f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f - dip, 0.70f,
                    0.05f, 0.05f, 0.06f, mixFlash(0.24f, flash), mixFlash(0.18f, flash), mixFlash(0.14f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.07f, 0.42f - dip, 0.44f,
                    0.04f, 0.04f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, 0.07f, 0.42f - dip, 0.44f,
                    0.04f, 0.04f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.24f, -0.46f,
                    0.22f, 0.20f, 0.34f, mixFlash(0.46f, flash), mixFlash(0.38f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.16f, -0.74f,
                    0.14f, 0.12f, 0.30f, mixFlash(0.40f, flash), mixFlash(0.32f, flash), mixFlash(0.25f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.10f, -0.96f,
                    0.08f, 0.07f, 0.20f, mixFlash(0.34f, flash), mixFlash(0.27f, flash), mixFlash(0.21f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.13f else 0.13f
                    val lz = if (leg < 2) 0.20f else -0.22f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.09f, lz + ph,
                        0.11f, 0.11f, 0.13f, mixFlash(0.56f, flash), mixFlash(0.46f, flash), mixFlash(0.35f, flash))
                }
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 0.05f, 0.36f + swing,
                    0.05f, 0.05f, 0.14f, mixFlash(0.92f, flash), mixFlash(0.88f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 0.05f, 0.36f - swing,
                    0.05f, 0.05f, 0.14f, mixFlash(0.92f, flash), mixFlash(0.88f, flash), mixFlash(0.78f, flash))
            } else if (a.kind == Animals.CANYON_HYRAX) {
                // Canyon hyrax: round red-brown body, cream
                // belly, round ears, short muzzle with small
                // front teeth, dark dorsal patch, no tail;
                // ambles, dips its head to crop rock-shelf
                // grass.
                val dip = graze * 0.9f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, -0.02f,
                    0.36f, 0.32f, 0.54f, mixFlash(0.58f, flash), mixFlash(0.42f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.20f, 0.02f,
                    0.28f, 0.16f, 0.42f, mixFlash(0.94f, flash), mixFlash(0.86f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.48f, -0.06f,
                    0.20f, 0.06f, 0.36f, mixFlash(0.38f, flash), mixFlash(0.28f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.38f - dip, 0.34f,
                    0.28f, 0.26f, 0.24f, mixFlash(0.62f, flash), mixFlash(0.46f, flash), mixFlash(0.34f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f - dip, 0.52f,
                    0.18f, 0.14f, 0.12f, mixFlash(0.94f, flash), mixFlash(0.86f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.22f - dip, 0.58f,
                    0.07f, 0.08f, 0.04f, mixFlash(0.98f, flash), mixFlash(0.96f, flash), mixFlash(0.90f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.38f - dip, 0.59f,
                    0.07f, 0.06f, 0.05f, mixFlash(0.16f, flash), mixFlash(0.11f, flash), mixFlash(0.09f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.14f, 0.54f - dip, 0.30f,
                    0.10f, 0.10f, 0.06f, mixFlash(0.50f, flash), mixFlash(0.36f, flash), mixFlash(0.26f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.14f, 0.54f - dip, 0.30f,
                    0.10f, 0.10f, 0.06f, mixFlash(0.50f, flash), mixFlash(0.36f, flash), mixFlash(0.26f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.09f, 0.44f - dip, 0.47f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, 0.09f, 0.44f - dip, 0.47f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.13f else 0.13f
                    val lz = if (leg < 2) 0.20f else -0.22f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.09f, lz + ph,
                        0.11f, 0.11f, 0.13f, mixFlash(0.46f, flash), mixFlash(0.34f, flash), mixFlash(0.24f, flash))
                }
            } else if (a.kind == Animals.MEADOW_PIKA) {
                // Meadow pika: round grey-brown body, cream
                // belly, big round ears with pale rims, no
                // tail, short legs; hops about, dips its
                // head to crop grass.
                val dip = graze * 0.9f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.26f, -0.02f,
                    0.32f, 0.30f, 0.44f, mixFlash(0.56f, flash), mixFlash(0.50f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.17f, 0.02f,
                    0.24f, 0.14f, 0.34f, mixFlash(0.94f, flash), mixFlash(0.90f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f - dip, 0.28f,
                    0.26f, 0.24f, 0.22f, mixFlash(0.60f, flash), mixFlash(0.54f, flash), mixFlash(0.46f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.27f - dip, 0.44f,
                    0.16f, 0.12f, 0.10f, mixFlash(0.94f, flash), mixFlash(0.90f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.32f - dip, 0.50f,
                    0.06f, 0.05f, 0.04f, mixFlash(0.30f, flash), mixFlash(0.22f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 0.50f - dip, 0.24f,
                    0.12f, 0.12f, 0.05f, mixFlash(0.94f, flash), mixFlash(0.90f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 0.50f - dip, 0.24f,
                    0.12f, 0.12f, 0.05f, mixFlash(0.94f, flash), mixFlash(0.90f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 0.50f - dip, 0.27f,
                    0.08f, 0.08f, 0.03f, mixFlash(0.48f, flash), mixFlash(0.42f, flash), mixFlash(0.36f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 0.50f - dip, 0.27f,
                    0.08f, 0.08f, 0.03f, mixFlash(0.48f, flash), mixFlash(0.42f, flash), mixFlash(0.36f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.39f - dip, 0.40f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.39f - dip, 0.40f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.11f else 0.11f
                    val lz = if (leg < 2) 0.16f else -0.18f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.07f, lz + ph,
                        0.09f, 0.09f, 0.11f, mixFlash(0.50f, flash), mixFlash(0.44f, flash), mixFlash(0.37f, flash))
                }
            } else if (a.kind == Animals.GLACIER_SEAL) {
                // Glacier seal: round grey-blue body, cream
                // belly, short muzzle with whisker dots,
                // front flippers and a rear flipper tail;
                // waddle-hops, dips its head to sniff the
                // ice.
                val dip = graze * 0.8f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.26f, -0.04f,
                    0.38f, 0.32f, 0.62f, mixFlash(0.52f, flash), mixFlash(0.60f, flash), mixFlash(0.68f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.16f, 0.0f,
                    0.30f, 0.16f, 0.48f, mixFlash(0.94f, flash), mixFlash(0.92f, flash), mixFlash(0.84f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f, -0.10f,
                    0.22f, 0.06f, 0.40f, mixFlash(0.38f, flash), mixFlash(0.46f, flash), mixFlash(0.55f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.36f - dip, 0.34f,
                    0.28f, 0.26f, 0.24f, mixFlash(0.58f, flash), mixFlash(0.65f, flash), mixFlash(0.72f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.28f - dip, 0.50f,
                    0.18f, 0.13f, 0.10f, mixFlash(0.94f, flash), mixFlash(0.92f, flash), mixFlash(0.84f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.35f - dip, 0.56f,
                    0.07f, 0.05f, 0.04f, mixFlash(0.16f, flash), mixFlash(0.15f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.10f, 0.26f - dip, 0.54f,
                    0.03f, 0.03f, 0.03f, mixFlash(0.30f, flash), mixFlash(0.32f, flash), mixFlash(0.34f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.10f, 0.26f - dip, 0.54f,
                    0.03f, 0.03f, 0.03f, mixFlash(0.30f, flash), mixFlash(0.32f, flash), mixFlash(0.34f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.09f, 0.43f - dip, 0.45f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.08f, 0.09f)
                emitBox(data, erx, a.y, erz, a.facing, 0.09f, 0.43f - dip, 0.45f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.08f, 0.09f)
                emitBox(data, erx, a.y, erz, a.facing, -0.24f, 0.10f, 0.16f + swing,
                    0.16f, 0.06f, 0.26f, mixFlash(0.42f, flash), mixFlash(0.50f, flash), mixFlash(0.59f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.24f, 0.10f, 0.16f - swing,
                    0.16f, 0.06f, 0.26f, mixFlash(0.42f, flash), mixFlash(0.50f, flash), mixFlash(0.59f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.10f, 0.09f, -0.42f,
                    0.14f, 0.05f, 0.24f, mixFlash(0.46f, flash), mixFlash(0.54f, flash), mixFlash(0.62f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.10f, 0.09f, -0.42f,
                    0.14f, 0.05f, 0.24f, mixFlash(0.46f, flash), mixFlash(0.54f, flash), mixFlash(0.62f, flash))
            } else if (a.kind == Animals.OASIS_GERBIL) {
                // Oasis gerbil: round sand-yellow body,
                // cream belly, big round ears, long tail
                // with a dark tuft; hops about, dips its
                // head to nibble grass seeds.
                val dip = graze * 0.9f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.24f, -0.02f,
                    0.30f, 0.28f, 0.42f, mixFlash(0.82f, flash), mixFlash(0.68f, flash), mixFlash(0.44f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.15f, 0.02f,
                    0.22f, 0.13f, 0.32f, mixFlash(0.96f, flash), mixFlash(0.90f, flash), mixFlash(0.76f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.32f - dip, 0.26f,
                    0.25f, 0.23f, 0.21f, mixFlash(0.85f, flash), mixFlash(0.71f, flash), mixFlash(0.47f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.25f - dip, 0.42f,
                    0.15f, 0.11f, 0.09f, mixFlash(0.96f, flash), mixFlash(0.90f, flash), mixFlash(0.76f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f - dip, 0.48f,
                    0.055f, 0.045f, 0.04f, mixFlash(0.42f, flash), mixFlash(0.28f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.12f, 0.48f - dip, 0.22f,
                    0.11f, 0.12f, 0.05f, mixFlash(0.88f, flash), mixFlash(0.74f, flash), mixFlash(0.50f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.12f, 0.48f - dip, 0.22f,
                    0.11f, 0.12f, 0.05f, mixFlash(0.88f, flash), mixFlash(0.74f, flash), mixFlash(0.50f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.12f, 0.48f - dip, 0.25f,
                    0.07f, 0.08f, 0.03f, mixFlash(0.96f, flash), mixFlash(0.82f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.12f, 0.48f - dip, 0.25f,
                    0.07f, 0.08f, 0.03f, mixFlash(0.96f, flash), mixFlash(0.82f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.37f - dip, 0.38f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.37f - dip, 0.38f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.06f, 0.05f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.22f, -0.38f,
                    0.05f, 0.05f, 0.34f, mixFlash(0.78f, flash), mixFlash(0.64f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.26f, -0.60f,
                    0.09f, 0.12f, 0.14f, mixFlash(0.36f, flash), mixFlash(0.27f, flash), mixFlash(0.20f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.10f else 0.10f
                    val lz = if (leg < 2) 0.14f else -0.16f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.06f, lz + ph,
                        0.08f, 0.08f, 0.10f, mixFlash(0.74f, flash), mixFlash(0.60f, flash), mixFlash(0.40f, flash))
                }
            } else if (a.kind == Animals.RAINFOREST_TOUCAN) {
                // Rainforest toucan: ink-black body, cream
                // throat, huge orange beak with a dark tip,
                // blue eye rings, long tail; hops about,
                // dips its head to peck fallen fruit.
                val dip = graze * 1.1f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f, -0.02f,
                    0.30f, 0.34f, 0.46f, mixFlash(0.13f, flash), mixFlash(0.13f, flash), mixFlash(0.17f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, 0.16f,
                    0.22f, 0.24f, 0.16f, mixFlash(0.97f, flash), mixFlash(0.93f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.17f, 0.38f, -0.06f,
                    0.06f, 0.26f, 0.34f, mixFlash(0.20f, flash), mixFlash(0.22f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.17f, 0.38f, -0.06f,
                    0.06f, 0.26f, 0.34f, mixFlash(0.20f, flash), mixFlash(0.22f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.56f - dip, 0.26f,
                    0.26f, 0.26f, 0.24f, mixFlash(0.15f, flash), mixFlash(0.15f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.47f - dip, 0.36f,
                    0.18f, 0.16f, 0.12f, mixFlash(0.97f, flash), mixFlash(0.93f, flash), mixFlash(0.78f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.58f - dip, 0.52f,
                    0.13f, 0.17f, 0.30f, mixFlash(0.98f, flash), mixFlash(0.58f, flash), mixFlash(0.14f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.55f - dip, 0.70f,
                    0.10f, 0.12f, 0.10f, mixFlash(0.85f, flash), mixFlash(0.30f, flash), mixFlash(0.12f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f - dip, 0.52f,
                    0.11f, 0.06f, 0.28f, mixFlash(0.92f, flash), mixFlash(0.72f, flash), mixFlash(0.24f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.12f, 0.62f - dip, 0.34f,
                    0.05f, 0.09f, 0.09f, mixFlash(0.25f, flash), mixFlash(0.55f, flash), mixFlash(0.85f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.12f, 0.62f - dip, 0.34f,
                    0.05f, 0.09f, 0.09f, mixFlash(0.25f, flash), mixFlash(0.55f, flash), mixFlash(0.85f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 0.62f - dip, 0.36f,
                    0.04f, 0.045f, 0.04f, 0.06f, 0.06f, 0.08f)
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 0.62f - dip, 0.36f,
                    0.04f, 0.045f, 0.04f, 0.06f, 0.06f, 0.08f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, -0.44f,
                    0.16f, 0.08f, 0.42f, mixFlash(0.16f, flash), mixFlash(0.17f, flash), mixFlash(0.24f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.09f, 0.08f, swing,
                    0.04f, 0.10f, 0.04f, mixFlash(0.45f, flash), mixFlash(0.50f, flash), mixFlash(0.55f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.09f, 0.08f, -swing,
                    0.04f, 0.10f, 0.04f, mixFlash(0.45f, flash), mixFlash(0.50f, flash), mixFlash(0.55f, flash))
            } else if (a.kind == Animals.DESERT_CAMEL) {
                // Desert camel: sand-brown body, cream
                // belly, two humps, long neck and small
                // head, slim legs, short tufted tail;
                // ambles, dips its head to crop dry brush.
                val dip = graze * 1.6f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.78f, -0.04f,
                    0.42f, 0.44f, 0.86f, mixFlash(0.78f, flash), mixFlash(0.62f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.60f, -0.02f,
                    0.34f, 0.18f, 0.70f, mixFlash(0.94f, flash), mixFlash(0.86f, flash), mixFlash(0.68f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.08f, 0.16f,
                    0.30f, 0.24f, 0.30f, mixFlash(0.72f, flash), mixFlash(0.56f, flash), mixFlash(0.37f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.08f, -0.28f,
                    0.30f, 0.24f, 0.30f, mixFlash(0.72f, flash), mixFlash(0.56f, flash), mixFlash(0.37f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.22f, 0.16f,
                    0.20f, 0.08f, 0.20f, mixFlash(0.60f, flash), mixFlash(0.45f, flash), mixFlash(0.29f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.22f, -0.28f,
                    0.20f, 0.08f, 0.20f, mixFlash(0.60f, flash), mixFlash(0.45f, flash), mixFlash(0.29f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.02f - dip * 0.5f, 0.52f,
                    0.20f, 0.56f, 0.22f, mixFlash(0.78f, flash), mixFlash(0.62f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.38f - dip, 0.62f,
                    0.24f, 0.24f, 0.30f, mixFlash(0.81f, flash), mixFlash(0.65f, flash), mixFlash(0.45f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.30f - dip, 0.82f,
                    0.17f, 0.15f, 0.16f, mixFlash(0.94f, flash), mixFlash(0.86f, flash), mixFlash(0.68f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.34f - dip, 0.92f,
                    0.08f, 0.06f, 0.05f, mixFlash(0.42f, flash), mixFlash(0.31f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.11f, 1.54f - dip, 0.54f,
                    0.08f, 0.10f, 0.05f, mixFlash(0.72f, flash), mixFlash(0.56f, flash), mixFlash(0.37f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.11f, 1.54f - dip, 0.54f,
                    0.08f, 0.10f, 0.05f, mixFlash(0.72f, flash), mixFlash(0.56f, flash), mixFlash(0.37f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.10f, 1.43f - dip, 0.74f,
                    0.045f, 0.045f, 0.04f, 0.10f, 0.08f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, 0.10f, 1.43f - dip, 0.74f,
                    0.045f, 0.045f, 0.04f, 0.10f, 0.08f, 0.06f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.72f, -0.56f,
                    0.06f, 0.34f, 0.06f, mixFlash(0.72f, flash), mixFlash(0.56f, flash), mixFlash(0.37f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f, -0.58f,
                    0.10f, 0.14f, 0.10f, mixFlash(0.42f, flash), mixFlash(0.31f, flash), mixFlash(0.22f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.14f else 0.14f
                    val lz = if (leg < 2) 0.30f else -0.34f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.28f, lz + ph,
                        0.11f, 0.56f, 0.13f, mixFlash(0.74f, flash), mixFlash(0.58f, flash), mixFlash(0.39f, flash))
                }
            } else if (a.kind == Animals.CHERRY_PHEASANT) {
                // Cherry pheasant: pink-white body, cherry-red
                // crest, long tail feathers with dark eye
                // spots; hops about, dips its head to peck
                // fallen petals.
                val dip = graze * 1.0f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.36f, -0.02f,
                    0.30f, 0.32f, 0.48f, mixFlash(0.96f, flash), mixFlash(0.86f, flash), mixFlash(0.84f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, 0.14f,
                    0.22f, 0.22f, 0.18f, mixFlash(0.99f, flash), mixFlash(0.94f, flash), mixFlash(0.90f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.17f, 0.40f, -0.06f,
                    0.06f, 0.24f, 0.36f, mixFlash(0.92f, flash), mixFlash(0.62f, flash), mixFlash(0.66f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.17f, 0.40f, -0.06f,
                    0.06f, 0.24f, 0.36f, mixFlash(0.92f, flash), mixFlash(0.62f, flash), mixFlash(0.66f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.60f - dip, 0.28f,
                    0.24f, 0.24f, 0.24f, mixFlash(0.97f, flash), mixFlash(0.88f, flash), mixFlash(0.86f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.78f - dip, 0.24f,
                    0.08f, 0.14f, 0.20f, mixFlash(0.88f, flash), mixFlash(0.30f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.56f - dip, 0.48f,
                    0.09f, 0.07f, 0.16f, mixFlash(0.92f, flash), mixFlash(0.58f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.11f, 0.64f - dip, 0.36f,
                    0.04f, 0.045f, 0.04f, 0.10f, 0.08f, 0.10f)
                emitBox(data, erx, a.y, erz, a.facing, 0.11f, 0.64f - dip, 0.36f,
                    0.04f, 0.045f, 0.04f, 0.10f, 0.08f, 0.10f)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f, -0.46f,
                    0.18f, 0.07f, 0.48f, mixFlash(0.90f, flash), mixFlash(0.55f, flash), mixFlash(0.60f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.06f, 0.46f, -0.62f,
                    0.07f, 0.05f, 0.12f, mixFlash(0.45f, flash), mixFlash(0.30f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.06f, 0.46f, -0.62f,
                    0.07f, 0.05f, 0.12f, mixFlash(0.45f, flash), mixFlash(0.30f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.09f, 0.09f, swing,
                    0.04f, 0.12f, 0.04f, mixFlash(0.80f, flash), mixFlash(0.58f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.09f, 0.09f, -swing,
                    0.04f, 0.12f, 0.04f, mixFlash(0.80f, flash), mixFlash(0.58f, flash), mixFlash(0.40f, flash))
            } else if (a.kind == Animals.SNOW_REINDEER) {
                // Snow reindeer: grey-brown body, cream neck
                // mane, branching antlers, short tail; ambles,
                // dips its head to paw snow for moss.
                val dip = graze * 1.3f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.72f, -0.04f,
                    0.44f, 0.46f, 0.88f, mixFlash(0.55f, flash), mixFlash(0.46f, flash), mixFlash(0.38f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.54f, -0.02f,
                    0.36f, 0.18f, 0.72f, mixFlash(0.92f, flash), mixFlash(0.88f, flash), mixFlash(0.80f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.88f - dip * 0.5f, 0.46f,
                    0.30f, 0.48f, 0.28f, mixFlash(0.94f, flash), mixFlash(0.90f, flash), mixFlash(0.82f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.14f - dip, 0.60f,
                    0.28f, 0.30f, 0.34f, mixFlash(0.60f, flash), mixFlash(0.51f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.06f - dip, 0.84f,
                    0.20f, 0.18f, 0.18f, mixFlash(0.92f, flash), mixFlash(0.88f, flash), mixFlash(0.80f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.10f - dip, 0.95f,
                    0.09f, 0.07f, 0.05f, mixFlash(0.30f, flash), mixFlash(0.24f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 1.18f - dip, 0.72f,
                    0.045f, 0.045f, 0.04f, 0.10f, 0.08f, 0.08f)
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 1.18f - dip, 0.72f,
                    0.045f, 0.045f, 0.04f, 0.10f, 0.08f, 0.08f)
                for (side in -1..1 step 2) {
                    val ax = side * 0.14f
                    emitBox(data, erx, a.y, erz, a.facing, ax, 1.48f - dip, 0.52f,
                        0.05f, 0.42f, 0.05f, mixFlash(0.78f, flash), mixFlash(0.70f, flash), mixFlash(0.58f, flash))
                    emitBox(data, erx, a.y, erz, a.facing, ax + side * 0.09f, 1.58f - dip, 0.52f,
                        0.14f, 0.05f, 0.05f, mixFlash(0.78f, flash), mixFlash(0.70f, flash), mixFlash(0.58f, flash))
                    emitBox(data, erx, a.y, erz, a.facing, ax, 1.62f - dip, 0.62f,
                        0.05f, 0.05f, 0.18f, mixFlash(0.78f, flash), mixFlash(0.70f, flash), mixFlash(0.58f, flash))
                    emitBox(data, erx, a.y, erz, a.facing, ax + side * 0.07f, 1.72f - dip, 0.48f,
                        0.12f, 0.05f, 0.05f, mixFlash(0.78f, flash), mixFlash(0.70f, flash), mixFlash(0.58f, flash))
                }
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.82f, -0.54f,
                    0.12f, 0.18f, 0.10f, mixFlash(0.94f, flash), mixFlash(0.90f, flash), mixFlash(0.82f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.14f else 0.14f
                    val lz = if (leg < 2) 0.30f else -0.34f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.26f, lz + ph,
                        0.11f, 0.52f, 0.13f, mixFlash(0.50f, flash), mixFlash(0.42f, flash), mixFlash(0.35f, flash))
                }
            } else if (a.kind == Animals.PLAINS_MEERKAT) {
                // Plains meerkat: sandy body, cream belly,
                // dark eye patches, back stripes, long tail
                // with a dark tip; hops about, dips its head
                // to dig for grubs.
                val dip = graze * 0.9f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f, -0.02f,
                    0.26f, 0.30f, 0.50f, mixFlash(0.82f, flash), mixFlash(0.68f, flash), mixFlash(0.46f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.26f, 0.06f,
                    0.20f, 0.16f, 0.36f, mixFlash(0.95f, flash), mixFlash(0.88f, flash), mixFlash(0.70f, flash))
                for (stripe in 0 until 3) {
                    emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f,
                        -0.18f + stripe * 0.14f,
                        0.27f, 0.05f, 0.06f, mixFlash(0.52f, flash), mixFlash(0.40f, flash), mixFlash(0.26f, flash))
                }
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.56f - dip, 0.32f,
                    0.24f, 0.24f, 0.24f, mixFlash(0.86f, flash), mixFlash(0.72f, flash), mixFlash(0.50f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.50f - dip, 0.50f,
                    0.14f, 0.12f, 0.14f, mixFlash(0.95f, flash), mixFlash(0.88f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f - dip, 0.59f,
                    0.06f, 0.05f, 0.05f, mixFlash(0.30f, flash), mixFlash(0.22f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.10f, 0.62f - dip, 0.42f,
                    0.07f, 0.09f, 0.04f, mixFlash(0.34f, flash), mixFlash(0.26f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.10f, 0.62f - dip, 0.42f,
                    0.07f, 0.09f, 0.04f, mixFlash(0.34f, flash), mixFlash(0.26f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.13f, 0.70f - dip, 0.26f,
                    0.06f, 0.08f, 0.04f, mixFlash(0.72f, flash), mixFlash(0.56f, flash), mixFlash(0.36f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.13f, 0.70f - dip, 0.26f,
                    0.06f, 0.08f, 0.04f, mixFlash(0.72f, flash), mixFlash(0.56f, flash), mixFlash(0.36f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, -0.48f,
                    0.07f, 0.07f, 0.44f, mixFlash(0.78f, flash), mixFlash(0.62f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.32f, -0.72f,
                    0.08f, 0.08f, 0.10f, mixFlash(0.34f, flash), mixFlash(0.26f, flash), mixFlash(0.18f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.09f else 0.09f
                    val lz = if (leg < 2) 0.16f else -0.18f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.10f, lz + ph,
                        0.07f, 0.20f, 0.08f, mixFlash(0.74f, flash), mixFlash(0.58f, flash), mixFlash(0.38f, flash))
                }
            } else if (a.kind == Animals.LAVA_SALAMANDER) {
                // Lava salamander: flat ink-black body with
                // orange ember spots, broad flat head, four
                // short clawed legs, long trailing tail;
                // creeps slowly, dips its head to sniff the
                // ember rock.
                val dip = graze * 0.5f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.22f, -0.04f,
                    0.36f, 0.22f, 0.72f, mixFlash(0.16f, flash), mixFlash(0.14f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f, -0.06f,
                    0.10f, 0.06f, 0.60f, mixFlash(0.94f, flash), mixFlash(0.42f, flash), mixFlash(0.14f, flash))
                for (spot in 0 until 3) {
                    val sx = if (spot % 2 == 0) -0.12f else 0.12f
                    emitBox(data, erx, a.y, erz, a.facing, sx, 0.34f,
                        -0.26f + spot * 0.20f,
                        0.09f, 0.05f, 0.11f, mixFlash(0.98f, flash), mixFlash(0.55f, flash), mixFlash(0.16f, flash))
                }
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.24f - dip, 0.44f,
                    0.34f, 0.18f, 0.30f, mixFlash(0.20f, flash), mixFlash(0.17f, flash), mixFlash(0.19f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.12f, 0.34f - dip, 0.52f,
                    0.05f, 0.05f, 0.04f, mixFlash(0.98f, flash), mixFlash(0.62f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.12f, 0.34f - dip, 0.52f,
                    0.05f, 0.05f, 0.04f, mixFlash(0.98f, flash), mixFlash(0.62f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.16f, -0.62f,
                    0.14f, 0.12f, 0.48f, mixFlash(0.16f, flash), mixFlash(0.14f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.13f, -0.92f,
                    0.07f, 0.07f, 0.22f, mixFlash(0.94f, flash), mixFlash(0.42f, flash), mixFlash(0.14f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.24f else 0.24f
                    val lz = if (leg < 2) 0.24f else -0.30f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.08f, lz + ph,
                        0.16f, 0.12f, 0.10f, mixFlash(0.20f, flash), mixFlash(0.17f, flash), mixFlash(0.19f, flash))
                }
            } else if (a.kind == Animals.REEF_TURTLE) {
                // Reef turtle: olive shell with pale scute
                // bands, cream plastron, four flippers paddling
                // in turn, short head dipping to graze seagrass.
                val dip = graze * 0.6f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f, -0.02f,
                    0.42f, 0.20f, 0.56f, mixFlash(0.38f, flash), mixFlash(0.48f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.42f, -0.02f,
                    0.34f, 0.10f, 0.46f, mixFlash(0.46f, flash), mixFlash(0.56f, flash), mixFlash(0.34f, flash))
                for (band in 0 until 3) {
                    emitBox(data, erx, a.y, erz, a.facing, 0f, 0.48f,
                        -0.20f + band * 0.18f,
                        0.36f, 0.04f, 0.06f, mixFlash(0.72f, flash), mixFlash(0.76f, flash), mixFlash(0.52f, flash))
                }
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.18f, -0.02f,
                    0.36f, 0.08f, 0.48f, mixFlash(0.94f, flash), mixFlash(0.88f, flash), mixFlash(0.68f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.30f - dip, 0.42f,
                    0.18f, 0.16f, 0.22f, mixFlash(0.52f, flash), mixFlash(0.62f, flash), mixFlash(0.40f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.36f - dip, 0.52f,
                    0.045f, 0.045f, 0.04f, 0.10f, 0.10f, 0.08f)
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.36f - dip, 0.52f,
                    0.045f, 0.045f, 0.04f, 0.10f, 0.10f, 0.08f)
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.34f else 0.34f
                    val lz = if (leg < 2) 0.24f else -0.28f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.22f + ph * 0.4f, lz,
                        0.22f, 0.05f, 0.14f, mixFlash(0.48f, flash), mixFlash(0.58f, flash), mixFlash(0.38f, flash))
                }
            } else if (a.kind == Animals.JUNGLE_TAPIR) {
                // Jungle tapir: dark brown body with a pale
                // saddle, long trunk-like snout, small ears,
                // stub tail; ambles, dips its head to sniff
                // fallen fruit.
                val dip = graze * 1.1f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.62f, -0.04f,
                    0.44f, 0.44f, 0.84f, mixFlash(0.30f, flash), mixFlash(0.24f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.78f, -0.16f,
                    0.46f, 0.30f, 0.44f, mixFlash(0.82f, flash), mixFlash(0.80f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.72f - dip * 0.5f, 0.46f,
                    0.30f, 0.36f, 0.30f, mixFlash(0.34f, flash), mixFlash(0.28f, flash), mixFlash(0.25f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.58f - dip, 0.68f,
                    0.16f, 0.26f, 0.24f, mixFlash(0.40f, flash), mixFlash(0.33f, flash), mixFlash(0.29f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.44f - dip, 0.80f,
                    0.12f, 0.10f, 0.08f, mixFlash(0.86f, flash), mixFlash(0.78f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.12f, 0.82f - dip * 0.5f, 0.58f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.07f, 0.07f)
                emitBox(data, erx, a.y, erz, a.facing, 0.12f, 0.82f - dip * 0.5f, 0.58f,
                    0.045f, 0.045f, 0.04f, 0.08f, 0.07f, 0.07f)
                emitBox(data, erx, a.y, erz, a.facing, -0.14f, 0.96f - dip * 0.5f, 0.40f,
                    0.07f, 0.12f, 0.05f, mixFlash(0.82f, flash), mixFlash(0.80f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.14f, 0.96f - dip * 0.5f, 0.40f,
                    0.07f, 0.12f, 0.05f, mixFlash(0.82f, flash), mixFlash(0.80f, flash), mixFlash(0.74f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.72f, -0.52f,
                    0.10f, 0.16f, 0.10f, mixFlash(0.30f, flash), mixFlash(0.24f, flash), mixFlash(0.22f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.15f else 0.15f
                    val lz = if (leg < 2) 0.28f else -0.32f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.20f, lz + ph,
                        0.12f, 0.40f, 0.13f, mixFlash(0.27f, flash), mixFlash(0.22f, flash), mixFlash(0.20f, flash))
                }
            } else if (a.kind == Animals.SALT_FLAMINGO) {
                // Salt flamingo: pink body, S-curved neck,
                // bent beak, stilt legs, dark flight feathers.
                val flap = sin(a.walkPhase * 2.0f) *
                    BirdFlight.wingAmp(a.flightState)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.78f, -0.04f,
                    0.26f, 0.28f, 0.52f, mixFlash(0.98f, flash), mixFlash(0.55f, flash), mixFlash(0.65f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.98f - graze * 0.5f, 0.26f,
                    0.11f, 0.34f, 0.11f, mixFlash(0.99f, flash), mixFlash(0.62f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.14f - graze, 0.34f,
                    0.13f, 0.13f, 0.16f, mixFlash(0.99f, flash), mixFlash(0.66f, flash), mixFlash(0.72f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 1.06f - graze, 0.52f,
                    0.07f, 0.07f, 0.22f, mixFlash(0.97f, flash), mixFlash(0.82f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.98f - graze, 0.62f,
                    0.06f, 0.10f, 0.08f, mixFlash(0.16f, flash), mixFlash(0.14f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.20f, 0.84f + flap, -0.06f,
                    0.05f, 0.20f, 0.44f, mixFlash(0.95f, flash), mixFlash(0.45f, flash), mixFlash(0.58f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.20f, 0.84f - flap, -0.06f,
                    0.05f, 0.20f, 0.44f, mixFlash(0.95f, flash), mixFlash(0.45f, flash), mixFlash(0.58f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.82f, -0.40f,
                    0.16f, 0.10f, 0.24f, mixFlash(0.20f, flash), mixFlash(0.16f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.32f, swing,
                    0.04f, 0.64f, 0.04f, mixFlash(0.95f, flash), mixFlash(0.50f, flash), mixFlash(0.55f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.32f, -swing,
                    0.04f, 0.64f, 0.04f, mixFlash(0.95f, flash), mixFlash(0.50f, flash), mixFlash(0.55f, flash))
            } else if (a.kind == Animals.BLACKSAND_GULL) {
                // Black-sand gull: white body, grey wings
                // with black tips, yellow beak, webbed feet.
                val flap = sin(a.walkPhase * 2.6f) *
                    BirdFlight.wingAmp(a.flightState)
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.36f, 0f,
                    0.24f, 0.24f, 0.46f, mixFlash(0.97f, flash), mixFlash(0.97f, flash), mixFlash(0.96f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.56f - graze, 0.30f,
                    0.17f, 0.17f, 0.17f, mixFlash(0.98f, flash), mixFlash(0.98f, flash), mixFlash(0.97f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f - graze, 0.50f,
                    0.06f, 0.05f, 0.18f, mixFlash(0.98f, flash), mixFlash(0.72f, flash), mixFlash(0.20f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.26f, 0.44f + flap, -0.04f,
                    0.05f, 0.16f, 0.42f, mixFlash(0.72f, flash), mixFlash(0.76f, flash), mixFlash(0.82f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.26f, 0.44f - flap, -0.04f,
                    0.05f, 0.16f, 0.42f, mixFlash(0.72f, flash), mixFlash(0.76f, flash), mixFlash(0.82f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.26f, 0.44f + flap, -0.30f,
                    0.05f, 0.14f, 0.12f, mixFlash(0.16f, flash), mixFlash(0.16f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.26f, 0.44f - flap, -0.30f,
                    0.05f, 0.14f, 0.12f, mixFlash(0.16f, flash), mixFlash(0.16f, flash), mixFlash(0.18f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.40f, -0.36f,
                    0.18f, 0.05f, 0.22f, mixFlash(0.95f, flash), mixFlash(0.95f, flash), mixFlash(0.94f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.08f, 0.10f, swing,
                    0.05f, 0.20f, 0.05f, mixFlash(0.95f, flash), mixFlash(0.62f, flash), mixFlash(0.30f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.08f, 0.10f, -swing,
                    0.05f, 0.20f, 0.05f, mixFlash(0.95f, flash), mixFlash(0.62f, flash), mixFlash(0.30f, flash))
            } else if (a.kind == Animals.OAK_BOAR) {
                // Oak boar: bristled brown body, mane ridge,
                // disc snout, white tusks, curly tail.
                val dip = graze * 1.2f
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.56f, -0.04f,
                    0.46f, 0.44f, 0.80f, mixFlash(0.42f, flash), mixFlash(0.32f, flash), mixFlash(0.24f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.84f, -0.04f,
                    0.14f, 0.14f, 0.72f, mixFlash(0.30f, flash), mixFlash(0.22f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.54f - dip * 0.5f, 0.48f,
                    0.34f, 0.36f, 0.30f, mixFlash(0.46f, flash), mixFlash(0.36f, flash), mixFlash(0.27f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.46f - dip, 0.68f,
                    0.22f, 0.18f, 0.10f, mixFlash(0.62f, flash), mixFlash(0.45f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.16f, 0.52f - dip, 0.62f,
                    0.05f, 0.14f, 0.05f, mixFlash(0.96f, flash), mixFlash(0.93f, flash), mixFlash(0.85f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.16f, 0.52f - dip, 0.62f,
                    0.05f, 0.14f, 0.05f, mixFlash(0.96f, flash), mixFlash(0.93f, flash), mixFlash(0.85f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.16f, 0.78f - dip * 0.5f, 0.42f,
                    0.08f, 0.14f, 0.05f, mixFlash(0.38f, flash), mixFlash(0.29f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.16f, 0.78f - dip * 0.5f, 0.42f,
                    0.08f, 0.14f, 0.05f, mixFlash(0.38f, flash), mixFlash(0.29f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.66f, -0.50f,
                    0.06f, 0.20f, 0.06f, mixFlash(0.36f, flash), mixFlash(0.27f, flash), mixFlash(0.20f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.16f else 0.16f
                    val lz = if (leg < 2) 0.26f else -0.32f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.17f, lz + ph,
                        0.11f, 0.34f, 0.11f, mixFlash(0.36f, flash), mixFlash(0.27f, flash), mixFlash(0.20f, flash))
                }
            } else if (a.kind == Animals.CONIFER_LYNX) {
                // Conifer lynx: sandy spotted coat, ear
                // tufts, cheek ruffs, stub tail, big paws.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f, -0.02f,
                    0.36f, 0.36f, 0.70f, mixFlash(0.78f, flash), mixFlash(0.66f, flash), mixFlash(0.50f, flash))
                for (spot in 0 until 4) {
                    val sx = if (spot % 2 == 0) -0.14f else 0.14f
                    emitBox(data, erx, a.y, erz, a.facing, sx, 0.66f,
                        -0.24f + spot * 0.16f,
                        0.10f, 0.06f, 0.10f, mixFlash(0.48f, flash), mixFlash(0.38f, flash), mixFlash(0.28f, flash))
                }
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.62f - graze, 0.46f,
                    0.28f, 0.28f, 0.26f, mixFlash(0.82f, flash), mixFlash(0.70f, flash), mixFlash(0.54f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.20f, 0.52f - graze, 0.44f,
                    0.10f, 0.24f, 0.14f, mixFlash(0.90f, flash), mixFlash(0.84f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.20f, 0.52f - graze, 0.44f,
                    0.10f, 0.24f, 0.14f, mixFlash(0.90f, flash), mixFlash(0.84f, flash), mixFlash(0.70f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.11f, 0.88f - graze, 0.42f,
                    0.07f, 0.16f, 0.05f, mixFlash(0.74f, flash), mixFlash(0.62f, flash), mixFlash(0.47f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.11f, 0.88f - graze, 0.42f,
                    0.07f, 0.16f, 0.05f, mixFlash(0.74f, flash), mixFlash(0.62f, flash), mixFlash(0.47f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.11f, 1.02f - graze, 0.42f,
                    0.03f, 0.14f, 0.03f, mixFlash(0.18f, flash), mixFlash(0.15f, flash), mixFlash(0.13f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.11f, 1.02f - graze, 0.42f,
                    0.03f, 0.14f, 0.03f, mixFlash(0.18f, flash), mixFlash(0.15f, flash), mixFlash(0.13f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.58f, -0.44f,
                    0.12f, 0.14f, 0.16f, mixFlash(0.76f, flash), mixFlash(0.64f, flash), mixFlash(0.48f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.58f, -0.54f,
                    0.12f, 0.14f, 0.05f, mixFlash(0.18f, flash), mixFlash(0.15f, flash), mixFlash(0.13f, flash))
                for (leg in 0 until 4) {
                    val lx = if (leg % 2 == 0) -0.13f else 0.13f
                    val lz = if (leg < 2) 0.24f else -0.28f
                    val ph = if (leg == 0 || leg == 3) swing else -swing
                    emitBox(data, erx, a.y, erz, a.facing, lx, 0.17f, lz + ph,
                        0.11f, 0.34f, 0.11f, mixFlash(0.74f, flash), mixFlash(0.62f, flash), mixFlash(0.47f, flash))
                }
            } else {
                // Chicken: white body, orange beak, red comb, tail up.
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.34f, 0f,
                    0.24f, 0.22f, 0.32f, mixFlash(0.96f, flash), mixFlash(0.95f, flash), mixFlash(0.92f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.58f - graze, 0.34f,
                    0.15f, 0.15f, 0.15f, mixFlash(0.97f, flash), mixFlash(0.96f, flash), mixFlash(0.93f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.54f - graze, 0.54f,
                    0.07f, 0.05f, 0.08f, mixFlash(0.95f, flash), mixFlash(0.55f, flash), mixFlash(0.12f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.76f - graze, 0.34f,
                    0.05f, 0.06f, 0.12f, mixFlash(0.85f, flash), mixFlash(0.16f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0f, 0.52f, -0.38f,
                    0.16f, 0.16f, 0.08f, mixFlash(0.90f, flash), mixFlash(0.89f, flash), mixFlash(0.85f, flash))
                emitBox(data, erx, a.y, erz, a.facing, -0.10f, 0.07f, swing,
                    0.035f, 0.07f, 0.035f, mixFlash(0.92f, flash), mixFlash(0.62f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, a.y, erz, a.facing, 0.10f, 0.07f, -swing,
                    0.035f, 0.07f, 0.035f, mixFlash(0.92f, flash), mixFlash(0.62f, flash), mixFlash(0.16f, flash))
            }
        }
        GLES30.glUseProgram(lineProgram)
        drawColoredIndexed(
            data.arr, 1f, data.size, relative = true
        )
    }

    // LAN remote players (v1.21.0): blocky person + name plate.
    private val remotePhase = HashMap<Int, Float>()
    private val remotePrev = HashMap<Int, FloatArray>()
    private val nameTextures = HashMap<Int, Pair<String, Int>>()

    private fun nameTexture(player: RemotePlayer): Int {
        val cached = nameTextures[player.id]
        if (cached != null && cached.first == player.name) {
            return cached.second
        }
        if (cached != null && cached.second != 0) {
            glIdScratch[0] = cached.second
                GLES30.glDeleteTextures(1, glIdScratch, 0)
        }
        val tex = try {
            val bmp = android.graphics.Bitmap.createBitmap(
                256, 64, android.graphics.Bitmap.Config.ARGB_8888
            )
            val canvas = android.graphics.Canvas(bmp)
            val paint = android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG
            ).apply {
                color = android.graphics.Color.WHITE
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                textSize = 40f
                setShadowLayer(5f, 0f, 2f, android.graphics.Color.BLACK)
            }
            while (paint.measureText(player.name) > 240f &&
                paint.textSize > 18f
            ) {
                paint.textSize -= 2f
            }
            canvas.drawText(player.name, 128f, 44f, paint)
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
            GLES30.glTexParameteri(
                GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER,
                GLES30.GL_LINEAR
            )
            GLES30.glTexParameteri(
                GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER,
                GLES30.GL_LINEAR
            )
            GLES30.glTexParameteri(
                GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S,
                GLES30.GL_CLAMP_TO_EDGE
            )
            GLES30.glTexParameteri(
                GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T,
                GLES30.GL_CLAMP_TO_EDGE
            )
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            bmp.recycle()
            ids[0]
        } catch (e: Throwable) {
            0
        }
        nameTextures[player.id] = player.name to tex
        return tex
    }

    private fun drawRemotePlayers() {
        val players = state.remotePlayers
        // Recycle name plates / phase state of players who left
        // (v1.22.0 audit: textures leaked for the whole session).
        if (nameTextures.isNotEmpty() &&
            !(nameTextures.size == players.size &&
                players.all { it.id in nameTextures })
        ) {
            val alive = HashSet<Int>(players.size)
            for (p in players) alive.add(p.id)
            val it = nameTextures.entries.iterator()
            while (it.hasNext()) {
                val entry = it.next()
                if (entry.key !in alive) {
                    if (entry.value.second != 0) {
                        glIdScratch[0] = entry.value.second
                        GLES30.glDeleteTextures(
                            1, glIdScratch, 0
                        )
                    }
                    it.remove()
                    remotePhase.remove(entry.key)
                    remotePrev.remove(entry.key)
                }
            }
        }
        if (players.isEmpty() || !state.playing) return
        val dim = state.world.dimension
        dropData.clear()
        val data = dropData
        var any = false
        for (p in players) {
            if (p.dimension != dim) continue
            any = true
            val erx = (p.xD - originX).toFloat()
            val erz = (p.zD - originZ).toFloat()
            val prev = remotePrev[p.id]
            var phase = remotePhase[p.id] ?: 0f
            if (prev != null) {
                val moved = kotlin.math.sqrt(
                    (p.x - prev[0]) * (p.x - prev[0]) +
                        (p.z - prev[1]) * (p.z - prev[1])
                )
                if ((moved >= 0.001f && moved <= 2f)) phase += moved * 3.2f
            }
            remotePhase[p.id] = phase
            val prevArr = remotePrev[p.id]
            if (prevArr == null) {
                remotePrev[p.id] = floatArrayOf(p.x, p.z)
            } else {
                prevArr[0] = p.x
                prevArr[1] = p.z
            }
            val swing = sin(phase) * 0.18f
            // Shirt colour per player id so friends are tellable apart.
            val shirt = REMOTE_SHIRTS[(p.id % 5 + 5) % 5]
            val facing = Math.PI.toFloat() - p.yaw
            // Legs, body, head, arms (same proportions as villagers).
            emitBox(data, erx, p.y, erz, facing, -0.14f, 0.36f, swing,
                0.13f, 0.36f, 0.15f, 0.25f, 0.28f, 0.55f)
            emitBox(data, erx, p.y, erz, facing, 0.14f, 0.36f, -swing,
                0.13f, 0.36f, 0.15f, 0.25f, 0.28f, 0.55f)
            emitBox(data, erx, p.y, erz, facing, 0f, 1.02f, 0f,
                0.30f, 0.32f, 0.17f, shirt[0], shirt[1], shirt[2])
            emitBox(data, erx, p.y, erz, facing, -0.42f, 1.02f, -swing,
                0.10f, 0.32f, 0.12f, shirt[0] * 0.85f, shirt[1] * 0.85f,
                shirt[2] * 0.85f)
            emitBox(data, erx, p.y, erz, facing, 0.42f, 1.02f, swing,
                0.10f, 0.32f, 0.12f, shirt[0] * 0.85f, shirt[1] * 0.85f,
                shirt[2] * 0.85f)
            emitBox(data, erx, p.y, erz, facing, 0f, 1.58f, 0f,
                0.26f, 0.26f, 0.26f, 0.92f, 0.72f, 0.55f)
            emitBox(data, erx, p.y, erz, facing, 0f, 1.80f, 0f,
                0.28f, 0.07f, 0.28f, 0.30f, 0.20f, 0.12f)
            emitBox(data, erx, p.y, erz, facing, -0.10f, 1.60f, 0.27f,
                0.045f, 0.045f, 0.02f, 0.10f, 0.10f, 0.12f)
            emitBox(data, erx, p.y, erz, facing, 0.10f, 1.60f, 0.27f,
                0.045f, 0.045f, 0.02f, 0.10f, 0.10f, 0.12f)
        }
        if (!any) return
        GLES30.glUseProgram(lineProgram)
        drawColoredIndexed(
            data.arr, 1f, data.size, relative = true
        )
        // Name plates: camera-facing textured quads above heads.
        val rx = cos(state.yaw)
        val rz = sin(state.yaw)
        GLES30.glUseProgram(program)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(uTex, 0)
        GLES30.glUniform1f(uOpaqueFallback, 0f)
        lastFallbackFar = 0f
        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvp, 0)
        GLES30.glUniform1f(uBright, 1.4f)
        GLES30.glUniform1f(uChunkFade, 1f)
        val eye = cameraPos()
        GLES30.glUniform3f(
            uCam, eye[0] - originX.toFloat(), eye[1],
            eye[2] - originZ.toFloat()
        )
        GLES30.glUniform3f(
            uOrigin, originX.toFloat(), 0f, originZ.toFloat()
        )
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(
            GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA
        )
        GLES30.glDepthMask(false)
        for (p in players) {
            if (p.dimension != dim) continue
            val tex = nameTexture(p)
            if (tex == 0) continue
            val cx = p.x
            val cy = p.y + 2.18f
            val cz = p.z
            val hw = 0.85f
            val hh = 0.21f
            val verts = nameVertsScratch
            verts[0] = cx - rx * hw; verts[1] = cy - hh
            verts[2] = cz - rz * hw; verts[3] = 0f
            verts[4] = 1f; verts[5] = 1f
            verts[6] = cx + rx * hw; verts[7] = cy - hh
            verts[8] = cz + rz * hw; verts[9] = 1f
            verts[10] = 1f; verts[11] = 1f
            verts[12] = cx + rx * hw; verts[13] = cy + hh
            verts[14] = cz + rz * hw; verts[15] = 1f
            verts[16] = 0f; verts[17] = 1f
            verts[18] = cx - rx * hw; verts[19] = cy - hh
            verts[20] = cz - rz * hw; verts[21] = 0f
            verts[22] = 1f; verts[23] = 1f
            verts[24] = cx + rx * hw; verts[25] = cy + hh
            verts[26] = cz + rz * hw; verts[27] = 1f
            verts[28] = 0f; verts[29] = 1f
            verts[30] = cx - rx * hw; verts[31] = cy + hh
            verts[32] = cz - rz * hw; verts[33] = 0f
            verts[34] = 0f; verts[35] = 1f
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
            val buf = directBuffer(verts.size)
            buf.put(verts).position(0)
            GLES30.glEnableVertexAttribArray(aPosLoc)
            GLES30.glVertexAttribPointer(
                aPosLoc, 3, GLES30.GL_FLOAT, false, 24, buf
            )
            buf.position(3)
            GLES30.glEnableVertexAttribArray(aUvLoc)
            GLES30.glVertexAttribPointer(
                aUvLoc, 2, GLES30.GL_FLOAT, false, 24, buf
            )
            buf.position(5)
            GLES30.glEnableVertexAttribArray(aShadeLoc)
            GLES30.glVertexAttribPointer(
                aShadeLoc, 1, GLES30.GL_FLOAT, false, 24, buf
            )
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
            GLES30.glDisableVertexAttribArray(aPosLoc)
            GLES30.glDisableVertexAttribArray(aUvLoc)
            GLES30.glDisableVertexAttribArray(aShadeLoc)
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    // Entity frustum cull (v6.158.0): monsters,
    // villagers, animals and drops behind the
    // camera used to emit every box every frame.
    // The box is generous (half-width 2, y-1..y+3)
    // so nothing on screen can be culled; planes
    // are origin-relative like erx/erz.
    private fun entityVisible(
        erx: Float, y: Float, erz: Float
    ): Boolean = Perf.aabbVisible(
        frustumPlanes,
        erx - 2f, y - 1f, erz - 2f,
        erx + 2f, y + 3f, erz + 2f
    )

    private fun drawMonsters() {
        if (monsters.isEmpty()) return
        dropData.clear()
        val data = dropData
        // Count hoist (v6.232.0): no indices range.
        var mi = 0
        val monsterCount = monsters.size
        while (mi < monsterCount) {
            val m = monsters[mi++]
            val erx = (m.xD - originX).toFloat()
            val erz = (m.zD - originZ).toFloat()
            if (!entityVisible(erx, m.y, erz)) continue
            val flash = m.flash
            if (m.kind == 1) {
                // Jumper: round orange body, one big eye, big feet;
                // stretches in the air, squashes on the ground.
                val stretch = if (m.onGround) 0.82f else 1.12f
                emitBox(data, erx, m.y, erz, m.facing, 0f, 0.52f * stretch, 0f,
                    0.42f, 0.44f * stretch, 0.40f,
                    mixFlash(0.92f, flash), mixFlash(0.52f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, m.y, erz, m.facing, 0f, 1.02f * stretch, 0f,
                    0.34f, 0.20f * stretch, 0.32f,
                    mixFlash(0.96f, flash), mixFlash(0.60f, flash), mixFlash(0.22f, flash))
                // Single big eye; pupil flares red during wind-up.
                emitBox(data, erx, m.y, erz, m.facing, 0f, 0.72f * stretch, 0.41f,
                    0.20f, 0.20f, 0.04f, 1f, 1f, 1f)
                if (m.windup > 0f) {
                    emitBox(data, erx, m.y, erz, m.facing, 0f, 0.72f * stretch, 0.45f,
                        0.10f, 0.10f, 0.02f, 1f, 0.15f, 0.1f)
                } else {
                    emitBox(data, erx, m.y, erz, m.facing, 0f, 0.72f * stretch, 0.45f,
                        0.09f, 0.09f, 0.02f, 0.08f, 0.08f, 0.12f)
                }
                // Mouth.
                emitBox(data, erx, m.y, erz, m.facing, 0f, 0.36f * stretch, 0.41f,
                    0.14f, 0.035f, 0.03f,
                    mixFlash(0.30f, flash), mixFlash(0.14f, flash), mixFlash(0.06f, flash))
                // Stubby arms + big feet.
                emitBox(data, erx, m.y, erz, m.facing, -0.52f, 0.55f * stretch, 0f,
                    0.10f, 0.26f, 0.12f, mixFlash(0.85f, flash), mixFlash(0.46f, flash), mixFlash(0.14f, flash))
                emitBox(data, erx, m.y, erz, m.facing, 0.52f, 0.55f * stretch, 0f,
                    0.10f, 0.26f, 0.12f, mixFlash(0.85f, flash), mixFlash(0.46f, flash), mixFlash(0.14f, flash))
                emitBox(data, erx, m.y, erz, m.facing, -0.22f, 0.07f, 0.08f,
                    0.17f, 0.07f, 0.26f, mixFlash(0.55f, flash), mixFlash(0.30f, flash), mixFlash(0.10f, flash))
                emitBox(data, erx, m.y, erz, m.facing, 0.22f, 0.07f, 0.08f,
                    0.17f, 0.07f, 0.26f, mixFlash(0.55f, flash), mixFlash(0.30f, flash), mixFlash(0.10f, flash))
                continue
            }
            val swing = sin(m.walkPhase) * 0.16f
            val winding = m.windup > 0f
            val armLift = if (winding) 0.55f else 0f
            if (m.kind == 2) {
                // Ember beast: dark red body, glowing cracks and eyes,
                // horned head; eyes flare during the wind-up.
                emitBox(data, erx, m.y, erz, m.facing, 0f, 0.58f, 0f,
                    0.42f, 0.48f, 0.28f,
                    mixFlash(0.42f, flash), mixFlash(0.16f, flash), mixFlash(0.14f, flash))
                emitBox(data, erx, m.y, erz, m.facing, 0f, 0.62f, 0.29f,
                    0.30f, 0.06f, 0.02f, 1f, 0.45f, 0.12f)
                emitBox(data, erx, m.y, erz, m.facing, 0f, 0.40f, 0.29f,
                    0.20f, 0.05f, 0.02f, 1f, 0.55f, 0.16f)
                emitBox(data, erx, m.y, erz, m.facing, 0f, 1.36f, 0f,
                    0.40f, 0.38f, 0.38f,
                    mixFlash(0.48f, flash), mixFlash(0.20f, flash), mixFlash(0.16f, flash))
                emitBox(data, erx, m.y, erz, m.facing, -0.34f, 1.72f, 0f,
                    0.08f, 0.16f, 0.08f,
                    mixFlash(0.30f, flash), mixFlash(0.24f, flash), mixFlash(0.22f, flash))
                emitBox(data, erx, m.y, erz, m.facing, 0.34f, 1.72f, 0f,
                    0.08f, 0.16f, 0.08f,
                    mixFlash(0.30f, flash), mixFlash(0.24f, flash), mixFlash(0.22f, flash))
                val eyeG = if (winding) 0.20f else 0.55f
                emitBox(data, erx, m.y, erz, m.facing, -0.17f, 1.44f, 0.39f,
                    0.11f, 0.11f, 0.04f, 1f, eyeG, 0.10f)
                emitBox(data, erx, m.y, erz, m.facing, 0.17f, 1.44f, 0.39f,
                    0.11f, 0.11f, 0.04f, 1f, eyeG, 0.10f)
                emitBox(data, erx, m.y, erz, m.facing, 0f, 1.14f, 0.35f,
                    0.18f, 0.05f, 0.03f, 1f, 0.40f, 0.10f)
                emitBox(data, erx, m.y, erz, m.facing, -0.54f,
                    0.66f + armLift, swing, 0.13f, 0.46f, 0.15f,
                    mixFlash(0.36f, flash), mixFlash(0.14f, flash), mixFlash(0.12f, flash))
                emitBox(data, erx, m.y, erz, m.facing, 0.54f,
                    0.66f + armLift, -swing, 0.13f, 0.46f, 0.15f,
                    mixFlash(0.36f, flash), mixFlash(0.14f, flash), mixFlash(0.12f, flash))
                emitBox(data, erx, m.y, erz, m.facing, -0.20f, 0.16f,
                    -swing * 0.7f, 0.16f, 0.18f, 0.18f,
                    mixFlash(0.28f, flash), mixFlash(0.11f, flash), mixFlash(0.10f, flash))
                emitBox(data, erx, m.y, erz, m.facing, 0.20f, 0.16f,
                    swing * 0.7f, 0.16f, 0.18f, 0.18f,
                    mixFlash(0.28f, flash), mixFlash(0.11f, flash), mixFlash(0.10f, flash))
                continue
            }
            if (m.kind == 3) {
                // Watcher (v4.2.0): deep-violet armour, gold
                // trim, one red eye that flares on wind-up
                // and dash; taller than a shade.
                emitBox(data, erx, m.y, erz, m.facing, 0f, 0.62f, 0f,
                    0.40f, 0.50f, 0.27f,
                    mixFlash(0.30f, flash), mixFlash(0.20f, flash), mixFlash(0.48f, flash))
                emitBox(data, erx, m.y, erz, m.facing, 0f, 0.86f, 0.28f,
                    0.30f, 0.05f, 0.02f, 0.95f, 0.75f, 0.25f)
                emitBox(data, erx, m.y, erz, m.facing, 0f, 0.44f, 0.28f,
                    0.34f, 0.05f, 0.02f, 0.95f, 0.75f, 0.25f)
                emitBox(data, erx, m.y, erz, m.facing, 0f, 1.42f, 0f,
                    0.38f, 0.36f, 0.36f,
                    mixFlash(0.36f, flash), mixFlash(0.26f, flash), mixFlash(0.55f, flash))
                // Helmet crest.
                emitBox(data, erx, m.y, erz, m.facing, 0f, 1.86f, 0f,
                    0.07f, 0.12f, 0.34f,
                    mixFlash(0.55f, flash), mixFlash(0.18f, flash), mixFlash(0.22f, flash))
                val eyeFlare = winding || m.dashTimer > 0f
                emitBox(data, erx, m.y, erz, m.facing, 0f, 1.48f, 0.37f,
                    0.16f, 0.16f, 0.04f,
                    1f, if (eyeFlare) 0.12f else 0.45f, 0.12f)
                emitBox(data, erx, m.y, erz, m.facing, -0.52f,
                    0.70f + armLift, swing, 0.13f, 0.48f, 0.15f,
                    mixFlash(0.26f, flash), mixFlash(0.17f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, m.y, erz, m.facing, 0.52f,
                    0.70f + armLift, -swing, 0.13f, 0.48f, 0.15f,
                    mixFlash(0.26f, flash), mixFlash(0.17f, flash), mixFlash(0.42f, flash))
                emitBox(data, erx, m.y, erz, m.facing, -0.20f, 0.16f,
                    -swing * 0.7f, 0.16f, 0.18f, 0.18f,
                    mixFlash(0.20f, flash), mixFlash(0.13f, flash), mixFlash(0.34f, flash))
                emitBox(data, erx, m.y, erz, m.facing, 0.20f, 0.16f,
                    swing * 0.7f, 0.16f, 0.18f, 0.18f,
                    mixFlash(0.20f, flash), mixFlash(0.13f, flash), mixFlash(0.34f, flash))
                continue
            }
            // Body (bright teal, readable at night), head, glowing
            // eyes, arms, legs. Eyes flare during the attack wind-up.
            emitBox(data, erx, m.y, erz, m.facing, 0f, 0.58f, 0f, 0.38f, 0.46f, 0.25f,
                mixFlash(0.20f, flash), mixFlash(0.55f, flash), mixFlash(0.58f, flash))
            emitBox(data, erx, m.y, erz, m.facing, 0f, 1.34f, 0f, 0.40f, 0.38f, 0.38f,
                mixFlash(0.24f, flash), mixFlash(0.64f, flash), mixFlash(0.66f, flash))
            val eyeR = 1f
            val eyeG = if (winding) 0.25f else 0.85f
            val eyeB = if (winding) 0.15f else 0.25f
            emitBox(data, erx, m.y, erz, m.facing, -0.17f, 1.42f, 0.39f, 0.10f, 0.10f, 0.04f,
                eyeR, eyeG, eyeB)
            emitBox(data, erx, m.y, erz, m.facing, 0.17f, 1.42f, 0.39f, 0.10f, 0.10f, 0.04f,
                eyeR, eyeG, eyeB)
            // Mouth.
            emitBox(data, erx, m.y, erz, m.facing, 0f, 1.12f, 0.35f, 0.16f, 0.04f, 0.03f,
                mixFlash(0.05f, flash), mixFlash(0.10f, flash), mixFlash(0.12f, flash))
            // Arms swinging opposite each other; both raise overhead
            // during the attack wind-up so the strike is telegraphed.
            emitBox(data, erx, m.y, erz, m.facing, -0.50f, 0.66f + armLift, swing, 0.12f, 0.44f, 0.14f,
                mixFlash(0.17f, flash), mixFlash(0.47f, flash), mixFlash(0.50f, flash))
            emitBox(data, erx, m.y, erz, m.facing, 0.50f, 0.66f + armLift, -swing, 0.12f, 0.44f, 0.14f,
                mixFlash(0.17f, flash), mixFlash(0.47f, flash), mixFlash(0.50f, flash))
            // Legs.
            emitBox(data, erx, m.y, erz, m.facing, -0.19f, 0.16f, -swing * 0.7f, 0.15f, 0.18f, 0.17f,
                mixFlash(0.14f, flash), mixFlash(0.38f, flash), mixFlash(0.41f, flash))
            emitBox(data, erx, m.y, erz, m.facing, 0.19f, 0.16f, swing * 0.7f, 0.15f, 0.18f, 0.17f,
                mixFlash(0.14f, flash), mixFlash(0.38f, flash), mixFlash(0.41f, flash))
        }
        GLES30.glUseProgram(lineProgram)
        drawColoredIndexed(
            data.arr, 1f, data.size, relative = true
        )
    }

    /** Hurt-flash colour mix; member function so drawing 28
     *  animals + 10 monsters allocates no capture object per
     *  entity per frame (v1.33.0). Same arithmetic as before. */
    private inline fun mixFlash(base: Float, flash: Float): Float =
        base + (1f - base) * flash

    /** Axis-aligned box in monster-local space, rotated to its facing. */
    private fun emitBox(
        out: FloatList, mx: Float, my: Float, mz: Float, facing: Float,
        cx: Float, cy: Float, cz: Float,
        hx: Float, hy: Float, hz: Float,
        r: Float, g: Float, b: Float
    ) {
        // Trig cache + bulk write (v1.31.0): was a sin/cos pair
        // and 216 bounds-checked adds per box; hundreds of
        // boxes per frame with 28 animals + villagers +
        // monsters on screen. Values are bit-identical.
        if (facing != boxTrigFacing) {
            boxTrigFacing = facing
            boxSinF = sin(facing)
            boxCosF = cos(facing)
        }
        val sinF = boxSinF
        val cosF = boxCosF
        // Rotate the eight unique corners once into
        // locals (v1.58.0): the 24 face vertices reuse
        // them, so two thirds of the rotation
        // multiplies were repeats (a scratch-array
        // form measured slower on the host; locals
        // measured faster and bit-identical). Corner
        // expressions match the old per-face form:
        // cx - hx is cx + (-1f) * hx exactly, and so
        // on, so written floats are bit-identical.
        val lx0 = cx - hx
        val lx1 = cx + hx
        val lz0 = cz - hz
        val lz1 = cz + hz
        val y0 = my + cy - hy
        val y1 = my + cy + hy
        val x0 = mx + lx0 * cosF + lz0 * sinF
        val z0 = mz - lx0 * sinF + lz0 * cosF
        val x1 = mx + lx1 * cosF + lz0 * sinF
        val z1 = mz - lx1 * sinF + lz0 * cosF
        val x2 = mx + lx1 * cosF + lz1 * sinF
        val z2 = mz - lx1 * sinF + lz1 * cosF
        val x3 = mx + lx0 * cosF + lz1 * sinF
        val z3 = mz - lx0 * sinF + lz1 * cosF
        out.ensure(24 * 6)
        val arr = out.arr
        var at = out.size
        // Four indexed corners per face (v1.43.0),
        // face order as the old BOX_FACES table
        // (4,5,6,7 / 1,0,3,2 / 3,2,6,7 / 1,0,4,5 /
        // 2,1,5,6 / 0,3,7,4), shades BOX_SHADES:
        // top, bottom, front, back,
        // right, left.
        run {
            val shade = BOX_SHADES[0]
            val sr = r * shade
            val sg = g * shade
            val sb = b * shade
            arr[at++] = x0; arr[at++] = y1
            arr[at++] = z0; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x1; arr[at++] = y1
            arr[at++] = z1; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x2; arr[at++] = y1
            arr[at++] = z2; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x3; arr[at++] = y1
            arr[at++] = z3; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
        }
        run {
            val shade = BOX_SHADES[1]
            val sr = r * shade
            val sg = g * shade
            val sb = b * shade
            arr[at++] = x1; arr[at++] = y0
            arr[at++] = z1; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x0; arr[at++] = y0
            arr[at++] = z0; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x3; arr[at++] = y0
            arr[at++] = z3; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x2; arr[at++] = y0
            arr[at++] = z2; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
        }
        run {
            val shade = BOX_SHADES[2]
            val sr = r * shade
            val sg = g * shade
            val sb = b * shade
            arr[at++] = x3; arr[at++] = y0
            arr[at++] = z3; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x2; arr[at++] = y0
            arr[at++] = z2; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x2; arr[at++] = y1
            arr[at++] = z2; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x3; arr[at++] = y1
            arr[at++] = z3; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
        }
        run {
            val shade = BOX_SHADES[3]
            val sr = r * shade
            val sg = g * shade
            val sb = b * shade
            arr[at++] = x1; arr[at++] = y0
            arr[at++] = z1; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x0; arr[at++] = y0
            arr[at++] = z0; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x0; arr[at++] = y1
            arr[at++] = z0; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x1; arr[at++] = y1
            arr[at++] = z1; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
        }
        run {
            val shade = BOX_SHADES[4]
            val sr = r * shade
            val sg = g * shade
            val sb = b * shade
            arr[at++] = x2; arr[at++] = y0
            arr[at++] = z2; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x1; arr[at++] = y0
            arr[at++] = z1; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x1; arr[at++] = y1
            arr[at++] = z1; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x2; arr[at++] = y1
            arr[at++] = z2; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
        }
        run {
            val shade = BOX_SHADES[5]
            val sr = r * shade
            val sg = g * shade
            val sb = b * shade
            arr[at++] = x0; arr[at++] = y0
            arr[at++] = z0; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x3; arr[at++] = y0
            arr[at++] = z3; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x3; arr[at++] = y1
            arr[at++] = z3; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
            arr[at++] = x0; arr[at++] = y1
            arr[at++] = z0; arr[at++] = sr
            arr[at++] = sg; arr[at++] = sb
        }
        out.size = at
    }


    /** Throttled minimap sampling (see minimapColors). */
    private fun updateMinimapCache() {
        if (!state.showMinimap) return
        // Centre cell from Double (v6.156.0).
        val bx = floor(state.pxD).toInt()
        val bz = floor(state.pzD).toInt()
        if (minimapRow >= Minimap.SIZE) {
            val moved = abs(bx - minimapSampleX) >= 3 ||
                abs(bz - minimapSampleZ) >= 3
            if (!moved && minimapTimer > 0f) return
            minimapTimer = 0.3f
            minimapSampleX = bx
            minimapSampleZ = bz
            minimapCenterX = bx
            minimapCenterZ = bz
            minimapRow = 0
        }
        val w = state.world
        // ~11 rows a frame: full refresh in about 6 frames.
        val rowEnd = min(Minimap.SIZE, minimapRow + 11)
        while (minimapRow < rowEnd) {
            val dz = minimapRow - Minimap.RADIUS
            for (dx in -Minimap.RADIUS..Minimap.RADIUS) {
                val x = minimapCenterX + dx * Minimap.STEP
                val z = minimapCenterZ + dz * Minimap.STEP
                val cell = minimapRow * Minimap.SIZE +
                    (dx + Minimap.RADIUS)
                minimapColors[cell] = minimapColorAt(w, x, z)
            }
            minimapRow++
        }
        if (minimapRow < Minimap.SIZE) return
        // Remember explored chunks for the fullscreen map.
        val pcx = w.chunkXOf(bx)
        val pcz = w.chunkZOf(bz)
        synchronized(state.exploredChunks) {
            // Trim the oldest tenth (v1.76.0, insertion
            // order) instead of clearing all 40000 and
            // blanking the explored map mid-session.
            var trim = ChunkPipeline.exploredTrimCount(
                state.exploredChunks.size
            )
            if (trim > 0) {
                val it = state.exploredChunks.iterator()
                while (trim > 0 && it.hasNext()) {
                    it.next(); it.remove(); trim--
                }
            }
            for (dz in -2..2) for (dx in -2..2) {
                // Revisit refreshes recency (v6.119.0):
                // plain add left a long-lived home area
                // at the oldest end, so the trim above
                // eventually blanked the map around the
                // place the player actually lives.
                val k = ((pcx + dx).toLong() shl 32) or
                    ((pcz + dz).toLong() and 0xFFFFFFFFL)
                state.exploredChunks.remove(k)
                state.exploredChunks.add(k)
            }
        }
    }

    /** Top-block colour of a column; unloaded chunks use terrain estimate
     *  so sampling never triggers chunk generation. */
    private fun minimapColorAt(w: World, x: Int, z: Int): Int {
        // One column lookup (v1.43.0): was isChunkLoaded +
        // topBlockAt, two map lookups per sampled cell.
        // One decision loaded or not (v4.3.0): 32-ecology
        // worlds colour by display biome, never by the
        // loaded top block, so cells do not flip colour
        // as chunks stream in.
        val top = if (w.generatorVersion >= 15 &&
            !w.isDimension
        ) {
            -1
        } else {
            w.loadedTopBlock(x, z)
        }
        if (top >= 0) {
            val b = top
            return if (b == Blocks.AIR) {
                Blocks.color(Blocks.WATER)
            } else {
                Blocks.color(b)
            }
        }
        if (minimapEstimateWorld !== w) {
            minimapEstimateWorld = w
            minimapEstimateCache.clear()
        }
        val cached = minimapEstimateCache.get(x, z)
        if (cached != MinimapEstimateCache.MISS) return cached
        val h = w.terrainHeight(x, z)
        // Height already known (v1.35.0): biomeAt recomputed it.
        val estimate = when {
            h < w.seaLevel -> Blocks.color(Blocks.WATER)
            h <= w.seaLevel + 1 &&
                w.generatorVersion < 15 ->
                Blocks.color(Blocks.SAND)
            w.generatorVersion >= 15 ->
                w.mapSurfaceColor(
                    x, z, h,
                    w.displayBiomeAtHeight(x, z, h)
                )
            else -> when (w.biomeAtHeight(x, z, h)) {
                Survival.Biome.DESERT -> Blocks.color(Blocks.SAND)
                Survival.Biome.SNOW -> Blocks.color(Blocks.SNOW)
                Survival.Biome.RAINFOREST -> Blocks.color(Blocks.RAIN_GRASS)
                Survival.Biome.MUSHROOM_ISLE -> Blocks.color(Blocks.MYCELIUM)
                Survival.Biome.VOLCANO -> Blocks.color(Blocks.BASALT)
                Survival.Biome.GLACIER -> Blocks.color(Blocks.ICE)
                Survival.Biome.CHERRY -> Blocks.color(Blocks.CHERRY_LEAVES)
                Survival.Biome.MAPLE -> Blocks.color(Blocks.MAPLE_LEAVES)
                Survival.Biome.CANYON ->
                    Blocks.color(Blocks.SANDSTONE)
                else -> Blocks.color(Blocks.GRASS)
            }
        }
        minimapEstimateCache.put(x, z, estimate)
        return estimate
    }

    /** Wear the held tool; on break remove one and notify. */
    private fun wearHeldTool() {
        val item = state.hotbar[state.selected.coerceIn(0, state.hotbar.size - 1)]
        // 坚韧 (v1.19.0): only every Nth use costs durability.
        if (!state.wearCounter.tick(item, Enchants.wearInterval(item))) {
            return
        }
        if (state.durability.wear(item, state.inventory.creative)) {
            state.inventory.remove(item, 1)
            spawnParticles(
                floor(state.pxD).toInt(), floor(state.py + 1f).toInt(),
                floor(state.pzD).toInt(), Blocks.PLANKS, 16
            )
            onToolBroken?.invoke(item)
            onEdit?.invoke()
        }
    }

    /** Long-press hotbar drop request from the UI thread (v1.17.0). */
    @Volatile private var pendingDropItem = -1
    @Volatile private var pendingDropCount = 0

    /** Drop one stack in front of the player as a 3D pickup. */
    fun requestDropStack(item: Int, count: Int) {
        if (item <= 0 || count <= 0) return
        pendingDropItem = item
        pendingDropCount = count.coerceAtMost(Inventory.MAX_STACK)
    }

    private fun processPendingDrop() {
        val item = pendingDropItem
        if (item < 0) return
        val count = pendingDropCount
        pendingDropItem = -1
        pendingDropCount = 0
        state.lookDirInto(lookDirScratch)
        val dir = lookDirScratch
        addDrop(
            obtainDrop(
                state.pxD + dir[0] * 1.2,
                state.py + 1.1f,
                state.pzD + dir[2] * 1.2,
                dir[0] * 3.2f, 2.6f, dir[2] * 3.2f,
                item, count = count
            )
        )
    }

    /** Bed interaction from the place button aimed at a bed. */
    private fun useBed(hit: Hit) {
        if (state.world.isDimension) {
            // Death in the dimension returns to the main world, so a
            // bed here sets no respawn and cannot skip the night.
            onToast?.invoke("星砂原野里睡不着，死亡会回到主世界")
            return
        }
        state.hasRespawn = true
        // Respawn beside the pillow (head half) for two-block beds.
        var rx = hit.x
        var rz = hit.z
        if (Blocks.isBedFoot(hit.block)) {
            val off = Blocks.bedPartnerOffset(hit.block)
            rx += off[0]
            rz += off[1]
        }
        state.respawnXD = rx + 0.5
        state.respawnY = hit.y + 1.01f
        state.respawnZD = rz + 0.5
        if (Survival.canSleep(state.timeOfDay)) {
            state.timeOfDay = Survival.WAKE_TIME
            monsters.clear()
            state.sleepFade = 1f
            onSleep?.invoke()
            onToast?.invoke("睡了一觉，天亮了")
        } else {
            onToast?.invoke("重生点已设在床边（晚上才能睡觉）")
        }
        onEdit?.invoke()
    }

    /** Is this farmland wet right now (nearby water or rain)? */
    private fun farmlandMoist(x: Int, y: Int, z: Int): Boolean {
        val w = state.world
        var hasWater = false
        outer@ for (dz in -Farming.MOISTURE_RADIUS..Farming.MOISTURE_RADIUS) {
            for (dx in -Farming.MOISTURE_RADIUS..Farming.MOISTURE_RADIUS) {
                for (dy in -1..1) {
                    if (WaterFlow.isWater(w.get(x + dx, y + dy, z + dz))) {
                        hasWater = true
                        break@outer
                    }
                }
            }
        }
        // Exposure only matters for rain wetting (v1.45.0):
        // isMoist is hasWater || (raining && exposed), so with
        // water nearby or no rain the ten-cell column scan
        // above the farmland could not change the answer.
        // Same result, value for value.
        val raining = state.weatherKind == 1
        if (hasWater || !raining) {
            return Farming.isMoist(hasWater, raining, true)
        }
        var exposed = true
        for (yy in y + 1..min(World.HEIGHT - 1, y + 10)) {
            if (Blocks.isSolid(w.get(x, yy, z))) {
                exposed = false
                break
            }
        }
        return Farming.isMoist(false, true, exposed)
    }

    /**
     * [farmlandMoist] memoised for one farm scan (v1.45.0):
     * a planted cell asks twice per scan — once for the
     * farmland, once for the crop above it — and each ask
     * scans up to 243 cells for water. Direct-mapped by
     * exact position, stamped per scan; a collision simply
     * recomputes. The scan's own edits (wet/dry flips, crop
     * stages, a popped crop) never change water or exposure,
     * so a memoised answer stays exact for the whole scan.
     */
    private fun farmlandMoistMemo(x: Int, y: Int, z: Int): Boolean {
        val slot = ((x * 73856093) xor (y * 19349663) xor
            (z * 83492791)) and 127
        if (farmMemoStamp[slot] == farmMemoGen &&
            farmMemoX[slot] == x && farmMemoY[slot] == y &&
            farmMemoZ[slot] == z
        ) {
            return farmMemoVal[slot]
        }
        val moist = farmlandMoist(x, y, z)
        farmMemoStamp[slot] = farmMemoGen
        farmMemoX[slot] = x
        farmMemoY[slot] = y
        farmMemoZ[slot] = z
        farmMemoVal[slot] = moist
        return moist
    }

    private fun dropItemAt(item: Int, x: Int, y: Int, z: Int, count: Int = 1) {
        repeat(count) {
            addDrop(
                obtainDrop(
                    x + 0.5, y + 0.55f, z + 0.5,
                    (rnd.nextFloat() - 0.5f) * 1.8f, 3.4f,
                    (rnd.nextFloat() - 0.5f) * 1.8f, item
                )
            )
        }
    }

    /**
     * Crop growth + farmland moisture. Scans only player edits in loaded
     * chunks (crops/farmland only exist as edits), once a second for
     * moisture and every [Farming.GROWTH_INTERVAL] for growth rolls.
     */
    private fun tickFarming(dt: Float) {
        farmScanTimer += dt
        farmGrowthTimer += dt
        if (farmScanTimer < 1f) return
        farmScanTimer = 0f
        val growNow = farmGrowthTimer >= Farming.GROWTH_INTERVAL
        if (growNow) farmGrowthTimer = 0f
        val w = state.world
        val raining = state.weatherKind == 1
        var changed = false
        // Collect target positions first: world.set below
        // mutates edit maps. Only farmland/crop positions are
        // copied into a reused scratch array (v1.45.0), and
        // since v1.54.0 they come from the world's farm-edit
        // index instead of scanning every player edit in
        // every chunk once a second — a big build taxed
        // every second even with no farm planted. The index
        // holds exactly the cells the old scan matched and
        // unloaded chunks are still skipped; iteration
        // order is the index's own, so growth rolls may
        // land on different crops than the old order gave,
        // probabilities unchanged.
        var targetCount = 0
        synchronized(w.editsLock) {
            for ((key, indices) in w.farmEditsByChunk) {
                val cx = (key shr 32).toInt()
                val cz = key.toInt()
                if (!w.isChunkLoaded(cx, cz)) continue
                for (index in indices) {
                    if ((targetCount + 1) * 3 > farmTargets.size) {
                        farmTargets = farmTargets.copyOf(
                            farmTargets.size * 2
                        )
                    }
                    val at = targetCount * 3
                    farmTargets[at] = cx * World.CHUNK +
                        (index and 15)
                    farmTargets[at + 1] = index shr 8
                    farmTargets[at + 2] = cz * World.CHUNK +
                        ((index shr 4) and 15)
                    targetCount++
                }
            }
        }
        farmMemoGen++
        if (farmMemoGen == Int.MAX_VALUE) {
            farmMemoStamp.fill(0)
            farmMemoGen = 1
        }
        // Rotating slice (v1.83.0): at most
        // MAX_FARM_PER_TICK targets per 1s tick, so
        // a large farm cannot land its whole
        // moisture/growth pass (plus the dirty marks
        // it feeds stream) on one frame. The offset
        // rotates so every target is reached; a farm
        // under the cap finishes in one tick exactly
        // as before.
        val farmSlice = ChunkPipeline.sliceCount(
            targetCount, ChunkPipeline.MAX_FARM_PER_TICK
        )
        val farmStart = if (targetCount > 0) {
            farmOffset % targetCount
        } else {
            0
        }
        farmOffset = farmStart + farmSlice
        for (fi in 0 until farmSlice) {
            val ti = (farmStart + fi) % targetCount
            val x = farmTargets[ti * 3]
            val y = farmTargets[ti * 3 + 1]
            val z = farmTargets[ti * 3 + 2]
            val block = w.get(x, y, z)
            if (Blocks.isFarmland(block)) {
                val want = if (farmlandMoistMemo(x, y, z)) {
                    Blocks.FARMLAND_WET
                } else {
                    Blocks.FARMLAND_DRY
                }
                if (want != block) {
                    w.set(x, y, z, want)
                    markDirtyAt(x, z)
                    changed = true
                }
            } else if (Blocks.isCrop(block)) {
                val below = w.get(x, y - 1, z)
                if (!Blocks.isFarmland(below)) {
                    // Support gone: the crop pops off as its seed.
                    w.set(x, y, z, Blocks.AIR)
                    markDirtyAt(x, z)
                    Farming.seedForCrop(block)?.let { dropItemAt(it, x, y, z) }
                    changed = true
                    continue
                }
                if (!growNow || Farming.isMature(block)) continue
                val moist = below == Blocks.FARMLAND_WET ||
                    farmlandMoistMemo(x, y - 1, z)
                if (Farming.shouldGrow(rnd.nextFloat(), moist, raining)) {
                    val next = Farming.nextStage(block)
                    w.set(x, y, z, next)
                    markDirtyAt(x, z)
                    spawnParticles(x, y, z, next, 8)
                    changed = true
                }
            }
        }
        if (changed) onEdit?.invoke()
    }

    private var digCooldown = 0f

    private fun tickDig(dt: Float, hit: Hit?) {
        if (digCooldown > 0f) digCooldown -= dt
        // Dig button aimed at a cart picks it back up (v1.27.0).
        if (state.digHeld && digCooldown <= 0f && !ride.riding) {
            val cart = aimedCart()
            if (cart != null) {
                val cartDist = sqrt(
                    ((cart.xD - state.pxD) * (cart.xD - state.pxD) +
                        (cart.zD - state.pzD) *
                        (cart.zD - state.pzD)).toFloat()
                )
                if (hit == null || hit.dist >= cartDist - 0.6f) {
                    carts.remove(cart)
                    digCooldown = 0.45f
                    state.digProgress = 0f
                    Breadcrumbs.add("矿车收回")
                    addDrop(
                        obtainDrop(
                            cart.xD, cart.y + 0.4f, cart.zD,
                            0f, 2.6f, 0f, Items.MINECART
                        )
                    )
                    spawnParticles(
                        floor(cart.xD).toInt(), floor(cart.y + 0.4f).toInt(),
                        floor(cart.zD).toInt(), Rail.id(false, false, 0), 12
                    )
                    onBreak?.invoke(Rail.id(false, false, 0))
                    refreshCartSnapshot()
                    onEdit?.invoke()
                    return
                }
            }
        }
        if (!state.digHeld || hit == null || hit.block == Blocks.BEDROCK ||
            digCooldown > 0f
        ) {
            state.digProgress = 0f
            digKey = Long.MIN_VALUE
            return
        }
        val key = ChunkPipeline.cellKey(hit.x, hit.y, hit.z)
        if (key != digKey) {
            digKey = key
            state.digProgress = 0f
        }
        val heldItem = state.hotbar[state.selected.coerceIn(0, state.hotbar.size - 1)]
        val speedMul = Items.digMultiplier(heldItem, hit.block)
        // Creative dig rhythm (v1.25.0): normal frequency by
        // default (0.28s + cracks), instant only if opted in;
        // survival keeps per-block hardness and tool multiplier.
        state.digProgress += if (state.inventory.creative) {
            dt / Perf.creativeDigSeconds(state.digSpeedIndex)
        } else {
            dt * speedMul / Blocks.hardness(hit.block)
        }
        particleTimer -= dt
        if (particleTimer <= 0f) {
            particleTimer = 0.09f
            spawnParticles(hit.x, hit.y, hit.z, hit.block, 3)
            onDigTick?.invoke(hit.block)
        }
        if (state.digProgress >= 1f) {
            editBlock(hit.x, hit.y, hit.z, Blocks.AIR)
            if (Blocks.isBed(hit.block) && hit.block != Blocks.BED) {
                // Digging either half removes the whole bed; the
                // drop below yields one bed item.
                val off = Blocks.bedPartnerOffset(hit.block)
                val px = hit.x + off[0]
                val pz = hit.z + off[1]
                if (Blocks.isBed(state.world.get(px, hit.y, pz))) {
                    editBlock(px, hit.y, pz, Blocks.AIR)
                    markDirtyAt(px, pz)
                }
            }
            if (Blocks.isDoor(hit.block)) {
                val otherY = if (Blocks.isDoorTop(hit.block)) {
                    hit.y - 1
                } else {
                    hit.y + 1
                }
                if (Blocks.isDoor(state.world.get(hit.x, otherY, hit.z))) {
                    editBlock(hit.x, otherY, hit.z, Blocks.AIR)
                }
            }
            if (Blocks.isStarGate(hit.block)) {
                val otherY = if (hit.block == Blocks.STAR_GATE_TOP) {
                    hit.y - 1
                } else {
                    hit.y + 1
                }
                if (Blocks.isStarGate(
                        state.world.get(hit.x, otherY, hit.z)
                    )
                ) {
                    editBlock(hit.x, otherY, hit.z, Blocks.AIR)
                }
            }
            if (Piston.isAny(hit.block)) {
                // Digging any part removes the whole piston; the
                // drop below yields one piston item (v1.26.0).
                val d = Piston.dirOf(hit.block)
                val px = if (Piston.isHead(hit.block)) {
                    hit.x - d[0]
                } else {
                    hit.x + d[0]
                }
                val py = if (Piston.isHead(hit.block)) {
                    hit.y - d[1]
                } else {
                    hit.y + d[1]
                }
                val pz = if (Piston.isHead(hit.block)) {
                    hit.z - d[2]
                } else {
                    hit.z + d[2]
                }
                if (Piston.isAny(state.world.get(px, py, pz))) {
                    editBlock(px, py, pz, Blocks.AIR)
                    markDirtyAt(px, pz)
                }
            }
            markDirtyForLight(hit.x, hit.z, hit.block)
            // Rails (v1.27.0): digging the support pops the rail
            // above off as a drop; neighbours re-orient either way.
            val aboveBlock = state.world.get(hit.x, hit.y + 1, hit.z)
            if (Rail.isRail(aboveBlock) &&
                !Rail.canSupport(state.world.get(hit.x, hit.y, hit.z))
            ) {
                editBlock(hit.x, hit.y + 1, hit.z, Blocks.AIR)
                markDirtyAt(hit.x, hit.z)
                dropItemAt(Rail.itemOf(aboveBlock), hit.x, hit.y + 1, hit.z)
                Breadcrumbs.add("轨道失去支撑掉落")
                reorientRailNeighbours(
                    hit.x, hit.y + 1, hit.z, broadcast = true
                )
            }
            if (Rail.isRail(hit.block)) {
                reorientRailNeighbours(hit.x, hit.y, hit.z, broadcast = true)
            }
            // Carpet / fence gate (v1.36.0): digging the support
            // pops the piece above off as a drop, like rails.
            if (Building.needsSupport(aboveBlock) &&
                !Blocks.isSolid(state.world.get(hit.x, hit.y, hit.z))
            ) {
                editBlock(hit.x, hit.y + 1, hit.z, Blocks.AIR)
                markDirtyAt(hit.x, hit.z)
                dropItemAt(
                    Building.itemOf(aboveBlock),
                    hit.x, hit.y + 1, hit.z
                )
            }
            // Re-evaluate nearby circuits: digging a wire splits
            // one, digging an obstacle lets a powered piston that
            // was blocked finally extend. Empty neighbourhoods
            // return immediately (seed scan only).
            recomputeSignal(hit.x, hit.y, hit.z)
            spawnParticles(hit.x, hit.y, hit.z, hit.block, 26)
            // 熔炼 (v1.34.0): iron ore / sand drop their smelted
            // form directly; 聚宝 extras use the same item.
            // Digging a storage chest (v1.87.0): everything
            // inside drops on the ground, nothing is eaten.
            if (hit.block == Blocks.CHEST ||
                hit.block == Blocks.CHEST_EMPTY
            ) {
                val key = ChestKey(
                    if (state.world.isDimension) 1 else 0,
                    hit.x, hit.y, hit.z
                )
                val inside = synchronized(state.chestLock) {
                    state.chestStore.takeAll(key)
                }
                for (slot in inside) {
                    dropItemAt(
                        slot.item, hit.x, hit.y, hit.z, slot.count
                    )
                }
            }
            val smelted = Enchants.smeltDrop(hit.block, heldItem)
            val dropItem = smelted ?: Drops.yieldFor(hit.block)
            if (dropItem != null) {
                dropItemAt(dropItem, hit.x, hit.y, hit.z)
                // 聚宝 (v1.19.0): every Nth ore/mature-crop dig
                // drops one extra of the same item.
                val fortuneEvery = Enchants.fortuneInterval(heldItem)
                val qualifies = Experience.xpForBlock(hit.block) > 0 ||
                    Farming.isMature(hit.block)
                if (fortuneEvery > 0 && qualifies &&
                    state.fortuneCounter.tick(heldItem, fortuneEvery)
                ) {
                    dropItemAt(dropItem, hit.x, hit.y, hit.z)
                }
                // 熔炼 III: every 3rd smelted drop yields one extra,
                // counted separately from 聚宝.
                val smeltEvery = Enchants.smeltBonusInterval(heldItem)
                if (smelted != null && smeltEvery > 0 &&
                    state.smeltCounter.tick(heldItem, smeltEvery)
                ) {
                    dropItemAt(dropItem, hit.x, hit.y, hit.z)
                }
            }
            // Experience: ores and whole mature crops (v1.19.0).
            gainXp(
                Experience.xpForBlock(hit.block) +
                    if (Farming.isMature(hit.block)) {
                        Experience.XP_HARVEST
                    } else {
                        0
                    }
            )
            // Farming extras: seeds hidden in grass/berry bushes, and
            // the seed back from a mature crop dug up whole.
            Farming.seedDropFor(hit.block, rnd.nextFloat())?.let { item ->
                dropItemAt(item, hit.x, hit.y, hit.z)
            }
            if (Farming.isMature(hit.block)) {
                Farming.seedForCrop(hit.block)?.let { item ->
                    dropItemAt(item, hit.x, hit.y, hit.z)
                }
                if (hit.block == Blocks.BERRY_CROP_3) {
                    dropItemAt(Items.BERRY, hit.x, hit.y, hit.z)
                }
            }
            if (Blocks.isFarmland(hit.block)) {
                val above = state.world.get(hit.x, hit.y + 1, hit.z)
                if (Blocks.isCrop(above)) {
                    editBlock(hit.x, hit.y + 1, hit.z, Blocks.AIR)
                    Farming.seedForCrop(above)?.let { item ->
                        dropItemAt(item, hit.x, hit.y + 1, hit.z)
                    }
                }
            }
            state.digProgress = 0f
            digKey = Long.MIN_VALUE
            digCooldown = Perf.digCooldownSeconds(
                state.digSpeedIndex, state.inventory.creative
            )
            wearHeldTool()
            if (!state.inventory.creative) {
                state.hunger = (state.hunger - Hunger.DIG_COST)
                    .coerceAtLeast(0f)
            }
            queueWaterAround(hit.x, hit.y, hit.z)
            onBreak?.invoke(hit.block)
            onEdit?.invoke()
        }
    }

    // ---- fishing (v1.12.0) ---------------------------------------------
    private inline fun heldItem(): Int =
        state.hotbar[state.selected.coerceIn(0, state.hotbar.size - 1)]

    private fun tickFishing(dt: Float) {
        if (!fishing.active) return
        val dx = fishing.bobberX - state.px
        val dz = fishing.bobberZ - state.pz
        if (Enchants.baseItem(heldItem()) != Items.FISHING_ROD ||
            state.panelKind != 0 ||
            dx * dx + dz * dz > Fishing.MAX_DISTANCE * Fishing.MAX_DISTANCE
        ) {
            fishing.cancel()
            onToast?.invoke("收竿了")
            return
        }
        val wasBiting = fishing.phase == Fishing.Phase.BITING
        val biteStarted = fishing.tick(dt)
        if (biteStarted) {
            spawnParticles(
                floor(fishing.bobberX).toInt(),
                floor(fishing.bobberY).toInt(),
                floor(fishing.bobberZ).toInt(), Blocks.WATER, 18
            )
            onSplash?.invoke()
            onToast?.invoke("鱼咬钩了，快点「放」收竿！")
        } else if (wasBiting && !fishing.active) {
            onToast?.invoke("鱼跑掉了，再抛一竿吧")
        }
        // Gentle ripples around the bobber while waiting.
        fishingSplashTimer -= dt
        if (fishing.active && fishingSplashTimer <= 0f) {
            fishingSplashTimer = 0.7f
            spawnParticles(
                floor(fishing.bobberX).toInt(),
                floor(fishing.bobberY).toInt(),
                floor(fishing.bobberZ).toInt(), Blocks.WATER, 3
            )
        }
    }

    /** Place-button action while holding the fishing rod. */
    private fun fishAction() {
        placeCooldown = 0.45f
        if (fishing.active) {
            when (fishing.reel()) {
                Fishing.Reel.CAUGHT -> {
                    val loot = Fishing.lootFor(rnd.nextFloat())
                    if (!state.inventory.creative) {
                        addPickedUp(loot, 1)
                    }
                    wearHeldTool()
                    spawnParticles(
                        floor(state.pxD).toInt(), floor(state.py + 1f).toInt(),
                        floor(state.pzD).toInt(), Blocks.WATER, 16
                    )
                    onPickup?.invoke(loot)
                    gainXp(Experience.XP_FISH)
                    onToast?.invoke(
                        when (loot) {
                            Items.RAW_FISH ->
                                "钓到一条鲜鱼！用煤矿石可以烤成熟鱼"
                            Blocks.GOLD.toInt() ->
                                "钓到一块金块！河底藏宝"
                            else -> "钓到一颗水晶！河底藏宝"
                        }
                    )
                    onEdit?.invoke()
                }
                Fishing.Reel.TOO_EARLY ->
                    onToast?.invoke("太早了，浮漂下沉时再收竿")
                Fishing.Reel.NONE -> Unit
            }
            return
        }
        if (!state.inventory.creative &&
            state.inventory.count(heldItem()) <= 0
        ) {
            onPlaceDenied?.invoke(Items.FISHING_ROD)
            return
        }
        // March the look ray to the first water cell (the block raycast
        // skips water, so fishing does its own short march).
        state.lookDirInto(lookDirScratch)
        val dir = lookDirScratch
        var t = 0.5f
        while (t <= 10f) {
            val x = state.px + dir[0] * t
            val y = state.eyeY() + dir[1] * t
            val z = state.pz + dir[2] * t
            val bx = floor(x).toInt()
            val by = floor(y).toInt()
            val bz = floor(z).toInt()
            val b = state.world.get(bx, by, bz)
            if (WaterFlow.isWater(b)) {
                // Bobber floats on the highest water cell of the column.
                var topY = by
                while (WaterFlow.isWater(state.world.get(bx, topY + 1, bz))) {
                    topY++
                }
                fishing.cast(
                    bx + 0.5f, topY + 0.92f, bz + 0.5f,
                    rnd.nextFloat(), weather.kind == WeatherSystem.Kind.RAIN
                )
                fishingSplashTimer = 0f
                onSplash?.invoke()
                onToast?.invoke("抛竿了，浮漂下沉时点「放」收竿")
                return
            }
            if (b != Blocks.AIR) break
            t += 0.2f
        }
        onToast?.invoke("把准星对准水面再抛竿")
    }

    /** Red-white bobber + line back to the player (v1.12.0). */
    private fun drawBobber() {
        if (!fishing.active) return
        val bob = sin(fishing.age * 2.6f) * 0.04f
        val cy = fishing.bobberY + bob - fishing.dip()
        // Scratch (v1.43.0): was a fresh FloatList(2048) and
        // line array every frame while fishing.
        val data = bobberData
        data.clear()
        emitBox(
            data, fishing.bobberX, cy - 0.09f, fishing.bobberZ, 0f,
            0f, 0.09f, 0f, 0.09f, 0.09f, 0.09f, 0.82f, 0.16f, 0.20f
        )
        emitBox(
            data, fishing.bobberX, cy + 0.02f, fishing.bobberZ, 0f,
            0f, 0.07f, 0f, 0.07f, 0.07f, 0.07f, 0.96f, 0.96f, 0.96f
        )
        GLES30.glUseProgram(lineProgram)
        drawColoredIndexed(data.arr, 1f, data.size)
        // Line from rod height to the bobber.
        val line = bobberLine
        line[0] = state.px; line[1] = state.eyeY() - 0.25f
        line[2] = state.pz; line[3] = 0.9f
        line[4] = 0.9f; line[5] = 0.9f
        line[6] = fishing.bobberX; line[7] = cy + 0.16f
        line[8] = fishing.bobberZ; line[9] = 0.9f
        line[10] = 0.9f; line[11] = 0.9f
        GLES30.glLineWidth(2f)
        drawColored(line, GLES30.GL_LINES, 0.75f, count = line.size)
    }

    private fun eatFood(item: Int) {
        if (!state.inventory.creative && state.inventory.count(item) <= 0) {
            onPlaceDenied?.invoke(item)
            return
        }
        val after = Hunger.eat(state.hunger, Items.foodValue(item))
        if (after == null) {
            onToast?.invoke("已经吃饱了")
            return
        }
        if (!state.inventory.creative) state.inventory.remove(item, 1)
        state.hunger = after
        onEat?.invoke(item)
        onEdit?.invoke()
    }

    private fun tickPlace(dt: Float, hit: Hit?) {
        placeCooldown -= dt
        if (!state.placeHeld) {
            placeCooldown = min(placeCooldown, 0f)
            return
        }
        if (placeCooldown > 0f) return
        // Riding: the place button dismounts (v1.27.0).
        if (ride.riding) {
            placeCooldown = 0.7f
            dismountCart(hop = false)
            return
        }
        // Aimed at a minecart: ride it (v1.27.0). Holding a
        // minecart aimed at a rail places a new cart instead,
        // handled below, so mounting wins only off-rail aim.
        val aimed = aimedCart()
        if (aimed != null && heldItem() != Items.MINECART) {
            val cartDist = sqrt(
                (aimed.x - state.px) * (aimed.x - state.px) +
                    (aimed.z - state.pz) * (aimed.z - state.pz)
            )
            if (hit == null || hit.dist >= cartDist - 0.6f) {
                placeCooldown = 0.7f
                mountCart(aimed)
                return
            }
        }
        // Aimed at a villager: talk and trade (v1.15.0).
        if (talkToVillager(hit)) return
        // Interactables first (v1.17.0): chest/door/bed must win
        // over eating and the fishing rod, or aiming at a chest with
        // food selected never opens it.
        if (hit != null) {
            if (Signal.isLever(hit.block)) {
                placeCooldown = 0.35f
                Breadcrumbs.add("星辉开关拨动")
                val next = if (hit.block == Blocks.SIGNAL_LEVER_ON) {
                    Blocks.SIGNAL_LEVER
                } else {
                    Blocks.SIGNAL_LEVER_ON
                }
                editBlock(hit.x, hit.y, hit.z, next)
                markDirtyAt(hit.x, hit.z)
                recomputeSignal(hit.x, hit.y, hit.z)
                spawnParticles(hit.x, hit.y, hit.z, next, 8)
                onPlace?.invoke(next)
                onToast?.invoke(
                    if (next == Blocks.SIGNAL_LEVER_ON) {
                        "星辉开关：开"
                    } else {
                        "星辉开关：关"
                    }
                )
                onEdit?.invoke()
                return
            }
            if (Blocks.isDoor(hit.block)) {
                placeCooldown = 0.35f
                val next = Blocks.toggledDoor(hit.block)
                editBlock(hit.x, hit.y, hit.z, next)
                val otherY = if (Blocks.isDoorTop(hit.block)) hit.y - 1 else hit.y + 1
                val other = state.world.get(hit.x, otherY, hit.z)
                if (Blocks.isDoor(other)) {
                    editBlock(hit.x, otherY, hit.z, Blocks.toggledDoor(other))
                }
                markDirtyAt(hit.x, hit.z)
                onPlace?.invoke(next)
                onToast?.invoke(if (Blocks.isDoorOpen(next)) "门开了" else "门关了")
                onEdit?.invoke()
                return
            }
            if (Building.isFenceGate(hit.block)) {
                placeCooldown = 0.35f
                val next = Building.toggledGate(hit.block)
                editBlock(hit.x, hit.y, hit.z, next)
                markDirtyAt(hit.x, hit.z)
                onPlace?.invoke(next)
                onToast?.invoke(
                    if (Building.isGateOpen(next)) {
                        "篱笆门开了"
                    } else {
                        "篱笆门关了"
                    }
                )
                onEdit?.invoke()
                return
            }
            if (hit.block == Blocks.CHEST || hit.block == Blocks.CHEST_EMPTY) {
                // Real storage chest (v1.87.0): open the
                // bag/chest screen. An unopened loot chest
                // seeds its reward into the grid on first
                // open (activity side) and becomes a plain
                // storage chest; the block turns CHEST_EMPTY
                // so the reward never respawns.
                placeCooldown = 0.5f
                val loot = hit.block == Blocks.CHEST
                if (loot) {
                    editBlock(hit.x, hit.y, hit.z, Blocks.CHEST_EMPTY)
                    markDirtyAt(hit.x, hit.z)
                    spawnParticles(hit.x, hit.y, hit.z, Blocks.CHEST, 18)
                    gainXp(Experience.XP_CHEST)
                }
                onOpenChest?.invoke(hit.x, hit.y, hit.z, loot)
                onEdit?.invoke()
                return
            }
            if (Blocks.isBed(hit.block)) {
                placeCooldown = 0.5f
                useBed(hit)
                return
            }
            if (hit.block == Blocks.ENCHANT_TABLE) {
                placeCooldown = 0.5f
                onOpenEnchant?.invoke()
                return
            }
        }
        // Eating: selected food + place button eats one, anywhere.
        val held = state.hotbar[state.selected.coerceIn(0, state.hotbar.size - 1)]
        if (Items.isFood(held)) {
            placeCooldown = 0.45f
            eatFood(held)
            return
        }
        if (Enchants.baseItem(held) == Items.FISHING_ROD) {
            fishAction()
            return
        }
        if (hit == null) return
        // Harvest a berry bush: berries in, plain leaves left behind.
        if (hit.block == Blocks.BERRY_BUSH) {
            placeCooldown = 0.4f
            editBlock(hit.x, hit.y, hit.z, Blocks.LEAVES)
            markDirtyAt(hit.x, hit.z)
            if (!state.inventory.creative) {
                addPickedUp(Items.BERRY, 1)
            }
            spawnParticles(hit.x, hit.y, hit.z, Blocks.BERRY_BUSH, 14)
            onPickup?.invoke(Items.BERRY)
            onEdit?.invoke()
            return
        }
        // Gentle harvest: mature crop + place button, plant stays.
        if (Farming.isMature(hit.block)) {
            placeCooldown = 0.45f
            val yield = Farming.harvestYield(hit.block)
            if (!state.inventory.creative) {
                for ((item, count) in yield) addPickedUp(item, count)
            }
            editBlock(
                hit.x, hit.y, hit.z, Farming.afterHarvest(hit.block)
            )
            markDirtyAt(hit.x, hit.z)
            spawnParticles(hit.x, hit.y, hit.z, hit.block, 16)
            onPlace?.invoke(hit.block)
            gainXp(Experience.XP_HARVEST)
            // Manual build (v6.420.0): no joinToString
            // lambda on the harvest toast, same text.
            val harvestSb = StringBuilder("收获：")
            var harvestFirst = true
            for ((itemId, count) in yield) {
                if (!harvestFirst) harvestSb.append('、')
                harvestFirst = false
                harvestSb.append(Items.name(itemId))
                harvestSb.append('×')
                harvestSb.append(count)
            }
            onToast?.invoke(harvestSb.toString())
            onEdit?.invoke()
            return
        }
        // Hoe: till grass/dirt into farmland.
        if (Items.isHoe(held)) {
            placeCooldown = 0.35f
            if (Blocks.isFarmland(hit.block)) {
                onToast?.invoke("这块地已经耕好了")
                return
            }
            if (!Farming.canTill(hit.block) ||
                state.world.get(hit.x, hit.y + 1, hit.z) != Blocks.AIR
            ) {
                onToast?.invoke("锄头只能耕草方块和泥土，上面还要空着")
                return
            }
            val moist = farmlandMoist(hit.x, hit.y, hit.z)
            editBlock(
                hit.x, hit.y, hit.z,
                if (moist) Blocks.FARMLAND_WET else Blocks.FARMLAND_DRY
            )
            markDirtyAt(hit.x, hit.z)
            spawnParticles(hit.x, hit.y, hit.z, Blocks.FARMLAND_DRY, 14)
            wearHeldTool()
            onPlace?.invoke(Blocks.FARMLAND_DRY)
            onToast?.invoke(
                if (moist) "耕好地了，土是湿的，长得快" else "耕好地了，靠近水会更湿润"
            )
            onEdit?.invoke()
            return
        }
        // Seeds: plant on top of farmland.
        if (Farming.isSeed(held)) {
            placeCooldown = 0.35f
            if (!Blocks.isFarmland(hit.block) || hit.ny != 1 ||
                state.world.get(hit.x, hit.y + 1, hit.z) != Blocks.AIR
            ) {
                onToast?.invoke("种子要种在耕地上面，先用锄头耕地")
                return
            }
            if (!state.inventory.creative &&
                state.inventory.count(held) <= 0
            ) {
                onPlaceDenied?.invoke(held)
                return
            }
            val crop = Farming.cropForSeed(held) ?: return
            if (!state.inventory.creative) state.inventory.remove(held, 1)
            editBlock(hit.x, hit.y + 1, hit.z, crop)
            markDirtyAt(hit.x, hit.z)
            spawnParticles(hit.x, hit.y + 1, hit.z, crop, 10)
            onPlace?.invoke(crop)
            onToast?.invoke("种下" + Items.name(held) + "，等它长大")
            onEdit?.invoke()
            return
        }
        // Minecart item: place a cart on the aimed rail (v1.27.0).
        if (held == Items.MINECART) {
            placeCooldown = 0.45f
            if (!Rail.isRail(hit.block)) {
                onToast?.invoke("矿车要放在轨道上，先铺轨道")
                return
            }
            if (carts.size >= Rail.MAX_CARTS) {
                onToast?.invoke(
                    "矿车太多了（最多 " + Rail.MAX_CARTS + " 辆），先收回一辆"
                )
                return
            }
            val cartX = hit.x + 0.5f
            val cartZ = hit.z + 0.5f
            val occupied = carts.any { c ->
                c.dimension == state.world.dimension &&
                    (c.x - cartX) * (c.x - cartX) +
                    (c.z - cartZ) * (c.z - cartZ) < 0.8f * 0.8f &&
                    abs(c.y - hit.y) < 1.5f
            }
            if (occupied) {
                onToast?.invoke("这格轨道上已经有矿车了")
                return
            }
            if (!state.inventory.consumeForPlace(held)) {
                onPlaceDenied?.invoke(held)
                return
            }
            val cart = Rail.Minecart(
                nextCartId++, cartX,
                hit.y + Rail.heightInCell(
                    Rail.shapeOf(hit.block), hit.x, hit.z, cartX, cartZ
                ),
                cartZ, dimension = state.world.dimension
            )
            state.lookDirInto(lookDirScratch)
            val look = lookDirScratch
            val lookLen = sqrt(look[0] * look[0] + look[2] * look[2])
            if (lookLen > 0.01f) {
                cart.headingX = look[0] / lookLen
                cart.headingZ = look[2] / lookLen
                cart.facing = kotlin.math.atan2(
                    cart.headingX, cart.headingZ
                )
            }
            carts.add(cart)
            Breadcrumbs.add("矿车放下")
            spawnParticles(hit.x, hit.y, hit.z, hit.block, 10)
            onPlace?.invoke(hit.block)
            onToast?.invoke("矿车放好了，点它乘坐，走过去撞它也能推着走")
            refreshCartSnapshot()
            onEdit?.invoke()
            return
        }
        val x = hit.x + hit.nx
        val y = hit.y + hit.ny
        val z = hit.z + hit.nz
        val existing = state.world.get(x, y, z)
        if (existing != Blocks.AIR && !Fluid.isFluid(existing)) return
        val item = state.hotbar[state.selected.coerceIn(0, state.hotbar.size - 1)]
        // Tools/sticks/food are not placeable; placeable blocks
        // above id 100 (cherry leaves, bamboo, pistons) are.
        if (item > 100 && !Blocks.isPlaceable(item) &&
            item != Items.PISTON && item != Items.STICKY_PISTON &&
            item != Items.RAIL && item != Items.POWERED_RAIL &&
            !Building.isBuildingItem(item)
        ) {
            placeCooldown = 0.35f
            onPlaceDenied?.invoke(item)
            return
        }
        val facing = Blocks.facingFromYaw(state.yaw)
        val block = when {
            item == Items.PISTON || item == Items.STICKY_PISTON ->
                Piston.id(
                    item == Items.STICKY_PISTON, false, false,
                    Piston.facingFromLook(state.yaw, state.pitch)
                )
            item == Items.RAIL || item == Items.POWERED_RAIL ->
                Rail.id(
                    item == Items.POWERED_RAIL, false,
                    Rail.desiredShape(
                        railNeighborDy(x, y, z), -1,
                        if (facing == 1 || facing == 3) 1 else 0
                    )
                )
            item == Blocks.STAIRS ->
                Blocks.stairsId(false, facing)
            item == Blocks.STONE_STAIRS ->
                Blocks.stairsId(true, facing)
            item == Blocks.DOOR_CLOSED ->
                Blocks.doorId(false, false, facing)
            item == Blocks.BED -> Blocks.bedFootId(facing)
            Building.isBuildingItem(item) ->
                Building.placedId(item, facing)
            else -> item
        }
        // Two-block bed: head cell in front must be free.
        var bedHeadX = x
        var bedHeadZ = z
        if (Blocks.isBedFoot(block)) {
            val off = Blocks.bedPartnerOffset(block)
            bedHeadX = x + off[0]
            bedHeadZ = z + off[1]
            val headExisting = state.world.get(bedHeadX, y, bedHeadZ)
            if (headExisting != Blocks.AIR &&
                headExisting != Blocks.WATER
            ) {
                placeCooldown = 0.35f
                onToast?.invoke("床要两格长，前面被挡住了")
                return
            }
        }
        if (Blocks.isDoor(block)) {
            val above = state.world.get(x, y + 1, z)
            if (above != Blocks.AIR && above != Blocks.WATER) {
                placeCooldown = 0.35f
                onToast?.invoke("门要两格高，上面被挡住了")
                return
            }
        }
        if (block == Blocks.STAR_GATE) {
            val above = state.world.get(x, y + 1, z)
            if (above != Blocks.AIR && above != Blocks.WATER) {
                placeCooldown = 0.35f
                onToast?.invoke("星门要两格高，上面被挡住了")
                return
            }
        }
        if (Rail.isRail(block) &&
            !Rail.canSupport(state.world.get(x, y - 1, z))
        ) {
            placeCooldown = 0.35f
            onToast?.invoke("轨道下面要有固体方块支撑")
            return
        }
        if (Building.needsSupport(block) &&
            !Blocks.isSolid(state.world.get(x, y - 1, z))
        ) {
            placeCooldown = 0.35f
            onToast?.invoke(
                Building.nameOf(block) + "下面要有固体方块支撑"
            )
            return
        }
        if (!state.inventory.canPlace(item)) {
            placeCooldown = 0.35f
            onPlaceDenied?.invoke(item)
            return
        }
        // Do not place a solid block inside the player.
        if (Blocks.isSolid(block) && block != Blocks.TORCH &&
            !Building.isCarpet(block)
        ) {
            val overlapX = x + 1 > state.px - 0.3f && x < state.px + 0.3f
            val overlapY = y + 1 > state.py && y < state.py + 1.8f
            val overlapZ = z + 1 > state.pz - 0.3f && z < state.pz + 0.3f
            if (overlapX && overlapY && overlapZ) return
        }
        if (!state.inventory.consumeForPlace(item)) {
            placeCooldown = 0.35f
            onPlaceDenied?.invoke(item)
            return
        }
        editBlock(x, y, z, block)
        if (Blocks.isBedFoot(block)) {
            editBlock(
                bedHeadX, y, bedHeadZ,
                Blocks.bedHeadId(Blocks.bedFacing(block))
            )
            markDirtyAt(bedHeadX, bedHeadZ)
        }
        if (Blocks.isDoor(block)) {
            editBlock(
                x, y + 1, z,
                Blocks.doorId(false, true, Blocks.facingOf(block))
            )
        }
        if (block == Blocks.STAR_GATE) {
            editBlock(x, y + 1, z, Blocks.STAR_GATE_TOP)
            onToast?.invoke("星门已开启，走进去试试")
        }
        markDirtyForLight(x, z, block)
        if (Piston.isPiston(block)) {
            onToast?.invoke(
                Piston.nameOf(block) + "朝" +
                    Piston.facingName(Piston.facingOf(block)) +
                    "推，接星辉线通电伸出"
            )
        }
        if (Rail.isRail(block)) {
            Breadcrumbs.add("轨道放下")
            reorientRailNeighbours(x, y, z, broadcast = true)
        }
        if (Signal.isSignalBlock(block)) recomputeSignal(x, y, z)
        queueWaterAround(x, y, z)
        placeCooldown = 0.22f
        onPlace?.invoke(block)
        onEdit?.invoke()
    }

    private fun collides(): Boolean {
        // Player box hoisted (v1.41.0): the bounds were
        // recomputed for every cell and every shape box, and
        // the fence/gate top override was re-decided per box
        // (a table has seven). Same tests, value for value.
        val px0 = state.pxD - 0.3
        val px1 = state.pxD + 0.3
        val py0 = state.py
        val py1 = state.py + 1.8f
        val pz0 = state.pzD - 0.3
        val pz1 = state.pzD + 0.3
        val minX = kotlin.math.floor(px0).toInt()
        val maxX = kotlin.math.floor(px1).toInt()
        val minY = floor(py0).toInt()
        val maxY = floor(py1).toInt()
        val minZ = kotlin.math.floor(pz0).toInt()
        val maxZ = kotlin.math.floor(pz1).toInt()
        for (y in minY..maxY) for (z in minZ..maxZ) for (x in minX..maxX) {
            val b = state.world.get(x, y, z)
            if (!Blocks.isSolid(b)) continue
            if (Blocks.isShape(b)) {
                // Shape blocks collide by their boxes (slab half height,
                // fence posts/rails, door panel); fence tops at 1.5.
                // Tall barriers (v1.43.0): one predicate in
                // Blocks; the inline list here missed the
                // v1.42 mossy/brick walls, so they could be
                // jumped (shape top 1.0 < jump apex ~1.25)
                // while the stone wall could not.
                val topOverride = if (Blocks.isTallBarrier(b)) {
                    y + Blocks.collisionHeight(b)
                } else {
                    Float.NaN
                }
                for (box in Blocks.shapeBoxes(b)) {
                    val top = if (topOverride.isNaN()) {
                        y + box[4]
                    } else {
                        topOverride
                    }
                    val overlapX = x + box[3] > px0.toFloat() &&
                        x + box[0] < px1.toFloat()
                    val overlapY = top > py0 &&
                        y + box[1] < py1
                    val overlapZ = z + box[5] > pz0.toFloat() &&
                        z + box[2] < pz1.toFloat()
                    if (overlapX && overlapY && overlapZ) return true
                }
                continue
            }
            val overlapX = x + 1 > px0 && x < px1
            val overlapY = y + 1 > py0 && y < py1
            val overlapZ = z + 1 > pz0 && z < pz1
            if (overlapX && overlapY && overlapZ) return true
        }
        return false
    }

    private fun moveAxis(axis: Int, delta: Float, inWater: Boolean) {
        if (delta == 0f) return
        val steps = max(1, (abs(delta) / 0.2f).toInt() + 1)
        val step = delta / steps
        repeat(steps) {
            when (axis) {
                0 -> state.pxD += step.toDouble()
                1 -> state.py += step
                else -> state.pzD += step.toDouble()
            }
            if (collides()) {
                // Half-step assist: walk up slabs and stairs smoothly.
                if (axis != 1 && state.onGround && !state.fly) {
                    val savedY = state.py
                    state.py = savedY + 0.51f
                    if (!collides()) return@repeat
                    state.py = savedY
                }
                // Step-up assist: climb a 1-block ledge when swimming
                // against a shore or holding jump against a block.
                if (axis != 1 && !state.downHeld && (inWater || state.jumpHeld || state.fly)) {
                    val savedY = state.py
                    val targetTop = floor(state.py) + 1.01f
                    // On land the assist may only reach about one block
                    // above the jump start, so a two-block wall stays a
                    // wall even at the jump apex (v1.9.0).
                    val allowed = state.fly || inWater ||
                        Movement.canStepUp(targetTop, jumpStartY)
                    state.py = targetTop
                    if (allowed && !collides()) {
                        if (inWater && state.jumpHeld) state.vy = max(state.vy, 2.2f)
                        return@repeat
                    }
                    state.py = savedY
                }
                when (axis) {
                    0 -> state.pxD -= step.toDouble()
                    1 -> {
                        state.py -= step
                        if (step < 0) state.onGround = true
                        state.vy = 0f
                    }
                    else -> state.pzD -= step.toDouble()
                }
                return
            }
        }
        state.py = state.py.coerceIn(0.5f, World.HEIGHT + 64f)
    }

    // ---- fluid flow (v3.7.0 unified engine) ------------------------------
    // Bounded active-set simulation: digging or placing near
    // fluid wakes the fluid cells around the edit; each fluid
    // then ticks on its own clock (water fast, lava slow)
    // with its own per-tick cell budget and per-event
    // creation budget. Changed cells wake their six
    // neighbours, so flow crosses chunk borders by plain
    // coordinates and markDirtyAt remeshes both sides.
    // Still lakes and lava pools are never queued and cost
    // nothing.

    private inline fun flowKey(x: Int, y: Int, z: Int): Long =
        ChunkPipeline.cellKey(x, y, z)

    // Packed flow queue (v6.197.0): queues hold the
    // cellKey Long instead of an IntArray per cell.
    // 25-bit x/z sign-extend back; y is 9 bits.
    private inline fun flowKeyX(key: Long): Int =
        ((key shr 34).toInt() shl 7) shr 7

    private inline fun flowKeyZ(key: Long): Int =
        (((key shr 9) and 0x1FFFFFFL).toInt() shl 7) shr 7

    private inline fun flowKeyY(key: Long): Int =
        (key and 0x1FFL).toInt()

    /** Queue a cell on its fluid's active set (no-op if dry). */
    private fun enqueueFlow(x: Int, y: Int, z: Int) {
        // Packed-key range (v6.197.0): past the 25-bit
        // x/z span the key wraps, so a far remote edit
        // could wake flow at the wrapped cell. Legal
        // play sits inside the +/-10M player clamp.
        if ((x < -16777216 || x > 16777215) ||
            (z < -16777216 || z > 16777215)
        ) {
            return
        }
        when (Fluid.kindOf(state.world.get(x, y, z))) {
            Fluid.Kind.WATER -> {
                if (flowQueue.size >=
                    ChunkPipeline.MAX_FLOW_QUEUE
                ) {
                    return
                }
                val key = flowKey(x, y, z)
                if (flowQueued.add(key)) {
                    flowQueue.addLast(key)
                }
            }
            Fluid.Kind.LAVA -> {
                if (lavaQueue.size >=
                    ChunkPipeline.MAX_FLOW_QUEUE
                ) {
                    return
                }
                val key = flowKey(x, y, z)
                if (lavaQueued.add(key)) {
                    lavaQueue.addLast(key)
                }
            }
            null -> Unit
        }
    }

    private fun queueWaterAround(x: Int, y: Int, z: Int) {
        // Wider trigger (v1.24.0, now both fluids): digging
        // a shore, placing into fluid, breaking a waterfall
        // source or breaching a lava pool all wake the
        // fluid, with budgets big enough to form a real
        // stream yet capped so flow can never flood the
        // frame or the save.
        flowBudget = max(
            flowBudget, Fluid.eventBudget(Fluid.Kind.WATER)
        )
        lavaBudget = max(
            lavaBudget, Fluid.eventBudget(Fluid.Kind.LAVA)
        )
        for (dy in -2..2) for (dx in -2..2) for (dz in -2..2) {
            if (dx * dx + dy * dy + dz * dz > 6) continue
            enqueueFlow(x + dx, y + dy, z + dz)
        }
    }

    private val pendingFlowWake = ArrayDeque<Long>()

    /**
     * One fluid's tick: at most [Fluid.tickCells] active
     * cells step; creation of new fluid cells draws on the
     * event budget, while retreat, levelling and
     * solidifying always run so a rebuilt dam drains and
     * water on lava always sets. Returns the remaining
     * budget.
     */
    private fun tickFluidQueue(
        kind: Fluid.Kind,
        queue: ArrayDeque<Long>,
        queued: HashSet<Long>,
        budgetIn: Int
    ): Int {
        var budget = budgetIn
        var processed = 0
        val cap = Fluid.tickCells(kind)
        while (queue.isNotEmpty() && processed < cap) {
            val pos = queue.removeFirst()
            queued.remove(pos)
            processed++
            val x = flowKeyX(pos)
            val y = flowKeyY(pos)
            val z = flowKeyZ(pos)
            if (Fluid.kindOf(state.world.get(x, y, z)) != kind) {
                // Cell changed fluid since it was queued:
                // hand it to the other active set.
                enqueueFlow(x, y, z)
                continue
            }
            val changeCount = Fluid.stepInto(
                x, y, z,
                { gx, gy, gz -> state.world.get(gx, gy, gz) },
                fluidChangeScratch
            )
            for (ci in 0 until changeCount) {
                val co = ci * 4
                val cx = fluidChangeScratch[co]
                val cy = fluidChangeScratch[co + 1]
                val cz = fluidChangeScratch[co + 2]
                val newBlock = fluidChangeScratch[co + 3]
                val old = state.world.get(cx, cy, cz)
                if (old == newBlock) continue
                val creating = Fluid.isFluid(newBlock) &&
                    Fluid.kindOf(old) != Fluid.kindOf(newBlock)
                if (creating) {
                    if (budget <= 0) continue
                    budget--
                }
                // Through editBlock so flow syncs to LAN guests.
                editBlock(cx, cy, cz, newBlock)
                markDirtyAt(cx, cz)
                onEdit?.invoke()
                // Wake the changed cell and its neighbours
                // so the stream keeps spreading / retreating
                // step by step, across chunk borders too.
                enqueueFlow(cx, cy, cz)
                enqueueFlow(cx + 1, cy, cz)
                enqueueFlow(cx - 1, cy, cz)
                enqueueFlow(cx, cy + 1, cz)
                enqueueFlow(cx, cy - 1, cz)
                enqueueFlow(cx, cy, cz + 1)
                enqueueFlow(cx, cy, cz - 1)
            }
        }
        return budget
    }

    private fun tickWaterFlow(dt: Float) {
        // Wake cap (v1.84.0): up to 256 remote edits
        // queue wakes per tick and all of them used
        // to scan in this same tick (about 81 world
        // reads each, model 20736 reads in a frame).
        // At most MAX_FLOW_WAKE_PER_TICK process now;
        // the rest stay queued in order, none lost.
        var wakes = 0
        while (wakes <
            ChunkPipeline.MAX_FLOW_WAKE_PER_TICK
        ) {
            val p = pendingFlowWake.removeFirstOrNull()
                ?: break
            wakes++
            queueWaterAround(
                flowKeyX(p), flowKeyY(p), flowKeyZ(p)
            )
        }
        if (flowQueue.isNotEmpty()) {
            flowTimer -= dt
            if (flowTimer <= 0f) {
                flowTimer = Fluid.tickSeconds(Fluid.Kind.WATER)
                flowBudget = tickFluidQueue(
                    Fluid.Kind.WATER, flowQueue, flowQueued,
                    flowBudget
                )
                if (flowQueue.isEmpty()) flowBudget = 0
            }
        }
        if (lavaQueue.isNotEmpty()) {
            lavaFlowTimer -= dt
            if (lavaFlowTimer <= 0f) {
                lavaFlowTimer = Fluid.tickSeconds(Fluid.Kind.LAVA)
                lavaBudget = tickFluidQueue(
                    Fluid.Kind.LAVA, lavaQueue, lavaQueued,
                    lavaBudget
                )
                if (lavaQueue.isEmpty()) lavaBudget = 0
            }
        }
    }

    // ---- dropped items -----------------------------------------------------

    /** Capped drop list (v1.14.0): full = oldest drop is replaced. */
    private fun addDrop(drop: DropItem) {
        if (drops.size >= ChunkPipeline.MAX_DROPS) {
            var oldest = 0
            val dropCount = drops.size
            var i = 0
            while (i < dropCount) {
                if (drops[i].age > drops[oldest].age) oldest = i
                i++
            }
            recycleDrop(drops.removeAt(oldest))
        }
        drops.add(drop)
    }

    /**
     * Pickup landing (v6.81.0 classic scan): same-item
     * hotbar stack first, then first empty hotbar slot,
     * else storage only. Total count always grows.
     */
    // Reused pickup scratch (v6.133.0): no mapped
    // list per pickup while the magnet vacuums.
    private val pickupSlotCounts = IntArray(16)

    private fun addPickedUp(item: Int, count: Int) {
        if (item <= 0 || count <= 0) return
        val hotbarCount = state.hotbar.size
        var s = 0
        while (s < hotbarCount) {
            if (s < pickupSlotCounts.size) {
                pickupSlotCounts[s] = BagSlots.slotCount(
                    state.hotbar, s,
                    state.inventory.count(state.hotbar[s])
                )
            }
            s++
        }
        val slot = BagSlots.pickupSlotArray(
            state.hotbar, item, state.inventory.count(item),
            pickupSlotCounts
        )
        state.inventory.add(item, count)
        // Render bounds hoist (v6.302.0): direct
        // size check, no indices range per pickup.
        if (slot >= 0 && slot < state.hotbar.size &&
            state.hotbar[slot] != item
        ) {
            val next = state.hotbar.toMutableList()
            next[slot] = item
            state.hotbar = next
        }
    }

    private fun tickDrops(dt: Float) {
        // Frame hoist (v6.228.0): player pos, despawn
        // square and dt terms once, not per drop.
        val pxD = state.pxD
        val pzD = state.pzD
        val eyeY = state.py + 0.9f
        val despawn = ChunkPipeline.DROP_DESPAWN_DIST
        val despawnSq = despawn * despawn
        val dtD = dt.toDouble()
        val gravDt = 18f * dt
        val it = drops.iterator()
        while (it.hasNext()) {
            val d = it.next()
            d.age += dt
            if (d.age > 240f) { it.remove(); recycleDrop(d); continue }
            // Left far behind by fast flight: despawn instead of
            // accumulating for the whole session (v1.14.0).
            // Double subtraction (v6.123.0): Float
            // px-d.x quantizes to whole blocks near
            // 10M, breaking the 3.4-block magnet and
            // 0.95-block pickup radii.
            val farX = (pxD - d.xD).toFloat()
            val farZ = (pzD - d.zD).toFloat()
            if (farX * farX + farZ * farZ > despawnSq) {
                it.remove()
                recycleDrop(d)
                continue
            }
            val dx = farX
            val dy = eyeY - d.y
            val dz = farZ
            // Squared gate (v1.39.0): most drops sit outside
            // magnet/pickup range and never need the root.
            val distSq = dx * dx + dy * dy + dz * dz
            val dist = if (distSq < 3.4f * 3.4f) {
                kotlin.math.sqrt(distSq)
            } else {
                Float.MAX_VALUE
            }
            // Resting sleep (v6.130.0): landed and still,
            // ground checked fresh, outside magnet range:
            // skip gravity + world lookup this frame.
            val resting = dist >= 3.4f && Perf.dropResting(
                d.vx, d.vy, d.vz, d.age, d.restCheckedAge
            )
            if (!resting && d.age > 0.35f && dist < 3.4f) {
                // Magnet: accelerate toward the player, faster as it nears.
                val pull = 14f + (3.4f - dist) * 16f
                if (dist > 0.001f) {
                    d.vx += dx / dist * pull * dt
                    d.vy += dy / dist * pull * dt
                    d.vz += dz / dist * pull * dt
                }
                d.vx *= 0.86f; d.vy *= 0.86f; d.vz *= 0.86f
            } else if (!resting) {
                d.vy -= gravDt
                d.vx *= 0.98f; d.vz *= 0.98f
            }
            if (!resting) {
                d.xD += d.vx * dtD
                d.y += d.vy * dt
                d.zD += d.vz * dtD
                // Rest on top of solid blocks, little bounce.
                val below = state.world.get(
                    floor(d.xD).toInt(),
                    floor(d.y - 0.22f).toInt(),
                    floor(d.zD).toInt()
                )
                if (Blocks.isSolid(below) && d.vy < 0f) {
                    d.y = floor(d.y - 0.22f) + 1.22f
                    d.vy = if (d.vy < -2.5f) {
                        -d.vy * 0.32f
                    } else {
                        0f
                    }
                    d.vx *= 0.7f; d.vz *= 0.7f
                    if (d.vy == 0f) d.restCheckedAge = d.age
                } else if (Blocks.isSolid(below) &&
                    d.vy == 0f
                ) {
                    // Periodic recheck still grounded.
                    d.restCheckedAge = d.age
                }
            }
            if (d.age > 0.3f && dist < 0.95f) {
                addPickedUp(d.item, d.count)
                onPickup?.invoke(d.item)
                it.remove()
                recycleDrop(d)
            }
        }
    }

    private fun drawDrops() {
        if (drops.isEmpty()) return
        // 3D mini-cubes (v1.9.0): block drops show their real top/side
        // textures, everything rotates and bobs, and a soft shadow on
        // the ground makes each drop easy to spot and judge.
        val shadowData = dropData
        shadowData.clear()
        val cubeData = dropCubeData
        cubeData.clear()
        val colorData = dropColorData
        colorData.clear()
        // Count hoist (v6.230.0): no indices range.
        val dropCount = drops.size
        var di = 0
        while (di < dropCount) {
            val d = drops[di]
            di++
            val bob = sin(d.age * 3.4f) * 0.06f
            val cy = d.y + bob
            // Relative to render origin (v1.81.0):
            // Double subtraction keeps sub-block
            // precision at 10M; draws below use
            // uOrigin=0 variants.
            val rx = (d.xD - originX).toFloat()
            val rz = (d.zD - originZ).toFloat()
            if (!entityVisible(rx, d.y, rz)) continue
            // Ground shadow (scan down through loaded
            // blocks only), cached per drop (v6.127.0):
            // same cell/start height and a fresh cache
            // skip the up-to-nine world lookups; crossing
            // a cell, falling a block, or 0.25s of age
            // rescans, so digging the block away still
            // moves the shadow promptly.
            val startY = floor(d.y).toInt()
            val dropCellX = floor(d.xD).toInt()
            val dropCellZ = floor(d.zD).toInt()
            if (Perf.dropShadowStale(
                    dropCellX, dropCellZ, startY,
                    d.shadowCellX, d.shadowCellZ,
                    d.shadowStartY, d.age, d.shadowAtAge
                )
            ) {
                var scanned = -1f
                for (yy in startY downTo max(0, startY - 8)) {
                    val b = state.world.get(
                        dropCellX, yy, dropCellZ
                    )
                    if (Blocks.isSolid(b)) {
                        scanned = yy +
                            Blocks.collisionHeight(b)
                        break
                    }
                }
                d.shadowCellX = dropCellX
                d.shadowCellZ = dropCellZ
                d.shadowStartY = startY
                d.shadowGroundY = scanned
                d.shadowAtAge = d.age
            }
            val groundY = d.shadowGroundY
            if (groundY >= 0f) {
                val heightAbove = (cy - groundY).coerceIn(0f, 3f)
                val radius = 0.30f - heightAbove * 0.05f
                val shade = 0.08f
                val shadowY = groundY + 0.02f
                // Static unit-circle table (v1.39.0): was 24
                // trig calls per drop per frame. Bulk write
                // (v1.62.0): 216 floats through add() paid a
                // bounds check and size update each; ensure
                // once and write the array directly, exactly
                // as emitBox does. Same values, same order.
                shadowData.ensure(12 * 18)
                val sArr = shadowData.arr
                var sAt = shadowData.size
                for (seg in 0 until 12) {
                    sArr[sAt++] = rx; sArr[sAt++] = shadowY
                    sArr[sAt++] = rz
                    sArr[sAt++] = shade; sArr[sAt++] = shade
                    sArr[sAt++] = shade
                    sArr[sAt++] =
                        rx + Perf.SHADOW_COS[seg] * radius
                    sArr[sAt++] = shadowY
                    sArr[sAt++] =
                        rz + Perf.SHADOW_SIN[seg] * radius
                    sArr[sAt++] = shade; sArr[sAt++] = shade
                    sArr[sAt++] = shade
                    sArr[sAt++] =
                        rx + Perf.SHADOW_COS[seg + 1] * radius
                    sArr[sAt++] = shadowY
                    sArr[sAt++] =
                        rz + Perf.SHADOW_SIN[seg + 1] * radius
                    sArr[sAt++] = shade; sArr[sAt++] = shade
                    sArr[sAt++] = shade
                }
                shadowData.size = sAt
            }
            val angle = d.age * 2.2f + d.item * 0.7f
            if ((d.item >= 1 && d.item <= 127) && !Items.isTool(d.item) &&
                d.item < 100
            ) {
                // Textured mini block.
                val block = d.item
                val half = 0.21f
                val cosA = cos(angle)
                val sinA = sin(angle)
                // Bulk write (v1.62.0): 216 floats through
                // add() per drop per frame; ensure once and
                // write directly. Same values, same order.
                cubeData.ensure(6 * 6 * 6)
                val cArr = cubeData.arr
                var cAt = cubeData.size
                for (dir in 0..5) {
                    val tile = Textures.tileFor(block, dir)
                    Textures.uvInto(tile, dropUvScratch)
                    val uv = dropUvScratch
                    val shade = SHADES[dir]
                    val corners = FACES[dir]
                    for (i in BOX_ORDER) {
                        val c = corners[i]
                        val lx = (c[0] - 0.5f) * half * 2f
                        val ly = (c[1] - 0.5f) * half * 2f
                        val lz = (c[2] - 0.5f) * half * 2f
                        cArr[cAt++] = rx + lx * cosA + lz * sinA
                        cArr[cAt++] = cy + ly
                        cArr[cAt++] = rz - lx * sinA + lz * cosA
                        cArr[cAt++] =
                            if (i == 0 || i == 3) uv[0] else uv[2]
                        cArr[cAt++] = if (i < 2) uv[3] else uv[1]
                        cArr[cAt++] = shade
                    }
                }
                cubeData.size = cAt
            } else {
                // Coloured mini cube for tools/food/seeds.
                val c = Items.color(d.item)
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                emitBox(
                    colorData, rx, cy - 0.19f, rz, angle,
                    0f, 0.19f, 0f, 0.19f, 0.19f, 0.19f, r, g, b
                )
            }
        }
        // Shadows first (translucent), then colour cubes, then blocks.
        GLES30.glUseProgram(lineProgram)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        GLES30.glUniformMatrix4fv(lineUMvp, 1, false, mvp, 0)
        GLES30.glUniform3f(lineUOrigin, 0f, 0f, 0f)
        drawColored(
            shadowData.arr, GLES30.GL_TRIANGLES, 0.34f,
            keepMvp = true, count = shadowData.size
        )
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
        if (colorData.size > 0) {
            drawColoredIndexed(colorData.arr, 1f, colorData.size, relative = true)
        }
        if (cubeData.size > 0) {
            GLES30.glUseProgram(program)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
            GLES30.glUniform1i(uTex, 0)
            GLES30.glUniform1f(uOpaqueFallback, 0f)
            lastFallbackFar = 0f
            GLES30.glUniformMatrix4fv(uMvp, 1, false, mvp, 0)
            GLES30.glUniform3f(uOrigin, 0f, 0f, 0f)
            val buf = directBuffer(cubeData.size)
            buf.put(cubeData.arr, 0, cubeData.size).position(0)
            GLES30.glEnableVertexAttribArray(aPosLoc)
            GLES30.glVertexAttribPointer(
                aPosLoc, 3, GLES30.GL_FLOAT, false, 24, buf
            )
            buf.position(3)
            GLES30.glEnableVertexAttribArray(aUvLoc)
            GLES30.glVertexAttribPointer(
                aUvLoc, 2, GLES30.GL_FLOAT, false, 24, buf
            )
            buf.position(5)
            GLES30.glEnableVertexAttribArray(aShadeLoc)
            GLES30.glVertexAttribPointer(
                aShadeLoc, 1, GLES30.GL_FLOAT, false, 24, buf
            )
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, cubeData.size / 6)
            GLES30.glDisableVertexAttribArray(aPosLoc)
            GLES30.glDisableVertexAttribArray(aUvLoc)
            GLES30.glDisableVertexAttribArray(aShadeLoc)
        }
    }

    // ---- particles -------------------------------------------------------

    /**
     * Falling leaves (v6.6.0): probe a few random
     * canopy cells near the player; leaf blocks shed
     * slow swaying particles in their own colour.
     * Bounded probes, pool-capped, no per-frame scan.
     */
    private fun shedLeaves() {
        if (!TemplateIsolation.ecologyFx(state.world)) return
        if (particles.size >=
            ChunkPipeline.MAX_PARTICLES - 8
        ) {
            return
        }
        val px = floor(state.pxD).toInt()
        val py = floor(state.py).toInt()
        val pz = floor(state.pzD).toInt()
        repeat(3) {
            val x = px + rnd.nextInt(
                Plants.SHED_RADIUS * 2 + 1
            ) - Plants.SHED_RADIUS
            val z = pz + rnd.nextInt(
                Plants.SHED_RADIUS * 2 + 1
            ) - Plants.SHED_RADIUS
            val y = py + 3 + rnd.nextInt(9)
            val block = state.world.get(x, y, z)
            if (!Plants.shedsLeaves(block)) return@repeat
            val c = Plants.leafParticleColor(block)
            particles.add(
                obtainParticle(
                    x + 0.5, y.toFloat(), z + 0.5,
                    0f, -Plants.SHED_FALL_SPEED, 0f,
                    3.5f + rnd.nextFloat() * 2.5f,
                    ((c shr 16) and 0xFF) / 255f,
                    ((c shr 8) and 0xFF) / 255f,
                    (c and 0xFF) / 255f,
                    grav = 0f, sway = Plants.SHED_SWAY
                )
            )
        }
    }

    private fun spawnParticles(bx: Int, by: Int, bz: Int, block: Int, count: Int) {
        val c = Blocks.color(block)
        val r = ((c shr 16) and 0xFF) / 255f
        val g = ((c shr 8) and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        repeat(count) {
            if (particles.size >= ChunkPipeline.MAX_PARTICLES) return
            particles.add(
                obtainParticle(
                    bx + 0.2 + rnd.nextFloat() * 0.6,
                    by + 0.2f + rnd.nextFloat() * 0.6f,
                    bz + 0.2 + rnd.nextFloat() * 0.6,
                    (rnd.nextFloat() - 0.5f) * 3.4f,
                    rnd.nextFloat() * 3.6f,
                    (rnd.nextFloat() - 0.5f) * 3.4f,
                    0.45f + rnd.nextFloat() * 0.4f, r, g, b
                )
            )
        }
    }

    private fun updateParticles(dt: Float) {
        // Reverse index loop + swap-remove (v6.136.0):
        // no iterator allocation, no O(n) shift per
        // dying particle; points are unordered.
        // Frame hoist (v6.226.0): dt as Double and
        // the shed fall speed once, not per particle.
        val dtD = dt.toDouble()
        val fallSpeed = -Plants.SHED_FALL_SPEED
        var i = particles.size - 1
        while (i >= 0) {
            val p = particles[i]
            i--
            p.life -= dt
            if (p.life <= 0f) {
                Perf.swapRemove(particles, i + 1)
                if (particlePool.size <
                    ChunkPipeline.MAX_PARTICLES
                ) {
                    particlePool.add(p)
                }
                continue
            }
            if (p.sway > 0f) {
                // Falling leaf (v6.6.0): terminal slow
                // fall plus sideways sway, no gravity
                // acceleration.
                p.vy = fallSpeed
                p.vx = kotlin.math.sin(
                    p.life * 3.1f + p.y
                ) * p.sway
            } else {
                p.vy -= p.grav * dt
            }
            p.xD += p.vx * dtD
            p.y += p.vy * dt
            p.zD += p.vz * dtD
        }
    }

    private fun drawParticles() {
        if (particles.isEmpty()) return
        GLES30.glUseProgram(lineProgram)
        GLES30.glUniformMatrix4fv(
            lineUMvp, 1, false, mvp, 0
        )
        // Relative vertices (v1.81.0): subtract the
        // origin in Double so points keep sub-block
        // precision at 10M; uOrigin is then zero.
        GLES30.glUniform3f(lineUOrigin, 0f, 0f, 0f)
        GLES30.glUniform1f(lineUAlpha, 1f)
        val aPos = lineAPos
        val aColor = lineAColor
        // Count hoist (v6.224.0): one size read, no
        // indices IntRange allocation per frame.
        val count = particles.size
        val floats = count * 6
        if (particleData.size < floats) {
            particleData = FloatArray(floats)
        }
        val data = particleData
        var i = 0
        var pi = 0
        while (pi < count) {
            val p = particles[pi]
            pi++
            data[i++] = (p.xD - originX).toFloat()
            data[i++] = p.y
            data[i++] = (p.zD - originZ).toFloat()
            data[i++] = p.r; data[i++] = p.g; data[i++] = p.b
        }
        val buf = directBuffer(floats)
        buf.put(data, 0, floats).position(0)
        GLES30.glEnableVertexAttribArray(aPos)
        GLES30.glVertexAttribPointer(aPos, 3, GLES30.GL_FLOAT, false, 24, buf)
        buf.position(3)
        GLES30.glEnableVertexAttribArray(aColor)
        GLES30.glVertexAttribPointer(aColor, 3, GLES30.GL_FLOAT, false, 24, buf)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, count)
        GLES30.glDisableVertexAttribArray(aPos)
        GLES30.glDisableVertexAttribArray(aColor)
    }

    /** Crack segment endpoint on the hit face (v1.60.0). */
    private fun crackFacePoint(
        hit: Hit, u: Float, v: Float, out: FloatArray
    ) {
        val off = 0.004f
        when {
            hit.nx > 0 -> {
                out[0] = hit.x + 1f + off
                out[1] = hit.y + v
                out[2] = hit.z + u
            }
            hit.nx < 0 -> {
                out[0] = hit.x - off
                out[1] = hit.y + v
                out[2] = hit.z + 1f - u
            }
            hit.ny > 0 -> {
                out[0] = hit.x + u
                out[1] = hit.y + 1f + off
                out[2] = hit.z + v
            }
            hit.ny < 0 -> {
                out[0] = hit.x + u
                out[1] = hit.y - off
                out[2] = hit.z + 1f - v
            }
            hit.nz > 0 -> {
                out[0] = hit.x + 1f - u
                out[1] = hit.y + v
                out[2] = hit.z + 1f + off
            }
            else -> {
                out[0] = hit.x + u
                out[1] = hit.y + v
                out[2] = hit.z - off
            }
        }
    }

    private fun drawHighlight(hit: Hit) {
        val e = 0.002f
        val x0 = hit.x - e
        val y0 = hit.y - e
        val z0 = hit.z - e
        val x1 = hit.x + 1 + e
        val y1 = hit.y + 1 + e
        val z1 = hit.z + 1 + e
        val edges = HIGHLIGHT_EDGES
        val data = highlightData
        var i = 0
        for (idx in edges) {
            data[i++] = if (BOX_SIGN_X[idx] < 0f) x0 else x1
            data[i++] = if (BOX_SIGN_Y[idx] < 0f) y0 else y1
            data[i++] = if (BOX_SIGN_Z[idx] < 0f) z0 else z1
            data[i++] = 0.08f; data[i++] = 0.08f; data[i++] = 0.08f
        }
        // Crack lines on the hit face only, growing with dig
        // progress (v1.16.0): feedback stays on the target block,
        // the surrounding chunk never flashes or relights.
        var vertices = edges.size
        val cracks = DigCracks.segmentCount(state.digProgress)
            .coerceAtMost((highlightData.size / 6 - edges.size) / 2)
        if (cracks > 0 && state.digHeld) {
            // Reused points + member facePoint (v1.60.0):
            // was a closure plus two FloatArray(3) per
            // frame while digging.
            val a = crackPointA
            val b = crackPointB
            for (c in 0 until cracks) {
                val seg = DigCracks.segment(c)
                crackFacePoint(hit, seg[0], seg[1], a)
                crackFacePoint(hit, seg[2], seg[3], b)
                data[i++] = a[0]; data[i++] = a[1]; data[i++] = a[2]
                data[i++] = 0.05f; data[i++] = 0.04f; data[i++] = 0.03f
                data[i++] = b[0]; data[i++] = b[1]; data[i++] = b[2]
                data[i++] = 0.05f; data[i++] = 0.04f; data[i++] = 0.03f
                vertices += 2
            }
        }
        GLES30.glUseProgram(lineProgram)
        GLES30.glUniformMatrix4fv(
            lineUMvp, 1, false, mvp, 0
        )
        GLES30.glUniform3f(
            lineUOrigin, originX.toFloat(), 0f,
            originZ.toFloat()
        )
        GLES30.glUniform1f(lineUAlpha, 1f)
        val aPos = lineAPos
        val aColor = lineAColor
        val buf = directBuffer(vertices * 6)
        buf.put(data, 0, vertices * 6).position(0)
        GLES30.glEnableVertexAttribArray(aPos)
        GLES30.glVertexAttribPointer(aPos, 3, GLES30.GL_FLOAT, false, 24, buf)
        buf.position(3)
        GLES30.glEnableVertexAttribArray(aColor)
        GLES30.glVertexAttribPointer(aColor, 3, GLES30.GL_FLOAT, false, 24, buf)
        GLES30.glLineWidth(4f)
        GLES30.glDrawArrays(GLES30.GL_LINES, 0, vertices)
        GLES30.glDisableVertexAttribArray(aPos)
        GLES30.glDisableVertexAttribArray(aColor)
    }

    // ---- sky: sun, moon, stars, clouds ----------------------------------

    private var cloudOffset = 0f
    private var cloudData: FloatArray? = null
    private var starData: FloatArray? = null

    private fun drawSkyObjects(dt: Float) {
        cloudOffset = (cloudOffset + dt * 0.55f) % 128f
        val eye = cameraPos()
        GLES30.glUseProgram(lineProgram)
        GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        // Sun and moon: square billboards far away, opposite each other.
        // The dimension keeps a fixed violet moon and permanent stars.
        val inDimension = state.world.isDimension
        if (inDimension) {
            sunDirScratch[0] = 0.35f
            sunDirScratch[1] = 0.42f
            sunDirScratch[2] = -0.62f
            drawBillboard(eye, sunDirScratch, 17f, 0.86f, 0.66f, 1f, 0.95f)
        } else {
            sunDirScratch[0] = sunCos() * 0.55f
            sunDirScratch[1] = sunSin()
            sunDirScratch[2] = -0.62f
            drawBillboard(eye, sunDirScratch, 13f, 1f, 0.86f, 0.42f, 0.95f)
            sunDirScratch[0] = -sunDirScratch[0]
            sunDirScratch[1] = -sunDirScratch[1]
            drawBillboard(eye, sunDirScratch, 9f, 0.88f, 0.92f, 1f, 0.9f)
        }

        // Stars fade in at night (always on in the dimension).
        val night = if (inDimension) {
            1f
        } else {
            (1f - daylight() * 1.6f).coerceIn(0f, 1f)
        }
        if (night > 0.03f) {
            // Static star dome (v6.216.0): vertices never
            // change, only the eye translation does, so
            // ride the model matrix like the clouds
            // instead of rewriting 2520 floats a frame.
            // Night fade folds into alpha squared, the
            // old colour*night by alpha=night product.
            val stars = starData ?: buildStars().also { starData = it }
            val model = cloudModel
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(
                model, 0,
                eye[0] - originX.toFloat(), eye[1],
                eye[2] - originZ.toFloat()
            )
            val vm = cloudVm
            Matrix.multiplyMM(vm, 0, view, 0, model, 0)
            Matrix.multiplyMM(cloudMvp, 0, proj, 0, vm, 0)
            GLES30.glUniformMatrix4fv(
                lineUMvp, 1, false, cloudMvp, 0
            )
            GLES30.glUniform3f(lineUOrigin, 0f, 0f, 0f)
            drawColored(
                stars, GLES30.GL_POINTS, night * night,
                keepMvp = true
            )
        }

        // Blocky clouds drifting overhead (none in the dimension).
        if (inDimension) {
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDepthMask(true)
            return
        }
        val clouds = cloudData ?: buildClouds().also { cloudData = it }
        val model = cloudModel
        Matrix.setIdentityM(model, 0)
        val snapX = floor(eye[0] / 96f) * 96f
        val snapZ = floor(eye[2] / 96f) * 96f
        // Cloud deck shifts with sea level (v1.75.0);
        // legacy worlds translate by 0 exactly.
        Matrix.translateM(
            model, 0,
            cloudOffset - 64f + snapX - originX.toFloat(),
            (state.world.seaLevel - World.SEA).toFloat(),
            snapZ - 48f - originZ.toFloat()
        )
        val vm = cloudVm
        Matrix.multiplyMM(vm, 0, view, 0, model, 0)
        Matrix.multiplyMM(cloudMvp, 0, proj, 0, vm, 0)
        GLES30.glUniformMatrix4fv(
            lineUMvp, 1, false, cloudMvp, 0
        )
        // Cloud vertices are deck-local and the model
        // already carries the relative snap, so the
        // shader origin must be zero for this draw.
        GLES30.glUniform3f(lineUOrigin, 0f, 0f, 0f)
        drawColored(clouds, GLES30.GL_TRIANGLES, 0.5f, keepMvp = true)
        drawRainbow(eye)
        drawLightning(eye)

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)
    }

    /**
     * Post-rain rainbow (v1.32.0): seven arc bands opposite the
     * sun, fixed buffer, alpha follows WeatherSystem.rainbow.
     */
    private fun drawRainbow(eye: FloatArray) {
        val alpha = weather.rainbow
        if (alpha <= 0.01f || !state.playing) return
        var dx = -sunCos() * 0.55f
        var dz = 0.62f
        val len = kotlin.math.sqrt(dx * dx + dz * dz)
            .coerceAtLeast(0.001f)
        dx /= len; dz /= len
        val cx = eye[0] + dx * 150f
        val cz = eye[2] + dz * 150f
        val cy = eye[1] - 18f
        // Arc plane: horizontal perpendicular + up.
        val px = -dz
        val pz = dx
        // Static arc (v6.218.0): local vertices built
        // once; per frame only the model matrix moves
        // (translate to the arc centre, rotate about Y
        // so local +X lands on the perpendicular).
        if (!rainbowBuilt) {
            rainbowBuilt = true
            var o = 0
            val segments = 28
            for (band in 0 until 7) {
                val radius = 88f - band * 3.4f
                val inner = radius - 3.4f
                val col = RAINBOW_COLORS[band]
                for (seg in 0 until segments) {
                    val c0 = Perf.RAINBOW_COS[seg]
                    val s0 = Perf.RAINBOW_SIN[seg]
                    val c1 = Perf.RAINBOW_COS[seg + 1]
                    val s1 = Perf.RAINBOW_SIN[seg + 1]
                    for (qi in 0 until 6) {
                        val rr = if (qi == 0 || qi == 1 ||
                            qi == 3
                        ) {
                            radius
                        } else {
                            inner
                        }
                        val c = if (qi == 0 || qi == 3 ||
                            qi == 5
                        ) c0 else c1
                        val sn = if (qi == 0 || qi == 3 ||
                            qi == 5
                        ) s0 else s1
                        rainbowData[o++] = c * rr
                        rainbowData[o++] = sn * rr
                        rainbowData[o++] = 0f
                        rainbowData[o++] = col[0]
                        rainbowData[o++] = col[1]
                        rainbowData[o++] = col[2]
                    }
                }
            }
        }
        val model = cloudModel
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(
            model, 0,
            cx - originX.toFloat(), cy,
            cz - originZ.toFloat()
        )
        Matrix.rotateM(
            model, 0,
            kotlin.math.atan2(-pz, px) * 57.29578f,
            0f, 1f, 0f
        )
        val vm = cloudVm
        Matrix.multiplyMM(vm, 0, view, 0, model, 0)
        Matrix.multiplyMM(cloudMvp, 0, proj, 0, vm, 0)
        GLES30.glUniformMatrix4fv(
            lineUMvp, 1, false, cloudMvp, 0
        )
        GLES30.glUniform3f(lineUOrigin, 0f, 0f, 0f)
        drawColored(
            rainbowData, GLES30.GL_TRIANGLES, alpha * 0.5f,
            keepMvp = true, count = rainbowData.size
        )
    }

    /**
     * Lightning bolt (v1.32.0): jagged line from cloud height to
     * the ground at the strike offset, visible while the sky
     * flash lasts. Purely visual, never harms anything.
     */
    private fun drawLightning(eye: FloatArray) {
        val flash = weather.flash
        if (flash <= 0.03f || !state.playing) return
        val bx = state.px + weather.boltX
        val bz = state.pz + weather.boltZ
        val topY = eye[1] + 55f
        val groundY = max(
            state.world.seaLevel.toFloat(), eye[1] - 24f
        )
        var seed = weather.boltSeed
        var o = 0
        var prevX = bx
        var prevZ = bz
        var prevY = topY
        val steps = 14
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val y = topY + (groundY - topY) * t
            val jag = (1f - t) * 3.2f + 0.4f
            // Inline LCG (v1.33.0): was a capturing local fun.
            seed = seed * 1103515245 + 12345
            val randX = ((seed ushr 16) and 0x7FFF) / 32768f
            seed = seed * 1103515245 + 12345
            val randZ = ((seed ushr 16) and 0x7FFF) / 32768f
            val x = if (i == steps) {
                bx
            } else {
                bx + (randX - 0.5f) * 2f * jag
            }
            val z = if (i == steps) {
                bz
            } else {
                bz + (randZ - 0.5f) * 2f * jag
            }
            boltData[o++] = prevX; boltData[o++] = prevY
            boltData[o++] = prevZ
            boltData[o++] = 1f; boltData[o++] = 0.98f
            boltData[o++] = 0.85f
            boltData[o++] = x; boltData[o++] = y; boltData[o++] = z
            boltData[o++] = 1f; boltData[o++] = 0.98f
            boltData[o++] = 0.85f
            prevX = x; prevY = y; prevZ = z
        }
        GLES30.glUniformMatrix4fv(lineUMvp, 1, false, mvp, 0)
        GLES30.glUniform3f(
            lineUOrigin, originX.toFloat(), 0f,
            originZ.toFloat()
        )
        drawColored(
            boltData, GLES30.GL_LINES, flash.coerceAtMost(1f),
            keepMvp = true, count = o
        )
    }

    /**
     * Wind leaves / petals / fog mist (v1.32.0): fixed pool of
     * 220 camera-facing quads drifting with the wind around the
     * player; count scales with wind strength (fog = slow mist),
     * colour follows the biome. Zero allocation per frame.
     */
    private fun drawWindLeaves(dt: Float) {
        if (!state.playing || state.world.isDimension) return
        val fog = weather.kind == WeatherSystem.Kind.FOG
        val count = if (fog) {
            (140 * weather.intensity).toInt()
        } else {
            (220 * ((weather.windStrength - 0.18f) / 0.82f)
                .coerceIn(0f, 1f)).toInt()
        }
        if (count <= 0) return
        val range = 36f
        if (!leafInit) {
            leafInit = true
            for (i in 0 until 220) {
                leafPool[i * 4] = (rnd.nextFloat() - 0.5f) * range
                leafPool[i * 4 + 1] = rnd.nextFloat() * 12f - 2f
                leafPool[i * 4 + 2] = (rnd.nextFloat() - 0.5f) * range
                leafPool[i * 4 + 3] = rnd.nextFloat() * 6.2832f
            }
        }
        val speed = if (fog) 0.7f else 2f + 7f * weather.windStrength
        val vx = weather.windX * speed
        val vz = weather.windZ * speed
        val col = when {
            fog -> LEAF_MIST
            lastBiome == Survival.Biome.CHERRY -> LEAF_PETAL
            lastBiome == Survival.Biome.MAPLE -> LEAF_MAPLE
            lastBiome == Survival.Biome.SNOW ||
                lastBiome == Survival.Biome.GLACIER -> LEAF_SNOW
            lastBiome == Survival.Biome.DESERT ||
                lastBiome == Survival.Biome.CANYON -> LEAF_SAND
            else -> LEAF_GREEN
        }
        val rx = cos(state.yaw)
        val rz = sin(state.yaw)
        val half = if (fog) 0.55f else 0.09f
        // Frame-constant corner offsets (v1.66.0, same
        // hoist as precipitation): the four billboard
        // corners times the camera right vector ran
        // twelve multiplies per leaf. Same products.
        val leafOffX0 = rx * (QUAD_X_SIGN[0] * half)
        val leafOffX1 = rx * (QUAD_X_SIGN[1] * half)
        val leafOffX2 = rx * (QUAD_X_SIGN[2] * half)
        val leafOffX3 = rx * (QUAD_X_SIGN[3] * half)
        val leafOffZ0 = rz * (QUAD_X_SIGN[0] * half)
        val leafOffZ1 = rz * (QUAD_X_SIGN[1] * half)
        val leafOffZ2 = rz * (QUAD_X_SIGN[2] * half)
        val leafOffZ3 = rz * (QUAD_X_SIGN[3] * half)
        val leafOffY0 = QUAD_Y_SIGN[0] * half
        val leafOffY1 = QUAD_Y_SIGN[1] * half
        val leafOffY2 = QUAD_Y_SIGN[2] * half
        val leafOffY3 = QUAD_Y_SIGN[3] * half
        val now = System.nanoTime() / 1_000_000_000.0
        // Leaf step hoist (v6.222.0): vx/vz times dt,
        // half range and bob amplitude are frame
        // constants; walk the pool by stride.
        val vxDt = vx * dt
        val vzDt = vz * dt
        val halfRange = range / 2f
        val bobAmp = if (fog) 0.15f else 0.45f
        var o = 0
        var base = 0
        for (i in 0 until count) {
            var x = leafPool[base] + vxDt
            var z = leafPool[base + 2] + vzDt
            if (x > halfRange) x -= range
            if (x < -halfRange) x += range
            if (z > halfRange) z -= range
            if (z < -halfRange) z += range
            leafPool[base] = x
            leafPool[base + 2] = z
            val bob = sin(
                (now * 2.2 + leafPool[base + 3]).toFloat()
            ) * bobAmp
            val wx = state.px + x
            val wy = state.py + leafPool[base + 1] + bob
            base += 4
            val wz = state.pz + z
            leafData[o++] = wx + leafOffX0
            leafData[o++] = wy + leafOffY0
            leafData[o++] = wz + leafOffZ0
            leafData[o++] = col[0]
            leafData[o++] = col[1]
            leafData[o++] = col[2]
            leafData[o++] = wx + leafOffX1
            leafData[o++] = wy + leafOffY1
            leafData[o++] = wz + leafOffZ1
            leafData[o++] = col[0]
            leafData[o++] = col[1]
            leafData[o++] = col[2]
            leafData[o++] = wx + leafOffX2
            leafData[o++] = wy + leafOffY2
            leafData[o++] = wz + leafOffZ2
            leafData[o++] = col[0]
            leafData[o++] = col[1]
            leafData[o++] = col[2]
            leafData[o++] = wx + leafOffX3
            leafData[o++] = wy + leafOffY3
            leafData[o++] = wz + leafOffZ3
            leafData[o++] = col[0]
            leafData[o++] = col[1]
            leafData[o++] = col[2]
        }
        GLES30.glUseProgram(lineProgram)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(
            GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA
        )
        GLES30.glDepthMask(false)
        drawColoredIndexed(
            leafData,
            if (fog) 0.16f * weather.intensity else 0.85f, o
        )
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawBillboard(
        eye: FloatArray, dir: FloatArray, size: Float,
        r: Float, g: Float, b: Float, alpha: Float
    ) {
        val dist = 170f
        val cx = eye[0] + dir[0] * dist
        val cy = eye[1] + dir[1] * dist
        val cz = eye[2] + dir[2] * dist
        // Billboard basis facing the camera.
        var rx = dir[2]
        var rz = -dir[0]
        val rl = kotlin.math.sqrt(rx * rx + rz * rz).coerceAtLeast(0.001f)
        rx /= rl; rz /= rl
        val ux = dir[1] * rz
        val uy = dir[2] * rx - dir[0] * rz
        val uz = -dir[1] * rx
        val order = BILLBOARD_ORDER
        val data = billboardData
        var i = 0
        for (idx in order) {
            val c0 = BILLBOARD_CORNERS[idx * 2]
            val c1 = BILLBOARD_CORNERS[idx * 2 + 1]
            data[i++] = cx + (rx * c0 + ux * c1) * size
            data[i++] = cy + uy * c1 * size
            data[i++] = cz + (rz * c0 + uz * c1) * size
            data[i++] = r; data[i++] = g; data[i++] = b
        }
        GLES30.glUniformMatrix4fv(
            lineUMvp, 1, false, mvp, 0
        )
        GLES30.glUniform3f(
            lineUOrigin, originX.toFloat(), 0f,
            originZ.toFloat()
        )
        drawColored(data, GLES30.GL_TRIANGLES, alpha, keepMvp = true)
    }

    private fun drawColored(
        data: FloatArray, mode: Int, alpha: Float, keepMvp: Boolean = false,
        count: Int = data.size
    ) {
        if (!keepMvp) {
            GLES30.glUniformMatrix4fv(
                lineUMvp, 1, false, mvp, 0
            )
            GLES30.glUniform3f(
                lineUOrigin, originX.toFloat(), 0f,
                originZ.toFloat()
            )
        }
        GLES30.glUniform1f(lineUAlpha, alpha)
        val aPos = lineAPos
        val aColor = lineAColor
        val buf = directBuffer(count)
        buf.put(data, 0, count).position(0)
        GLES30.glEnableVertexAttribArray(aPos)
        GLES30.glVertexAttribPointer(aPos, 3, GLES30.GL_FLOAT, false, 24, buf)
        buf.position(3)
        GLES30.glEnableVertexAttribArray(aColor)
        GLES30.glVertexAttribPointer(aColor, 3, GLES30.GL_FLOAT, false, 24, buf)
        GLES30.glDrawArrays(mode, 0, count / 6)
        GLES30.glDisableVertexAttribArray(aPos)
        GLES30.glDisableVertexAttribArray(aColor)
    }

    /**
     * Indexed variant of [drawColored] (v1.43.0) for quad
     * streams written as 4 corners per quad (24 floats):
     * entity boxes, precipitation, wind leaves. The shared
     * quad index buffer expands each quad to the same two
     * triangles (0,1,2, 0,2,3) the six-corner form drew, so
     * the picture is unchanged for a third less vertex data
     * written per frame and copied into the direct buffer.
     * If the index buffer cannot be created the draw is
     * skipped for this frame (chunk bands do the same).
     */
    private fun drawColoredIndexed(
        data: FloatArray, alpha: Float, count: Int,
        relative: Boolean = false
    ) {
        val faces = count / 24
        if (faces <= 0) return
        ensureQuadIndexBuffer(faces)
        if (quadIbo == 0) return
        GLES30.glUniformMatrix4fv(lineUMvp, 1, false, mvp, 0)
        if (relative) {
            // Vertices already origin-relative (v1.81.0).
            GLES30.glUniform3f(lineUOrigin, 0f, 0f, 0f)
        } else {
            GLES30.glUniform3f(
                lineUOrigin, originX.toFloat(), 0f,
                originZ.toFloat()
            )
        }
        GLES30.glUniform1f(lineUAlpha, alpha)
        val buf = directBuffer(count)
        buf.put(data, 0, count).position(0)
        GLES30.glEnableVertexAttribArray(lineAPos)
        GLES30.glVertexAttribPointer(
            lineAPos, 3, GLES30.GL_FLOAT, false, 24, buf
        )
        buf.position(3)
        GLES30.glEnableVertexAttribArray(lineAColor)
        GLES30.glVertexAttribPointer(
            lineAColor, 3, GLES30.GL_FLOAT, false, 24, buf
        )
        GLES30.glBindBuffer(
            GLES30.GL_ELEMENT_ARRAY_BUFFER, quadIbo
        )
        GLES30.glDrawElements(
            GLES30.GL_TRIANGLES, faces * 6,
            GLES30.GL_UNSIGNED_INT, 0
        )
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES30.glDisableVertexAttribArray(lineAPos)
        GLES30.glDisableVertexAttribArray(lineAColor)
    }

    /** Reused direct buffer for line/point drawing. */
    private fun directBuffer(floats: Int): FloatBuffer {
        var buf = coloredBuf
        if (buf == null || buf.capacity() < floats) {
            buf = ByteBuffer.allocateDirect(max(4, floats * 4))
                .order(ByteOrder.nativeOrder()).asFloatBuffer()
            coloredBuf = buf
        }
        buf.clear()
        return buf
    }

    private fun buildStars(): FloatArray {
        val r = Random(2026)
        val out = FloatList(4096)
        repeat(420) {
            val theta = r.nextFloat() * Math.PI.toFloat() * 2f
            val y = r.nextFloat() * 0.95f + 0.04f
            val ring = kotlin.math.sqrt(1f - y * y)
            out.add(cos(theta) * ring * 175f)
            out.add(y * 175f)
            out.add(sin(theta) * ring * 175f)
            val b = 0.55f + r.nextFloat() * 0.45f
            out.add(b); out.add(b); out.add(min(1f, b + 0.08f))
        }
        return out.arr.copyOf(out.size)
    }

    private fun buildClouds(): FloatArray {
        val out = FloatList(16384)
        val cell = 6f
        val y = 84f
        for (gz in -4 until 24) {
            for (gx in -4 until 36) {
                val h = ((gx * 374761393L + gz * 668265263L) xor
                    ((gx * 374761393L + gz * 668265263L) shr 13)) and 0xFF
                // Smooth-ish blobs: only cells whose neighbours also pass.
                val h2 = ((gx + 1) * 374761393L + gz * 668265263L) and 0xFF
                if (h > 92 || h2 > 150) continue
                val x0 = gx * cell
                val z0 = gz * cell
                val shade = 0.96f
                for (idx in BILLBOARD_ORDER) {
                    out.add(x0 + if (idx == 1 || idx == 2) cell else 0f)
                    out.add(y)
                    out.add(z0 + if (idx >= 2) cell else 0f)
                    out.add(shade); out.add(shade); out.add(1f)
                }
            }
        }
        return out.arr.copyOf(out.size)
    }

    // ---- chunk meshing ---------------------------------------------------

    /**
     * Chunk streaming: generate + mesh chunks inside the view radius
     * (nearest first, a few per frame so frames stay smooth), unload
     * chunks beyond radius+2. Edits live in the world separately, so
     * returning to an unloaded chunk restores it exactly.
     */
    /**
     * Chunk streaming (v1.9.0): generation and meshing run on background
     * workers, nearest first; the GL thread only installs finished data
     * and uploads finished meshes inside a hard per-frame budget, so
     * exploring no longer stalls frames. Failures retry automatically
     * and empty meshes self-heal — a loaded chunk never stays void.
     */
    private fun streamChunks() {
        val w = state.world
        val centerX = if (state.playing) state.px else w.spawnX()
        val centerZ = if (state.playing) state.pz else w.spawnZ()
        val ccx = Math.floorDiv(floor(centerX).toInt(), World.CHUNK)
        val ccz = Math.floorDiv(floor(centerZ).toInt(), World.CHUNK)
        // Full-detail generation reaches the detail radius plus one
        // ring so the fog edge always has terrain behind it; beyond
        // that, simplified far terrain covers the view (v1.16.0).
        // The detail radius shrinks with altitude (v1.26.0): the
        // height above the surface is sampled twice a second, not
        // per frame, and growing back is hysteresis-delayed.
        val viewRadius = state.viewChunks.coerceIn(
            ChunkPipeline.MIN_VIEW_CHUNKS, ChunkPipeline.MAX_VIEW_CHUNKS
        )
        val nowMs = System.currentTimeMillis()
        if (nowMs - heightAboveAtMs >= 500L) {
            heightAboveAtMs = nowMs
            heightAboveCache = if (state.world.isDimension) {
                max(0f, state.py - 48f)
            } else {
                // Height only (v1.28.0): surfaceEstimate also
                // resolved biome/climate and threw it away.
                val surface = state.world.terrainHeight(
                    floor(state.pxD).toInt(), floor(state.pzD).toInt()
                )
                max(0f, state.eyeY() - (surface + 1f))
            }
        }
        detailRadius = detailController.update(
            viewRadius, state.renderChunks, heightAboveCache,
            state.fps, state.autoSimplify, nowMs
        )
        detailRadiusNow = detailRadius
        val radius = detailRadius + 1
        var submits = 0
        // Time-sliced budget (v1.16.0): counts are ceilings, the hard
        // limiter is a GL-thread deadline checked between items. Low
        // fps shrinks the slice but never to zero and the next frame
        // re-judges, so streaming cannot lock fps into a low gear.
        val budget = ChunkPipeline.budgetForRadius(
            state.fps, state.fpsCap, detailRadius
        )
        // Deadline instead of a capturing closure (v1.35.0):
        // same time-slice judgement, no per-frame closure
        // object passed into streamFarTerrain.
        val sliceDeadlineNs = System.nanoTime() +
            (budget.sliceMs * 1_000_000f).toLong()
        // Hot chunks (v5.6.0): ahead-and-near work
        // takes the edit path's bounded exemptions
        // (see ChunkPipeline.isHot). The submit gate
        // opens HOT_EXTRA_SUBMITS past the shared
        // budget for hot/urgent work only.
        fun hotAt(cx: Int, cz: Int, dist: Int): Boolean =
            ChunkPipeline.isHot(
                dist, aheadDot(cx - ccx, cz - ccz)
            )
        // Yaw rate for turn prefetch (v6.87.0).
        if (!lastYawForRate.isNaN() && nowMs > lastYawAtMs) {
            // Modulo wrap (v6.174.0): the old while
            // loop subtracted one turn per iteration,
            // unbounded for a huge accumulated yaw.
            val dy = GlWorldState.sanitizeYaw(
                state.yaw - lastYawForRate
            )
            yawRateNow = dy * 1000f / (nowMs - lastYawAtMs)
        }
        lastYawForRate = state.yaw
        lastYawAtMs = nowMs
        val turnExtra =
            ChunkPipeline.turnPrefetchExtra(yawRateNow)
        fun submitGateOpen(hot: Boolean): Boolean =
            submits < budget.submits +
                (if (hot) {
                    ChunkPipeline.HOT_EXTRA_SUBMITS + turnExtra
                } else {
                    0
                })
        // Heading swing (v5.6.0): turning in place
        // rescans the newly faced ring instead of
        // waiting out the missing-scan cooldown.
        var headX = state.vx
        var headZ = state.vz
        if (headX * headX + headZ * headZ < 0.25f) {
            headX = kotlin.math.sin(state.yaw)
            headZ = -kotlin.math.cos(state.yaw)
        }
        val headLen = kotlin.math.sqrt(
            headX * headX + headZ * headZ
        )
        if (headLen > 0f) {
            headX /= headLen
            headZ /= headLen
        }
        val headingSwungNow = scanHeadingValid &&
            ChunkPipeline.headingSwung(
                headX * scanHeadingX +
                    headZ * scanHeadingZ
            )
        if (!scanHeadingValid || headingSwungNow) {
            scanHeadingX = headX
            scanHeadingZ = headZ
            scanHeadingValid = true
        }
        streamCenterX = ccx
        streamCenterZ = ccz
        streamRadius = radius
        streamViewRadius = viewRadius

        // Unload far chunks (mesh VBOs + voxel data; edits are kept).
        // Near chunks are never unloaded, whatever the race. The
        // scan only runs when the centre/radius moved (v1.28.0):
        // at render radius 32 it walked thousands of map entries
        // every frame to find nothing.
        if (ccx != unloadCenterX || ccz != unloadCenterZ ||
            radius != unloadRadius
        ) {
            unloadCenterX = ccx
            unloadCenterZ = ccz
            unloadRadius = radius
            unloadPending = true
            // Rebuild against the new centre (v1.83.0).
            unloadQueueCount = 0
            unloadQueueAt = 0
        }
        if (unloadPending) {
            // Deletion queue (v1.83.0): one walk
            // collects the out-of-circle keys, then
            // deletions drain 16/frame from the queue.
            // The old shape re-walked the whole
            // resident table every frame until the
            // capped deletions finished (model radius
            // 27: 2593 resident, 57 deletions, 4 frames
            // = 10372 entry visits; now 2593). A centre
            // move mid-drain rebuilds the queue, and
            // each key is rechecked against the
            // current circle before deletion.
            if (unloadQueueAt >= unloadQueueCount) {
                unloadQueueCount = 0
                unloadQueueAt = 0
                for (k in chunks.keys) {
                    val cx = (k shr 32).toInt()
                    val cz = k.toInt()
                    if (ChunkPipeline.shouldUnloadCircle(
                            cx - ccx, cz - ccz, radius
                        )
                    ) {
                        if (unloadQueueCount ==
                            unloadQueue.size
                        ) {
                            unloadQueue = unloadQueue
                                .copyOf(unloadQueue.size * 2)
                        }
                        unloadQueue[unloadQueueCount++] = k
                    }
                }
            }
            var deleted = 0
            while (unloadQueueAt < unloadQueueCount &&
                deleted <
                ChunkPipeline.MAX_UNLOADS_PER_FRAME
            ) {
                val k = unloadQueue[unloadQueueAt++]
                val cx = (k shr 32).toInt()
                val cz = k.toInt()
                if (!ChunkPipeline.shouldUnloadCircle(
                        cx - ccx, cz - ccz, radius
                    )
                ) {
                    continue
                }
                val mesh = chunks.remove(k) ?: continue
                deleteMeshBuffers(mesh)
                cntUnloaded++
                deleted++
                chunkSnapshotDirty = true
                w.unloadChunk(cx, cz)
            }
            if (unloadQueueAt >= unloadQueueCount) {
                unloadPending = false
                unloadQueueCount = 0
                unloadQueueAt = 0
                // Voxel orphans (v1.76.0): chunks
                // installed but never meshed have no
                // mesh record above, so they never
                // unloaded and pinned voxel data all
                // session. Same circle, once the
                // capped mesh queue drains.
                w.unloadChunksOutside(ccx, ccz, radius)
            }
        }

        // Install finished background generations (budgeted). Data is
        // installed even if an empty mesh record already exists — the
        // old code discarded the data in that case and left a void.
        var installed = 0
        var hotInstalled = 0
        // Intake cap (v1.84.0): stale results used to
        // continue uncounted, so a burst of them
        // drained unbounded in one frame.
        // Hot-first install (v5.6.0): results poll
        // into a scratch and install hot/nearest
        // first with a bounded extra allowance, so
        // completion order no longer lets far chunks
        // install ahead of the faced blurry ring.
        var genPolled = 0
        while (genPolled <
            ChunkPipeline.MAX_GEN_RESULTS_PER_FRAME &&
            genScratch.size <
            ChunkPipeline.MAX_GEN_RESULTS_PER_FRAME * 2
        ) {
            val polled = genResults.poll() ?: break
            genScratch.add(polled)
            genPolled++
        }
        while (genScratch.isNotEmpty()) {
            var bestIdx = 0
            var bestDist = Int.MAX_VALUE
            var bestHot = false
            // Count hoist (v6.242.0): no indices
            // range per install round.
            val genCount = genScratch.size
            var gi = 0
            while (gi < genCount) {
                val cand = genScratch[gi]
                gi++
                val candDist = ChunkPipeline.distance(
                    cand.cx, cand.cz, ccx, ccz
                )
                val candHot = hotAt(
                    cand.cx, cand.cz, candDist
                )
                if ((candHot && !bestHot) ||
                    (candHot == bestHot &&
                        candDist < bestDist)
                ) {
                    bestIdx = gi - 1
                    bestDist = candDist
                    bestHot = candHot
                }
            }
            val dist = bestDist
            val hot = bestHot
            if (installed >= budget.installs &&
                !(hot && hotInstalled <
                    ChunkPipeline.HOT_EXTRA_INSTALLS)
            ) {
                break
            }
            if (installed > 0 && !hot &&
                System.nanoTime() >= sliceDeadlineNs
            ) {
                break
            }
            val result = genScratch.removeAt(bestIdx)
            genGate.release(key(result.cx, result.cz))
            if (result.world !== w || result.token != worldToken) continue
            if (!ChunkPipeline.isNear(dist, radius)) continue
            val wasLoaded = w.isChunkLoaded(result.cx, result.cz)
            w.installChunk(result.cx, result.cz, result.data)
            installed++
            if (hot) hotInstalled++
            cntGenInstall++
            if (DiagLog.detailOn) {
                DiagLog.detail(
                    "genInstall",
                    result.cx.toString() + "," + result.cz
                )
            }
            // First-mesh neighbour wait (v3.9.0):
            // building now against air borders would
            // cost a whole second build+upload when
            // the neighbours land. Defer briefly; the
            // far placeholder covers, the last
            // neighbour install pulls it due, and the
            // timeout submits regardless. A chunk
            // that already has a drawable mesh (edit
            // remesh territory) never waits.
            val existingMesh =
                chunks[key(result.cx, result.cz)]
            val firstMesh = existingMesh == null ||
                (!existingMesh.drawable &&
                    !existingMesh.meshedEmpty &&
                    !existingMesh.needsRemesh)
            val waitMasks = if (firstMesh) {
                neighbourMasks(w, result.cx, result.cz)
            } else {
                0
            }
            if (firstMesh && ChunkPipeline.meshShouldWait(
                    dist, urgent = false,
                    loadedMask = waitMasks and 0xF,
                    inCircleMask = (waitMasks shr 4) and 0xF,
                    waitedMs = -1L,
                    hot = hot
                )
            ) {
                deferMeshWait(
                    key(result.cx, result.cz), nowMs
                )
            } else if (submitMesh(
                    result.cx, result.cz, dist,
                    urgent = false
                )
            ) {
                submits++
            }
            pullMeshWaitNeighbours(
                w, result.cx, result.cz, nowMs
            )
            if (!wasLoaded) {
                // Neighbours may have culled border faces
                // against the previously missing chunk:
                // remesh only neighbours that already have
                // a mesh. The old four-corner markDirtyAt
                // also re-dirtied this chunk itself and
                // every neighbour on every install, so a
                // loading ring remeshed each chunk many
                // times (device log: 1328 uploads for 711
                // chunks). Neighbours without a mesh yet
                // build from current data via the missing
                // scan and need no dirty mark.
                markMeshedNeighboursDirty(result.cx, result.cz)
            }
        }
        if (genScratch.size >=
            ChunkPipeline.MAX_GEN_RESULTS_PER_FRAME * 2 &&
            genResults.peek() != null
        ) {
            cntDrainCap++
        }

        // Upload finished meshes inside the frame budget; the rest wait
        // for the next frame, urgent (edited) chunks first.
        // Intake cap (v1.84.0): this loop used to drain
        // the whole queue, each result linearly scanning
        // pending for a duplicate, no slice check; a
        // post-hitch burst (model 64 results) cost about
        // 3072 comparisons in one frame, now 768.
        var meshPolled = 0
        while (meshPolled <
            ChunkPipeline.MAX_MESH_RESULTS_PER_FRAME
        ) {
            val result = urgentMeshResults.poll()
                ?: meshResults.poll() ?: break
            meshPolled++
            meshGate.release(key(result.cx, result.cz))
            if (result.world !== w || result.token != worldToken) continue
            // Same chunk rebuilt while an older result was
            // still queued: keep only the newest (v1.74.0
            // duplicate-upload dedup).
            var replaced = false
            // Key-set gate (v1.89.0): most results are
            // not duplicates, and the old shape linearly
            // scanned the whole pending table for each
            // one (worst 16 results x 48 entries = 768
            // comparisons a frame). The v1.88 key set
            // answers existence in O(1); the scan below
            // now runs only for a true duplicate, where
            // the index is actually needed.
            val mayDuplicate = pendingMeshKeys.contains(
                key(result.cx, result.cz)
            )
            val pendingCount = if (mayDuplicate) {
                pendingMeshUploads.size
            } else {
                0
            }
            var pi = 0
            while (pi < pendingCount) {
                val old = pendingMeshUploads[pi]
                pi++
                if (old.cx == result.cx && old.cz == result.cz) {
                    if (old.upStarted && !old.uploadDone) {
                        // Partially uploaded (v1.81.0):
                        // replacing now would leave half
                        // new data in the VBOs. Keep the
                        // in-flight upload, discard this
                        // result, remesh after it lands.
                        synchronized(meshDirtyAgain) {
                            meshDirtyAgain.add(
                                key(result.cx, result.cz)
                            )
                        }
                        cntDupSkip++
                    } else {
                        // Only the newest waits (v1.74.0);
                        // the superseded result never
                        // uploads (v1.81.0 count).
                        pendingMeshUploads[pi - 1] = result
                        cntDupSkip++
                    }
                    replaced = true
                    break
                }
            }
            // Hard cap (v1.81.0 backpressure): submission
            // already pauses at pendingMeshCap, so this
            // only bounds urgent remesh bursts; anything
            // dropped here is re-queued by the missing
            // scan, never lost.
            if (!replaced &&
                pendingMeshUploads.size <
                ChunkPipeline.pendingMeshCap(detailRadius) + 16
            ) {
                pendingMeshUploads.add(result)
                pendingMeshKeys.add(
                    key(result.cx, result.cz)
                )
            }
            pendingSortDirty = true
        }
        if (meshPolled >=
            ChunkPipeline.MAX_MESH_RESULTS_PER_FRAME &&
            (meshResults.peek() != null ||
                urgentMeshResults.peek() != null)
        ) {
            cntDrainCap++
        }
        if (pendingMeshUploads.isNotEmpty()) {
            // Sort only when something arrived or the centre moved
            // (v1.16.0): sorting a backlog every frame wasted GL time.
            if (pendingSortDirty || headingSwungNow ||
                ccx != missingCenterX ||
                ccz != missingCenterZ
            ) {
                pendingSortDirty = false
                // Counting-bucket order (v1.84.0):
                // urgent first, then distance, stable
                // within a key; each distance computed
                // once, scratch reused. The comparator
                // sort recomputed both distances per
                // comparison (model n=48: 203 compares,
                // 360 distance calls).
                val pendingCount = pendingMeshUploads.size
                if (pendingSortScratch.size < pendingCount) {
                    val grown = max(
                        pendingCount,
                        pendingSortScratch.size * 2
                    )
                    pendingSortScratch =
                        arrayOfNulls(grown)
                    pendingKeyScratch = IntArray(grown)
                }
                for (pi in 0 until pendingCount) {
                    val item = pendingMeshUploads[pi]
                    val itemDist = ChunkPipeline.distance(
                        item.cx, item.cz, ccx, ccz
                    )
                    pendingKeyScratch[pi] =
                        ChunkPipeline.pendingOrderKey(
                            item.urgent, itemDist,
                            hot = hotAt(
                                item.cx, item.cz, itemDist
                            )
                        )
                }
                Perf.bucketOffsets(
                    pendingKeyScratch, pendingCount,
                    128, pendingBucketOffsets
                )
                for (b in 0 until 128) {
                    pendingBucketCursor[b] =
                        pendingBucketOffsets[b]
                }
                for (pi in 0 until pendingCount) {
                    val at = pendingBucketCursor[
                        pendingKeyScratch[pi]
                    ]++
                    pendingSortScratch[at] =
                        pendingMeshUploads[pi]
                }
                for (pi in 0 until pendingCount) {
                    pendingMeshUploads[pi] =
                        pendingSortScratch[pi]!!
                }
            }
            // Sliced upload under a hard float cap
            // (v1.81.0): no first-upload exemption, an
            // oversize mesh spans frames instead of
            // spiking stream by 10-48ms in one go.
            var floats = 0
            // Upload time budget (v1.84.0): slices
            // step at 64KB and stop at this deadline
            // after the first slice; uploadUs in the
            // perf line calibrates the real cost.
            val uploadDeadlineNs = System.nanoTime() +
                ChunkPipeline.MAX_UPLOAD_TIME_US * 1000L
            val iterator = pendingMeshUploads.iterator()
            while (iterator.hasNext()) {
                if (floats >= budget.uploadFloats +
                    ChunkPipeline.HOT_UPLOAD_EXTRA_FLOATS &&
                    pendingMeshUploads.none { it.urgent }
                ) {
                    break
                }
                val result = iterator.next()
                val dist = ChunkPipeline.distance(
                    result.cx, result.cz, ccx, ccz
                )
                val hot = !result.urgent &&
                    hotAt(result.cx, result.cz, dist)
                // Bounded hot exemption (v5.6.0): a
                // faced blurry chunk uploads past the
                // float budget and the time slice, up
                // to HOT_UPLOAD_EXTRA_FLOATS and still
                // under the upload time cap inside
                // uploadMeshSlice; normal work waits.
                if (!result.urgent && !hot &&
                    (floats >= budget.uploadFloats ||
                        (floats > 0 &&
                            System.nanoTime() >=
                            sliceDeadlineNs))
                ) {
                    continue
                }
                if (!ChunkPipeline.isNear(dist, radius) &&
                    !result.upStarted
                ) {
                    iterator.remove()
                    pendingMeshKeys.remove(
                        key(result.cx, result.cz)
                    )
                    continue
                }
                if (ChunkPipeline.gpuGuardBlocks(
                        gpuMeshBytes, result.urgent
                    ) && !result.upStarted
                ) {
                    cntGuardHits++
                    continue
                }
                val uploadStartNs = System.nanoTime()
                val used = uploadMeshSlice(
                    result,
                    when {
                        result.urgent -> maxOf(
                            budget.uploadFloats - floats,
                            result.uploadFloats
                        )
                        hot -> maxOf(
                            budget.uploadFloats +
                                ChunkPipeline
                                    .HOT_UPLOAD_EXTRA_FLOATS -
                                floats,
                            0
                        )
                        else -> budget.uploadFloats - floats
                    },
                    uploadDeadlineNs
                )
                cntUploadUs +=
                    (System.nanoTime() - uploadStartNs) / 1000L
                floats += used
                cntUploadFloats += used
                if (result.uploadDone) {
                    iterator.remove()
                    pendingMeshKeys.remove(
                        key(result.cx, result.cz)
                    )
                    cntMeshUpload++
                    if (hot) cntHotUp++
                    if (result.urgent &&
                        result.snapshotAtMs > 0L
                    ) {
                        val lag = System
                            .currentTimeMillis() -
                            result.snapshotAtMs
                        if (lag > editLagMaxMs) {
                            editLagMaxMs = lag
                        }
                    }
                    if (DiagLog.detailOn) {
                        DiagLog.detail(
                            "meshUpload",
                            result.cx.toString() + "," +
                                result.cz +
                                " floats=" +
                                result.uploadFloats
                        )
                    }
                }
            }
        }

        // Edited chunks remesh first (urgent), a few submissions
        // a frame. Capped take (v1.83.0): at most
        // MAX_DIRTY_PER_FRAME keys leave the set; the
        // rest stay queued instead of draining whole
        // and re-queueing one synchronized add at a
        // time every frame until submits catch up.
        dirtyScratch.clear()
        synchronized(dirty) {
            val it = dirty.iterator()
            while (it.hasNext() &&
                dirtyScratch.size <
                ChunkPipeline.MAX_DIRTY_PER_FRAME
            ) {
                dirtyScratch.add(it.next())
                it.remove()
            }
        }
        val dirtyNow = dirtyScratch
        var dirtySubmitted = 0
        // Dirty submit hoist (v6.246.0): count once,
        // while step instead of indices range.
        val dirtyCount = dirtyNow.size
        var di = 0
        while (di < dirtyCount) {
            val k = dirtyNow[di]
            di++
            // Slice deadline (v1.83.0): each submit
            // copies a chunk snapshot on this thread;
            // after the first, honour the same slice
            // the missing scan already honoured and
            // re-queue the untouched remainder whole.
            if (dirtySubmitted > 0 &&
                System.nanoTime() >= sliceDeadlineNs
            ) {
                synchronized(dirty) {
                    var ri = di - 1
                    while (ri < dirtyCount) {
                        dirty.add(dirtyNow[ri])
                        ri++
                    }
                }
                break
            }
            val cx = (k shr 32).toInt()
            val cz = k.toInt()
            val dist = ChunkPipeline.distance(cx, cz, ccx, ccz)
            if (!ChunkPipeline.isNear(dist, radius) ||
                !w.isChunkLoaded(cx, cz)
            ) {
                // Never drop an edit remesh (v1.14.0): flag the mesh
                // record so the missing scan rebuilds it on return.
                chunks[k]?.needsRemesh = true
                continue
            }
            chunks[k]?.meshedEmpty = false
            // An edit remesh never waits (v3.9.0).
            meshWaitDue.remove(k)
            if (!submitGateOpen(hot = true)) {
                synchronized(dirty) { dirty.add(k) }
                continue
            }
            if (submitMesh(cx, cz, dist, urgent = true)) {
                submits++
                dirtySubmitted++
            } else if (!meshGate.isInFlight(k)) {
                // Gate full: keep it dirty for the next frame.
                synchronized(dirty) { dirty.add(k) }
            }
        }

        // First-mesh waits due (v3.9.0): neighbours
        // all landed (pulled due by the install) or
        // the wait timed out. Same submit budget and
        // slice as neighbour remeshes; a gate-full
        // retry requeues briefly instead of dropping
        // the chunk back to the missing scan.
        if (meshWaitDue.isNotEmpty()) {
            // Hot pull (v5.6.0): a waiting chunk that
            // is now in the player's face submits at
            // once instead of serving the neighbour
            // wait; the walk only runs while the
            // table is non-empty (loading), never in
            // steady state.
            meshWaitScratch.clear()
            var nextWaitEarliest = Long.MAX_VALUE
            val waitIt = meshWaitDue.entries.iterator()
            while (waitIt.hasNext()) {
                val entry = waitIt.next()
                if (entry.value > nowMs) {
                    val wx0 = (entry.key shr 32).toInt()
                    val wz0 = entry.key.toInt()
                    val dist0 = ChunkPipeline.distance(
                        wx0, wz0, ccx, ccz
                    )
                    if (!hotAt(wx0, wz0, dist0)) {
                        if (entry.value <
                            nextWaitEarliest
                        ) {
                            nextWaitEarliest =
                                entry.value
                        }
                        continue
                    }
                }
                meshWaitScratch.add(entry.key)
                waitIt.remove()
            }
            for (waitKey in meshWaitScratch) {
                val wx = (waitKey shr 32).toInt()
                val wz = waitKey.toInt()
                val dist = ChunkPipeline.distance(
                    wx, wz, ccx, ccz
                )
                val mesh = chunks[waitKey]
                if (!ChunkPipeline.isNear(dist, radius) ||
                    !w.isChunkLoaded(wx, wz) ||
                    (mesh != null && (mesh.drawable ||
                        mesh.meshedEmpty ||
                        mesh.needsRemesh)) ||
                    meshGate.isInFlight(waitKey) ||
                    waitKey in pendingMeshKeys
                ) {
                    continue
                }
                val waitHot = hotAt(wx, wz, dist)
                if (!submitGateOpen(waitHot)) {
                    meshWaitDue[waitKey] = nowMs
                    if (nowMs < nextWaitEarliest) {
                        nextWaitEarliest = nowMs
                    }
                    continue
                }
                val masks = neighbourMasks(w, wx, wz)
                val ready = !ChunkPipeline.meshShouldWait(
                    dist, urgent = false,
                    loadedMask = masks and 0xF,
                    inCircleMask = (masks shr 4) and 0xF,
                    waitedMs = 0L,
                    hot = waitHot
                )
                if (submitMesh(
                        wx, wz, dist, urgent = false
                    )
                ) {
                    submits++
                    if (ready) cntWaitReady++
                    else cntWaitTimeout++
                } else {
                    val retryDue = if (waitHot) {
                        nowMs
                    } else {
                        nowMs + 150L
                    }
                    meshWaitDue[waitKey] = retryDue
                    if (retryDue < nextWaitEarliest) {
                        nextWaitEarliest = retryDue
                    }
                }
            }
            meshWaitEarliestMs = nextWaitEarliest
        }

        // Coalesced neighbour remeshes whose window
        // expired (v1.81.0): one submit per chunk per
        // install burst, inside the submit budget.
        // Earliest-due gate (v1.83.0): while the
        // coalescing window is still running, skip
        // the whole table instead of walking every
        // entry every frame.
        if (neighbourRemeshDue.isNotEmpty()) {
            neighbourRetry.clear()
            var nextEarliest = Long.MAX_VALUE
            var neighbourSubmitted = 0
            // Snapshot the due keys first (v1.86.0 CME
            // root fix): submitMesh's duplicate-pending
            // intercept writes back into
            // neighbourRemeshDue, so submitting while
            // iterating the map threw
            // ConcurrentModificationException in
            // streamChunks (seen in v1.81/83/84 logs).
            // Collect due keys, remove them, then
            // submit outside the iteration; requeues
            // land in the map safely.
            neighbourDueScratch.clear()
            val dueIt = neighbourRemeshDue.entries.iterator()
            while (dueIt.hasNext()) {
                val entry = dueIt.next()
                if (entry.value > nowMs) {
                    // Hot pull (v5.6.0), as the wait
                    // table: faced neighbours remesh
                    // now, not after the coalesce.
                    val nx0 = (entry.key shr 32).toInt()
                    val nz0 = entry.key.toInt()
                    val dist0 = ChunkPipeline.distance(
                        nx0, nz0, ccx, ccz
                    )
                    if (!hotAt(nx0, nz0, dist0)) {
                        if (entry.value < nextEarliest) {
                            nextEarliest = entry.value
                        }
                        continue
                    }
                }
                neighbourDueScratch.add(entry.key)
                dueIt.remove()
            }
            for (dueKey in neighbourDueScratch) {
                val dueDist = ChunkPipeline.distance(
                    (dueKey shr 32).toInt(),
                    dueKey.toInt(), ccx, ccz
                )
                val dueHot = hotAt(
                    (dueKey shr 32).toInt(),
                    dueKey.toInt(), dueDist
                )
                if (!submitGateOpen(dueHot) ||
                    (neighbourSubmitted > 0 && !dueHot &&
                        System.nanoTime() >=
                        sliceDeadlineNs)
                ) {
                    // Budget/slice spent: requeue the
                    // remainder for the next window.
                    neighbourRetry.add(dueKey)
                    continue
                }
                val nx = (dueKey shr 32).toInt()
                val nz = dueKey.toInt()
                val dist = ChunkPipeline.distance(
                    nx, nz, ccx, ccz
                )
                if (!ChunkPipeline.isNear(dist, radius) ||
                    !w.isChunkLoaded(nx, nz)
                ) {
                    continue
                }
                if (submitMesh(nx, nz, dist, urgent = false)) {
                    submits++
                    neighbourSubmitted++
                } else {
                    // Gate/backpressure: retry next
                    // window.
                    neighbourRetry.add(dueKey)
                }
            }
            for (retryKey in neighbourRetry) {
                val retryDist = ChunkPipeline.distance(
                    (retryKey shr 32).toInt(),
                    retryKey.toInt(), ccx, ccz
                )
                val retryDue = if (
                    hotAt(
                        (retryKey shr 32).toInt(),
                        retryKey.toInt(), retryDist
                    )
                ) {
                    nowMs
                } else {
                    nowMs + ChunkPipeline
                        .NEIGHBOUR_REMESH_DELAY_MS
                }
                neighbourRemeshDue[retryKey] = retryDue
                if (retryDue < nextEarliest) {
                    nextEarliest = retryDue
                }
            }
            neighbourEarliestDueMs = nextEarliest
        }

        // Missing chunks in radius, nearest first. The sorted candidate
        // list is cached and only rebuilt when the centre/radius changes.
        // After a full scan that submitted nothing, cool down
        // (time-based since v1.84.0) before the self-heal rescan (v1.28.0): at
        // radius 32 the scan was ~4.5k hash lookups per frame
        // even with everything loaded. Centre/radius changes,
        // installs and edits above still act immediately.
        val centerMoved = ccx != missingCenterX ||
            ccz != missingCenterZ || radius != missingRadius
        if (centerMoved || headingSwungNow) {
            missingScanCooldownUntilMs = 0L
            missingScanBackoffMs =
                ChunkPipeline.SCAN_COOLDOWN_MS
            missingScanCursor = 0
            missingCycleSubmitted = false
        }
        if (centerMoved) {
            missingCenterX = ccx
            missingCenterZ = ccz
            missingRadius = radius
            // Packed candidates (v1.39.0): circular stream
            // area (v1.31.0) as one sorted IntArray of offsets
            // instead of thousands of two-element arrays.
            missingCache = ChunkPipeline.streamCandidates(radius)
        }
        // Cursor-amortized scan (v1.52.0): a full pass over
        // the candidate list spreads across frames instead
        // of landing thousands of map lookups on one frame
        // every 16 frames. Same cooldown after a
        // full pass that submitted nothing, same submit
        // budget and time-slice gates; the cursor pauses
        // where it stopped and resumes next frame, so
        // nearest-first order holds within a pass. Centre
        // or radius changes restart the pass at the nearest
        // candidate.
        var guardGenThisFrame = 0
        if (nowMs < missingScanCooldownUntilMs) {
            // Cooling down (v1.84.0 time-based).
        } else {
            val scanEnd = ChunkPipeline.missingScanEnd(
                missingCache.size, missingScanCursor
            )
            val scanStartCursor = missingScanCursor
            // First gate-closed normal candidate
            // (v5.6.0): the scan keeps walking for
            // hot candidates past it, then rewinds
            // here so skipped normals retry next
            // frame instead of after a full pass.
            var skippedCursor = -1
            while (missingScanCursor < scanEnd) {
                if (submits >= budget.submits +
                    ChunkPipeline.HOT_EXTRA_SUBMITS
                ) {
                    break
                }
                // Both gates saturated (v1.81.0): no
                // candidate can submit this frame, stop
                // instead of walking up to 640 hash
                // lookups for nothing. Cursor stays, so
                // nearest-first order is preserved.
                if (genGate.isFull() && meshGate.isFull()) {
                    break
                }
                // Past the slice the scan still walks
                // a bounded head of its segment
                // (v5.6.0) so a hot candidate is found
                // this frame; the walk itself stays
                // capped for p95.
                if (submits > 0 &&
                    missingScanCursor - scanStartCursor >
                    128 &&
                    System.nanoTime() >= sliceDeadlineNs
                ) {
                    break
                }
                // Deadline cadence (v1.82.0): even with
                // nothing submitted, a loaded ring must
                // not walk 640 lookups past the slice.
                if (ChunkPipeline.scanDeadlineDue(
                        missingScanCursor - scanStartCursor
                    ) &&
                    missingScanCursor - scanStartCursor >
                    128 &&
                    System.nanoTime() >= sliceDeadlineNs
                ) {
                    break
                }
                val candidate = missingCache[missingScanCursor]
                missingScanCursor++
                cntScanned++
                val candDx = ChunkPipeline.candidateDx(candidate)
                val candDz = ChunkPipeline.candidateDz(candidate)
                val cx = ccx + candDx
                val cz = ccz + candDz
                val k = key(cx, cz)
                // Distance from the offsets already decoded
                // (v1.91.0): distance(cx, cz, ccx, ccz) is
                // max(|dx|, |dz|) by construction.
                val dist = maxOf(
                    kotlin.math.abs(candDx),
                    kotlin.math.abs(candDz)
                )
                val candHot = hotAt(cx, cz, dist)
                if (!submitGateOpen(candHot)) {
                    if (skippedCursor < 0) {
                        skippedCursor =
                            missingScanCursor - 1
                    }
                    continue
                }
                val mesh = chunks[k]
                // Deep-band restore (v1.88.0): a loaded
                // mesh whose deep bands were deferred
                // rebuilds whole when the player comes
                // near or goes underground, nearest
                // first (candidate order) inside the
                // normal submit budget. The rebuild
                // itself never defers at restore
                // distance (see deepDeferred verdict).
                if (mesh != null &&
                    mesh.deepDeferredFaces > 0 &&
                    !mesh.needsRemesh &&
                    ChunkPipeline.deepRestoreDue(
                        dist, detailRadius, heightAboveCache
                    ) && w.isChunkLoaded(cx, cz) &&
                    !meshGate.isInFlight(k)
                ) {
                    if (submitMesh(
                            cx, cz, dist, urgent = dist <= 1
                        )
                    ) {
                        submits++
                        missingCycleSubmitted = true
                    }
                    continue
                }
                // Counts alone never prove a mesh can draw
                // (v1.72.0): a present-but-undrawable mesh
                // (dead VAOs, failed upload) must remesh,
                // not block the chunk forever.
                if (mesh != null && !mesh.needsRemesh &&
                    (((mesh.opaqueCount > 0 ||
                        mesh.transCount > 0) && mesh.drawable) ||
                        mesh.meshedEmpty)
                ) {
                    continue
                }
                if (w.isChunkLoaded(cx, cz)) {
                    // Voxel data present but no (or an empty)
                    // mesh: mesh it in the background. This
                    // also self-heals any chunk whose mesh
                    // came back empty or failed to upload.
                    if (meshGate.isInFlight(k)) continue
                    // First-mesh wait (v3.9.0): a waiting
                    // chunk submits from the wait table,
                    // not from this scan; a first mesh
                    // whose neighbours are still missing
                    // defers here too (loaded before the
                    // wait existed, or a failed build).
                    if (k in meshWaitDue) continue
                    val firstMesh = mesh == null ||
                        (!mesh.drawable &&
                            !mesh.meshedEmpty &&
                            !mesh.needsRemesh)
                    if (firstMesh && dist > 1) {
                        val masks = neighbourMasks(w, cx, cz)
                        if (ChunkPipeline.meshShouldWait(
                                dist, urgent = false,
                                loadedMask = masks and 0xF,
                                inCircleMask =
                                    (masks shr 4) and 0xF,
                                waitedMs = -1L,
                                hot = candHot
                            )
                        ) {
                            deferMeshWait(k, nowMs)
                            missingCycleSubmitted = true
                            continue
                        }
                    }
                    if (submitMesh(
                            cx, cz, dist, urgent = dist <= 1
                        )
                    ) {
                        submits++
                        missingCycleSubmitted = true
                    }
                    continue
                }
                if (ChunkPipeline.heapGuardBlocks(
                        heapRatioCache, dist,
                        guardGenThisFrame
                    )
                ) {
                    cntGuardHits++
                    continue
                }
                if (!genGate.tryAcquire(
                        k, nowMs, hotSlot = candHot
                    )
                ) {
                    continue
                }
                submits++
                if (candHot) cntHotSub++
                missingCycleSubmitted = true
                if (ChunkPipeline.heapGuardBlocks(
                        heapRatioCache
                    )
                ) {
                    guardGenThisFrame++
                }
                val worldRef = w
                val token = worldToken
                submitChunkTask(
                    ChunkPipeline.priority(
                        dist, urgent = false,
                        aheadDot(cx - ccx, cz - ccz)
                    )
                ) {
                    // Fast flight left this chunk behind (or
                    // the world switched): skip the work and
                    // free the gate slot for a near chunk
                    // instead of generating into void.
                    if (token != worldToken ||
                        ChunkPipeline.distance(
                            cx, cz, streamCenterX, streamCenterZ
                        ) > streamRadius + 2
                    ) {
                        genGate.release(k)
                    } else {
                        try {
                            val data = worldRef.generateChunkData(
                                cx, cz
                            )
                            genResults.add(
                                GenResult(
                                    worldRef, token, cx, cz, data
                                )
                            )
                        } catch (e: Throwable) {
                            genGate.fail(
                                k, System.currentTimeMillis()
                            )
                        }
                    }
                }
            }
            if (skippedCursor >= 0 &&
                skippedCursor < missingScanCursor
            ) {
                missingScanCursor = skippedCursor
            }
            if (missingScanCursor >= missingCache.size) {
                missingScanCursor = 0
                cntScanPasses++
                if (!missingCycleSubmitted) {
                    // Exponential backoff (v1.84.0).
                    missingScanCooldownUntilMs =
                        nowMs + missingScanBackoffMs
                    missingScanBackoffMs =
                        ChunkPipeline.nextScanCooldownMs(
                            missingScanBackoffMs
                        )
                } else {
                    missingScanBackoffMs =
                        ChunkPipeline.SCAN_COOLDOWN_MS
                }
                missingCycleSubmitted = false
            }
        }
        streamFarTerrain(
            w, ccx, ccz, viewRadius, detailRadius, nowMs,
            sliceDeadlineNs
        )
    }

    /**
     * Far simplified terrain streaming (v1.16.0): heightfield chunks
     * between the full-detail radius and the view distance, built in
     * the background at low priority and uploaded inside the same
     * frame slice, so a 32-chunk view never drags the frame rate.
     */
    private fun streamFarTerrain(
        w: World, ccx: Int, ccz: Int, viewRadius: Int,
        detail: Int, nowMs: Long, sliceDeadlineNs: Long
    ) {
        // Far quads merge coarser while auto-simplify
        // is on and the player is high or fps is low
        // (v1.80.0): this is all auto-simplify does
        // now — it coarsens the smooth horizon and
        // placeholders, never the render radius.
        val farStep = DetailScale.farStep(
            DetailScale.farSimplified(
                state.autoSimplify, heightAboveCache,
                state.fps
            )
        )
        // No early-out when view <= detail (v1.80.0):
        // far meshes inside the render radius are the
        // placeholders shown until each full-detail
        // chunk lands, then deleted on upload.
        // Unload far chunks left behind (only on centre/radius move,
        // never a full scan every frame). Detail radius counts
        // too (v1.33.0): altitude simplification shrinking the
        // detail radius exposed a ring with no far candidates
        // until the centre crossed a chunk border.
        if (ccx != farCenterX || ccz != farCenterZ ||
            viewRadius != farRadius || detail != farDetail
        ) {
            farUnloadPending = true
            farUnloadQueueCount = 0
            farUnloadQueueAt = 0
            farCenterX = ccx
            farCenterZ = ccz
            farRadius = viewRadius
            farDetail = detail
            farScanCooldownUntilMs = 0L
            farScanBackoffMs =
                ChunkPipeline.SCAN_COOLDOWN_MS
            farScanCursor = 0
            farCycleSubmitted = false
            // Packed candidates (v1.39.0), whole view
            // circle (v1.80.0): horizon ring beyond the
            // render radius plus placeholders inside it
            // for chunks not loaded yet. Nearest first,
            // so the ground under the player is covered
            // before the distant ring.
            farCandidates =
                ChunkPipeline.streamCandidates(viewRadius)
        }
        if (farUnloadPending) {
            // Same deletion queue as detail unload
            // (v1.83.0): one collecting walk, then
            // 16 deletions/frame with a live circle
            // recheck, instead of re-walking the far
            // table every frame of the drain.
            if (farUnloadQueueAt >= farUnloadQueueCount) {
                farUnloadQueueCount = 0
                farUnloadQueueAt = 0
                for (k in farChunks.keys) {
                    val cx = (k shr 32).toInt()
                    val cz = k.toInt()
                    if (ChunkPipeline.shouldUnloadCircle(
                            cx - ccx, cz - ccz, viewRadius
                        )
                    ) {
                        if (farUnloadQueueCount ==
                            farUnloadQueue.size
                        ) {
                            farUnloadQueue = farUnloadQueue
                                .copyOf(
                                    farUnloadQueue.size * 2
                                )
                        }
                        farUnloadQueue[
                            farUnloadQueueCount++
                        ] = k
                    }
                }
            }
            var deleted = 0
            while (farUnloadQueueAt <
                farUnloadQueueCount &&
                deleted <
                ChunkPipeline.MAX_UNLOADS_PER_FRAME
            ) {
                val k = farUnloadQueue[farUnloadQueueAt++]
                val cx = (k shr 32).toInt()
                val cz = k.toInt()
                if (!ChunkPipeline.shouldUnloadCircle(
                        cx - ccx, cz - ccz, viewRadius
                    )
                ) {
                    continue
                }
                val far = farChunks.remove(k) ?: continue
                deleteFarBuffers(far)
                farSnapshotDirty = true
                deleted++
            }
            if (farUnloadQueueAt >= farUnloadQueueCount) {
                farUnloadPending = false
                farUnloadQueueCount = 0
                farUnloadQueueAt = 0
            }
        }
        // Upload finished far meshes (v1.74.0 budget,
        // inside the slice).
        // Pace once per frame (v1.91.0): the upload and
        // scan loop conditions recomputed farPerFrame
        // per candidate (up to 640+ times a frame).
        val farPace = ChunkPipeline.farPerFrame(detail, viewRadius)
        var farUploads = 0
        // Intake cap (v1.84.0), same rule as the
        // generation/mesh queues: stale far results
        // no longer drain unbounded.
        var farPolled = 0
        while (farUploads < farPace &&
            farPolled <
            ChunkPipeline.MAX_FAR_RESULTS_PER_FRAME
        ) {
            val result = farResults.poll() ?: break
            farPolled++
            farGate.release(key(result.cx, result.cz))
            if (result.world !== w || result.token != worldToken) continue
            if (ChunkPipeline.distance(result.cx, result.cz, ccx, ccz) >
                viewRadius + 1
            ) {
                continue
            }
            if (farUploads >= ChunkPipeline.FAR_MIN_PER_FRAME &&
                System.nanoTime() >= sliceDeadlineNs
            ) {
                // Put it back for the next frame via the gate retry:
                // simplest correct route is re-queue the result.
                farResults.add(result)
                break
            }
            val farKey = key(result.cx, result.cz)
            val far = farChunks.getOrPut(farKey) {
                farSnapshotDirty = true
                FarMesh()
            }
            far.cx = result.cx
            far.cz = result.cz
            val vbo = upload(far.vbo, far.cap, result.data.vertices)
            if (vbo != 0) {
                far.cap = lastUploadCap
                far.vbo = vbo
                // Indexed quads (v1.28.0): 24 floats/quad.
                val faces = result.data.vertices.size / 24
                far.count = faces * 6
                far.vao = reuseOrMakeVao(far.vao, far.vaoIbo, vbo, faces)
                far.vaoIbo = quadIbo
                far.minY = result.data.minY
                far.maxY = result.data.maxY
                far.step = result.step
                farUploads++
                cntFarUp++
                if (DiagLog.detailOn) {
                    DiagLog.detail(
                        "farUpload",
                        result.cx.toString() + "," +
                            result.cz +
                            " faces=" + (far.count / 6)
                    )
                }
                if (!ChunkPipeline.farUsable(far.count, far.vao)) {
                    // Upload produced nothing drawable: arm
                    // the retry delay; the far scan rebuilds
                    // unusable entries instead of skipping
                    // them forever (v1.72.0).
                    farGate.fail(
                        farKey, System.currentTimeMillis()
                    )
                }
            } else {
                farGate.fail(farKey, System.currentTimeMillis())
            }
        }
        if (farPolled >=
            ChunkPipeline.MAX_FAR_RESULTS_PER_FRAME &&
            farResults.peek() != null
        ) {
            cntDrainCap++
        }
        // Submit nearest missing far chunks, low priority.
        // Cursor-amortized scan (v1.45.0): one full pass over
        // the far ring spreads across frames instead of
        // landing thousands of map lookups on a single frame
        // every 16 frames. Same cooldown after a
        // full pass that submitted nothing, same 2 submits
        // per frame and time-slice gates; the cursor pauses
        // where it stopped and resumes next frame, so
        // nearest-first order holds within a pass.
        var farSubmits = 0
        if (nowMs < farScanCooldownUntilMs) {
            // Cooling down (v1.84.0 time-based).
        } else {
            val scanEnd = ChunkPipeline.farScanEnd(
                farCandidates.size, farScanCursor
            )
            val farScanStartCursor = farScanCursor
            while (farScanCursor < scanEnd) {
                if (farSubmits >= farPace) break
                // Independent minimum quota (v1.81.0):
                // the detail slice being spent must not
                // starve far to 0/0 for a whole loading
                // minute; first FAR_MIN submits always run.
                if (farSubmits >= ChunkPipeline.FAR_MIN_PER_FRAME &&
                    System.nanoTime() >= sliceDeadlineNs
                ) {
                    cntFarSkip++
                    break
                }
                // Far gate saturated (v1.81.0): stop
                // walking candidates that cannot submit.
                if (farGate.isFull()) break
                if (farSubmits >=
                    ChunkPipeline.FAR_MIN_PER_FRAME &&
                    ChunkPipeline.scanDeadlineDue(
                        farScanCursor - farScanStartCursor
                    ) &&
                    System.nanoTime() >= sliceDeadlineNs
                ) {
                    cntFarSkip++
                    break
                }
                val candidate = farCandidates[farScanCursor]
                farScanCursor++
                cntScanned++
                val candDx = ChunkPipeline.candidateDx(candidate)
                val candDz = ChunkPipeline.candidateDz(candidate)
                val cx = ccx + candDx
                val cz = ccz + candDz
                val k = key(cx, cz)
                // Offset distance (v1.91.0), as in the
                // missing scan above.
                val dist = maxOf(
                    kotlin.math.abs(candDx),
                    kotlin.math.abs(candDz)
                )
                // Placeholder not needed where the
                // full-detail mesh already draws
                // (v1.80.0): skip building it, and free
                // a leftover placeholder's buffers.
                if (dist <= detail &&
                    chunks[k]?.drawable == true
                ) {
                    val stale = farChunks.remove(k)
                    if (stale != null) {
                        deleteFarBuffers(stale)
                        farSnapshotDirty = true
                    }
                    continue
                }
                // Placeholder skip (v1.88.0): the full
                // mesh is already building and queues
                // ahead of this placeholder, so building
                // it would burn a worker for a mesh that
                // never draws. A failed mesh build is
                // retried by the next far scan.
                if (!ChunkPipeline.farPlaceholderWorthwhile(
                        dist, detail, meshGate.isInFlight(k)
                    )
                ) {
                    continue
                }
                val existingFar = farChunks[k]
                if (existingFar != null &&
                    existingFar.step == farStep &&
                    ChunkPipeline.farUsable(
                        existingFar.count, existingFar.vao
                    )
                ) {
                    continue
                }
                if (!farGate.tryAcquire(k, nowMs)) {
                    cntFarSkip++
                    continue
                }
                farSubmits++
                cntFarSub++
                farCycleSubmitted = true
                val token = worldToken
                val worldRef = w
                submitChunkTask(ChunkPipeline.farPriority(dist, detail)) {
                    if (token != worldToken ||
                        ChunkPipeline.staleFarTask(
                            ChunkPipeline.distance(
                                cx, cz,
                                streamCenterX, streamCenterZ
                            ),
                            streamViewRadius
                        )
                    ) {
                        // Left behind (v1.76.0): free the slot
                        // instead of building a heightfield
                        // nobody will see; the far scan
                        // re-queues it if the player returns.
                        farGate.release(k)
                    } else {
                        try {
                            val data = FarTerrain.build(
                                worldRef, cx, cz, farStep
                            )
                            farResults.add(
                                FarResult(
                                    worldRef, token, cx, cz, data, farStep
                                )
                            )
                        } catch (e: Throwable) {
                            farGate.fail(k, System.currentTimeMillis())
                        }
                    }
                }
            }
            if (farScanCursor >= farCandidates.size) {
                farScanCursor = 0
                cntScanPasses++
                if (!farCycleSubmitted) {
                    farScanCooldownUntilMs =
                        nowMs + farScanBackoffMs
                    farScanBackoffMs =
                        ChunkPipeline.nextScanCooldownMs(
                            farScanBackoffMs
                        )
                } else {
                    farScanBackoffMs =
                        ChunkPipeline.SCAN_COOLDOWN_MS
                }
                farCycleSubmitted = false
            }
        }
    }

    /** Resident GPU bytes of one mesh (v1.85.0). */
    private fun meshGpuBytes(mesh: ChunkMesh): Long =
        if (mesh.packed) {
            ((mesh.opaqueCount + mesh.transCount) / 6)
                .toLong() * ChunkMesher.PACKED_FACE_BYTES
        } else {
            ((mesh.opaqueCount + mesh.transCount) / 6)
                .toLong() * ChunkMesher.FLOAT_FACE_BYTES
        }

    /** Deferred-deep residency accounting (v1.88.0):
     *  single place adjusting the heapParts totals. */
    private fun setDeepDeferred(mesh: ChunkMesh, faces: Int) {
        if (mesh.deepDeferredFaces > 0) {
            deepDeferredChunks--
            deepDeferredFacesResident -=
                mesh.deepDeferredFaces
        }
        mesh.deepDeferredFaces = faces
        if (faces > 0) {
            deepDeferredChunks++
            deepDeferredFacesResident += faces
        }
        if (deepDeferredChunks < 0) deepDeferredChunks = 0
        if (deepDeferredFacesResident < 0L) {
            deepDeferredFacesResident = 0L
        }
    }

    private fun deleteMeshBuffers(mesh: ChunkMesh) {
        setDeepDeferred(mesh, 0)
        gpuMeshBytes -= mesh.gpuAccountedBytes
        if (gpuMeshBytes < 0L) gpuMeshBytes = 0L
        mesh.gpuAccountedBytes = 0L
        // Reused id list (v1.60.0): was an ArrayList plus
        // a toIntArray copy per unloaded chunk.
        var idCount = 0
        // Count hoist (v6.240.0): no indices ranges
        // in mesh teardown/upload tail loops.
        val delBandCount = mesh.bands.size
        var bi = 0
        while (bi < delBandCount) {
            val band = mesh.bands[bi]
            bi++
            deleteVao(band.opaqueVao)
            deleteVao(band.transVao)
            band.opaqueVao = 0
            band.transVao = 0
            band.opaqueVaoIbo = 0
            band.transVaoIbo = 0
            if (band.opaqueVbo != 0) {
                if (idCount == glIdListScratch.size) {
                    glIdListScratch =
                        glIdListScratch.copyOf(idCount * 2)
                }
                glIdListScratch[idCount++] = band.opaqueVbo
            }
            if (band.transVbo != 0) {
                if (idCount == glIdListScratch.size) {
                    glIdListScratch =
                        glIdListScratch.copyOf(idCount * 2)
                }
                glIdListScratch[idCount++] = band.transVbo
            }
        }
        if (idCount > 0) {
            GLES30.glDeleteBuffers(idCount, glIdListScratch, 0)
            idCount = 0
        }
        val delGroupCount = mesh.groups.size
        var gi = 0
        while (gi < delGroupCount) {
            val group = mesh.groups[gi]
            gi++
            deleteVao(group.vao)
            group.vao = 0
            if (group.vbo != 0) {
                if (idCount == glIdListScratch.size) {
                    glIdListScratch =
                        glIdListScratch.copyOf(idCount * 2)
                }
                glIdListScratch[idCount++] = group.vbo
                group.vbo = 0
            }
            if (group.ebo != 0) {
                if (idCount == glIdListScratch.size) {
                    glIdListScratch =
                        glIdListScratch.copyOf(idCount * 2)
                }
                glIdListScratch[idCount++] = group.ebo
                group.ebo = 0
            }
        }
        if (idCount > 0) {
            GLES30.glDeleteBuffers(idCount, glIdListScratch, 0)
            idCount = 0
        }
        mesh.groups.clear()
        mesh.packed = false
        mesh.bands.clear()
        mesh.opaqueCount = 0
        mesh.transCount = 0
        mesh.drawable = false
        mesh.uploadedAtMs = 0L
        mesh.topY = 0
    }

    /**
     * Queue a background mesh build from a voxel snapshot. Returns true
     * when a task was submitted. If a build is already running, the
     * chunk is remembered and remeshed right after it lands.
     */
    private fun submitMesh(
        cx: Int, cz: Int, dist: Int, urgent: Boolean
    ): Boolean {
        // Backpressure (v1.81.0): when finished meshes
        // already wait for upload, building more only
        // piles up vertex arrays (and the old pending
        // cap dropped finished work outright). Pause
        // non-urgent submission; the missing scan
        // revisits once uploads drain.
        // Cached heap ratio (v1.84.0, refreshed in
        // diagTick): no Runtime JNI per submission.
        val heapRatio = heapRatioCache
        val hot = urgent || ChunkPipeline.isHot(
            dist,
            aheadDot(
                cx - streamCenterX, cz - streamCenterZ
            )
        )
        if (!ChunkPipeline.canSubmitMesh(
                pendingMeshUploads.size,
                meshGate.inFlightCount(),
                urgent, detailRadius, heapRatio,
                hot = hot
            )
        ) {
            return false
        }
        val k = key(cx, cz)
        if (meshGate.isInFlight(k)) {
            synchronized(meshDirtyAgain) { meshDirtyAgain.add(k) }
            return false
        }
        // Duplicate-build intercept (v1.81.0): a
        // finished result for this chunk already waits
        // for upload; building another now only wastes
        // a worker and an upload. Non-urgent requests
        // requeue through the coalescing window so
        // border data still refreshes after upload.
        if (!urgent && k in pendingMeshKeys) {
            // O(1) key-set check (v1.88.0), same
            // verdict and requeue as the linear scan.
            cntDupSkip++
            if (hot) {
                // Faced chunk (v5.6.0): the pending
                // upload already sorts hot-first;
                // remesh right after it lands instead
                // of serving the coalesce window.
                synchronized(meshDirtyAgain) {
                    meshDirtyAgain.add(k)
                }
                return false
            }
            val dueAt = System.currentTimeMillis() +
                ChunkPipeline.NEIGHBOUR_REMESH_DELAY_MS
            neighbourRemeshDue[k] = dueAt
            if (dueAt < neighbourEarliestDueMs) {
                neighbourEarliestDueMs = dueAt
            }
            return false
        }
        val w = state.world
        // Snapshot copy on the worker (v1.84.0):
        // the GL thread only captures column
        // references; the 18x(topY+3)x18 copy that
        // used to run here per submission (a direct
        // stream-spike source) now runs in the task
        // below with editStamp validation.
        val source = w.snapshotSource(cx, cz) ?: return false
        val snapshotAtMs = System.currentTimeMillis()
        val torches = collectTorches(w, cx, cz)
        if (!meshGate.tryAcquire(
                k, System.currentTimeMillis(),
                hotSlot = hot
            )
        ) {
            return false
        }
        // Deep-band delayed upload verdict (v1.88.0)
        // judged at submit: distance and above-ground
        // state are known here, the worker only strips.
        val deferDeep = ChunkPipeline.deepDeferred(
            dist, detailRadius, urgent, heightAboveCache
        )
        val token = worldToken
        val taskBody: () -> Unit = {
            if (token != worldToken) {
                meshGate.release(k)
            } else if (!urgent &&
                ChunkPipeline.distance(
                    cx, cz, streamCenterX, streamCenterZ
                ) > streamRadius + 2
            ) {
                // Left behind: free the slot; the missing scan
                // re-queues it if the player comes back.
                meshGate.release(k)
                synchronized(dirty) { dirty.add(k) }
            } else {
                // Copy the snapshot here (v1.84.0),
                // retrying if an edit landed mid-copy
                // (editStamp sum moved). After three
                // torn attempts the last copy is used:
                // the edit that tore it also marked
                // the chunk dirty, so a remesh follows.
                var snapshot: FlatChunkSnapshot? = null
                try {
                    var attempt = 0
                    while (true) {
                        val stampBefore = source.stampSum()
                        val snapStartNs = System.nanoTime()
                        val copied = w.chunkFlatSnapshot(source)
                        val snapUs =
                            (System.nanoTime() - snapStartNs) / 1000L
                        cntSnapBytesK.addAndGet(
                            copied.blocks.size * 2L / 1024L
                        )
                        cntSnapMaxUs.accumulateAndGet(snapUs) {
                            a, b -> maxOf(a, b)
                        }
                        if (source.stampSum() == stampBefore ||
                            attempt >= 2
                        ) {
                            snapshot = copied
                            break
                        }
                        cntSnapRetry.incrementAndGet()
                        copied.release()
                        attempt++
                    }
                    val snapshot = snapshot!!
                    // Border-plane hashes (v3.9.0) from
                    // the exact snapshot being meshed,
                    // before it returns to the pool.
                    val borderHashes =
                        snapshot.borderHashes()
                    val mesh = ChunkMesher.buildFlat(
                        snapshot, torches, state.nativeMeshing
                    )
                    // Partition, then let the raw mesh
                    // go (v1.83.0): only band data and
                    // face counts travel to the GL
                    // thread. Face conservation between
                    // mesh and bands is unit tested.
                    val partitioned =
                        ChunkMesher.partitionBands(
                            mesh,
                            ChunkMesher.surfaceMinY(snapshot)
                        )
                    // Deep-band delayed upload (v1.88.0):
                    // strip deep bands before packing so
                    // packing, direct buffers, upload
                    // bytes and GPU residency are all
                    // saved; surface bands are whole.
                    // Face counts below then cover only
                    // what uploads (conservation: surface
                    // + deferred = partitioned total).
                    val stripped = if (deferDeep) {
                        ChunkMesher.stripDeepBands(partitioned)
                    } else {
                        ChunkMesher.StrippedBands(
                            partitioned, 0
                        )
                    }
                    val bands = stripped.bands
                    // Pack on the worker (v1.85.0):
                    // direct buffers travel to the GL
                    // thread, float arrays are released
                    // here. Null plan = float fallback.
                    val plan = ChunkMesher.packBands(bands)
                    (if (urgent) {
                        urgentMeshResults
                    } else {
                        meshResults
                    }).add(
                        MeshResult(
                            w, token, cx, cz, urgent,
                            snapshot.topY,
                            bands,
                            opaqueFaces = if (
                                stripped.deferredFaces > 0
                            ) {
                                bands.sumOf { it.opaqueFaces }
                            } else {
                                mesh.opaque.size /
                                    ChunkMesher.FACE_FLOATS
                            },
                            transFaces = if (
                                stripped.deferredFaces > 0
                            ) {
                                bands.sumOf { it.transFaces }
                            } else {
                                mesh.trans.size /
                                    ChunkMesher.FACE_FLOATS
                            },
                            snapshotAtMs = snapshotAtMs,
                            plan = plan,
                            deepDeferredFaces =
                                stripped.deferredFaces,
                            borderHashes = borderHashes
                        )
                    )
                } catch (e: Throwable) {
                    meshGate.fail(k, System.currentTimeMillis())
                    synchronized(dirty) { dirty.add(k) }
                } finally {
                    // The mesh holds its own vertex arrays; the
                    // snapshot blocks are dead after buildFlat.
                    snapshot?.release()
                }
            }
        }
        if (hot && !urgent) cntHotSub++
        if (urgent) {
            urgentExecutor.execute(taskBody)
        } else {
            submitChunkTask(
                ChunkPipeline.priority(
                    dist, urgent,
                    aheadDot(
                        cx - streamCenterX,
                        cz - streamCenterZ
                    )
                ),
                taskBody
            )
        }
        return true
    }

    /**
     * Torch/campfire light sources around a chunk (simplified
     * light), flat (x, y, z, scale) quadruples (v1.56.0):
     * one growable array written directly, instead of a list
     * of per-light arrays the mesher then re-filtered and
     * re-flattened. Same lights, same order, same values.
     */
    // Kept test for one cached structure light: dropped
    // only when its chunk is loaded and the block there
    // is no longer a light (dug out since generation).
    private fun structureLightKept(
        w: World, light: FloatArray
    ): Boolean {
        val lx = floor(light[0]).toInt()
        val ly = floor(light[1]).toInt()
        val lz = floor(light[2]).toInt()
        if (!w.isChunkLoaded(w.chunkXOf(lx), w.chunkZOf(lz))) {
            return true
        }
        val b = w.get(lx, ly, lz)
        return b == Blocks.TORCH || b == Blocks.CAMPFIRE ||
            b == Blocks.EMBER_BLOCK ||
            b == Blocks.SIGNAL_LAMP_ON ||
            Building.isLantern(b)
    }

    private fun collectTorches(w: World, cx: Int, cz: Int): FloatArray {
        // Exact-size fill (v1.60.0): the old shape boxed a
        // capturing addLight closure, snapshotted nine
        // IntArrays from the light index, grew the result
        // by doubling and trimmed it with a final copy.
        // Now: count placed + kept structure lights, one
        // allocation, direct writes. Same lights, same
        // order (placed 3x3 chunks, then structure), same
        // values.
        val placedScale = if (state.lightingIndex >= 2) 1.3f else 1f
        var placed = 0
        for (dz in -1..1) for (dx in -1..1) {
            placed += w.lightEditCount(cx + dx, cz + dz)
        }
        // Structure lights are seed-determined: cache per chunk
        // instead of rescanning village regions per submission.
        val structureLights = structureLightCache.getOrPut(key(cx, cz)) {
            var drop = ChunkPipeline.cacheTrimCount(
                structureLightCache.size
            )
            if (drop > 0) {
                val it = structureLightCache.keys.iterator()
                while (drop > 0 && it.hasNext()) {
                    it.next(); it.remove(); drop--
                }
            }
            w.structureLights(cx, cz)
        }
        if (structureKeptScratch.size < structureLights.size) {
            structureKeptScratch = BooleanArray(
                maxOf(
                    structureLights.size,
                    structureKeptScratch.size * 2
                )
            )
        }
        var kept = 0
        // Count hoist (v6.234.0): no indices range,
        // shared by both passes below.
        val structureLightCount = structureLights.size
        var li = 0
        while (li < structureLightCount) {
            val verdict =
                structureLightKept(w, structureLights[li])
            structureKeptScratch[li] = verdict
            if (verdict) kept++
            li++
        }
        if (placed + kept == 0) return ChunkMesher.EMPTY_TORCHES
        val torches = FloatArray((placed + kept) * 4)
        var count = 0
        // Placed lights from the world's light-edit index
        // (v1.52.0): the old scan walked every player edit
        // in the nine surrounding chunks on every mesh
        // submission, so remeshing near a big build paid for
        // the whole build each time. The index holds exactly
        // the edits the scan matched.
        for (dz in -1..1) for (dx in -1..1) {
            count = w.writeLightEdits(
                cx + dx, cz + dz, placedScale, torches, count
            )
        }
        li = 0
        while (li < structureLightCount) {
            val cur = li++
            if (!structureKeptScratch[cur]) continue
            if (count + 4 > torches.size) break
            val light = structureLights[cur]
            torches[count++] = light[0]
            torches[count++] = light[1]
            torches[count++] = light[2]
            torches[count++] = light[3]
        }
        return if (count == torches.size) {
            torches
        } else {
            torches.copyOf(count)
        }
    }

    /**
     * Upload one finished mesh. Returns false (and queues a rebuild)
     * when the GL upload fails, instead of leaving an empty record
     * that blocks the chunk forever.
     */
    /**
     * Upload one slice of a finished mesh (v1.81.0):
     * at most [floatBudget] floats this call, resuming
     * from the progress in [result]. The mesh becomes
     * drawable (counts, placeholder freed, dirty-again
     * honoured) only when every band/pass has landed,
     * so a half-uploaded mesh never draws and the old
     * mesh keeps drawing meanwhile. Returns floats
     * uploaded this call. A single pass array larger
     * than the budget is split with glBufferSubData
     * offsets; allocation happens on its first slice.
     */
    /**
     * Sliced packed upload (v1.85.0): vertex segments
     * (per band/pass, straight from the worker's
     * direct buffers, zero copy) then group index
     * segments, under the same byte budget, 64KB
     * slice step and time deadline as the float
     * path. Fresh group buffers are allocated beside
     * the live mesh; only when every byte has landed
     * are bands/groups swapped in atomically and the
     * old buffers deleted, so a half-uploaded chunk
     * never draws and the old mesh keeps drawing
     * meanwhile. Returns budget floats used
     * (bytes / 4).
     */
    private fun uploadPackedSlice(
        result: MeshResult, mesh: ChunkMesh,
        floatBudget: Int, deadlineNs: Long
    ): Int {
        val plan = result.plan ?: return 0
        // Segment table (v1.92.0): a pure function of
        // bands + plan, built once and cached on the
        // result; the old shape rebuilt six ArrayLists
        // with boxed adds on every slice call (about
        // five calls per packed chunk, GL thread).
        // Stride 6: kind, group, band, pass, dst, bytes.
        val segs = result.packedSegments
            ?: ChunkMesher.packedSegmentTable(
                result.bands, plan
            ).also { result.packedSegments = it }
        val segCount = segs.size / ChunkMesher.SEG_STRIDE
        while (result.newGroups.size < plan.groups.size) {
            result.newGroups.add(ChunkMesh.Group())
        }
        var byteBudget = floatBudget * 4
        var usedBytes = 0
        while (result.upSeg < segCount && byteBudget > 0) {
            if (usedBytes > 0 &&
                System.nanoTime() >= deadlineNs
            ) {
                break
            }
            val seg = result.upSeg
            val segAt = seg * ChunkMesher.SEG_STRIDE
            val group = result.newGroups[segs[segAt + 1]]
            val isIndex = segs[segAt] == 1
            // Allocate the group buffer on first touch.
            if (result.upByteOffset == 0) {
                val existing = if (isIndex) group.ebo else group.vbo
                if (existing == 0) {
                    val ids = IntArray(1)
                    GLES30.glGenBuffers(1, ids, 0)
                    if (ids[0] == 0) {
                        result.upOk = false
                    } else {
                        val target = if (isIndex) {
                            GLES30.GL_ELEMENT_ARRAY_BUFFER
                        } else {
                            GLES30.GL_ARRAY_BUFFER
                        }
                        GLES30.glBindBuffer(target, ids[0])
                        GLES30.glBufferData(
                            target,
                            if (isIndex) {
                                plan.groups[segs[segAt + 1]]
                                    .indexBytes
                            } else {
                                plan.groups[segs[segAt + 1]]
                                    .vertexBytes
                            },
                            null, GLES30.GL_STATIC_DRAW
                        )
                        GLES30.glBindBuffer(target, 0)
                        if (isIndex) {
                            group.ebo = ids[0]
                        } else {
                            group.vbo = ids[0]
                        }
                    }
                }
            }
            val remaining = segs[segAt + 5] - result.upByteOffset
            val slice = minOf(
                remaining, byteBudget,
                ChunkPipeline.MAX_UPLOAD_SLICE_FLOATS * 4
            )
            if (slice <= 0) break
            val sliceFloats = (slice + 3) / 4
            if (sliceFloats > cntUpSliceMax) {
                cntUpSliceMax = sliceFloats
            }
            result.upStarted = true
            val bufferId = if (isIndex) group.ebo else group.vbo
            if (bufferId != 0) {
                val src = if (isIndex) {
                    plan.groups[segs[segAt + 1]].indexData
                } else if (segs[segAt + 3] == 0) {
                    result.bands[segs[segAt + 2]].packedOpaque
                } else {
                    result.bands[segs[segAt + 2]].packedTrans
                }
                if (src == null) {
                    result.upOk = false
                } else {
                    // Zero copy: the worker's direct
                    // buffer is handed to GL as-is,
                    // windowed to this slice.
                    val view = src.duplicate()
                    view.position(result.upByteOffset)
                    view.limit(result.upByteOffset + slice)
                    val target = if (isIndex) {
                        GLES30.GL_ELEMENT_ARRAY_BUFFER
                    } else {
                        GLES30.GL_ARRAY_BUFFER
                    }
                    GLES30.glBindBuffer(target, bufferId)
                    GLES30.glBufferSubData(
                        target,
                        segs[segAt + 4] + result.upByteOffset,
                        slice, view
                    )
                    GLES30.glBindBuffer(target, 0)
                }
            } else {
                result.upOk = false
            }
            result.upByteOffset += slice
            byteBudget -= slice
            usedBytes += slice
            if (result.upByteOffset >= segs[segAt + 5]) {
                result.upSeg++
                result.upByteOffset = 0
            }
        }
        if (result.upSeg < segCount) {
            return (usedBytes + 3) / 4
        }
        // All bytes landed: build VAOs, then swap.
        result.upPackedDone = true
        result.upBand = result.bands.size
        if (result.upOk) {
            val newGroupCount = result.newGroups.size
            var g = 0
            while (g < newGroupCount) {
                val group = result.newGroups[g]
                g++
                val ids = IntArray(1)
                GLES30.glGenVertexArrays(1, ids, 0)
                if (ids[0] == 0 || group.vbo == 0 ||
                    group.ebo == 0
                ) {
                    result.upOk = false
                    break
                }
                group.vao = ids[0]
                GLES30.glBindVertexArray(group.vao)
                GLES30.glBindBuffer(
                    GLES30.GL_ARRAY_BUFFER, group.vbo
                )
                GLES30.glEnableVertexAttribArray(0)
                GLES30.glVertexAttribIPointer(
                    0, 2, GLES30.GL_UNSIGNED_INT,
                    ChunkMesher.PACKED_VERTEX_BYTES, 0
                )
                GLES30.glBindBuffer(
                    GLES30.GL_ELEMENT_ARRAY_BUFFER, group.ebo
                )
                GLES30.glBindVertexArray(0)
                GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
            }
        }
        val meshKey = key(result.cx, result.cz)
        if (!result.upOk) {
            // Drop the fresh groups, keep the old mesh
            // drawing, queue the self-heal remesh.
            val failGroupCount = result.newGroups.size
            var g = 0
            while (g < failGroupCount) {
                val group = result.newGroups[g]
                g++
                deleteVao(group.vao)
                val ids = IntArray(2)
                var n = 0
                if (group.vbo != 0) ids[n++] = group.vbo
                if (group.ebo != 0) ids[n++] = group.ebo
                if (n > 0) GLES30.glDeleteBuffers(n, ids, 0)
            }
            result.newGroups.clear()
            mesh.drawable = mesh.bands.isNotEmpty() &&
                mesh.drawable
            mesh.needsRemesh = true
            synchronized(dirty) { dirty.add(meshKey) }
            return (usedBytes + 3) / 4
        }
        val uploadedAt = mesh.uploadedAtMs
        deleteMeshBuffers(mesh)
        mesh.uploadedAtMs = uploadedAt
        mesh.bands.clear()
        val resultBandCount = result.bands.size
        var bi = 0
        while (bi < resultBandCount) {
            val data = result.bands[bi]
            bi++
            val band = ChunkMesh.Band()
            band.minY = data.minY
            band.maxY = data.maxY
            band.deep = data.deep
            band.group = data.group
            band.opaqueCount = data.opaqueFaces * 6
            band.transCount = data.transFaces * 6
            band.opaqueIndexOffset = data.opaqueIndexOffset
            band.transIndexOffset = data.transIndexOffset
            mesh.bands.add(band)
        }
        mesh.groups.clear()
        mesh.groups.addAll(result.newGroups)
        result.newGroups.clear()
        mesh.packed = true
        mesh.opaqueCount = result.opaqueFaces * 6
        mesh.transCount = result.transFaces * 6
        mesh.gpuAccountedBytes = meshGpuBytes(mesh)
        gpuMeshBytes += mesh.gpuAccountedBytes
        mesh.meshedEmpty = result.bands.isEmpty()
        mesh.drawable = mesh.bands.isNotEmpty()
        mesh.needsRemesh = false
        setDeepDeferred(mesh, result.deepDeferredFaces)
        // All-deep chunk (v1.88.0): no surface band
        // landed, so the far placeholder keeps
        // covering until deep bands restore.
        if (mesh.drawable || (mesh.meshedEmpty &&
                result.deepDeferredFaces == 0)
        ) {
            val placeholder = farChunks.remove(meshKey)
            if (placeholder != null) {
                deleteFarBuffers(placeholder)
                farSnapshotDirty = true
            }
        }
        mesh.topY = result.topY
            mesh.snapshotAtMs = result.snapshotAtMs
        mesh.borderHashes = result.borderHashes
        mesh.snapshotTopY = result.topY
        if (mesh.uploadedAtMs == 0L) {
            mesh.uploadedAtMs = System.nanoTime() / 1_000_000L
        }
        val again = synchronized(meshDirtyAgain) {
            meshDirtyAgain.remove(meshKey)
        }
        if (again) synchronized(dirty) { dirty.add(meshKey) }
        return (usedBytes + 3) / 4
    }

    private fun uploadMeshSlice(
        result: MeshResult, floatBudget: Int,
        deadlineNs: Long = Long.MAX_VALUE
    ): Int {
        if (floatBudget <= 0) return 0
        val meshKey = key(result.cx, result.cz)
        val mesh = chunks.getOrPut(meshKey) {
            chunkSnapshotDirty = true
            ChunkMesh()
        }
        mesh.cx = result.cx
        mesh.cz = result.cz
        if (result.plan != null) {
            if (packedProgramLink != 1) {
                // Packed shader unusable on this
                // driver and the float arrays are
                // already released: latch packing off
                // for the session and remesh this
                // chunk through the float path.
                ChunkMesher.PACKED_VERTICES = false
                result.upBand = result.bands.size
                mesh.needsRemesh = true
                synchronized(dirty) { dirty.add(meshKey) }
                DiagLog.add(
                    "texevent packed program unusable, " +
                        "packing latched off"
                )
                return 0
            }
            return uploadPackedSlice(
                result, mesh, floatBudget, deadlineNs
            )
        }
        if (mesh.packed && !result.upStarted) {
            // Format switch packed -> float (oversize
            // band): old packed bands share Band
            // objects with the float upload, so drop
            // them first rather than draw new counts
            // against old index offsets.
            val uploadedAt = mesh.uploadedAtMs
            deleteMeshBuffers(mesh)
            mesh.uploadedAtMs = uploadedAt
        }
        var budgetLeft = floatBudget
        var used = 0
        while (result.upBand < result.bands.size &&
            budgetLeft > 0
        ) {
            val index = result.upBand
            val bandData = result.bands[index]
            while (mesh.bands.size <= index) {
                mesh.bands.add(ChunkMesh.Band())
            }
            val band = mesh.bands[index]
            if (result.upPass == 0 && result.upOffset == 0) {
                band.minY = bandData.minY
                band.maxY = bandData.maxY
                band.deep = bandData.deep
            }
            val data = if (result.upPass == 0) {
                bandData.opaque
            } else {
                bandData.trans
            }
            if (data.isEmpty()) {
                // Empty pass skips GL entirely (v1.31.0).
                if (result.upPass == 0) {
                    band.opaqueCount = 0
                    deleteVao(band.opaqueVao)
                    band.opaqueVao = 0
                    band.opaqueVaoIbo = 0
                } else {
                    band.transCount = 0
                    deleteVao(band.transVao)
                    band.transVao = 0
                    band.transVaoIbo = 0
                }
                advanceUploadPass(result)
                continue
            }
            // 64KB slice step + time budget
            // (v1.84.0): after the first slice of
            // this call, stop at the deadline and
            // resume next frame from upOffset.
            if (used > 0 &&
                System.nanoTime() >= deadlineNs
            ) {
                break
            }
            val slice = minOf(
                ChunkPipeline.uploadSlice(
                    data.size - result.upOffset, budgetLeft
                ),
                ChunkPipeline.MAX_UPLOAD_SLICE_FLOATS
            )
            if (slice <= 0) break
            if (slice > cntUpSliceMax) {
                cntUpSliceMax = slice
            }
            result.upStarted = true
            val vbo = uploadSlice(
                if (result.upPass == 0) {
                    band.opaqueVbo
                } else {
                    band.transVbo
                },
                if (result.upPass == 0) {
                    band.opaqueCap
                } else {
                    band.transCap
                },
                data, result.upOffset, slice
            )
            // VBO failure keeps the old handle/cap
            // (v1.84.0): overwriting with 0 leaked
            // the previous buffer name for the rest
            // of the session.
            if (vbo != 0) {
                if (result.upPass == 0) {
                    band.opaqueCap = lastUploadCap
                    band.opaqueVbo = vbo
                } else {
                    band.transCap = lastUploadCap
                    band.transVbo = vbo
                }
            } else {
                result.upOk = false
            }
            result.upOffset += slice
            budgetLeft -= slice
            used += slice
            if (result.upOffset >= data.size) {
                // Pass complete: publish count + VAO.
                val faces = data.size /
                    ChunkMesher.INDEXED_FACE_FLOATS
                if (result.upPass == 0) {
                    band.opaqueCount = faces * 6
                    band.opaqueVao = reuseOrMakeVao(
                        band.opaqueVao, band.opaqueVaoIbo,
                        vbo, faces, chunkFormat = true
                    )
                    band.opaqueVaoIbo = quadIbo
                    if (band.opaqueVao == 0) result.upOk = false
                } else {
                    band.transCount = faces * 6
                    band.transVao = reuseOrMakeVao(
                        band.transVao, band.transVaoIbo,
                        vbo, faces, chunkFormat = true
                    )
                    band.transVaoIbo = quadIbo
                    if (band.transVao == 0) result.upOk = false
                }
                advanceUploadPass(result)
            }
        }
        if (!result.uploadDone) return used
        // All bands landed: surplus bands deleted so
        // GPU memory tracks the current mesh.
        while (mesh.bands.size > result.bands.size) {
            val surplus = mesh.bands.removeAt(mesh.bands.size - 1)
            deleteVao(surplus.opaqueVao)
            deleteVao(surplus.transVao)
            var idCount = 0
            if (surplus.opaqueVbo != 0) {
                glIdListScratch[idCount++] = surplus.opaqueVbo
            }
            if (surplus.transVbo != 0) {
                glIdListScratch[idCount++] = surplus.transVbo
            }
            if (idCount > 0) {
                GLES30.glDeleteBuffers(
                    idCount, glIdListScratch, 0
                )
            }
        }
        if (!result.upOk) {
            mesh.drawable = false
            mesh.needsRemesh = true
            synchronized(dirty) { dirty.add(meshKey) }
            return used
        }
        mesh.opaqueCount = result.opaqueFaces * 6
        mesh.transCount = result.transFaces * 6
        gpuMeshBytes -= mesh.gpuAccountedBytes
        mesh.gpuAccountedBytes = meshGpuBytes(mesh)
        gpuMeshBytes += mesh.gpuAccountedBytes
        if (gpuMeshBytes < 0L) gpuMeshBytes = 0L
        if (result.bands.isNotEmpty()) cntPackedFallback++
        // Bands partition empty exactly when the raw
        // mesh was empty (v1.83.0).
        mesh.meshedEmpty = result.bands.isEmpty()
        setDeepDeferred(mesh, result.deepDeferredFaces)
        var anyDrawable = false
        val drawableBandCount = mesh.bands.size
        var bi = 0
        while (bi < drawableBandCount) {
            val band = mesh.bands[bi]
            bi++
            if ((band.opaqueVao != 0 &&
                    band.opaqueCount > 0) ||
                (band.transVao != 0 &&
                    band.transCount > 0)
            ) {
                anyDrawable = true
                break
            }
        }
        mesh.drawable = anyDrawable
        mesh.needsRemesh = false
        if (mesh.drawable || (mesh.meshedEmpty &&
                result.deepDeferredFaces == 0)
        ) {
            val placeholder = farChunks.remove(meshKey)
            if (placeholder != null) {
                deleteFarBuffers(placeholder)
                farSnapshotDirty = true
            }
        }
        mesh.topY = result.topY
            mesh.snapshotAtMs = result.snapshotAtMs
        mesh.borderHashes = result.borderHashes
        mesh.snapshotTopY = result.topY
        if (mesh.uploadedAtMs == 0L) {
            mesh.uploadedAtMs = System.nanoTime() / 1_000_000L
        }
        val again = synchronized(meshDirtyAgain) {
            meshDirtyAgain.remove(meshKey)
        }
        if (again) synchronized(dirty) { dirty.add(meshKey) }
        return used
    }

    private fun advanceUploadPass(result: MeshResult) {
        result.upOffset = 0
        if (result.upPass == 0) {
            result.upPass = 1
        } else {
            result.upPass = 0
            result.upBand++
        }
    }

    /**
     * Upload [count] floats of [data] at [offset]
     * (v1.81.0 slice): first slice allocates the
     * grown capacity empty, every slice lands with
     * glBufferSubData at its byte offset. Returns the
     * VBO id or 0; [lastUploadCap] carries capacity.
     */
    private fun uploadSlice(
        oldVbo: Int, oldCap: Int, data: FloatArray,
        offset: Int, count: Int
    ): Int {
        var vbo = oldVbo
        if (vbo == 0) {
            val ids = IntArray(1)
            GLES30.glGenBuffers(1, ids, 0)
            vbo = ids[0]
            if (vbo == 0) {
                lastUploadCap = 0
                return 0
            }
        }
        val buf = directBuffer(max(1, count))
        buf.put(data, offset, count).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        if (offset == 0 && (oldVbo == 0 || data.size > oldCap)) {
            val cap = max(data.size, oldCap + oldCap / 2)
            GLES30.glBufferData(
                GLES30.GL_ARRAY_BUFFER, cap * 4, null,
                GLES30.GL_STATIC_DRAW
            )
            lastUploadCap = cap
        } else {
            lastUploadCap = oldCap
        }
        GLES30.glBufferSubData(
            GLES30.GL_ARRAY_BUFFER, offset * 4, count * 4, buf
        )
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return vbo
    }

    /** Capacity after the last [upload] call (GL thread only). */
    private var lastUploadCap = 0

    /**
     * Upload vertex floats; returns the VBO id, or 0 on GL failure.
     * When the existing allocation is big enough the data goes in
     * with glBufferSubData instead of reallocating the GPU buffer
     * on every remesh (v1.14.0); growth keeps headroom.
     */
    private fun upload(oldVbo: Int, oldCap: Int, data: FloatArray): Int {
        var vbo = oldVbo
        if (vbo == 0) {
            // Independent array (v1.79.0 alias audit).
            val ids = IntArray(1)
            GLES30.glGenBuffers(1, ids, 0)
            vbo = ids[0]
            if (vbo == 0) {
                lastUploadCap = 0
                return 0
            }
        }
        // Buffer sized for the grown capacity too (v1.43.0):
        // cap can exceed data.size (headroom growth), and
        // glBufferData(cap * 4) read past a buffer sized only
        // for the data whenever the shared direct buffer had
        // not already grown larger for other reasons.
        val grownCap = max(data.size, oldCap + oldCap / 2)
        val buf = directBuffer(max(1, grownCap))
        buf.put(data).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        if (oldVbo != 0 && data.size <= oldCap) {
            GLES30.glBufferSubData(
                GLES30.GL_ARRAY_BUFFER, 0, data.size * 4, buf
            )
            lastUploadCap = oldCap
        } else {
            val cap = grownCap
            // Static usage (v1.28.0): chunk/far meshes are drawn
            // many frames per upload; dynamic told the driver
            // the opposite. Allocate the grown capacity
            // empty, then upload only the real floats
            // (v1.80.0): the old single call uploaded the
            // whole capacity including the garbage tail
            // past data.size — up to ~1.5x the bytes on
            // every growing band upload during loading.
            GLES30.glBufferData(
                GLES30.GL_ARRAY_BUFFER, cap * 4, null,
                GLES30.GL_STATIC_DRAW
            )
            GLES30.glBufferSubData(
                GLES30.GL_ARRAY_BUFFER, 0, data.size * 4, buf
            )
            lastUploadCap = cap
        }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return vbo
    }

    // ---- GL helpers --------------------------------------------------------

    private fun linkStatus(p: Int): Int {
        if (p == 0) return 0
        val iv = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, iv, 0)
        return iv[0]
    }

    /**
     * Build a program with compile/link status checked and
     * logged (v1.78.0): the old unchecked build could hand
     * back an unlinked program whose draws silently no-op
     * — a transparent world with healthy draw counters and
     * a grey fallback that never executes.
     */
    private fun buildProgram(
        vert: String, frag: String, tag: String
    ): Int {
        fun shader(type: Int, src: String): Int {
            val id = GLES30.glCreateShader(type)
            GLES30.glShaderSource(id, src)
            GLES30.glCompileShader(id)
            val iv = IntArray(1)
            GLES30.glGetShaderiv(
                id, GLES30.GL_COMPILE_STATUS, iv, 0
            )
            if (iv[0] == 0) {
                DiagLog.add(
                    "texevent shader compile failed " + tag +
                        " type=" + type + " log=" +
                        GLES30.glGetShaderInfoLog(id)
                            .replace('\n', ' ').take(300)
                )
            }
            return id
        }
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, shader(GLES30.GL_VERTEX_SHADER, vert))
        GLES30.glAttachShader(p, shader(GLES30.GL_FRAGMENT_SHADER, frag))
        GLES30.glLinkProgram(p)
        if (linkStatus(p) != 1) {
            DiagLog.add(
                "texevent program link failed " + tag +
                    " id=" + p + " log=" +
                    GLES30.glGetProgramInfoLog(p)
                        .replace('\n', ' ').take(300)
            )
        }
        return p
    }

    /** Atlas parameters, re-asserted on every upload and
     *  every world draw (v1.75.0): panels/HUD share this
     *  context and must not be able to leave the atlas with
     *  a mipmap filter it has no mipmaps for, or a wrap mode
     *  that samples outside the atlas. */
    private fun atlasTexParams() {
        // Pixel style wants crisp nearest; realistic reads
        // better linear. Mipmaps are generated on upload, so
        // the min filter names a mipmap mode explicitly.
        // Pixel style: nearest magnification keeps the
        // crisp look, but NEAREST_MIPMAP_NEAREST made
        // flat ice/snow shimmer with moire at altitude
        // (v1.80.0) — trilinear minification blends mip
        // levels while texels stay hard up close.
        val minFilter = if (Textures.style == 1) {
            GLES30.GL_LINEAR_MIPMAP_LINEAR
        } else {
            GLES30.GL_NEAREST_MIPMAP_LINEAR
        }
        val magFilter = if (Textures.style == 1) {
            GLES30.GL_LINEAR
        } else {
            GLES30.GL_NEAREST
        }
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MIN_FILTER, minFilter
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MAG_FILTER, magFilter
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE
        )
        // Explicit mip range (v1.78.0): a stale MAX_LEVEL
        // below the generated chain makes the texture
        // incomplete and every sample transparent.
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_BASE_LEVEL, 0
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MAX_LEVEL,
            AtlasTextureState.maxMipLevel(
                Textures.COLS * Textures.TILE,
                Textures.ROWS * Textures.TILE
            )
        )
        // Anisotropic filtering where the driver offers
        // it (v1.80.0): grazing-angle ground (ice lakes
        // from altitude) stops smearing/shimmering.
        // EXT enum values; guarded so a driver without
        // the extension just keeps trilinear.
        try {
            if (anisoMaxCache < 0f) {
                GLES30.glGetFloatv(0x84FF, anisoScratch, 0)
                anisoMaxCache = anisoScratch[0]
            }
            if (anisoMaxCache > 1f) {
                GLES30.glTexParameterf(
                    GLES30.GL_TEXTURE_2D, 0x84FE,
                    minOf(8f, anisoMaxCache)
                )
            }
        } catch (e: Throwable) {
            // Optional extension; ignore.
        }
    }

    /** Upload the atlas image into [id] with parameters and
     *  mipmaps (v1.75.0). Cached atlas bitmap is shared with
     *  the isometric block icons; do not recycle it. */
    private fun uploadAtlasImage(id: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        atlasTexParams()
        GLUtils.texImage2D(
            GLES30.GL_TEXTURE_2D, 0, Textures.atlas(), 0
        )
        val upErr = GLES30.glGetError()
        if (upErr != GLES30.GL_NO_ERROR) {
            DiagLog.add(
                "texevent atlas texImage glErr=" + upErr +
                    " id=" + id
            )
        }
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        val mipErr = GLES30.glGetError()
        if (mipErr != GLES30.GL_NO_ERROR) {
            // A failed mipmap build leaves the texture
            // incomplete under a mipmap min filter
            // (v1.79.0): name it separately.
            DiagLog.add(
                "texevent atlas mipmap glErr=" + mipErr +
                    " id=" + id
            )
        }
        atlasTexParams()
        atlasUploadCount++
        val err = GLES30.glGetError()
        if (err != GLES30.GL_NO_ERROR) {
            DiagLog.add(
                "texevent atlas upload glErr=" + err +
                    " id=" + id + " style=" + Textures.style
            )
        }
    }

    /** Bind the atlas for the world passes and re-assert its
     *  parameters (v1.75.0): four cheap calls per frame so no
     *  earlier draw in this context can leave chunk faces
     *  sampling a transparent or incomplete texture. */
    private fun bindAtlasForWorld(
        reassertParams: Boolean = true
    ) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        // Parameters are texture-object state and nothing
        // between the far and chunk passes changes them,
        // so the second bind per frame only re-binds
        // (v1.79.0): six fewer GL calls per frame, the
        // full re-assert still runs before the far pass.
        if (reassertParams) atlasTexParams()
    }

    private fun uploadTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        if (ids[0] != 0) uploadAtlasImage(ids[0])
        return ids[0]
    }

    companion object {
        private val RAINBOW_COLORS = arrayOf(
            floatArrayOf(0.92f, 0.25f, 0.22f),
            floatArrayOf(0.95f, 0.55f, 0.18f),
            floatArrayOf(0.96f, 0.85f, 0.25f),
            floatArrayOf(0.35f, 0.80f, 0.35f),
            floatArrayOf(0.25f, 0.55f, 0.92f),
            floatArrayOf(0.35f, 0.32f, 0.85f),
            floatArrayOf(0.62f, 0.35f, 0.85f)
        )
        private val LEAF_GREEN = floatArrayOf(0.35f, 0.68f, 0.28f)
        private val LEAF_PETAL = floatArrayOf(0.98f, 0.72f, 0.82f)
        private val LEAF_MAPLE = floatArrayOf(0.92f, 0.48f, 0.16f)
        private val LEAF_SNOW = floatArrayOf(0.95f, 0.97f, 1f)
        private val LEAF_SAND = floatArrayOf(0.90f, 0.78f, 0.52f)
        private val LEAF_MIST = floatArrayOf(0.88f, 0.92f, 0.96f)
        // Static colour tables (v1.22.0): were rebuilt per entity
        // per frame in the draw paths.
        private val REMOTE_SHIRTS = arrayOf(
            floatArrayOf(0.20f, 0.55f, 0.85f),
            floatArrayOf(0.85f, 0.35f, 0.30f),
            floatArrayOf(0.30f, 0.75f, 0.40f),
            floatArrayOf(0.90f, 0.70f, 0.20f),
            floatArrayOf(0.65f, 0.40f, 0.85f)
        )
        private val VILLAGER_SHIRTS = arrayOf(
            floatArrayOf(0.34f, 0.56f, 0.28f),
            floatArrayOf(0.62f, 0.30f, 0.20f),
            floatArrayOf(0.24f, 0.42f, 0.66f),
            floatArrayOf(0.52f, 0.52f, 0.56f)
        )
        private val VILLAGER_PANTS = arrayOf(
            floatArrayOf(0.42f, 0.32f, 0.20f),
            floatArrayOf(0.34f, 0.26f, 0.20f),
            floatArrayOf(0.26f, 0.30f, 0.40f),
            floatArrayOf(0.36f, 0.34f, 0.32f)
        )
        private val DIRS = arrayOf(
            intArrayOf(1, 0, 0), intArrayOf(-1, 0, 0),
            intArrayOf(0, 1, 0), intArrayOf(0, -1, 0),
            intArrayOf(0, 0, 1), intArrayOf(0, 0, -1)
        )
        private val SHADES = floatArrayOf(0.82f, 0.82f, 1f, 0.55f, 0.92f, 0.7f)
        private val FACES = arrayOf(
            // +x
            arrayOf(
                floatArrayOf(1f, 0f, 1f), floatArrayOf(1f, 0f, 0f),
                floatArrayOf(1f, 1f, 0f), floatArrayOf(1f, 1f, 1f)
            ),
            // -x
            arrayOf(
                floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 1f),
                floatArrayOf(0f, 1f, 1f), floatArrayOf(0f, 1f, 0f)
            ),
            // +y
            arrayOf(
                floatArrayOf(0f, 1f, 1f), floatArrayOf(1f, 1f, 1f),
                floatArrayOf(1f, 1f, 0f), floatArrayOf(0f, 1f, 0f)
            ),
            // -y
            arrayOf(
                floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 0f, 0f),
                floatArrayOf(1f, 0f, 1f), floatArrayOf(0f, 0f, 1f)
            ),
            // +z
            arrayOf(
                floatArrayOf(0f, 0f, 1f), floatArrayOf(1f, 0f, 1f),
                floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 1f, 1f)
            ),
            // -z
            arrayOf(
                floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, 0f),
                floatArrayOf(0f, 1f, 0f), floatArrayOf(1f, 1f, 0f)
            )
        )

        private const val VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 2) in float aShade;
uniform mat4 uMvp;
uniform vec3 uCam;
uniform vec3 uOrigin;
out vec2 vUv;
out float vShade;
out float vDist;
void main() {
    vUv = aUv;
    vShade = aShade;
    vec3 rel = aPos - uOrigin;
    vDist = distance(rel, uCam);
    gl_Position = uMvp * vec4(rel, 1.0);
}
"""
        private const val FRAG = """#version 300 es
precision mediump float;
uniform sampler2D uTex;
uniform float uBright;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uFogStart;
uniform float uFogEnd;
uniform float uTime;
uniform float uChunkFade;
uniform float uQuality;
uniform vec3 uSunTint;
uniform float uOpaqueFallback;
in vec2 vUv;
in float vShade;
in float vDist;
out vec4 fragColor;
void main() {
    vec2 uv = vUv;
    // Water tile 11 (col 3, row 1 of the 8x25 atlas): ripple UVs
    // Atlas rows (v6.219.0): far shaders still used the old
    // 19-row constants after ROWS grew to 25, so far water/
    // waterfall/cutout tile tests all missed their tiles.
    // and force translucency. The shipped tile is opaque, which
    // made every lake a solid blue block (v1.24.0 fix); the old
    // ripple bounds also predated the taller atlas.
    float alphaMul = 1.0;
    if (uv.x > 0.375 && uv.x < 0.5 && uv.y > 0.04 && uv.y < 0.08) {
        float rippleAmp = 0.006 *
            (0.30 + 0.70 * clamp(1.0 - vDist / 140.0, 0.0, 1.0) * clamp(1.0 - vDist / 140.0, 0.0, 1.0) * clamp(1.0 - vDist / 140.0, 0.0, 1.0) * (clamp(1.0 - vDist / 140.0, 0.0, 1.0) * (clamp(1.0 - vDist / 140.0, 0.0, 1.0) * 6.0 - 15.0) + 10.0)); // Ripple fade (v6.425.0) knee (v6.445.0) quintic (v6.499.0)
        float rippleSin = sin(uTime * 1.7 + vDist * 0.35);
        float rippleCos = cos(uTime * 1.3 + vDist * 0.27);
        uv.x += rippleSin * rippleSin * rippleSin * rippleAmp; // Ripple knee (v6.475.0)
        uv.y += rippleCos * rippleCos * rippleCos * rippleAmp;
        uv = clamp(uv, vec2(0.378, 0.043), vec2(0.497, 0.077));
        alphaMul = mix(0.58, 0.72, clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * 6.0 - 15.0) + 10.0)); // Water alpha (v6.421.0) knee (v6.441.0) quintic (v6.497.0)
    }
    // Waterfall curtain tile 48 (col 0, row 6 of 8x25): scroll,
    // translucent sheet instead of a solid slab.
    if (uv.x < 0.125 && uv.y > 0.24 && uv.y < 0.28) {
        uv.y = 0.24 + fract((uv.y - 0.24) * 25.0 + uTime * 0.35) * 0.04;
        alphaMul = mix(0.50, 0.64, clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * 6.0 - 15.0) + 10.0)); // Waterfall alpha (v6.423.0) knee (v6.443.0) quintic (v6.497.0)
    }
    vec4 c = texture(uTex, uv);
    // Alpha-cutout plant tiles (v4.3.0): transparent
    // pixels discard even in the opaque pass; the grey
    // fallback below turned crossed plants into boards.
    int cutTile = int(floor(uv.y * 25.0)) * 8 + int(floor(uv.x * 8.0));
    bool cutout = cutTile == 27 ||
        (cutTile >= 35 && cutTile <= 38) ||
        (cutTile >= 40 && cutTile <= 45) ||
        cutTile == 64 || cutTile == 67 || cutTile == 68 ||
        cutTile == 70 || cutTile == 72 || cutTile == 73 ||
        cutTile == 74 || cutTile == 76 ||
        cutTile == 139 || cutTile == 140 || cutTile == 141;
    // Mip-alpha compensation (v6.215.0): distant
    // cutout texels average below 0.5 and the canopy
    // holes out; ease the threshold with distance.
    if (cutout && c.a < mix(0.5, 0.18,
        clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (3.0 - 2.0 * clamp(vDist / 90.0, 0.0, 1.0)))) discard; // Cutout knee (v6.447.0)
    if (uOpaqueFallback > 0.5 &&
        (c.a < 0.05 || isnan(c.r) || isnan(c.g) ||
         isnan(c.b) || isnan(c.a))) {
        // Opaque far terrain (v1.78.0): a transparent or
        // NaN sample means the atlas binding/image is
        // broken; shaded grey keeps the world visible.
        // NaN fails every alpha comparison, so it must be
        // tested explicitly or the fallback never fires.
        c = vec4(0.55, 0.55, 0.55, 1.0);
    } else if (c.a < 0.05) {
        discard;
    }
    vec3 col = c.rgb * vShade * uBright * uSunTint;
    float nightT45 = clamp((1.05 - uBright) / 0.45, 0.0, 1.0);
    float nightKnee45 = 0.45 * nightT45 * nightT45 * (3.0 - 2.0 * nightT45); // Night knee (v6.463.0)
    float nightT60 = clamp((1.05 - uBright) / 0.6, 0.0, 1.0);
    float nightKnee60 = 0.6 * nightT60 * nightT60 * (3.0 - 2.0 * nightT60); // Night knee (v6.461.0)
    float nightT55 = clamp((1.05 - uBright) / 0.55, 0.0, 1.0);
    float nightKnee55 = 0.55 * nightT55 * nightT55 * (3.0 - 2.0 * nightT55);
    float nightT50 = clamp((1.05 - uBright) / 0.50, 0.0, 1.0);
    float nightKnee50 = 0.50 * nightT50 * nightT50 * (3.0 - 2.0 * nightT50);
    // Water sun glint (v1.24.0 lighting): moving sparkle on the
    // water tile only, stronger on the fine tier, off on tier 0.
    // Ice glint (v6.217.0): tile 22 shares the water
    // sparkle at 0.45 strength; ice was dead matte.
    // Snow sparkle (v6.221.0): tiles 16/79 at 0.28.
    // Crystal sparkle (v6.229.0): tile 13 at 0.6.
    // Copper/obsidian glint (v6.243.0): 144/138.
    // Colored glass glint (v6.245.0): 107/108 at 0.3.
    // Glass/gold glint (v6.247.0): 9 at 0.3, 18 at 0.4.
    // Iron/coal glint (v6.249.0): 39 at 0.3, 12 at 0.15.
    // Ore glint (v6.345.0): tiles 145-148 at 0.35.
    // Metal glint (v6.347.0): tiles 81-91 at 0.25.
    // Star glint (v6.357.0): tiles 49-51/56-63 at 0.3.
    // Window glint (v6.361.0): 97 at 0.3, 102 at 0.25.
    // Roof/display glint (v6.365.0): 96 at 0.18, 126 at 0.3.
    // Pillar/pattern glint (v6.367.0): 98/99 at 0.2, 124 at 0.25.
    // Awning/arch glint (v6.369.0): tiles 135-137 at 0.18.
    // Polished stair glint (v6.371.0): 127/129/132/133 at 0.18.
    // Frame/cabinet glint (v6.373.0): 110 at 0.25, 115 at 0.15.
    // Furniture glint (v6.375.0): tiles 112-114 at 0.12.
    // Beam/bookshelf glint (v6.377.0): 100/101 at 0.12, 109 at 0.15.
    // Rest stair glint (v6.379.0): 118/125/128/130/131/134 at 0.15.
    // Carpet glint (v6.381.0): 103/104/119-122 at 0.10.
    // Gate/chimney/pot glint (v6.383.0): 105/111 at 0.12, 106 at 0.15.
    // Wall glint (v6.385.0): 116/117/123 at 0.12.
    // Wool glint (v6.387.0): 28/92-95 at 0.10.
    // Bed glint (v6.389.0): 23/24/46/47 at 0.10.
    // Leaf glint (v6.391.0): 67/69/71/149/150 at 0.12.
    // Log glint (v6.393.0): tiles 151-155 at 0.12.
    // Coral glint (v6.395.0): tiles 72-75 at 0.15.
    // Ground glint (v6.397.0): tiles 186-189 at 0.10.
    // Bloom glint (v6.399.0): tiles 190-193 at 0.12.
    // Desert door glint (v6.401.0): tiles 20/21/25/26/29/31 at 0.12.
    // Ember glint (v6.403.0): at 0.15.
    // Ground base glint (v6.405.0): at 0.06.
    // Plank brick glint (v6.407.0): at 0.10.
    // Forest glint (v6.409.0): at 0.10.
    // Farm glint (v6.411.0): at 0.12.
    // Ecology glint (v6.413.0): at 0.12.
    // Rainforest glint (v6.415.0): at 0.12.
    // Piston glint (v6.417.0): at 0.15.
    if (uQuality >= 1.0 &&
        (alphaMul < 1.0 || cutTile == 22 ||
         cutTile == 16 || cutTile == 79 ||
         cutTile == 13 || cutTile == 144 ||
         cutTile == 138 || cutTile == 107 ||
         cutTile == 108 || cutTile == 9 ||
         cutTile == 18 || cutTile == 39 ||
         cutTile == 12 ||
         (cutTile >= 145 && cutTile <= 148) ||
         (cutTile >= 81 && cutTile <= 91) ||
         (cutTile >= 49 && cutTile <= 51) ||
         (cutTile >= 56 && cutTile <= 63) ||
         cutTile == 97 || cutTile == 102 ||
         cutTile == 96 || cutTile == 126 ||
         cutTile == 98 || cutTile == 99 ||
         cutTile == 124 ||
         (cutTile >= 135 && cutTile <= 137) ||
         cutTile == 127 || cutTile == 129 ||
         cutTile == 132 || cutTile == 133 ||
         cutTile == 110 || cutTile == 115 ||
         (cutTile >= 112 && cutTile <= 114) ||
         cutTile == 100 || cutTile == 101 ||
         cutTile == 109 || cutTile == 118 ||
         cutTile == 125 || cutTile == 128 ||
         cutTile == 130 || cutTile == 131 ||
         cutTile == 134 || cutTile == 103 ||
         cutTile == 104 ||
         (cutTile >= 119 && cutTile <= 122) ||
         cutTile == 105 || cutTile == 106 ||
         cutTile == 111 ||
         cutTile == 116 || cutTile == 117 || cutTile == 123 ||
         cutTile == 28 || (cutTile >= 92 && cutTile <= 95) ||
         cutTile == 23 || cutTile == 24 || cutTile == 46 || cutTile == 47 ||
         cutTile == 67 || cutTile == 69 || cutTile == 71 || cutTile == 149 || cutTile == 150 ||
         (cutTile >= 151 && cutTile <= 155) ||
         (cutTile == 72 || cutTile == 73 || cutTile == 74 || cutTile == 75) ||
         (cutTile >= 186 && cutTile <= 189) ||
         (cutTile >= 190 && cutTile <= 193) ||
         (cutTile == 20 || cutTile == 21 || cutTile == 25 || cutTile == 26 || cutTile == 29 || cutTile == 31 ||
         (cutTile == 48 || cutTile == 52 || cutTile == 53 || cutTile == 55 || cutTile == 139 || cutTile == 140) ||
         (cutTile == 0 || cutTile == 1 || cutTile == 2 || cutTile == 3 || cutTile == 4 || cutTile == 15) ||
         (cutTile == 8 || cutTile == 10 || cutTile == 14 || cutTile == 17 || cutTile == 30 || cutTile == 32) ||
         (cutTile == 5 || cutTile == 6 || cutTile == 7 || cutTile == 65 || cutTile == 66 || cutTile == 70) ||
         (cutTile >= 33 && cutTile <= 38) ||
         (cutTile == 27 || (cutTile >= 40 && cutTile <= 45)) ||
         (cutTile == 64 || cutTile == 68 || cutTile == 76 || cutTile == 77 || cutTile == 78 || cutTile == 141) ||
         (cutTile == 80)))) {
        float sparkle = sin(uv.x * 340.0 + uTime * 2.6) *
                        sin(uv.y * 290.0 - uTime * 2.1);
        float glintBase = smoothstep(0.64, 1.0,
            sparkle * sparkle * sparkle); // Sparkle knee (v6.471.0)
        float glint = glintBase * glintBase * glintBase *
            (glintBase * (glintBase * 6.0 - 15.0) + 10.0) * // Glint peak knee (v6.489.0)
                      (uQuality >= 2.0 ? 0.34 : 0.16) *
                      (cutTile == 22 ? 0.45 :
                       cutTile == 13 ? 0.6 :
                       cutTile == 144 ? 0.35 :
                       cutTile == 138 ? 0.2 :
                       (cutTile == 107 || cutTile == 108 ||
                        cutTile == 9)
                           ? 0.3 :
                       cutTile == 18 ? 0.4 :
                       cutTile == 39 ? 0.3 :
                       cutTile == 12 ? 0.15 :
                       (cutTile >= 145 && cutTile <= 148)
                           ? 0.35 :
                       (cutTile >= 81 && cutTile <= 91)
                           ? 0.25 :
                       ((cutTile >= 49 && cutTile <= 51) ||
                        (cutTile >= 56 && cutTile <= 63) ||
                        cutTile == 97)
                           ? 0.3 :
                       ((cutTile >= 135 && cutTile <= 137) ||
                        cutTile == 127 || cutTile == 129 ||
                        cutTile == 132 || cutTile == 133)
                           ? 0.18 :
                       cutTile == 124 ? 0.25 :
                       (cutTile == 98 || cutTile == 99)
                           ? 0.2 :
                       cutTile == 126 ? 0.3 :
                       cutTile == 96 ? 0.18 :
                       cutTile == 110 ? 0.25 :
                       cutTile == 115 ? 0.15 :
                       ((cutTile >= 112 && cutTile <= 114) ||
                        cutTile == 100 || cutTile == 101)
                           ? 0.12 :
                       cutTile == 109 ? 0.15 :
                       (cutTile == 118 || cutTile == 125 ||
                        cutTile == 128 || cutTile == 130 ||
                        cutTile == 131 || cutTile == 134)
                           ? 0.15 :
                       (cutTile == 103 || cutTile == 104 ||
                        (cutTile >= 119 && cutTile <= 122))
                           ? 0.10 :
                       (cutTile == 105 || cutTile == 111)
                           ? 0.12 :
                       (cutTile == 116 || cutTile == 117 || cutTile == 123) ? 0.12 :
                       (cutTile == 28 || (cutTile >= 92 && cutTile <= 95)) ? 0.10 :
                       (cutTile == 23 || cutTile == 24 || cutTile == 46 || cutTile == 47) ? 0.10 :
                       (cutTile == 67 || cutTile == 69 || cutTile == 71 || cutTile == 149 || cutTile == 150) ? 0.12 :
                       (cutTile >= 151 && cutTile <= 155) ? 0.12 :
                       (cutTile == 72 || cutTile == 73 || cutTile == 74 || cutTile == 75) ? 0.15 :
                       (cutTile >= 186 && cutTile <= 189) ? 0.10 :
                       (cutTile >= 190 && cutTile <= 193) ? 0.12 :
                       (cutTile == 20 || cutTile == 21 || cutTile == 25 || cutTile == 26 || cutTile == 29 || cutTile == 31) ? 0.12 :
                       (cutTile == 48 || cutTile == 52 || cutTile == 53 || cutTile == 55 || cutTile == 139 || cutTile == 140) ? 0.15 :
                       (cutTile == 0 || cutTile == 1 || cutTile == 2 || cutTile == 3 || cutTile == 4 || cutTile == 15) ? 0.06 :
                       (cutTile == 8 || cutTile == 10 || cutTile == 14 || cutTile == 17 || cutTile == 30 || cutTile == 32) ? 0.10 :
                       (cutTile == 5 || cutTile == 6 || cutTile == 7 || cutTile == 65 || cutTile == 66 || cutTile == 70) ? 0.10 :
                       (cutTile >= 33 && cutTile <= 38) ? 0.12 :
                       (cutTile == 27 || (cutTile >= 40 && cutTile <= 45)) ? 0.12 :
                       (cutTile == 64 || cutTile == 68 || cutTile == 76 || cutTile == 77 || cutTile == 78 || cutTile == 141) ? 0.12 :
                       (cutTile == 80) ? 0.15 :
                       cutTile == 106 ? 0.15 :
                       cutTile == 102 ? 0.25 :
                       (cutTile == 16 || cutTile == 79)
                           ? 0.28 : 1.0);
        float glintFade = clamp(1.0 - vDist / 90.0,
            0.0, 1.0);
        glintFade = glintFade * glintFade *
            (3.0 - 2.0 * glintFade); // Glint knee (v6.437.0)
        col += vec3(1.0, 0.97, 0.88) * glint *
            glintFade;
    }
    // Lava glow (v6.223.0): tile 54 is emissive; a
    // slow breathing term keeps it alive at night.
    if (cutTile == 54) {
        float pulseSin = sin(uTime * 2.1 +
            uv.x * 36.0 + uv.y * 28.0);
        col += vec3(0.32, 0.11, 0.02) *
            (0.78 + 0.22 * pulseSin * pulseSin * pulseSin); // Pulse knee (v6.465.0)
    }
    // Glow flora (v6.225.0): tiles 139/140 emit
    // light but rendered dead matte in caves.
    if (cutTile == 139 || cutTile == 140) {
        float pulseSin = sin(uTime * 1.6 + uv.x * 30.0);
        float pulse = 0.82 + 0.18 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.465.0)
        col += (cutTile == 139
            ? vec3(0.05, 0.20, 0.16)
            : vec3(0.06, 0.16, 0.22)) * pulse;
    }
    // Lantern glow (v6.227.0): tile 102 lights the
    // night but rendered dead matte.
    if (cutTile == 102) {
        float flickSinA = sin(uTime * 7.3);
        float flickSinB = sin(uTime * 13.7 + uv.y * 20.0);
        float flicker = 0.90 + 0.06 * flickSinA * flickSinA * flickSinA
            + 0.04 * flickSinB * flickSinB * flickSinB; // Flicker knee (v6.469.0)
        col += vec3(0.30, 0.19, 0.05) * flicker;
    }
    // Ore glow (v6.231.0): tiles 145-148 emit faint
    // light (5/8/5/10) but rendered dead matte.
    if (cutTile >= 145 && cutTile <= 148) {
        float pulseSin = sin(uTime * 1.9 + uv.x * 34.0 + uv.y * 26.0);
        float pulse = 0.85 + 0.15 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.465.0)
        vec3 oreCol = cutTile == 145
            ? vec3(0.03, 0.06, 0.14)
            : cutTile == 146
            ? vec3(0.14, 0.11, 0.04)
            : cutTile == 147
            ? vec3(0.03, 0.11, 0.06)
            : vec3(0.07, 0.13, 0.15);
        col += oreCol * pulse;
    }
    // Ember glow (v6.233.0): tiles 53/55 emit 9/13
    // but rendered dead matte in the lava layer.
    if (cutTile == 53 || cutTile == 55) {
        float pulseSin = sin(uTime * 2.0 + uv.x * 40.0 + uv.y * 30.0);
        float pulse = 0.80 + 0.20 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.465.0)
        col += (cutTile == 55
            ? vec3(0.30, 0.10, 0.02)
            : vec3(0.18, 0.06, 0.01)) * pulse;
    }
    // Flame glow (v6.235.0): campfire tile 32 and
    // torch tile 30 are the brightest emitters but
    // rendered dead matte at night.
    if (cutTile == 30 || cutTile == 32) {
        float flickSinA = sin(uTime * 8.1);
        float flickSinB = sin(uTime * 15.3 + uv.y * 24.0);
        float flicker = 0.88 + 0.07 * flickSinA * flickSinA * flickSinA
            + 0.05 * flickSinB * flickSinB * flickSinB; // Flicker knee (v6.469.0)
        col += (cutTile == 32
            ? vec3(0.34, 0.20, 0.05)
            : vec3(0.28, 0.17, 0.04)) * flicker;
    }
    // Signal/star glow (v6.237.0): lit signal lamp
    // tile 63 and star gate tile 50 emit 13/14 but
    // rendered dead matte at night.
    if (cutTile == 63 || cutTile == 50) {
        float pulseSin = sin(uTime * 1.8 + uv.x * 32.0 + uv.y * 24.0);
        float pulse = 0.86 + 0.14 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.467.0)
        col += (cutTile == 63
            ? vec3(0.30, 0.22, 0.06)
            : vec3(0.16, 0.10, 0.30)) * pulse;
    }
    // Crystal/signal glow (v6.239.0): crystal tile
    // 13 emits 7 but was dead matte in caves; lit
    // signal tiles 57/59/61 read no brighter than
    // their off states in the dark.
    if (cutTile == 13 || cutTile == 57 ||
        cutTile == 59 || cutTile == 61) {
        float pulseSin = sin(uTime * 2.2 + uv.x * 38.0 + uv.y * 30.0);
        float pulse = 0.84 + 0.16 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.467.0)
        col += (cutTile == 13
            ? vec3(0.04, 0.14, 0.17)
            : vec3(0.16, 0.11, 0.03)) * pulse;
    }
    // Window/rail glow (v6.241.0): window tile 97
    // was dead black at night; lit powered rail
    // tile 90 read no brighter than unpowered.
    if (cutTile == 97) {
        col += vec3(0.30, 0.20, 0.06) *
            nightKnee60;
    }
    if (cutTile == 90) {
        float pulseSin = sin(uTime * 2.6 + uv.x * 30.0);
        col += vec3(0.14, 0.09, 0.02) *
            (0.85 + 0.15 * pulseSin * pulseSin * pulseSin); // Pulse knee (v6.467.0)
    }
    // Enchant/star-sand glow (v6.251.0): tiles
    // 49/51 were dead matte magic blocks.
    if (cutTile == 49 || cutTile == 51) {
        float pulseSin = sin(uTime * 1.8 + uv.x * 34.0 + uv.y * 26.0);
        float pulse = 0.82 + 0.18 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.467.0)
        col += (cutTile == 49
            ? vec3(0.10, 0.04, 0.16)
            : vec3(0.13, 0.10, 0.03)) * pulse;
    }
    // Coral glow (v6.253.0): tiles 72/73 were
    // dead matte underwater.
    if (cutTile == 72 || cutTile == 73) {
        float pulseSin = sin(uTime * 1.5 + uv.x * 30.0 + uv.y * 24.0);
        float pulse = 0.84 + 0.16 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.467.0)
        col += (cutTile == 72
            ? vec3(0.14, 0.05, 0.09)
            : vec3(0.15, 0.07, 0.02)) * pulse;
    }
    // Flower night glow (v6.255.0): tiles
    // 42/43/68 were dead black at night.
    if (cutTile == 42 || cutTile == 43 ||
        cutTile == 68) {
        col += (cutTile == 42
            ? vec3(0.16, 0.12, 0.02)
            : cutTile == 43
            ? vec3(0.04, 0.07, 0.16)
            : vec3(0.14, 0.05, 0.10)) *
            nightKnee55;
    }
    // Berry mushroom night glow (v6.257.0):
    // tiles 27/40/41 were dead at night.
    if (cutTile == 27 || cutTile == 40 ||
        cutTile == 41) {
        col += (cutTile == 27
            ? vec3(0.13, 0.03, 0.08)
            : cutTile == 40
            ? vec3(0.15, 0.04, 0.03)
            : vec3(0.11, 0.07, 0.03)) *
            nightKnee50;
    }
    // Reed vine leaf night glow (v6.259.0):
    // tiles 45/64/67 were dead at night.
    if (cutTile == 45 || cutTile == 64 ||
        cutTile == 67) {
        col += (cutTile == 45
            ? vec3(0.05, 0.11, 0.07)
            : cutTile == 64
            ? vec3(0.03, 0.12, 0.05)
            : vec3(0.04, 0.13, 0.06)) *
            nightKnee45;
    }
    // Wheat night glow (v6.261.0): tiles
    // 37/38 were dead at night.
    if (cutTile == 37 || cutTile == 38) {
        col += (cutTile == 37
            ? vec3(0.05, 0.11, 0.04)
            : vec3(0.14, 0.10, 0.03)) *
            nightKnee45;
    }
    // Sprout berry crop night glow (v6.263.0):
    // tiles 35/36 were dead at night.
    if (cutTile == 35 || cutTile == 36) {
        col += (cutTile == 35
            ? vec3(0.04, 0.12, 0.05)
            : vec3(0.12, 0.04, 0.07)) *
            nightKnee45;
    }
    // Bamboo mangrove sapling night glow
    // (v6.265.0): tiles 70/76/141 were dead
    // at night.
    if (cutTile == 70 || cutTile == 76 ||
        cutTile == 141) {
        col += (cutTile == 70
            ? vec3(0.04, 0.13, 0.05)
            : cutTile == 76
            ? vec3(0.08, 0.10, 0.03)
            : vec3(0.05, 0.12, 0.06)) *
            nightKnee45;
    }
    // Glow bloom mushroom stalactite night
    // glow (v6.267.0): tiles 139/140/74
    // were dead at night.
    if (cutTile == 139 || cutTile == 140 ||
        cutTile == 74) {
        col += (cutTile == 139
            ? vec3(0.10, 0.06, 0.13)
            : cutTile == 140
            ? vec3(0.04, 0.11, 0.13)
            : vec3(0.05, 0.06, 0.08)) *
            nightKnee45;
    }
    // Leaf night glow (v6.269.0): tiles
    // 149/150 were dead at night.
    if (cutTile == 149 || cutTile == 150) {
        col += (cutTile == 149
            ? vec3(0.02, 0.08, 0.03)
            : vec3(0.05, 0.12, 0.04)) *
            nightKnee45;
    }
    // Ground bloom night glow (v6.271.0):
    // tiles 190-193 were dead at night.
    if (cutTile >= 190 && cutTile <= 193) {
        col += (cutTile == 190
            ? vec3(0.04, 0.12, 0.05)
            : cutTile == 191
            ? vec3(0.13, 0.06, 0.08)
            : cutTile == 192
            ? vec3(0.08, 0.10, 0.13)
            : vec3(0.03, 0.11, 0.10)) *
            nightKnee45;
    }
    // Ground cover night glow (v6.273.0):
    // tiles 186-189 were dead at night.
    if (cutTile >= 186 && cutTile <= 189) {
        col += (cutTile == 186
            ? vec3(0.03, 0.08, 0.03)
            : cutTile == 187
            ? vec3(0.09, 0.08, 0.06)
            : cutTile == 188
            ? vec3(0.08, 0.05, 0.06)
            : vec3(0.07, 0.05, 0.02)) *
            nightKnee45;
    }
    // Log night glow (v6.275.0): tiles
    // 151-155 were dead at night.
    if (cutTile >= 151 && cutTile <= 155) {
        col += (cutTile == 151
            ? vec3(0.07, 0.05, 0.02)
            : cutTile == 152
            ? vec3(0.10, 0.05, 0.06)
            : cutTile == 153
            ? vec3(0.09, 0.04, 0.02)
            : cutTile == 154
            ? vec3(0.09, 0.07, 0.03)
            : vec3(0.06, 0.06, 0.06)) *
            nightKnee45;
    }
    // Copper obsidian night glow (v6.277.0):
    // tiles 144/138 were dead at night.
    if (cutTile == 144 || cutTile == 138) {
        col += (cutTile == 144
            ? vec3(0.13, 0.06, 0.02)
            : vec3(0.05, 0.03, 0.09)) *
            nightKnee45;
    }
    // Brick night glow (v6.279.0): tiles
    // 123/124 were dead at night.
    if (cutTile == 123 || cutTile == 124) {
        col += (cutTile == 123
            ? vec3(0.03, 0.08, 0.03)
            : vec3(0.03, 0.05, 0.11)) *
            nightKnee45;
    }
    // Awning rail arch night glow (v6.281.0):
    // tiles 135-137 were dead at night.
    if (cutTile >= 135 && cutTile <= 137) {
        col += (cutTile == 135
            ? vec3(0.10, 0.06, 0.03)
            : cutTile == 136
            ? vec3(0.08, 0.05, 0.02)
            : vec3(0.06, 0.06, 0.07)) *
            nightKnee45;
    }
    // Stair night glow (v6.283.0): tiles
    // 125/127/128 were dead at night.
    if (cutTile == 125 || cutTile == 127 ||
        cutTile == 128) {
        col += (cutTile == 125
            ? vec3(0.10, 0.06, 0.02)
            : cutTile == 127
            ? vec3(0.03, 0.05, 0.11)
            : vec3(0.11, 0.06, 0.08)) *
            nightKnee45;
    }
    // Stair cover night glow (v6.285.0):
    // tiles 129-131 were dead at night.
    if (cutTile >= 129 && cutTile <= 131) {
        col += (cutTile == 129
            ? vec3(0.06, 0.06, 0.06)
            : cutTile == 130
            ? vec3(0.05, 0.10, 0.03)
            : vec3(0.03, 0.08, 0.03)) *
            nightKnee45;
    }
    // Stair deep night glow (v6.287.0):
    // tiles 132-134 were dead at night.
    if (cutTile >= 132 && cutTile <= 134) {
        col += (cutTile == 132
            ? vec3(0.03, 0.05, 0.11)
            : cutTile == 133
            ? vec3(0.11, 0.09, 0.04)
            : vec3(0.05, 0.05, 0.07)) *
            nightKnee45;
    }
    // Cabinet night glow (v6.289.0): tile
    // 126 was dead at night.
    if (cutTile == 126) {
        col += vec3(0.10, 0.07, 0.03) *
            nightKnee45;
    }
    // Sakura maple night glow (v6.291.0):
    // tiles 69/71 were dead at night.
    if (cutTile == 69 || cutTile == 71) {
        col += (cutTile == 69
            ? vec3(0.11, 0.05, 0.08)
            : vec3(0.11, 0.04, 0.02)) *
            nightKnee45;
    }
    // Mushroom snow night glow (v6.293.0):
    // tiles 77-79 were dead at night.
    if (cutTile >= 77 && cutTile <= 79) {
        col += (cutTile == 77
            ? vec3(0.10, 0.03, 0.03)
            : cutTile == 78
            ? vec3(0.07, 0.04, 0.10)
            : vec3(0.07, 0.08, 0.10)) *
            nightKnee45;
    }
    // Wool night glow (v6.295.0): tiles
    // 92-95 were dead at night.
    if (cutTile >= 92 && cutTile <= 95) {
        col += (cutTile == 92
            ? vec3(0.11, 0.03, 0.03)
            : cutTile == 93
            ? vec3(0.03, 0.05, 0.11)
            : cutTile == 94
            ? vec3(0.11, 0.09, 0.02)
            : vec3(0.03, 0.10, 0.04)) *
            nightKnee45;
    }
    // Carpet night glow (v6.297.0): tiles
    // 103/104/119-122 were dead at night.
    if (cutTile == 103 || cutTile == 104 ||
        (cutTile >= 119 && cutTile <= 122)) {
        col += (cutTile == 103
            ? vec3(0.10, 0.03, 0.03)
            : cutTile == 104
            ? vec3(0.03, 0.05, 0.10)
            : cutTile == 119
            ? vec3(0.10, 0.08, 0.02)
            : cutTile == 120
            ? vec3(0.03, 0.09, 0.04)
            : cutTile == 121
            ? vec3(0.07, 0.03, 0.10)
            : vec3(0.08, 0.08, 0.08)) *
            nightKnee45;
    }
    // Roof pillar beam night glow
    // (v6.299.0): tiles 96/98-101 dead.
    if (cutTile == 96 ||
        (cutTile >= 98 && cutTile <= 101)) {
        col += (cutTile == 96
            ? vec3(0.09, 0.04, 0.03)
            : cutTile == 98
            ? vec3(0.08, 0.07, 0.06)
            : cutTile == 99
            ? vec3(0.09, 0.08, 0.06)
            : cutTile == 100
            ? vec3(0.09, 0.06, 0.03)
            : vec3(0.10, 0.07, 0.04)) *
            nightKnee45;
    }
    // Shelf frame pot night glow
    // (v6.301.0): tiles 109-111 dead.
    if (cutTile >= 109 && cutTile <= 111) {
        col += (cutTile == 109
            ? vec3(0.09, 0.05, 0.08)
            : cutTile == 110
            ? vec3(0.10, 0.07, 0.03)
            : vec3(0.04, 0.10, 0.05)) *
            nightKnee45;
    }
    // Table chair bench night glow
    // (v6.303.0): tiles 112-114 dead.
    if (cutTile >= 112 && cutTile <= 114) {
        col += (cutTile == 112
            ? vec3(0.10, 0.07, 0.04)
            : cutTile == 113
            ? vec3(0.09, 0.06, 0.03)
            : vec3(0.08, 0.06, 0.04)) *
            nightKnee45;
    }
    // Cabinet wall night glow
    // (v6.305.0): tiles 115-117 dead.
    if (cutTile >= 115 && cutTile <= 117) {
        col += (cutTile == 115
            ? vec3(0.09, 0.06, 0.04)
            : cutTile == 116
            ? vec3(0.04, 0.09, 0.04)
            : vec3(0.10, 0.05, 0.04)) *
            nightKnee45;
    }
    // Gate chimney stair night glow
    // (v6.307.0): tiles 105/106/118 dead.
    if (cutTile == 105 || cutTile == 106 ||
        cutTile == 118) {
        col += (cutTile == 105
            ? vec3(0.09, 0.06, 0.03)
            : cutTile == 106
            ? vec3(0.10, 0.05, 0.04)
            : vec3(0.10, 0.07, 0.04)) *
            nightKnee45;
    }
    // Colored glass night glow
    // (v6.309.0): tiles 107/108 dead at night.
    if (cutTile == 107 || cutTile == 108) {
        col += (cutTile == 107
            ? vec3(0.03, 0.09, 0.10)
            : vec3(0.10, 0.05, 0.08)) *
            nightKnee45;
    }
    // Pistonhead rail night glow
    // (v6.329.0): tiles 85/86/87 dead at night.
    if (cutTile == 85 || cutTile == 86 ||
        cutTile == 87) {
        col += (cutTile == 85
            ? vec3(0.08, 0.07, 0.05)
            : vec3(0.06, 0.07, 0.09)) *
            nightKnee45;
    }
    // Piston rest night glow
    // (v6.327.0): tiles 82/83/84 dead at night.
    if (cutTile == 82 || cutTile == 83 ||
        cutTile == 84) {
        col += (cutTile == 82
            ? vec3(0.04, 0.09, 0.04)
            : vec3(0.08, 0.07, 0.05)) *
            nightKnee45;
    }
    // Rain pistonface night glow
    // (v6.325.0): tiles 65/66/81 dead at night.
    if (cutTile == 65 || cutTile == 66 ||
        cutTile == 81) {
        col += (cutTile == 81
            ? vec3(0.08, 0.07, 0.05)
            : vec3(0.03, 0.09, 0.04)) *
            nightKnee45;
    }
    // Plate lamp piston night glow
    // (v6.323.0): tiles 60/62/80 dead at night.
    if (cutTile == 60 || cutTile == 62 ||
        cutTile == 80) {
        col += (cutTile == 62
            ? vec3(0.09, 0.07, 0.03)
            : vec3(0.07, 0.06, 0.05)) *
            nightKnee45;
    }
    // Farmland basalt night glow
    // (v6.321.0): tiles 33/34/75 dead at night.
    if (cutTile == 33 || cutTile == 34 ||
        cutTile == 75) {
        col += (cutTile == 75
            ? vec3(0.05, 0.05, 0.07)
            : cutTile == 34
            ? vec3(0.06, 0.04, 0.03)
            : vec3(0.09, 0.06, 0.03)) *
            nightKnee45;
    }
    // Ember signal night glow
    // (v6.319.0): tiles 52/56/58 dead at night.
    if (cutTile == 52 || cutTile == 56 ||
        cutTile == 58) {
        col += (cutTile == 52
            ? vec3(0.13, 0.06, 0.02)
            : vec3(0.10, 0.03, 0.03)) *
            nightKnee45;
    }
    // Iron deadbush falls night glow
    // (v6.317.0): tiles 39/44/48 dead at night.
    if (cutTile == 39 || cutTile == 44 ||
        cutTile == 48) {
        col += (cutTile == 48
            ? vec3(0.04, 0.09, 0.13)
            : cutTile == 39
            ? vec3(0.10, 0.08, 0.06)
            : vec3(0.08, 0.06, 0.03)) *
            nightKnee45;
    }
    // Glass ice wool night glow
    // (v6.315.0): tiles 9/22/28 dead at night.
    if (cutTile == 9 || cutTile == 22 ||
        cutTile == 28) {
        col += (cutTile == 22
            ? vec3(0.05, 0.10, 0.16)
            : cutTile == 9
            ? vec3(0.06, 0.09, 0.10)
            : vec3(0.09, 0.09, 0.08)) *
            nightKnee45;
    }
    // Bed door chest night glow
    // (v6.313.0): tiles 23/24/29/31/46/47 dead.
    if (cutTile == 23 || cutTile == 24 ||
        cutTile == 29 || cutTile == 31 ||
        cutTile == 46 || cutTile == 47) {
        col += (cutTile == 29
            ? vec3(0.09, 0.06, 0.03)
            : cutTile == 31
            ? vec3(0.10, 0.07, 0.03)
            : vec3(0.08, 0.05, 0.06)) *
            nightKnee45;
    }
    // Grass dirt night glow
    // (v6.335.0): tiles 0/1/2 dead at night.
    if (cutTile == 0 || cutTile == 1 ||
        cutTile == 2) {
        col += (cutTile == 0
            ? vec3(0.04, 0.10, 0.03)
            : cutTile == 1
            ? vec3(0.06, 0.08, 0.03)
            : vec3(0.09, 0.06, 0.03)) *
            nightKnee45;
    }
    // Stone sand planks night glow
    // (v6.337.0): tiles 3/4/8 dead at night.
    if (cutTile == 3 || cutTile == 4 ||
        cutTile == 8) {
        col += (cutTile == 3
            ? vec3(0.06, 0.07, 0.09)
            : cutTile == 4
            ? vec3(0.11, 0.09, 0.04)
            : vec3(0.10, 0.07, 0.03)) *
            nightKnee45;
    }
    // Log leaves night glow
    // (v6.339.0): tiles 5/6/7 dead at night.
    if (cutTile == 5 || cutTile == 6 ||
        cutTile == 7) {
        col += (cutTile == 7
            ? vec3(0.03, 0.09, 0.03)
            : cutTile == 6
            ? vec3(0.10, 0.08, 0.04)
            : vec3(0.08, 0.05, 0.03)) *
            nightKnee45;
    }
    // Stonebrick cactus sandstone night glow
    // (v6.341.0): tiles 17/20/21 dead at night.
    if (cutTile == 17 || cutTile == 20 ||
        cutTile == 21) {
        col += (cutTile == 20
            ? vec3(0.03, 0.10, 0.04)
            : cutTile == 21
            ? vec3(0.11, 0.09, 0.05)
            : vec3(0.06, 0.07, 0.08)) *
            nightKnee45;
    }
    // Water jungle night glow
    // (v6.343.0): tiles 11/25/26 dead at night.
    if (cutTile == 11 || cutTile == 25 ||
        cutTile == 26) {
        col += (cutTile == 11
            ? vec3(0.02, 0.05, 0.11)
            : cutTile == 25
            ? vec3(0.04, 0.10, 0.03)
            : vec3(0.07, 0.08, 0.03)) *
            nightKnee45;
    }
    float fog = 1.0 - exp(-uFogDensity * uFogDensity * vDist * vDist);
    // Fog soft knee (v6.419.0): smoothstep shaping
    // keeps mid-distance clearer, ring still caps far.
    fog = fog * fog * fog *
        (fog * (fog * 6.0 - 15.0) + 10.0); // Fog density knee (v6.491.0)
    float ring = smoothstep(uFogStart, uFogEnd, vDist);
    ring = ring * ring * ring *
        (ring * (ring * 6.0 - 15.0) + 10.0); // Fog ring knee (v6.481.0)
    float fadeFog = 1.0 - uChunkFade;
    fadeFog = fadeFog * fadeFog * fadeFog *
        (fadeFog * (fadeFog * 6.0 - 15.0) + 10.0); // Chunk fade knee (v6.457.0) quintic (v6.495.0)
    col = mix(col, uFogColor, clamp(max(max(fog, ring), fadeFog), 0.0, 1.0));
    // Dither (v6.213.0): sub-LSB screen hash breaks
    // fog-gradient banding on the 8-bit framebuffer.
    col += (fract(sin(dot(gl_FragCoord.xy,
        vec2(12.9898, 78.233))) * 43758.5453) - 0.5) *
        (0.55 + 0.90 * clamp(vDist / 120.0, 0.0, 1.0) * clamp(vDist / 120.0, 0.0, 1.0) * (3.0 - 2.0 * clamp(vDist / 120.0, 0.0, 1.0))) / 255.0; // Fog dither scale (v6.427.0) knee (v6.449.0)
    fragColor = vec4(col,
        uOpaqueFallback > 0.5 ? 1.0 : c.a * alphaMul);
}
"""
        // Plain far fragment (v1.79.0): retry target when
        // FRAG fails to build on a driver. Same opaque
        // fallback, no water ripple/scroll branches.
        private const val FRAG_SIMPLE = """#version 300 es
precision mediump float;
uniform sampler2D uTex;
uniform float uBright;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uFogStart;
uniform float uFogEnd;
uniform float uTime;
uniform float uChunkFade;
uniform float uQuality;
uniform vec3 uSunTint;
uniform float uOpaqueFallback;
in vec2 vUv;
in float vShade;
in float vDist;
out vec4 fragColor;
void main() {
    vec2 uv = vUv;
    vec4 c = texture(uTex, uv);
    // Alpha-cutout plant tiles (v4.3.0): transparent
    // pixels discard even in the opaque pass; the grey
    // fallback below turned crossed plants into boards.
    int cutTile = int(floor(uv.y * 25.0)) * 8 + int(floor(uv.x * 8.0));
    bool cutout = cutTile == 27 ||
        (cutTile >= 35 && cutTile <= 38) ||
        (cutTile >= 40 && cutTile <= 45) ||
        cutTile == 64 || cutTile == 67 || cutTile == 68 ||
        cutTile == 70 || cutTile == 72 || cutTile == 73 ||
        cutTile == 74 || cutTile == 76 ||
        cutTile == 139 || cutTile == 140 || cutTile == 141;
    // Mip-alpha compensation (v6.215.0): distant
    // cutout texels average below 0.5 and the canopy
    // holes out; ease the threshold with distance.
    if (cutout && c.a < mix(0.5, 0.18,
        clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (3.0 - 2.0 * clamp(vDist / 90.0, 0.0, 1.0)))) discard; // Cutout knee (v6.447.0)
    if (uOpaqueFallback > 0.5 &&
        (c.a < 0.05 || isnan(c.r) || isnan(c.g) ||
         isnan(c.b) || isnan(c.a))) {
        c = vec4(0.55, 0.55, 0.55, 1.0);
    } else if (c.a < 0.05) {
        discard;
    }
    vec3 col = c.rgb * vShade * uBright * uSunTint;
    float fog = 1.0 - exp(-uFogDensity * uFogDensity * vDist * vDist);
    // Fog soft knee (v6.419.0): smoothstep shaping
    // keeps mid-distance clearer, ring still caps far.
    fog = fog * fog * fog *
        (fog * (fog * 6.0 - 15.0) + 10.0); // Fog density knee (v6.491.0)
    float ring = smoothstep(uFogStart, uFogEnd, vDist);
    ring = ring * ring * ring *
        (ring * (ring * 6.0 - 15.0) + 10.0); // Fog ring knee (v6.481.0)
    float fadeFog = 1.0 - uChunkFade;
    fadeFog = fadeFog * fadeFog * fadeFog *
        (fadeFog * (fadeFog * 6.0 - 15.0) + 10.0); // Chunk fade knee (v6.457.0) quintic (v6.495.0)
    col = mix(col, uFogColor, clamp(max(max(fog, ring), fadeFog), 0.0, 1.0));
    // Fallback dither (v6.363.0): same fog banding
    // break as the main fragment.
    col += (fract(sin(dot(gl_FragCoord.xy,
        vec2(12.9898, 78.233))) * 43758.5453) - 0.5) *
        (0.55 + 0.90 * clamp(vDist / 120.0, 0.0, 1.0) * clamp(vDist / 120.0, 0.0, 1.0) * (3.0 - 2.0 * clamp(vDist / 120.0, 0.0, 1.0))) / 255.0; // Fog dither scale (v6.427.0) knee (v6.449.0)
    fragColor = vec4(col,
        uOpaqueFallback > 0.5 ? 1.0 : c.a);
}
"""
        // Chunk-band shaders (v1.29.0): vertices carry tile-local
        // UV in tile units plus the atlas tile index, so a
        // greedily merged face can span many blocks while the
        // fragment shader wraps the UV back into the one tile
        // (fract tiling, half-texel inset preserved). Explicit
        // gradients from the continuous local UV keep mip choice
        // correct across tile seams. Water/waterfall detection
        // runs on the reconstructed atlas UV, identical to FRAG.
        private const val VERT_CHUNK = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 2) in float aShade;
layout(location = 3) in float aTile;
uniform mat4 uMvp;
uniform vec3 uCam;
uniform vec3 uOrigin;
out highp vec2 vLocal;
out highp float vTile;
out float vShade;
out float vDist;
out highp vec3 vWorld;
void main() {
    vLocal = aUv;
    vTile = aTile;
    vShade = aShade;
    vec3 rel = aPos - uOrigin;
    vWorld = rel;
    vDist = distance(rel, uCam);
    gl_Position = uMvp * vec4(rel, 1.0);
}
"""
        // Packed chunk vertices (v1.85.0): two u32
        // words per vertex decoded in-shader; layout
        // mirrors ChunkMesher.packVertex exactly.
        // Fragment stage is FRAG_CHUNK unchanged.
        private const val VERT_CHUNK_PACKED = """#version 300 es
layout(location = 0) in uvec2 aPacked;
uniform mat4 uMvp;
uniform vec3 uCam;
uniform vec3 uOrigin;
uniform float uBandBaseY;
out highp vec2 vLocal;
out highp float vTile;
out float vShade;
out float vDist;
out highp vec3 vWorld;
void main() {
    uint w0 = aPacked.x;
    uint w1 = aPacked.y;
    vec3 pos = vec3(
        float(w0 & 0x7FFu) / 64.0,
        uBandBaseY + float((w0 >> 11) & 0x1FFFu) / 32.0,
        float(w1 & 0x7FFu) / 64.0);
    uint qu = (w1 >> 11) & 0x1Fu;
    uint qv = (w1 >> 16) & 0xFFu;
    vLocal = vec2(
        qu == 0u ? 0.0 : float(qu) - 1.0 / 512.0,
        qv == 0u ? 0.0 : float(qv) - 1.0 / 512.0);
    vTile = float(w1 >> 24);
    vShade = float(w0 >> 24) / 64.0;
    vec3 rel = pos - uOrigin;
    vWorld = rel;
    vDist = distance(rel, uCam);
    gl_Position = uMvp * vec4(rel, 1.0);
}
"""
        private const val FRAG_CHUNK = """#version 300 es
precision mediump float;
uniform sampler2D uTex;
uniform float uBright;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uFogStart;
uniform float uFogEnd;
uniform float uTime;
uniform float uChunkFade;
uniform float uQuality;
uniform vec3 uSunTint;
uniform vec2 uAtlas;
uniform vec2 uTileInset;
uniform float uOpaqueFallback;
uniform sampler2D uShadowMap;
uniform mat4 uLightMvp;
uniform float uShadowStrength;
uniform vec3 uSunDir;
uniform vec3 uSkyColor;
uniform highp vec3 uCam;
in highp vec2 vLocal;
in highp float vTile;
in highp float vShade;
in highp float vDist;
in highp vec3 vWorld;
out vec4 fragColor;
void main() {
    vec2 tileSize = 1.0 / uAtlas;
    vec2 origin = vec2(mod(vTile, uAtlas.x),
                       floor(vTile / uAtlas.x)) * tileSize;
    vec2 f = fract(vLocal);
    vec2 uv = origin +
        (uTileInset + f * (1.0 - 2.0 * uTileInset)) * tileSize;
    vec2 gradScale = tileSize * (1.0 - 2.0 * uTileInset);
    vec2 gradX = dFdx(vLocal) * gradScale;
    vec2 gradY = dFdy(vLocal) * gradScale;
    float alphaMul = 1.0;
    float isWater = 0.0;
    if (int(vTile + 0.5) == 11) {
        isWater = 1.0;
        float rippleAmp = 0.006 *
            (0.30 + 0.70 * clamp(1.0 - vDist / 140.0, 0.0, 1.0) * clamp(1.0 - vDist / 140.0, 0.0, 1.0) * clamp(1.0 - vDist / 140.0, 0.0, 1.0) * (clamp(1.0 - vDist / 140.0, 0.0, 1.0) * (clamp(1.0 - vDist / 140.0, 0.0, 1.0) * 6.0 - 15.0) + 10.0)); // Ripple fade (v6.425.0) knee (v6.445.0) quintic (v6.499.0)
        float rippleSin = sin(uTime * 1.7 + vDist * 0.35);
        float rippleCos = cos(uTime * 1.3 + vDist * 0.27);
        uv.x += rippleSin * rippleSin * rippleSin * rippleAmp; // Ripple knee (v6.475.0)
        uv.y += rippleCos * rippleCos * rippleCos * rippleAmp;
        uv = clamp(uv, vec2(0.378, 0.043), vec2(0.497, 0.077));
        alphaMul = mix(0.58, 0.72, clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * 6.0 - 15.0) + 10.0)); // Water alpha (v6.421.0) knee (v6.441.0) quintic (v6.497.0)
    }
    if (int(vTile + 0.5) == 48) {
        uv.y = 0.24 + fract((uv.y - 0.24) * 25.0 + uTime * 0.35) * 0.04;
        alphaMul = mix(0.50, 0.64, clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * 6.0 - 15.0) + 10.0)); // Waterfall alpha (v6.423.0) knee (v6.443.0) quintic (v6.497.0)
    }
    vec4 c = textureGrad(uTex, uv, gradX, gradY);
    // Alpha-cutout plant tiles (v4.3.0): transparent
    // pixels discard even in the opaque pass; the grey
    // fallback below turned crossed plants into boards.
    int cutTile = int(vTile + 0.5);
    bool cutout = cutTile == 27 ||
        (cutTile >= 35 && cutTile <= 38) ||
        (cutTile >= 40 && cutTile <= 45) ||
        cutTile == 64 || cutTile == 67 || cutTile == 68 ||
        cutTile == 70 || cutTile == 72 || cutTile == 73 ||
        cutTile == 74 || cutTile == 76 ||
        cutTile == 139 || cutTile == 140 || cutTile == 141;
    // Mip-alpha compensation (v6.215.0): distant
    // cutout texels average below 0.5 and the canopy
    // holes out; ease the threshold with distance.
    if (cutout && c.a < mix(0.5, 0.18,
        clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (3.0 - 2.0 * clamp(vDist / 90.0, 0.0, 1.0)))) discard; // Cutout knee (v6.447.0)
    if (uOpaqueFallback > 0.5 &&
        (c.a < 0.05 || isnan(c.r) || isnan(c.g) ||
         isnan(c.b) || isnan(c.a))) {
        // Opaque pass (v1.75.0, NaN arm v1.78.0): a
        // transparent or NaN sample here means the atlas
        // binding/image is broken, not a cutout texel;
        // shaded grey keeps the world visible. NaN fails
        // the alpha comparison, so test it explicitly.
        c = vec4(0.55, 0.55, 0.55, 1.0);
    } else if (c.a < 0.05) {
        discard;
    }
    vec3 col = c.rgb * vShade * uBright * uSunTint;
    float nightT45 = clamp((1.05 - uBright) / 0.45, 0.0, 1.0);
    float nightKnee45 = 0.45 * nightT45 * nightT45 * (3.0 - 2.0 * nightT45); // Night knee (v6.463.0)
    float nightT60 = clamp((1.05 - uBright) / 0.6, 0.0, 1.0);
    float nightKnee60 = 0.6 * nightT60 * nightT60 * (3.0 - 2.0 * nightT60); // Night knee (v6.461.0)
    float nightT55 = clamp((1.05 - uBright) / 0.55, 0.0, 1.0);
    float nightKnee55 = 0.55 * nightT55 * nightT55 * (3.0 - 2.0 * nightT55);
    float nightT50 = clamp((1.05 - uBright) / 0.50, 0.0, 1.0);
    float nightKnee50 = 0.50 * nightT50 * nightT50 * (3.0 - 2.0 * nightT50);
    // Per-cell variation (v4.1.0): natural tiles get a
    // subtle per-block tint from a cell hash (period 64,
    // a divisor of the 512 origin step, so rebasing the
    // floating origin never shifts the pattern). Breaks
    // up large flat tiling; fades out with distance.
    {
        int tileId = int(vTile + 0.5);
        bool natural = tileId == 0 || tileId == 1 ||
            tileId == 2 || tileId == 3 || tileId == 4 ||
            tileId == 5 || tileId == 7 || tileId == 8 ||
            tileId == 15 || tileId == 16 || tileId == 17 ||
            tileId == 21 || tileId == 22 || tileId == 25 ||
            tileId == 26;
        if (natural) {
            vec3 cell = mod(floor(vWorld + 0.001), 64.0);
            float h1 = fract(sin(dot(cell,
                vec3(12.9898, 78.233, 37.719))) * 43758.5453);
            float h2 = fract(sin(dot(cell,
                vec3(26.651, 14.237, 53.913))) * 28001.8384);
            float fade = clamp(1.0 - vDist / 120.0, 0.0, 1.0);
            fade = fade * fade * (3.0 - 2.0 * fade); // Natural tint knee (v6.451.0)
            float tint = mix(1.0, 0.955 + 0.09 * h1, fade);
            float warm = (h2 - 0.5) * 0.035 * fade;
            col *= tint;
            col.r *= 1.0 + warm;
            col.b *= 1.0 - warm;
        }
    }
    // Ice glint (v6.217.0): tile 22 shares the water
    // sparkle at 0.45 strength; ice was dead matte.
    // Snow sparkle (v6.221.0): tiles 16/79 at 0.28.
    // Crystal sparkle (v6.229.0): tile 13 at 0.6.
    // Copper/obsidian glint (v6.243.0): 144/138.
    // Colored glass glint (v6.245.0): 107/108 at 0.3.
    // Glass/gold glint (v6.247.0): 9 at 0.3, 18 at 0.4.
    // Iron/coal glint (v6.249.0): 39 at 0.3, 12 at 0.15.
    // Ore glint (v6.345.0): tiles 145-148 at 0.35.
    // Metal glint (v6.347.0): tiles 81-91 at 0.25.
    // Star glint (v6.357.0): tiles 49-51/56-63 at 0.3.
    // Window glint (v6.361.0): 97 at 0.3, 102 at 0.25.
    // Roof/display glint (v6.365.0): 96 at 0.18, 126 at 0.3.
    // Pillar/pattern glint (v6.367.0): 98/99 at 0.2, 124 at 0.25.
    // Awning/arch glint (v6.369.0): tiles 135-137 at 0.18.
    // Polished stair glint (v6.371.0): 127/129/132/133 at 0.18.
    // Frame/cabinet glint (v6.373.0): 110 at 0.25, 115 at 0.15.
    // Furniture glint (v6.375.0): tiles 112-114 at 0.12.
    // Beam/bookshelf glint (v6.377.0): 100/101 at 0.12, 109 at 0.15.
    // Rest stair glint (v6.379.0): 118/125/128/130/131/134 at 0.15.
    // Carpet glint (v6.381.0): 103/104/119-122 at 0.10.
    // Gate/chimney/pot glint (v6.383.0): 105/111 at 0.12, 106 at 0.15.
    // Wall glint (v6.385.0): 116/117/123 at 0.12.
    // Wool glint (v6.387.0): 28/92-95 at 0.10.
    // Bed glint (v6.389.0): 23/24/46/47 at 0.10.
    // Leaf glint (v6.391.0): 67/69/71/149/150 at 0.12.
    // Log glint (v6.393.0): tiles 151-155 at 0.12.
    // Coral glint (v6.395.0): tiles 72-75 at 0.15.
    // Ground glint (v6.397.0): tiles 186-189 at 0.10.
    // Bloom glint (v6.399.0): tiles 190-193 at 0.12.
    // Desert door glint (v6.401.0): tiles 20/21/25/26/29/31 at 0.12.
    // Ember glint (v6.403.0): at 0.15.
    // Ground base glint (v6.405.0): at 0.06.
    // Plank brick glint (v6.407.0): at 0.10.
    // Forest glint (v6.409.0): at 0.10.
    // Farm glint (v6.411.0): at 0.12.
    // Ecology glint (v6.413.0): at 0.12.
    // Rainforest glint (v6.415.0): at 0.12.
    // Piston glint (v6.417.0): at 0.15.
    if (uQuality >= 1.0 &&
        (alphaMul < 1.0 || cutTile == 22 ||
         cutTile == 16 || cutTile == 79 ||
         cutTile == 13 || cutTile == 144 ||
         cutTile == 138 || cutTile == 107 ||
         cutTile == 108 || cutTile == 9 ||
         cutTile == 18 || cutTile == 39 ||
         cutTile == 12 ||
         (cutTile >= 145 && cutTile <= 148) ||
         (cutTile >= 81 && cutTile <= 91) ||
         (cutTile >= 49 && cutTile <= 51) ||
         (cutTile >= 56 && cutTile <= 63) ||
         cutTile == 97 || cutTile == 102 ||
         cutTile == 96 || cutTile == 126 ||
         cutTile == 98 || cutTile == 99 ||
         cutTile == 124 ||
         (cutTile >= 135 && cutTile <= 137) ||
         cutTile == 127 || cutTile == 129 ||
         cutTile == 132 || cutTile == 133 ||
         cutTile == 110 || cutTile == 115 ||
         (cutTile >= 112 && cutTile <= 114) ||
         cutTile == 100 || cutTile == 101 ||
         cutTile == 109 || cutTile == 118 ||
         cutTile == 125 || cutTile == 128 ||
         cutTile == 130 || cutTile == 131 ||
         cutTile == 134 || cutTile == 103 ||
         cutTile == 104 ||
         (cutTile >= 119 && cutTile <= 122) ||
         cutTile == 105 || cutTile == 106 ||
         cutTile == 111 ||
         cutTile == 116 || cutTile == 117 || cutTile == 123 ||
         cutTile == 28 || (cutTile >= 92 && cutTile <= 95) ||
         cutTile == 23 || cutTile == 24 || cutTile == 46 || cutTile == 47 ||
         cutTile == 67 || cutTile == 69 || cutTile == 71 || cutTile == 149 || cutTile == 150 ||
         (cutTile >= 151 && cutTile <= 155) ||
         (cutTile == 72 || cutTile == 73 || cutTile == 74 || cutTile == 75) ||
         (cutTile >= 186 && cutTile <= 189) ||
         (cutTile >= 190 && cutTile <= 193) ||
         (cutTile == 20 || cutTile == 21 || cutTile == 25 || cutTile == 26 || cutTile == 29 || cutTile == 31 ||
         (cutTile == 48 || cutTile == 52 || cutTile == 53 || cutTile == 55 || cutTile == 139 || cutTile == 140) ||
         (cutTile == 0 || cutTile == 1 || cutTile == 2 || cutTile == 3 || cutTile == 4 || cutTile == 15) ||
         (cutTile == 8 || cutTile == 10 || cutTile == 14 || cutTile == 17 || cutTile == 30 || cutTile == 32) ||
         (cutTile == 5 || cutTile == 6 || cutTile == 7 || cutTile == 65 || cutTile == 66 || cutTile == 70) ||
         (cutTile >= 33 && cutTile <= 38) ||
         (cutTile == 27 || (cutTile >= 40 && cutTile <= 45)) ||
         (cutTile == 64 || cutTile == 68 || cutTile == 76 || cutTile == 77 || cutTile == 78 || cutTile == 141) ||
         (cutTile == 80)))) {
        float sparkle = sin(uv.x * 340.0 + uTime * 2.6) *
                        sin(uv.y * 290.0 - uTime * 2.1);
        float glintBase = smoothstep(0.64, 1.0,
            sparkle * sparkle * sparkle); // Sparkle knee (v6.471.0)
        float glint = glintBase * glintBase * glintBase *
            (glintBase * (glintBase * 6.0 - 15.0) + 10.0) * // Glint peak knee (v6.489.0)
                      (uQuality >= 2.0 ? 0.34 : 0.16) *
                      (cutTile == 22 ? 0.45 :
                       cutTile == 13 ? 0.6 :
                       cutTile == 144 ? 0.35 :
                       cutTile == 138 ? 0.2 :
                       (cutTile == 107 || cutTile == 108 ||
                        cutTile == 9)
                           ? 0.3 :
                       cutTile == 18 ? 0.4 :
                       cutTile == 39 ? 0.3 :
                       cutTile == 12 ? 0.15 :
                       (cutTile >= 145 && cutTile <= 148)
                           ? 0.35 :
                       (cutTile >= 81 && cutTile <= 91)
                           ? 0.25 :
                       ((cutTile >= 49 && cutTile <= 51) ||
                        (cutTile >= 56 && cutTile <= 63) ||
                        cutTile == 97)
                           ? 0.3 :
                       ((cutTile >= 135 && cutTile <= 137) ||
                        cutTile == 127 || cutTile == 129 ||
                        cutTile == 132 || cutTile == 133)
                           ? 0.18 :
                       cutTile == 124 ? 0.25 :
                       (cutTile == 98 || cutTile == 99)
                           ? 0.2 :
                       cutTile == 126 ? 0.3 :
                       cutTile == 96 ? 0.18 :
                       cutTile == 110 ? 0.25 :
                       cutTile == 115 ? 0.15 :
                       ((cutTile >= 112 && cutTile <= 114) ||
                        cutTile == 100 || cutTile == 101)
                           ? 0.12 :
                       cutTile == 109 ? 0.15 :
                       (cutTile == 118 || cutTile == 125 ||
                        cutTile == 128 || cutTile == 130 ||
                        cutTile == 131 || cutTile == 134)
                           ? 0.15 :
                       (cutTile == 103 || cutTile == 104 ||
                        (cutTile >= 119 && cutTile <= 122))
                           ? 0.10 :
                       (cutTile == 105 || cutTile == 111)
                           ? 0.12 :
                       (cutTile == 116 || cutTile == 117 || cutTile == 123) ? 0.12 :
                       (cutTile == 28 || (cutTile >= 92 && cutTile <= 95)) ? 0.10 :
                       (cutTile == 23 || cutTile == 24 || cutTile == 46 || cutTile == 47) ? 0.10 :
                       (cutTile == 67 || cutTile == 69 || cutTile == 71 || cutTile == 149 || cutTile == 150) ? 0.12 :
                       (cutTile >= 151 && cutTile <= 155) ? 0.12 :
                       (cutTile == 72 || cutTile == 73 || cutTile == 74 || cutTile == 75) ? 0.15 :
                       (cutTile >= 186 && cutTile <= 189) ? 0.10 :
                       (cutTile >= 190 && cutTile <= 193) ? 0.12 :
                       (cutTile == 20 || cutTile == 21 || cutTile == 25 || cutTile == 26 || cutTile == 29 || cutTile == 31) ? 0.12 :
                       (cutTile == 48 || cutTile == 52 || cutTile == 53 || cutTile == 55 || cutTile == 139 || cutTile == 140) ? 0.15 :
                       (cutTile == 0 || cutTile == 1 || cutTile == 2 || cutTile == 3 || cutTile == 4 || cutTile == 15) ? 0.06 :
                       (cutTile == 8 || cutTile == 10 || cutTile == 14 || cutTile == 17 || cutTile == 30 || cutTile == 32) ? 0.10 :
                       (cutTile == 5 || cutTile == 6 || cutTile == 7 || cutTile == 65 || cutTile == 66 || cutTile == 70) ? 0.10 :
                       (cutTile >= 33 && cutTile <= 38) ? 0.12 :
                       (cutTile == 27 || (cutTile >= 40 && cutTile <= 45)) ? 0.12 :
                       (cutTile == 64 || cutTile == 68 || cutTile == 76 || cutTile == 77 || cutTile == 78 || cutTile == 141) ? 0.12 :
                       (cutTile == 80) ? 0.15 :
                       cutTile == 106 ? 0.15 :
                       cutTile == 102 ? 0.25 :
                       (cutTile == 16 || cutTile == 79)
                           ? 0.28 : 1.0);
        float glintFade = clamp(1.0 - vDist / 90.0,
            0.0, 1.0);
        glintFade = glintFade * glintFade *
            (3.0 - 2.0 * glintFade); // Glint knee (v6.437.0)
        col += vec3(1.0, 0.97, 0.88) * glint *
            glintFade;
    }
    // Lava glow (v6.223.0): tile 54 is emissive; a
    // slow breathing term keeps it alive at night.
    if (cutTile == 54) {
        float pulseSin = sin(uTime * 2.1 +
            uv.x * 36.0 + uv.y * 28.0);
        col += vec3(0.32, 0.11, 0.02) *
            (0.78 + 0.22 * pulseSin * pulseSin * pulseSin); // Pulse knee (v6.465.0)
    }
    // Glow flora (v6.225.0): tiles 139/140 emit
    // light but rendered dead matte in caves.
    if (cutTile == 139 || cutTile == 140) {
        float pulseSin = sin(uTime * 1.6 + uv.x * 30.0);
        float pulse = 0.82 + 0.18 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.465.0)
        col += (cutTile == 139
            ? vec3(0.05, 0.20, 0.16)
            : vec3(0.06, 0.16, 0.22)) * pulse;
    }
    // Lantern glow (v6.227.0): tile 102 lights the
    // night but rendered dead matte.
    if (cutTile == 102) {
        float flickSinA = sin(uTime * 7.3);
        float flickSinB = sin(uTime * 13.7 + uv.y * 20.0);
        float flicker = 0.90 + 0.06 * flickSinA * flickSinA * flickSinA
            + 0.04 * flickSinB * flickSinB * flickSinB; // Flicker knee (v6.469.0)
        col += vec3(0.30, 0.19, 0.05) * flicker;
    }
    // Ore glow (v6.231.0): tiles 145-148 emit faint
    // light (5/8/5/10) but rendered dead matte.
    if (cutTile >= 145 && cutTile <= 148) {
        float pulseSin = sin(uTime * 1.9 + uv.x * 34.0 + uv.y * 26.0);
        float pulse = 0.85 + 0.15 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.465.0)
        vec3 oreCol = cutTile == 145
            ? vec3(0.03, 0.06, 0.14)
            : cutTile == 146
            ? vec3(0.14, 0.11, 0.04)
            : cutTile == 147
            ? vec3(0.03, 0.11, 0.06)
            : vec3(0.07, 0.13, 0.15);
        col += oreCol * pulse;
    }
    // Ember glow (v6.233.0): tiles 53/55 emit 9/13
    // but rendered dead matte in the lava layer.
    if (cutTile == 53 || cutTile == 55) {
        float pulseSin = sin(uTime * 2.0 + uv.x * 40.0 + uv.y * 30.0);
        float pulse = 0.80 + 0.20 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.465.0)
        col += (cutTile == 55
            ? vec3(0.30, 0.10, 0.02)
            : vec3(0.18, 0.06, 0.01)) * pulse;
    }
    // Flame glow (v6.235.0): campfire tile 32 and
    // torch tile 30 are the brightest emitters but
    // rendered dead matte at night.
    if (cutTile == 30 || cutTile == 32) {
        float flickSinA = sin(uTime * 8.1);
        float flickSinB = sin(uTime * 15.3 + uv.y * 24.0);
        float flicker = 0.88 + 0.07 * flickSinA * flickSinA * flickSinA
            + 0.05 * flickSinB * flickSinB * flickSinB; // Flicker knee (v6.469.0)
        col += (cutTile == 32
            ? vec3(0.34, 0.20, 0.05)
            : vec3(0.28, 0.17, 0.04)) * flicker;
    }
    // Signal/star glow (v6.237.0): lit signal lamp
    // tile 63 and star gate tile 50 emit 13/14 but
    // rendered dead matte at night.
    if (cutTile == 63 || cutTile == 50) {
        float pulseSin = sin(uTime * 1.8 + uv.x * 32.0 + uv.y * 24.0);
        float pulse = 0.86 + 0.14 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.467.0)
        col += (cutTile == 63
            ? vec3(0.30, 0.22, 0.06)
            : vec3(0.16, 0.10, 0.30)) * pulse;
    }
    // Crystal/signal glow (v6.239.0): crystal tile
    // 13 emits 7 but was dead matte in caves; lit
    // signal tiles 57/59/61 read no brighter than
    // their off states in the dark.
    if (cutTile == 13 || cutTile == 57 ||
        cutTile == 59 || cutTile == 61) {
        float pulseSin = sin(uTime * 2.2 + uv.x * 38.0 + uv.y * 30.0);
        float pulse = 0.84 + 0.16 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.467.0)
        col += (cutTile == 13
            ? vec3(0.04, 0.14, 0.17)
            : vec3(0.16, 0.11, 0.03)) * pulse;
    }
    // Window/rail glow (v6.241.0): window tile 97
    // was dead black at night; lit powered rail
    // tile 90 read no brighter than unpowered.
    if (cutTile == 97) {
        col += vec3(0.30, 0.20, 0.06) *
            nightKnee60;
    }
    if (cutTile == 90) {
        float pulseSin = sin(uTime * 2.6 + uv.x * 30.0);
        col += vec3(0.14, 0.09, 0.02) *
            (0.85 + 0.15 * pulseSin * pulseSin * pulseSin); // Pulse knee (v6.467.0)
    }
    // Enchant/star-sand glow (v6.251.0): tiles
    // 49/51 were dead matte magic blocks.
    if (cutTile == 49 || cutTile == 51) {
        float pulseSin = sin(uTime * 1.8 + uv.x * 34.0 + uv.y * 26.0);
        float pulse = 0.82 + 0.18 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.467.0)
        col += (cutTile == 49
            ? vec3(0.10, 0.04, 0.16)
            : vec3(0.13, 0.10, 0.03)) * pulse;
    }
    // Coral glow (v6.253.0): tiles 72/73 were
    // dead matte underwater.
    if (cutTile == 72 || cutTile == 73) {
        float pulseSin = sin(uTime * 1.5 + uv.x * 30.0 + uv.y * 24.0);
        float pulse = 0.84 + 0.16 * pulseSin * pulseSin * pulseSin; // Pulse knee (v6.467.0)
        col += (cutTile == 72
            ? vec3(0.14, 0.05, 0.09)
            : vec3(0.15, 0.07, 0.02)) * pulse;
    }
    // Flower night glow (v6.255.0): tiles
    // 42/43/68 were dead black at night.
    if (cutTile == 42 || cutTile == 43 ||
        cutTile == 68) {
        col += (cutTile == 42
            ? vec3(0.16, 0.12, 0.02)
            : cutTile == 43
            ? vec3(0.04, 0.07, 0.16)
            : vec3(0.14, 0.05, 0.10)) *
            nightKnee55;
    }
    // Berry mushroom night glow (v6.257.0):
    // tiles 27/40/41 were dead at night.
    if (cutTile == 27 || cutTile == 40 ||
        cutTile == 41) {
        col += (cutTile == 27
            ? vec3(0.13, 0.03, 0.08)
            : cutTile == 40
            ? vec3(0.15, 0.04, 0.03)
            : vec3(0.11, 0.07, 0.03)) *
            nightKnee50;
    }
    // Reed vine leaf night glow (v6.259.0):
    // tiles 45/64/67 were dead at night.
    if (cutTile == 45 || cutTile == 64 ||
        cutTile == 67) {
        col += (cutTile == 45
            ? vec3(0.05, 0.11, 0.07)
            : cutTile == 64
            ? vec3(0.03, 0.12, 0.05)
            : vec3(0.04, 0.13, 0.06)) *
            nightKnee45;
    }
    // Wheat night glow (v6.261.0): tiles
    // 37/38 were dead at night.
    if (cutTile == 37 || cutTile == 38) {
        col += (cutTile == 37
            ? vec3(0.05, 0.11, 0.04)
            : vec3(0.14, 0.10, 0.03)) *
            nightKnee45;
    }
    // Sprout berry crop night glow (v6.263.0):
    // tiles 35/36 were dead at night.
    if (cutTile == 35 || cutTile == 36) {
        col += (cutTile == 35
            ? vec3(0.04, 0.12, 0.05)
            : vec3(0.12, 0.04, 0.07)) *
            nightKnee45;
    }
    // Bamboo mangrove sapling night glow
    // (v6.265.0): tiles 70/76/141 were dead
    // at night.
    if (cutTile == 70 || cutTile == 76 ||
        cutTile == 141) {
        col += (cutTile == 70
            ? vec3(0.04, 0.13, 0.05)
            : cutTile == 76
            ? vec3(0.08, 0.10, 0.03)
            : vec3(0.05, 0.12, 0.06)) *
            nightKnee45;
    }
    // Glow bloom mushroom stalactite night
    // glow (v6.267.0): tiles 139/140/74
    // were dead at night.
    if (cutTile == 139 || cutTile == 140 ||
        cutTile == 74) {
        col += (cutTile == 139
            ? vec3(0.10, 0.06, 0.13)
            : cutTile == 140
            ? vec3(0.04, 0.11, 0.13)
            : vec3(0.05, 0.06, 0.08)) *
            nightKnee45;
    }
    // Leaf night glow (v6.269.0): tiles
    // 149/150 were dead at night.
    if (cutTile == 149 || cutTile == 150) {
        col += (cutTile == 149
            ? vec3(0.02, 0.08, 0.03)
            : vec3(0.05, 0.12, 0.04)) *
            nightKnee45;
    }
    // Ground bloom night glow (v6.271.0):
    // tiles 190-193 were dead at night.
    if (cutTile >= 190 && cutTile <= 193) {
        col += (cutTile == 190
            ? vec3(0.04, 0.12, 0.05)
            : cutTile == 191
            ? vec3(0.13, 0.06, 0.08)
            : cutTile == 192
            ? vec3(0.08, 0.10, 0.13)
            : vec3(0.03, 0.11, 0.10)) *
            nightKnee45;
    }
    // Ground cover night glow (v6.273.0):
    // tiles 186-189 were dead at night.
    if (cutTile >= 186 && cutTile <= 189) {
        col += (cutTile == 186
            ? vec3(0.03, 0.08, 0.03)
            : cutTile == 187
            ? vec3(0.09, 0.08, 0.06)
            : cutTile == 188
            ? vec3(0.08, 0.05, 0.06)
            : vec3(0.07, 0.05, 0.02)) *
            nightKnee45;
    }
    // Log night glow (v6.275.0): tiles
    // 151-155 were dead at night.
    if (cutTile >= 151 && cutTile <= 155) {
        col += (cutTile == 151
            ? vec3(0.07, 0.05, 0.02)
            : cutTile == 152
            ? vec3(0.10, 0.05, 0.06)
            : cutTile == 153
            ? vec3(0.09, 0.04, 0.02)
            : cutTile == 154
            ? vec3(0.09, 0.07, 0.03)
            : vec3(0.06, 0.06, 0.06)) *
            nightKnee45;
    }
    // Copper obsidian night glow (v6.277.0):
    // tiles 144/138 were dead at night.
    if (cutTile == 144 || cutTile == 138) {
        col += (cutTile == 144
            ? vec3(0.13, 0.06, 0.02)
            : vec3(0.05, 0.03, 0.09)) *
            nightKnee45;
    }
    // Brick night glow (v6.279.0): tiles
    // 123/124 were dead at night.
    if (cutTile == 123 || cutTile == 124) {
        col += (cutTile == 123
            ? vec3(0.03, 0.08, 0.03)
            : vec3(0.03, 0.05, 0.11)) *
            nightKnee45;
    }
    // Awning rail arch night glow (v6.281.0):
    // tiles 135-137 were dead at night.
    if (cutTile >= 135 && cutTile <= 137) {
        col += (cutTile == 135
            ? vec3(0.10, 0.06, 0.03)
            : cutTile == 136
            ? vec3(0.08, 0.05, 0.02)
            : vec3(0.06, 0.06, 0.07)) *
            nightKnee45;
    }
    // Stair night glow (v6.283.0): tiles
    // 125/127/128 were dead at night.
    if (cutTile == 125 || cutTile == 127 ||
        cutTile == 128) {
        col += (cutTile == 125
            ? vec3(0.10, 0.06, 0.02)
            : cutTile == 127
            ? vec3(0.03, 0.05, 0.11)
            : vec3(0.11, 0.06, 0.08)) *
            nightKnee45;
    }
    // Stair cover night glow (v6.285.0):
    // tiles 129-131 were dead at night.
    if (cutTile >= 129 && cutTile <= 131) {
        col += (cutTile == 129
            ? vec3(0.06, 0.06, 0.06)
            : cutTile == 130
            ? vec3(0.05, 0.10, 0.03)
            : vec3(0.03, 0.08, 0.03)) *
            nightKnee45;
    }
    // Stair deep night glow (v6.287.0):
    // tiles 132-134 were dead at night.
    if (cutTile >= 132 && cutTile <= 134) {
        col += (cutTile == 132
            ? vec3(0.03, 0.05, 0.11)
            : cutTile == 133
            ? vec3(0.11, 0.09, 0.04)
            : vec3(0.05, 0.05, 0.07)) *
            nightKnee45;
    }
    // Cabinet night glow (v6.289.0): tile
    // 126 was dead at night.
    if (cutTile == 126) {
        col += vec3(0.10, 0.07, 0.03) *
            nightKnee45;
    }
    // Sakura maple night glow (v6.291.0):
    // tiles 69/71 were dead at night.
    if (cutTile == 69 || cutTile == 71) {
        col += (cutTile == 69
            ? vec3(0.11, 0.05, 0.08)
            : vec3(0.11, 0.04, 0.02)) *
            nightKnee45;
    }
    // Mushroom snow night glow (v6.293.0):
    // tiles 77-79 were dead at night.
    if (cutTile >= 77 && cutTile <= 79) {
        col += (cutTile == 77
            ? vec3(0.10, 0.03, 0.03)
            : cutTile == 78
            ? vec3(0.07, 0.04, 0.10)
            : vec3(0.07, 0.08, 0.10)) *
            nightKnee45;
    }
    // Wool night glow (v6.295.0): tiles
    // 92-95 were dead at night.
    if (cutTile >= 92 && cutTile <= 95) {
        col += (cutTile == 92
            ? vec3(0.11, 0.03, 0.03)
            : cutTile == 93
            ? vec3(0.03, 0.05, 0.11)
            : cutTile == 94
            ? vec3(0.11, 0.09, 0.02)
            : vec3(0.03, 0.10, 0.04)) *
            nightKnee45;
    }
    // Carpet night glow (v6.297.0): tiles
    // 103/104/119-122 were dead at night.
    if (cutTile == 103 || cutTile == 104 ||
        (cutTile >= 119 && cutTile <= 122)) {
        col += (cutTile == 103
            ? vec3(0.10, 0.03, 0.03)
            : cutTile == 104
            ? vec3(0.03, 0.05, 0.10)
            : cutTile == 119
            ? vec3(0.10, 0.08, 0.02)
            : cutTile == 120
            ? vec3(0.03, 0.09, 0.04)
            : cutTile == 121
            ? vec3(0.07, 0.03, 0.10)
            : vec3(0.08, 0.08, 0.08)) *
            nightKnee45;
    }
    // Roof pillar beam night glow
    // (v6.299.0): tiles 96/98-101 dead.
    if (cutTile == 96 ||
        (cutTile >= 98 && cutTile <= 101)) {
        col += (cutTile == 96
            ? vec3(0.09, 0.04, 0.03)
            : cutTile == 98
            ? vec3(0.08, 0.07, 0.06)
            : cutTile == 99
            ? vec3(0.09, 0.08, 0.06)
            : cutTile == 100
            ? vec3(0.09, 0.06, 0.03)
            : vec3(0.10, 0.07, 0.04)) *
            nightKnee45;
    }
    // Shelf frame pot night glow
    // (v6.301.0): tiles 109-111 dead.
    if (cutTile >= 109 && cutTile <= 111) {
        col += (cutTile == 109
            ? vec3(0.09, 0.05, 0.08)
            : cutTile == 110
            ? vec3(0.10, 0.07, 0.03)
            : vec3(0.04, 0.10, 0.05)) *
            nightKnee45;
    }
    // Table chair bench night glow
    // (v6.303.0): tiles 112-114 dead.
    if (cutTile >= 112 && cutTile <= 114) {
        col += (cutTile == 112
            ? vec3(0.10, 0.07, 0.04)
            : cutTile == 113
            ? vec3(0.09, 0.06, 0.03)
            : vec3(0.08, 0.06, 0.04)) *
            nightKnee45;
    }
    // Cabinet wall night glow
    // (v6.305.0): tiles 115-117 dead.
    if (cutTile >= 115 && cutTile <= 117) {
        col += (cutTile == 115
            ? vec3(0.09, 0.06, 0.04)
            : cutTile == 116
            ? vec3(0.04, 0.09, 0.04)
            : vec3(0.10, 0.05, 0.04)) *
            nightKnee45;
    }
    // Gate chimney stair night glow
    // (v6.307.0): tiles 105/106/118 dead.
    if (cutTile == 105 || cutTile == 106 ||
        cutTile == 118) {
        col += (cutTile == 105
            ? vec3(0.09, 0.06, 0.03)
            : cutTile == 106
            ? vec3(0.10, 0.05, 0.04)
            : vec3(0.10, 0.07, 0.04)) *
            nightKnee45;
    }
    // Colored glass night glow
    // (v6.309.0): tiles 107/108 dead at night.
    if (cutTile == 107 || cutTile == 108) {
        col += (cutTile == 107
            ? vec3(0.03, 0.09, 0.10)
            : vec3(0.10, 0.05, 0.08)) *
            nightKnee45;
    }
    // Pistonhead rail night glow
    // (v6.329.0): tiles 85/86/87 dead at night.
    if (cutTile == 85 || cutTile == 86 ||
        cutTile == 87) {
        col += (cutTile == 85
            ? vec3(0.08, 0.07, 0.05)
            : vec3(0.06, 0.07, 0.09)) *
            nightKnee45;
    }
    // Piston rest night glow
    // (v6.327.0): tiles 82/83/84 dead at night.
    if (cutTile == 82 || cutTile == 83 ||
        cutTile == 84) {
        col += (cutTile == 82
            ? vec3(0.04, 0.09, 0.04)
            : vec3(0.08, 0.07, 0.05)) *
            nightKnee45;
    }
    // Rain pistonface night glow
    // (v6.325.0): tiles 65/66/81 dead at night.
    if (cutTile == 65 || cutTile == 66 ||
        cutTile == 81) {
        col += (cutTile == 81
            ? vec3(0.08, 0.07, 0.05)
            : vec3(0.03, 0.09, 0.04)) *
            nightKnee45;
    }
    // Plate lamp piston night glow
    // (v6.323.0): tiles 60/62/80 dead at night.
    if (cutTile == 60 || cutTile == 62 ||
        cutTile == 80) {
        col += (cutTile == 62
            ? vec3(0.09, 0.07, 0.03)
            : vec3(0.07, 0.06, 0.05)) *
            nightKnee45;
    }
    // Farmland basalt night glow
    // (v6.321.0): tiles 33/34/75 dead at night.
    if (cutTile == 33 || cutTile == 34 ||
        cutTile == 75) {
        col += (cutTile == 75
            ? vec3(0.05, 0.05, 0.07)
            : cutTile == 34
            ? vec3(0.06, 0.04, 0.03)
            : vec3(0.09, 0.06, 0.03)) *
            nightKnee45;
    }
    // Ember signal night glow
    // (v6.319.0): tiles 52/56/58 dead at night.
    if (cutTile == 52 || cutTile == 56 ||
        cutTile == 58) {
        col += (cutTile == 52
            ? vec3(0.13, 0.06, 0.02)
            : vec3(0.10, 0.03, 0.03)) *
            nightKnee45;
    }
    // Iron deadbush falls night glow
    // (v6.317.0): tiles 39/44/48 dead at night.
    if (cutTile == 39 || cutTile == 44 ||
        cutTile == 48) {
        col += (cutTile == 48
            ? vec3(0.04, 0.09, 0.13)
            : cutTile == 39
            ? vec3(0.10, 0.08, 0.06)
            : vec3(0.08, 0.06, 0.03)) *
            nightKnee45;
    }
    // Glass ice wool night glow
    // (v6.315.0): tiles 9/22/28 dead at night.
    if (cutTile == 9 || cutTile == 22 ||
        cutTile == 28) {
        col += (cutTile == 22
            ? vec3(0.05, 0.10, 0.16)
            : cutTile == 9
            ? vec3(0.06, 0.09, 0.10)
            : vec3(0.09, 0.09, 0.08)) *
            nightKnee45;
    }
    // Bed door chest night glow
    // (v6.313.0): tiles 23/24/29/31/46/47 dead.
    if (cutTile == 23 || cutTile == 24 ||
        cutTile == 29 || cutTile == 31 ||
        cutTile == 46 || cutTile == 47) {
        col += (cutTile == 29
            ? vec3(0.09, 0.06, 0.03)
            : cutTile == 31
            ? vec3(0.10, 0.07, 0.03)
            : vec3(0.08, 0.05, 0.06)) *
            nightKnee45;
    }

    // Slope powered cart night glow
    // (v6.331.0): tiles 88/89/91 dead at night.
    if (cutTile == 88 || cutTile == 89 ||
        cutTile == 91) {
        col += (cutTile == 89
            ? vec3(0.11, 0.08, 0.02)
            : vec3(0.06, 0.07, 0.09)) *
            nightKnee45;
    }

    // Brick bedrock gravel night glow
    // (v6.333.0): tiles 10/14/15 dead at night.
    if (cutTile == 10 || cutTile == 14 ||
        cutTile == 15) {
        col += (cutTile == 10
            ? vec3(0.11, 0.04, 0.03)
            : cutTile == 14
            ? vec3(0.05, 0.05, 0.07)
            : vec3(0.08, 0.07, 0.06)) *
            nightKnee45;
    }

    // Grass dirt night glow
    // (v6.335.0): tiles 0/1/2 dead at night.
    if (cutTile == 0 || cutTile == 1 ||
        cutTile == 2) {
        col += (cutTile == 0
            ? vec3(0.04, 0.10, 0.03)
            : cutTile == 1
            ? vec3(0.06, 0.08, 0.03)
            : vec3(0.09, 0.06, 0.03)) *
            nightKnee45;
    }

    // Stone sand planks night glow
    // (v6.337.0): tiles 3/4/8 dead at night.
    if (cutTile == 3 || cutTile == 4 ||
        cutTile == 8) {
        col += (cutTile == 3
            ? vec3(0.06, 0.07, 0.09)
            : cutTile == 4
            ? vec3(0.11, 0.09, 0.04)
            : vec3(0.10, 0.07, 0.03)) *
            nightKnee45;
    }

    // Log leaves night glow
    // (v6.339.0): tiles 5/6/7 dead at night.
    if (cutTile == 5 || cutTile == 6 ||
        cutTile == 7) {
        col += (cutTile == 7
            ? vec3(0.03, 0.09, 0.03)
            : cutTile == 6
            ? vec3(0.10, 0.08, 0.04)
            : vec3(0.08, 0.05, 0.03)) *
            nightKnee45;
    }

    // Stonebrick cactus sandstone night glow
    // (v6.341.0): tiles 17/20/21 dead at night.
    if (cutTile == 17 || cutTile == 20 ||
        cutTile == 21) {
        col += (cutTile == 20
            ? vec3(0.03, 0.10, 0.04)
            : cutTile == 21
            ? vec3(0.11, 0.09, 0.05)
            : vec3(0.06, 0.07, 0.08)) *
            nightKnee45;
    }

    // Water jungle night glow
    // (v6.343.0): tiles 11/25/26 dead at night.
    if (cutTile == 11 || cutTile == 25 ||
        cutTile == 26) {
        col += (cutTile == 11
            ? vec3(0.02, 0.05, 0.11)
            : cutTile == 25
            ? vec3(0.04, 0.10, 0.03)
            : vec3(0.07, 0.08, 0.03)) *
            nightKnee45;
    }

    // Fine tier (v4.0.0): sun shadow (PCF 3x3), water
    // reflection/caustics, height fog + sun inscatter.
    // Basic/off tiers skip the whole block; the baked
    // dual-channel light already carries those tiers.
    if (uQuality >= 2.0) {
        vec3 nrm = normalize(cross(dFdx(vWorld), dFdy(vWorld)));
        if (dot(nrm, vWorld - uCam) > 0.0) nrm = -nrm;
        if (uShadowStrength > 0.001) {
            vec4 lp = uLightMvp * vec4(vWorld, 1.0);
            vec3 sc = lp.xyz / lp.w * 0.5 + 0.5;
            if (sc.x > 0.0 && sc.x < 1.0 && sc.y > 0.0 &&
                sc.y < 1.0 && sc.z > 0.0 && sc.z < 1.0) {
                float bias = max(
                    0.0016 * (1.0 - dot(nrm, uSunDir)), 0.0004);
                float texel = 1.0 / 1024.0;
                float shadow = 0.0;
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        float d = texture(
                            uShadowMap,
                            sc.xy + vec2(float(dx), float(dy)) *
                                texel).r;
                        shadow += sc.z - bias > d ? 1.0 : 0.0;
                    }
                }
                shadow /= 9.0;
                shadow = shadow * shadow *
                    (3.0 - 2.0 * shadow); // Shadow PCF knee (v6.483.0)
                float edge = smoothstep(0.0, 0.06, sc.x) *
                    smoothstep(1.0, 0.94, sc.x) *
                    smoothstep(0.0, 0.06, sc.y) *
                    smoothstep(1.0, 0.94, sc.y);
                edge = edge * edge * edge *
                    (edge * (edge * 6.0 - 15.0) + 10.0); // Shadow edge knee (v6.477.0)
                col *= 1.0 - uShadowStrength * shadow * edge;
            }
        }
        if (isWater > 0.5) {
            vec3 viewDir = normalize(uCam - vWorld);
            float fres = pow(
                1.0 - clamp(viewDir.y, 0.0, 1.0), 2.0);
            float fresKnee = fres * fres *
                (3.0 - 2.0 * fres); // Fresnel knee (v6.433.0)
            float reflFade = clamp(1.0 - vDist / 160.0,
                0.0, 1.0);
            reflFade = reflFade * reflFade * reflFade *
                (reflFade * (reflFade * 6.0 - 15.0) + 10.0); // Water fade knee (v6.493.0) // Refl fade knee (v6.439.0)
            float refl = (0.16 + 0.38 * fresKnee) *
                reflFade;
            col = mix(col, uSkyColor * 1.15, refl);
            float caSinA = sin(vWorld.x * 2.1 + uTime * 1.9);
            float caSinB = sin(vWorld.z * 1.7 - uTime * 1.6);
            float caSinC = sin((vWorld.x + vWorld.z) * 1.3 + uTime * 1.2);
            float ca = caSinA * caSinA * caSinA *
                caSinB * caSinB * caSinB +
                caSinC * caSinC * caSinC; // Caustic wave knee (v6.473.0)
            float caBase = clamp(ca * 0.34 + 0.5, 0.0, 1.0);
            caBase = caBase * caBase * (3.0 - 2.0 * caBase); // Caustic base knee (v6.459.0)
            float caustic = pow(caBase, 6.0);
            caustic = caustic * caustic * caustic *
                (caustic * (caustic * 6.0 - 15.0) + 10.0); // Caustic peak knee (v6.485.0)
            float caFade = clamp(1.0 - vDist / 90.0,
                0.0, 1.0);
            caFade = caFade * caFade * caFade *
                (caFade * (caFade * 6.0 - 15.0) + 10.0); // Water fade knee (v6.493.0) // Caustic knee (v6.435.0)
            col += vec3(0.75, 0.9, 1.0) * caustic *
                0.20 * caFade;
        }
    } else if (uQuality >= 1.0 && isWater > 0.5) {
        // Basic water reflection (v6.349.0): cheap
        // sky sheen so basic-tier lakes are not dead.
        // Basic fresnel (v6.359.0): grazing views
        // reflect more sky than top-down views.
        float bfres = pow(1.0 - clamp(
            normalize(uCam - vWorld).y, 0.0, 1.0), 2.0);
        float breflFade = clamp(1.0 - vDist / 140.0,
            0.0, 1.0);
        breflFade = breflFade * breflFade * breflFade *
            (breflFade * (breflFade * 6.0 - 15.0) + 10.0); // Water fade knee (v6.493.0) // Refl fade knee (v6.439.0)
        col = mix(col, uSkyColor * 1.08,
            (0.06 + 0.14 * bfres * bfres *
                (3.0 - 2.0 * bfres)) * // Fresnel knee (v6.433.0)
            breflFade);
        // Basic caustic (v6.355.0): cheap sparkle.
        float bcaSinA = sin(vWorld.x * 2.1 + uTime * 1.9);
        float bcaSinB = sin(vWorld.z * 1.7 - uTime * 1.6);
        float bca = bcaSinA * bcaSinA * bcaSinA *
            bcaSinB * bcaSinB * bcaSinB; // Caustic wave knee (v6.473.0)
        float bcaFade = clamp(1.0 - vDist / 90.0,
            0.0, 1.0);
        bcaFade = bcaFade * bcaFade * bcaFade *
            (bcaFade * (bcaFade * 6.0 - 15.0) + 10.0); // Water fade knee (v6.493.0) // Caustic knee (v6.435.0)
        float bcaBase = clamp(bca * 0.5 + 0.5, 0.0, 1.0);
        bcaBase = bcaBase * bcaBase * (3.0 - 2.0 * bcaBase); // Caustic base knee (v6.459.0)
        float bcaustic = pow(bcaBase, 6.0);
        bcaustic = bcaustic * bcaustic * bcaustic *
            (bcaustic * (bcaustic * 6.0 - 15.0) + 10.0); // Caustic peak knee (v6.485.0)
        col += vec3(0.75, 0.9, 1.0) * bcaustic *
            0.08 * bcaFade;
    }
    float fog = 1.0 - exp(-uFogDensity * uFogDensity * vDist * vDist);
    // Fog soft knee (v6.419.0): smoothstep shaping
    // keeps mid-distance clearer, ring still caps far.
    fog = fog * fog * fog *
        (fog * (fog * 6.0 - 15.0) + 10.0); // Fog density knee (v6.491.0)
    float ring = smoothstep(uFogStart, uFogEnd, vDist);
    ring = ring * ring * ring *
        (ring * (ring * 6.0 - 15.0) + 10.0); // Fog ring knee (v6.481.0)
    float fadeFog = 1.0 - uChunkFade;
    fadeFog = fadeFog * fadeFog * fadeFog *
        (fadeFog * (fadeFog * 6.0 - 15.0) + 10.0); // Chunk fade knee (v6.457.0) quintic (v6.495.0)
    float fogAmt = clamp(max(max(fog, ring), fadeFog), 0.0, 1.0);
    if (uQuality >= 2.0) {
        // Height fog hugs the ground plane; sun inscatter
        // warms the haze toward the sun (fine tier).
        float hfDist = 1.0 - exp(-vDist * 0.0016);
        hfDist = hfDist * hfDist * (3.0 - 2.0 * hfDist); // Height fog knee (v6.453.0)
        float hf = hfDist *
            exp(-max(vWorld.y - uCam.y, 0.0) * 0.030 -
                max(uCam.y - vWorld.y, 0.0) * 0.012) * 0.30; // Valley fog (v6.429.0)
        float hfKnee = hf / 0.30;
        hf = 0.30 * hfKnee * hfKnee *
            (3.0 - 2.0 * hfKnee); // Valley fog knee (v6.487.0)
        fogAmt = clamp(fogAmt + hf * (1.0 - fogAmt), 0.0, 1.0);
    } else if (uQuality >= 1.0) {
        // Basic height fog (v6.351.0): half strength.
        float hfDist = 1.0 - exp(-vDist * 0.0016);
        hfDist = hfDist * hfDist * (3.0 - 2.0 * hfDist); // Height fog knee (v6.453.0)
        float hf = hfDist *
            exp(-max(vWorld.y - uCam.y, 0.0) * 0.030 -
                max(uCam.y - vWorld.y, 0.0) * 0.012) * 0.15; // Valley fog (v6.429.0)
        float hfKnee = hf / 0.15;
        hf = 0.15 * hfKnee * hfKnee *
            (3.0 - 2.0 * hfKnee); // Valley fog knee (v6.487.0)
        fogAmt = clamp(fogAmt + hf * (1.0 - fogAmt), 0.0, 1.0);
    }
    col = mix(col, uFogColor, fogAmt);
    if (uQuality >= 2.0) {
        float sunDot = max(dot(
            normalize(vWorld - uCam), uSunDir), 0.0);
        float sunAmt = pow(sunDot, 6.0) +
            0.35 * pow(sunDot, 2.0); // Sun halo (v6.431.0)
        float sunKnee = sunAmt / 1.35;
        sunAmt = 1.35 * sunKnee * sunKnee *
            (3.0 - 2.0 * sunKnee); // Sun halo knee (v6.479.0)
        col += uSunTint * sunAmt * fogAmt * fogAmt * (3.0 - 2.0 * fogAmt) * 0.10; // Sun fog knee (v6.455.0)
    } else if (uQuality >= 1.0) {
        // Basic sun inscatter (v6.353.0): half strength.
        float sunDot = max(dot(
            normalize(vWorld - uCam), uSunDir), 0.0);
        float sunAmt = pow(sunDot, 6.0) +
            0.35 * pow(sunDot, 2.0); // Sun halo (v6.431.0)
        float sunKnee = sunAmt / 1.35;
        sunAmt = 1.35 * sunKnee * sunKnee *
            (3.0 - 2.0 * sunKnee); // Sun halo knee (v6.479.0)
        col += uSunTint * sunAmt * fogAmt * fogAmt * (3.0 - 2.0 * fogAmt) * 0.05; // Sun fog knee (v6.455.0)
    }
    // Dither (v6.213.0): sub-LSB screen hash breaks
    // fog-gradient banding on the 8-bit framebuffer.
    col += (fract(sin(dot(gl_FragCoord.xy,
        vec2(12.9898, 78.233))) * 43758.5453) - 0.5) *
        (0.55 + 0.90 * clamp(vDist / 120.0, 0.0, 1.0) * clamp(vDist / 120.0, 0.0, 1.0) * (3.0 - 2.0 * clamp(vDist / 120.0, 0.0, 1.0))) / 255.0; // Fog dither scale (v6.427.0) knee (v6.449.0)
    fragColor = vec4(col,
        uOpaqueFallback > 0.5 ? 1.0 : c.a * alphaMul);
}
"""
        // Plain-sampling chunk fragment (v1.78.0): retry
        // target when the gradient variant fails to build
        // on a driver. Same tile reconstruction and opaque
        // fallback, no textureGrad/dFdx.
        private const val FRAG_CHUNK_SIMPLE = """#version 300 es
precision mediump float;
uniform sampler2D uTex;
uniform float uBright;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uFogStart;
uniform float uFogEnd;
uniform float uTime;
uniform float uChunkFade;
uniform float uQuality;
uniform vec3 uSunTint;
uniform vec2 uAtlas;
uniform vec2 uTileInset;
uniform float uOpaqueFallback;
uniform sampler2D uShadowMap;
uniform mat4 uLightMvp;
uniform float uShadowStrength;
uniform vec3 uSunDir;
uniform vec3 uSkyColor;
uniform highp vec3 uCam;
in highp vec2 vLocal;
in highp float vTile;
in highp float vShade;
in highp float vDist;
in highp vec3 vWorld;
out vec4 fragColor;
void main() {
    vec2 tileSize = 1.0 / uAtlas;
    vec2 origin = vec2(mod(vTile, uAtlas.x),
                       floor(vTile / uAtlas.x)) * tileSize;
    vec2 f = fract(vLocal);
    vec2 uv = origin +
        (uTileInset + f * (1.0 - 2.0 * uTileInset)) * tileSize;
    float alphaMul = 1.0;
    float isWater = 0.0;
    if (int(vTile + 0.5) == 11) {
        isWater = 1.0;
        alphaMul = mix(0.58, 0.72, clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * 6.0 - 15.0) + 10.0)); // Water alpha (v6.421.0) knee (v6.441.0) quintic (v6.497.0)
    }
    if (int(vTile + 0.5) == 48) {
        alphaMul = mix(0.50, 0.64, clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * 6.0 - 15.0) + 10.0)); // Waterfall alpha (v6.423.0) knee (v6.443.0) quintic (v6.497.0)
    }
    vec4 c = texture(uTex, uv);
    // Alpha-cutout plant tiles (v4.3.0): transparent
    // pixels discard even in the opaque pass; the grey
    // fallback below turned crossed plants into boards.
    int cutTile = int(vTile + 0.5);
    bool cutout = cutTile == 27 ||
        (cutTile >= 35 && cutTile <= 38) ||
        (cutTile >= 40 && cutTile <= 45) ||
        cutTile == 64 || cutTile == 67 || cutTile == 68 ||
        cutTile == 70 || cutTile == 72 || cutTile == 73 ||
        cutTile == 74 || cutTile == 76 ||
        cutTile == 139 || cutTile == 140 || cutTile == 141;
    // Mip-alpha compensation (v6.215.0): distant
    // cutout texels average below 0.5 and the canopy
    // holes out; ease the threshold with distance.
    if (cutout && c.a < mix(0.5, 0.18,
        clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (3.0 - 2.0 * clamp(vDist / 90.0, 0.0, 1.0)))) discard; // Cutout knee (v6.447.0)
    if (uOpaqueFallback > 0.5 &&
        (c.a < 0.05 || isnan(c.r) || isnan(c.g) ||
         isnan(c.b) || isnan(c.a))) {
        c = vec4(0.55, 0.55, 0.55, 1.0);
    } else if (c.a < 0.05) {
        discard;
    }
    vec3 col = c.rgb * vShade * uBright * uSunTint;
    // Per-cell variation (v4.1.0): natural tiles get a
    // subtle per-block tint from a cell hash (period 64,
    // a divisor of the 512 origin step, so rebasing the
    // floating origin never shifts the pattern). Breaks
    // up large flat tiling; fades out with distance.
    {
        int tileId = int(vTile + 0.5);
        bool natural = tileId == 0 || tileId == 1 ||
            tileId == 2 || tileId == 3 || tileId == 4 ||
            tileId == 5 || tileId == 7 || tileId == 8 ||
            tileId == 15 || tileId == 16 || tileId == 17 ||
            tileId == 21 || tileId == 22 || tileId == 25 ||
            tileId == 26;
        if (natural) {
            vec3 cell = mod(floor(vWorld + 0.001), 64.0);
            float h1 = fract(sin(dot(cell,
                vec3(12.9898, 78.233, 37.719))) * 43758.5453);
            float h2 = fract(sin(dot(cell,
                vec3(26.651, 14.237, 53.913))) * 28001.8384);
            float fade = clamp(1.0 - vDist / 120.0, 0.0, 1.0);
            fade = fade * fade * (3.0 - 2.0 * fade); // Natural tint knee (v6.451.0)
            float tint = mix(1.0, 0.955 + 0.09 * h1, fade);
            float warm = (h2 - 0.5) * 0.035 * fade;
            col *= tint;
            col.r *= 1.0 + warm;
            col.b *= 1.0 - warm;
        }
    }

    // Slope powered cart night glow
    // (v6.331.0): tiles 88/89/91 dead at night.
    if (cutTile == 88 || cutTile == 89 ||
        cutTile == 91) {
        col += (cutTile == 89
            ? vec3(0.11, 0.08, 0.02)
            : vec3(0.06, 0.07, 0.09)) *
            nightKnee45;
    }

    // Brick bedrock gravel night glow
    // (v6.333.0): tiles 10/14/15 dead at night.
    if (cutTile == 10 || cutTile == 14 ||
        cutTile == 15) {
        col += (cutTile == 10
            ? vec3(0.11, 0.04, 0.03)
            : cutTile == 14
            ? vec3(0.05, 0.05, 0.07)
            : vec3(0.08, 0.07, 0.06)) *
            nightKnee45;
    }

    // Grass dirt night glow
    // (v6.335.0): tiles 0/1/2 dead at night.
    if (cutTile == 0 || cutTile == 1 ||
        cutTile == 2) {
        col += (cutTile == 0
            ? vec3(0.04, 0.10, 0.03)
            : cutTile == 1
            ? vec3(0.06, 0.08, 0.03)
            : vec3(0.09, 0.06, 0.03)) *
            nightKnee45;
    }

    // Stone sand planks night glow
    // (v6.337.0): tiles 3/4/8 dead at night.
    if (cutTile == 3 || cutTile == 4 ||
        cutTile == 8) {
        col += (cutTile == 3
            ? vec3(0.06, 0.07, 0.09)
            : cutTile == 4
            ? vec3(0.11, 0.09, 0.04)
            : vec3(0.10, 0.07, 0.03)) *
            nightKnee45;
    }

    // Log leaves night glow
    // (v6.339.0): tiles 5/6/7 dead at night.
    if (cutTile == 5 || cutTile == 6 ||
        cutTile == 7) {
        col += (cutTile == 7
            ? vec3(0.03, 0.09, 0.03)
            : cutTile == 6
            ? vec3(0.10, 0.08, 0.04)
            : vec3(0.08, 0.05, 0.03)) *
            nightKnee45;
    }

    // Stonebrick cactus sandstone night glow
    // (v6.341.0): tiles 17/20/21 dead at night.
    if (cutTile == 17 || cutTile == 20 ||
        cutTile == 21) {
        col += (cutTile == 20
            ? vec3(0.03, 0.10, 0.04)
            : cutTile == 21
            ? vec3(0.11, 0.09, 0.05)
            : vec3(0.06, 0.07, 0.08)) *
            nightKnee45;
    }

    // Water jungle night glow
    // (v6.343.0): tiles 11/25/26 dead at night.
    if (cutTile == 11 || cutTile == 25 ||
        cutTile == 26) {
        col += (cutTile == 11
            ? vec3(0.02, 0.05, 0.11)
            : cutTile == 25
            ? vec3(0.04, 0.10, 0.03)
            : vec3(0.07, 0.08, 0.03)) *
            nightKnee45;
    }

    // Fine tier (v4.0.0): sun shadow (PCF 3x3), water
    // reflection/caustics, height fog + sun inscatter.
    // Basic/off tiers skip the whole block; the baked
    // dual-channel light already carries those tiers.
    if (uQuality >= 2.0) {
        // Plain variant: no derivatives on this driver,
        // up-normal approximation for bias/reflection.
        vec3 nrm = vec3(0.0, 1.0, 0.0);
        if (uShadowStrength > 0.001) {
            vec4 lp = uLightMvp * vec4(vWorld, 1.0);
            vec3 sc = lp.xyz / lp.w * 0.5 + 0.5;
            if (sc.x > 0.0 && sc.x < 1.0 && sc.y > 0.0 &&
                sc.y < 1.0 && sc.z > 0.0 && sc.z < 1.0) {
                float bias = max(
                    0.0016 * (1.0 - dot(nrm, uSunDir)), 0.0004);
                float texel = 1.0 / 1024.0;
                float shadow = 0.0;
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        float d = texture(
                            uShadowMap,
                            sc.xy + vec2(float(dx), float(dy)) *
                                texel).r;
                        shadow += sc.z - bias > d ? 1.0 : 0.0;
                    }
                }
                shadow /= 9.0;
                shadow = shadow * shadow *
                    (3.0 - 2.0 * shadow); // Shadow PCF knee (v6.483.0)
                float edge = smoothstep(0.0, 0.06, sc.x) *
                    smoothstep(1.0, 0.94, sc.x) *
                    smoothstep(0.0, 0.06, sc.y) *
                    smoothstep(1.0, 0.94, sc.y);
                edge = edge * edge * edge *
                    (edge * (edge * 6.0 - 15.0) + 10.0); // Shadow edge knee (v6.477.0)
                col *= 1.0 - uShadowStrength * shadow * edge;
            }
        }
        if (isWater > 0.5) {
            vec3 viewDir = normalize(uCam - vWorld);
            float fres = pow(
                1.0 - clamp(viewDir.y, 0.0, 1.0), 2.0);
            float fresKnee = fres * fres *
                (3.0 - 2.0 * fres); // Fresnel knee (v6.433.0)
            float reflFade = clamp(1.0 - vDist / 160.0,
                0.0, 1.0);
            reflFade = reflFade * reflFade * reflFade *
                (reflFade * (reflFade * 6.0 - 15.0) + 10.0); // Water fade knee (v6.493.0) // Refl fade knee (v6.439.0)
            float refl = (0.16 + 0.38 * fresKnee) *
                reflFade;
            col = mix(col, uSkyColor * 1.15, refl);
            float caSinA = sin(vWorld.x * 2.1 + uTime * 1.9);
            float caSinB = sin(vWorld.z * 1.7 - uTime * 1.6);
            float caSinC = sin((vWorld.x + vWorld.z) * 1.3 + uTime * 1.2);
            float ca = caSinA * caSinA * caSinA *
                caSinB * caSinB * caSinB +
                caSinC * caSinC * caSinC; // Caustic wave knee (v6.473.0)
            float caBase = clamp(ca * 0.34 + 0.5, 0.0, 1.0);
            caBase = caBase * caBase * (3.0 - 2.0 * caBase); // Caustic base knee (v6.459.0)
            float caustic = pow(caBase, 6.0);
            caustic = caustic * caustic * caustic *
                (caustic * (caustic * 6.0 - 15.0) + 10.0); // Caustic peak knee (v6.485.0)
            float caFade = clamp(1.0 - vDist / 90.0,
                0.0, 1.0);
            caFade = caFade * caFade * caFade *
                (caFade * (caFade * 6.0 - 15.0) + 10.0); // Water fade knee (v6.493.0) // Caustic knee (v6.435.0)
            col += vec3(0.75, 0.9, 1.0) * caustic *
                0.20 * caFade;
        }
    } else if (uQuality >= 1.0 && isWater > 0.5) {
        // Basic water reflection (v6.349.0): cheap
        // sky sheen so basic-tier lakes are not dead.
        // Basic fresnel (v6.359.0): grazing views
        // reflect more sky than top-down views.
        float bfres = pow(1.0 - clamp(
            normalize(uCam - vWorld).y, 0.0, 1.0), 2.0);
        float breflFade = clamp(1.0 - vDist / 140.0,
            0.0, 1.0);
        breflFade = breflFade * breflFade * breflFade *
            (breflFade * (breflFade * 6.0 - 15.0) + 10.0); // Water fade knee (v6.493.0) // Refl fade knee (v6.439.0)
        col = mix(col, uSkyColor * 1.08,
            (0.06 + 0.14 * bfres * bfres *
                (3.0 - 2.0 * bfres)) * // Fresnel knee (v6.433.0)
            breflFade);
        // Basic caustic (v6.355.0): cheap sparkle.
        float bcaSinA = sin(vWorld.x * 2.1 + uTime * 1.9);
        float bcaSinB = sin(vWorld.z * 1.7 - uTime * 1.6);
        float bca = bcaSinA * bcaSinA * bcaSinA *
            bcaSinB * bcaSinB * bcaSinB; // Caustic wave knee (v6.473.0)
        float bcaFade = clamp(1.0 - vDist / 90.0,
            0.0, 1.0);
        bcaFade = bcaFade * bcaFade * bcaFade *
            (bcaFade * (bcaFade * 6.0 - 15.0) + 10.0); // Water fade knee (v6.493.0) // Caustic knee (v6.435.0)
        float bcaBase = clamp(bca * 0.5 + 0.5, 0.0, 1.0);
        bcaBase = bcaBase * bcaBase * (3.0 - 2.0 * bcaBase); // Caustic base knee (v6.459.0)
        float bcaustic = pow(bcaBase, 6.0);
        bcaustic = bcaustic * bcaustic * bcaustic *
            (bcaustic * (bcaustic * 6.0 - 15.0) + 10.0); // Caustic peak knee (v6.485.0)
        col += vec3(0.75, 0.9, 1.0) * bcaustic *
            0.08 * bcaFade;
    }
    float fog = 1.0 - exp(-uFogDensity * uFogDensity * vDist * vDist);
    // Fog soft knee (v6.419.0): smoothstep shaping
    // keeps mid-distance clearer, ring still caps far.
    fog = fog * fog * fog *
        (fog * (fog * 6.0 - 15.0) + 10.0); // Fog density knee (v6.491.0)
    float ring = smoothstep(uFogStart, uFogEnd, vDist);
    ring = ring * ring * ring *
        (ring * (ring * 6.0 - 15.0) + 10.0); // Fog ring knee (v6.481.0)
    float fadeFog = 1.0 - uChunkFade;
    fadeFog = fadeFog * fadeFog * fadeFog *
        (fadeFog * (fadeFog * 6.0 - 15.0) + 10.0); // Chunk fade knee (v6.457.0) quintic (v6.495.0)
    float fogAmt = clamp(max(max(fog, ring), fadeFog), 0.0, 1.0);
    if (uQuality >= 2.0) {
        float hfDist = 1.0 - exp(-vDist * 0.0016);
        hfDist = hfDist * hfDist * (3.0 - 2.0 * hfDist); // Height fog knee (v6.453.0)
        float hf = hfDist *
            exp(-max(vWorld.y - uCam.y, 0.0) * 0.030 -
                max(uCam.y - vWorld.y, 0.0) * 0.012) * 0.30; // Valley fog (v6.429.0)
        float hfKnee = hf / 0.30;
        hf = 0.30 * hfKnee * hfKnee *
            (3.0 - 2.0 * hfKnee); // Valley fog knee (v6.487.0)
        fogAmt = clamp(fogAmt + hf * (1.0 - fogAmt), 0.0, 1.0);
    } else if (uQuality >= 1.0) {
        // Basic height fog (v6.351.0): half strength.
        float hfDist = 1.0 - exp(-vDist * 0.0016);
        hfDist = hfDist * hfDist * (3.0 - 2.0 * hfDist); // Height fog knee (v6.453.0)
        float hf = hfDist *
            exp(-max(vWorld.y - uCam.y, 0.0) * 0.030 -
                max(uCam.y - vWorld.y, 0.0) * 0.012) * 0.15; // Valley fog (v6.429.0)
        float hfKnee = hf / 0.15;
        hf = 0.15 * hfKnee * hfKnee *
            (3.0 - 2.0 * hfKnee); // Valley fog knee (v6.487.0)
        fogAmt = clamp(fogAmt + hf * (1.0 - fogAmt), 0.0, 1.0);
    }
    col = mix(col, uFogColor, fogAmt);
    if (uQuality >= 2.0) {
        float sunDot = max(dot(
            normalize(vWorld - uCam), uSunDir), 0.0);
        float sunAmt = pow(sunDot, 6.0) +
            0.35 * pow(sunDot, 2.0); // Sun halo (v6.431.0)
        float sunKnee = sunAmt / 1.35;
        sunAmt = 1.35 * sunKnee * sunKnee *
            (3.0 - 2.0 * sunKnee); // Sun halo knee (v6.479.0)
        col += uSunTint * sunAmt * fogAmt * fogAmt * (3.0 - 2.0 * fogAmt) * 0.10; // Sun fog knee (v6.455.0)
    } else if (uQuality >= 1.0) {
        // Basic sun inscatter (v6.353.0): half strength.
        float sunDot = max(dot(
            normalize(vWorld - uCam), uSunDir), 0.0);
        float sunAmt = pow(sunDot, 6.0) +
            0.35 * pow(sunDot, 2.0); // Sun halo (v6.431.0)
        float sunKnee = sunAmt / 1.35;
        sunAmt = 1.35 * sunKnee * sunKnee *
            (3.0 - 2.0 * sunKnee); // Sun halo knee (v6.479.0)
        col += uSunTint * sunAmt * fogAmt * fogAmt * (3.0 - 2.0 * fogAmt) * 0.05; // Sun fog knee (v6.455.0)
    }
    // Dither (v6.213.0): sub-LSB screen hash breaks
    // fog-gradient banding on the 8-bit framebuffer.
    col += (fract(sin(dot(gl_FragCoord.xy,
        vec2(12.9898, 78.233))) * 43758.5453) - 0.5) *
        (0.55 + 0.90 * clamp(vDist / 120.0, 0.0, 1.0) * clamp(vDist / 120.0, 0.0, 1.0) * (3.0 - 2.0 * clamp(vDist / 120.0, 0.0, 1.0))) / 255.0; // Fog dither scale (v6.427.0) knee (v6.449.0)
    fragColor = vec4(col,
        uOpaqueFallback > 0.5 ? 1.0 : c.a * alphaMul);
}
"""
        // Safe chunk fragment (v4.0.1): no shadow
        // sampler, no uCam, no fine-tier block, no
        // derivatives. Final link fallback so a
        // strict driver can never leave the chunk
        // program unlinked (invisible world, live
        // counters). Missing uniforms read as -1
        // locations and their writes are ignored.
        private const val FRAG_CHUNK_SAFE = """#version 300 es
precision mediump float;
uniform sampler2D uTex;
uniform float uBright;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uFogStart;
uniform float uFogEnd;
uniform float uTime;
uniform float uChunkFade;
uniform float uQuality;
uniform vec3 uSunTint;
uniform vec2 uAtlas;
uniform vec2 uTileInset;
uniform float uOpaqueFallback;
in highp vec2 vLocal;
in highp float vTile;
in highp float vShade;
in highp float vDist;
in highp vec3 vWorld;
out vec4 fragColor;
void main() {
    vec2 tileSize = 1.0 / uAtlas;
    vec2 origin = vec2(mod(vTile, uAtlas.x),
                       floor(vTile / uAtlas.x)) * tileSize;
    vec2 f = fract(vLocal);
    vec2 uv = origin +
        (uTileInset + f * (1.0 - 2.0 * uTileInset)) * tileSize;
    float alphaMul = 1.0;
    if (int(vTile + 0.5) == 11) alphaMul = mix(0.58, 0.72, clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * 6.0 - 15.0) + 10.0)); // Water alpha (v6.421.0) knee (v6.441.0) quintic (v6.497.0)
    if (int(vTile + 0.5) == 48) alphaMul = mix(0.50, 0.64, clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * (clamp(vDist / 90.0, 0.0, 1.0) * 6.0 - 15.0) + 10.0)); // Waterfall alpha (v6.423.0) knee (v6.443.0) quintic (v6.497.0)
    vec4 c = texture(uTex, uv);
    // Alpha-cutout plant tiles (v4.3.0): transparent
    // pixels discard even in the opaque pass; the grey
    // fallback below turned crossed plants into boards.
    int cutTile = int(vTile + 0.5);
    bool cutout = cutTile == 27 ||
        (cutTile >= 35 && cutTile <= 38) ||
        (cutTile >= 40 && cutTile <= 45) ||
        cutTile == 64 || cutTile == 67 || cutTile == 68 ||
        cutTile == 70 || cutTile == 72 || cutTile == 73 ||
        cutTile == 74 || cutTile == 76 ||
        cutTile == 139 || cutTile == 140 || cutTile == 141;
    // Mip-alpha compensation (v6.215.0): distant
    // cutout texels average below 0.5 and the canopy
    // holes out; ease the threshold with distance.
    if (cutout && c.a < mix(0.5, 0.18,
        clamp(vDist / 90.0, 0.0, 1.0) * clamp(vDist / 90.0, 0.0, 1.0) * (3.0 - 2.0 * clamp(vDist / 90.0, 0.0, 1.0)))) discard; // Cutout knee (v6.447.0)
    if (uOpaqueFallback > 0.5 &&
        (c.a < 0.05 || isnan(c.r) || isnan(c.g) ||
         isnan(c.b) || isnan(c.a))) {
        c = vec4(0.55, 0.55, 0.55, 1.0);
    } else if (c.a < 0.05) {
        discard;
    }
    vec3 col = c.rgb * vShade * uBright * uSunTint;
    float fog = 1.0 - exp(-uFogDensity * uFogDensity * vDist * vDist);
    // Fog soft knee (v6.419.0): smoothstep shaping
    // keeps mid-distance clearer, ring still caps far.
    fog = fog * fog * fog *
        (fog * (fog * 6.0 - 15.0) + 10.0); // Fog density knee (v6.491.0)
    float ring = smoothstep(uFogStart, uFogEnd, vDist);
    ring = ring * ring * ring *
        (ring * (ring * 6.0 - 15.0) + 10.0); // Fog ring knee (v6.481.0)
    float fadeFog = 1.0 - uChunkFade;
    fadeFog = fadeFog * fadeFog * fadeFog *
        (fadeFog * (fadeFog * 6.0 - 15.0) + 10.0); // Chunk fade knee (v6.457.0) quintic (v6.495.0)
    col = mix(col, uFogColor,
        clamp(max(max(fog, ring), fadeFog), 0.0, 1.0));
    // Fallback dither (v6.363.0): same fog banding
    // break as the main fragment.
    col += (fract(sin(dot(gl_FragCoord.xy,
        vec2(12.9898, 78.233))) * 43758.5453) - 0.5) *
        (0.55 + 0.90 * clamp(vDist / 120.0, 0.0, 1.0) * clamp(vDist / 120.0, 0.0, 1.0) * (3.0 - 2.0 * clamp(vDist / 120.0, 0.0, 1.0))) / 255.0; // Fog dither scale (v6.427.0) knee (v6.449.0)
    fragColor = vec4(col,
        uOpaqueFallback > 0.5 ? 1.0 : c.a * alphaMul);
}
"""
        // Depth-only programs for the sun shadow map
        // (v4.0.0 fine tier): same vertex formats and
        // attribute locations as the chunk programs, so
        // the resident VAOs draw unchanged.
        private const val VERT_DEPTH = """#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uMvp;
uniform vec3 uOrigin;
void main() {
    gl_Position = uMvp * vec4(aPos - uOrigin, 1.0);
}
"""
        private const val VERT_DEPTH_PACKED = """#version 300 es
layout(location = 0) in uvec2 aPacked;
uniform mat4 uMvp;
uniform vec3 uOrigin;
uniform float uBandBaseY;
void main() {
    uint w0 = aPacked.x;
    uint w1 = aPacked.y;
    vec3 pos = vec3(
        float(w0 & 0x7FFu) / 64.0,
        uBandBaseY + float((w0 >> 11) & 0x1FFFu) / 32.0,
        float(w1 & 0x7FFu) / 64.0);
    gl_Position = uMvp * vec4(pos - uOrigin, 1.0);
}
"""
        private const val FRAG_DEPTH = """#version 300 es
precision mediump float;
out vec4 fragColor;
void main() {
    fragColor = vec4(1.0);
}
"""
        private const val LINE_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aColor;
uniform mat4 uMvp;
uniform vec3 uOrigin;
out vec3 vColor;
void main() {
    vColor = aColor;
    gl_PointSize = 9.0;
    gl_Position = uMvp * vec4(aPos - uOrigin, 1.0);
}
"""
        private val HIGHLIGHT_EDGES = intArrayOf(
            0, 1, 1, 2, 2, 3, 3, 0,
            4, 5, 5, 6, 6, 7, 7, 4,
            0, 4, 1, 5, 2, 6, 3, 7
        )
        private val BILLBOARD_CORNERS = floatArrayOf(
            -1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f
        )
        private val BILLBOARD_ORDER = intArrayOf(0, 1, 2, 0, 2, 3)
        // Precipitation / wind-leaf quad corners (v1.35.0,
        // indexed four-corner form v1.43.0: BL, BR, TR, TL):
        // sign tables replace a per-corner when branch inside
        // the 1600-drop / 220-leaf loops. Values identical.
        private val QUAD_X_SIGN = floatArrayOf(
            -1f, 1f, 1f, -1f
        )
        private val QUAD_Y_SIGN = floatArrayOf(
            -1f, -1f, 1f, 1f
        )
        // Entity box tables (v1.28.0, see emitBox): corner signs,
        // face corner indices (top/bottom/front/back/right/left)
        // and per-face shades, identical to the old literals.
        private val BOX_SIGN_X = floatArrayOf(
            -1f, 1f, 1f, -1f, -1f, 1f, 1f, -1f
        )
        private val BOX_SIGN_Y = floatArrayOf(
            -1f, -1f, -1f, -1f, 1f, 1f, 1f, 1f
        )
        private val BOX_SIGN_Z = floatArrayOf(
            -1f, -1f, 1f, 1f, -1f, -1f, 1f, 1f
        )
        private val BOX_ORDER = intArrayOf(0, 1, 2, 0, 2, 3)
        private val BOX_SHADES = floatArrayOf(
            1f, 0.55f, 0.85f, 0.65f, 0.75f, 0.75f
        )
        private const val LINE_FRAG = """#version 300 es
precision mediump float;
uniform float uAlpha;
in vec3 vColor;
out vec4 fragColor;
void main() {
    fragColor = vec4(vColor, uAlpha);
}
"""
    }
}
