package com.tuxunworld.android

/**
 * Render diagnostic log (v1.73.0 emergency): one line per
 * second with chunk/mesh/far/draw/cull counters, camera and
 * radii, plus an automatic snapshot line when nothing draws
 * for a sustained stretch. Ring buffer with a hard cap, so
 * logging can never grow memory or drag the frame rate:
 * counters are plain ints accumulated during the frame and
 * one string is built per second.
 *
 * Settings (Settings -> Log): master switch (default on),
 * crash auto-copy (default on), capture mode copying the
 * log to the clipboard every 5s in game (default off) and
 * detailed events (default off).
 */
object DiagLog {
    /** Master switch: off records nothing at all. */
    @Volatile var enabled = true

    /** Copy a new crash log to the clipboard on next launch. */
    @Volatile var crashAutoCopy = true

    /** In game, copy the log to the clipboard every 5s. */
    @Volatile var capture = false

    /** Fine-grained events (chunk/mesh/cull/entity/touch/save). */
    @Volatile var detailed = false

    const val MAX_LINES = 600
    // Detailed cap lowered (v3.4.0 heap): log lines
    // are resident strings; 1200 still covers the
    // crash window the capture flow copies.
    const val MAX_LINES_DETAILED = 1200
    /** Single-line cap: one runaway line cannot pin
     *  the heap (v3.4.0). Raised to 1024 (v6.106.0):
     *  the perf line runs about 835 chars, so the
     *  512 cap silently cut its upload/heap/meshWait
     *  tail -- the exact frame-target data. */
    const val MAX_LINE_CHARS = 1024
    const val CAPTURE_INTERVAL_MS = 5000L

    /** Sustained empty drawing that counts as an anomaly. */
    const val ANOMALY_EMPTY_MS = 2000L

    /** Minimum spacing between watchdog stream resets. */
    const val WATCHDOG_COOLDOWN_MS = 5000L

    private val lines = ArrayDeque<String>()

    // Save events since the last perf line
    // (v1.84.0 spike attribution): saveGame runs on
    // the UI thread and captures edit snapshots;
    // counting it beside the phase maxes separates
    // save cost from stream/draw cost.
    private val saveEvents =
        java.util.concurrent.atomic.AtomicInteger(0)

    fun noteSave() {
        saveEvents.incrementAndGet()
    }

    fun drainSaveEvents(): Int = saveEvents.getAndSet(0)

    @Synchronized
    fun add(line: String) {
        if (!enabled) return
        lines.addLast(
            if (line.length > MAX_LINE_CHARS) {
                line.substring(0, MAX_LINE_CHARS)
            } else {
                line
            }
        )
        val cap = if (detailed) MAX_LINES_DETAILED else MAX_LINES
        while (lines.size > cap) lines.removeFirst()
    }

    /**
     * Call-site guard (v1.83.0): detail() arguments
     * are built before the call, so the stream hot
     * path paid string concatenation per install /
     * upload even with detailed logging off. Guard
     * the call with this and the strings are only
     * built when they will be recorded.
     */
    val detailOn: Boolean get() = enabled && detailed

    /** Detailed event; a no-op unless detailed logging is on. */
    fun detail(tag: String, message: String) {
        if (!enabled || !detailed) return
        add("detail " + tag + " " + message)
    }

    @Synchronized
    fun snapshot(): String {
        if (lines.isEmpty()) {
            return "暂无渲染诊断日志。进入世界后每秒记录一条。"
        }
        // Presized manual build (v6.410.0): capture
        // mode copies up to 1200 long lines every 5s;
        // a default-capacity builder recopied the
        // growing text on every growth step.
        val sb = StringBuilder(lines.size * 160)
        var first = true
        for (line in lines) {
            if (!first) sb.append('\n')
            first = false
            sb.append(line)
        }
        return sb.toString()
    }

    @Synchronized
    fun lineCount(): Int = lines.size

    @Synchronized
    fun clear() = lines.clear()

    /** One per-second render line; pure formatting. */
    fun renderLine(
        timeText: String,
        fps: Float,
        camX: Float, camY: Float, camZ: Float,
        viewChunks: Int, renderChunks: Int, detailRadius: Int,
        nearMeshes: Int, nearDrawable: Int,
        farMeshes: Int, farUsable: Int,
        visibleBands: Int, drawCalls: Int, drawnFaces: Int,
        fogCulled: Int, frustumCulled: Int,
        genInFlight: Int, meshInFlight: Int, farInFlight: Int,
        watchdogResets: Int,
        anomaly: Boolean,
        yaw: Float = 0f, pitch: Float = 0f,
        aspect: Float = 0f, fogEnd: Float = 0f,
        weatherKind: Int = 0,
        loadedInTarget: Int = -1, targetTotal: Int = -1
    ): String {
        val sb = StringBuilder(192)
        if (anomaly) sb.append("ANOMALY ")
        sb.append(timeText)
        sb.append(" fps=").append(fps.toInt())
        sb.append(" cam=").append(camX.toInt()).append(',')
            .append(camY.toInt()).append(',').append(camZ.toInt())
        sb.append(" view=").append(viewChunks)
        sb.append(" render=").append(renderChunks)
        sb.append(" detail=").append(detailRadius)
        sb.append(" near=").append(nearDrawable).append('/')
            .append(nearMeshes)
        sb.append(" far=").append(farUsable).append('/')
            .append(farMeshes)
        sb.append(" bands=").append(visibleBands)
        sb.append(" draws=").append(drawCalls)
        sb.append(" faces=").append(drawnFaces)
        sb.append(" cullFog=").append(fogCulled)
        sb.append(" cullFrustum=").append(frustumCulled)
        sb.append(" inflight=").append(genInFlight).append('/')
            .append(meshInFlight).append('/').append(farInFlight)
        sb.append(" watchdog=").append(watchdogResets)
        // Camera/fog fields (v1.74.0): separate camera,
        // fog and GL-state causes in the next device log.
        sb.append(" yaw=").append(
            String.format("%.2f", yaw)
        )
        sb.append(" pitch=").append(
            String.format("%.2f", pitch)
        )
        sb.append(" aspect=").append(
            String.format("%.2f", aspect)
        )
        sb.append(" fogEnd=").append(fogEnd.toInt())
        sb.append(" weather=").append(weatherKind)
        // Setting vs target vs loaded (v1.80.0): render=
        // is the setting, detail= the target radius
        // (must equal it), loaded= honest progress.
        if (targetTotal >= 0) {
            sb.append(" loaded=").append(loadedInTarget)
                .append('/').append(targetTotal)
        }
        return sb.toString()
    }

    /**
     * One per-second texture/GL-state line (v1.78.0): every
     * field that can falsify a transparent-world cause —
     * atlas handle vs live binding, active unit, sampler
     * parameters read back, art style, surface/upload
     * generations, re-upload count and last reason, program
     * ids and link status, uniform locations, last opaque
     * fallback values, blend/depth/cull/color-mask/scissor/
     * viewport read back, and the pending GL error. Pure
     * formatting; Renderer queries the live state.
     */
    fun textureLine(
        atlasId: Int, boundId: Int, activeUnit: Int,
        minFilter: Int, magFilter: Int,
        wrapS: Int, wrapT: Int,
        style: Int, styleVersion: Int,
        surfaceGen: Int, uploadedGen: Int,
        uploadCount: Int, uploadReason: String,
        programId: Int, programLink: Int,
        chunkProgramId: Int, chunkLink: Int,
        uTexLoc: Int, cuTexLoc: Int,
        uFallbackLoc: Int, cuFallbackLoc: Int,
        fallbackFar: Float, fallbackChunk: Float,
        blend: Boolean, depthTest: Boolean, depthMask: Boolean,
        cull: Boolean, colorMask: Int,
        scissor: Boolean, viewportW: Int, viewportH: Int,
        rasterDiscard: Boolean, glError: Int,
        playing: Boolean, panelKind: Int,
        baseLevel: Int = -1, maxLevel: Int = -1,
        framebuffer: Int = -1, sampler: Int = -1,
        depthFunc: Int = -1, currentProgram: Int = -1,
        atlasUniformX: Float = -1f,
        atlasUniformY: Float = -1f,
        mvpFinite: Boolean = true, eyeFinite: Boolean = true,
        quadIbo: Int = -1, iboIsBuffer: Boolean = false,
        iboBytes: Int = -1, quadIboFaces: Int = -1,
        retiredIbos: Int = -1
    ): String {
        val sb = StringBuilder(320)
        sb.append("tex atlas=").append(atlasId)
        sb.append(" bound=").append(boundId)
        sb.append(" unit=").append(activeUnit)
        sb.append(" minF=").append(minFilter)
        sb.append(" magF=").append(magFilter)
        sb.append(" wrap=").append(wrapS).append('/').append(wrapT)
        sb.append(" style=").append(style)
            .append('/').append(styleVersion)
        sb.append(" surf=").append(surfaceGen)
            .append('/').append(uploadedGen)
        sb.append(" uploads=").append(uploadCount)
        sb.append(" lastUp=").append(uploadReason)
        sb.append(" prog=").append(programId)
            .append('/').append(programLink)
        sb.append(" chunkProg=").append(chunkProgramId)
            .append('/').append(chunkLink)
        sb.append(" uTexLoc=").append(uTexLoc)
            .append('/').append(cuTexLoc)
        sb.append(" fbLoc=").append(uFallbackLoc)
            .append('/').append(cuFallbackLoc)
        sb.append(" fbVal=").append(fallbackFar)
            .append('/').append(fallbackChunk)
        sb.append(" blend=").append(if (blend) 1 else 0)
        sb.append(" depth=").append(if (depthTest) 1 else 0)
            .append('/').append(if (depthMask) 1 else 0)
        sb.append(" cull=").append(if (cull) 1 else 0)
        sb.append(" colorMask=").append(colorMask)
        sb.append(" scissor=").append(if (scissor) 1 else 0)
        sb.append(" viewport=").append(viewportW)
            .append('x').append(viewportH)
        sb.append(" rastDiscard=")
            .append(if (rasterDiscard) 1 else 0)
        sb.append(" glErr=").append(glError)
        sb.append(" playing=").append(if (playing) 1 else 0)
        sb.append(" panel=").append(panelKind)
        // v1.79.0 falsifiable extras: mip range readback,
        // framebuffer/sampler bindings, depth function,
        // program actually current at draw time, the
        // atlas-size uniform value the driver holds, and
        // camera/MVP finiteness.
        sb.append(" mip=").append(baseLevel)
            .append('/').append(maxLevel)
        sb.append(" fb=").append(framebuffer)
        sb.append(" sampler=").append(sampler)
        sb.append(" depthFunc=").append(depthFunc)
        sb.append(" curProg=").append(currentProgram)
        sb.append(" atlasU=").append(atlasUniformX)
            .append('/').append(atlasUniformY)
        sb.append(" mvpFin=").append(if (mvpFinite) 1 else 0)
        sb.append(" eyeFin=").append(if (eyeFinite) 1 else 0)
        // Shared quad index buffer (v1.79.0): the
        // scratch-alias root cause made this a dead name
        // with a raised face capacity.
        sb.append(" quadIbo=").append(quadIbo)
            .append('/').append(if (iboIsBuffer) 1 else 0)
        sb.append(" iboBytes=").append(iboBytes)
        sb.append(" iboFaces=").append(quadIboFaces)
        sb.append(" retiredIbo=").append(retiredIbos)
        return sb.toString()
    }

    /**
     * Anomaly judgement (pure): drawing has been empty
     * (zero faces) continuously for [ANOMALY_EMPTY_MS] while
     * playing. [emptySinceMs] < 0 means drawing is fine.
     */
    fun isAnomaly(
        playing: Boolean, emptySinceMs: Long, nowMs: Long
    ): Boolean =
        playing && emptySinceMs >= 0L &&
            nowMs - emptySinceMs >= ANOMALY_EMPTY_MS

    /** Watchdog reset may run again after the cooldown. */
    fun watchdogReady(lastResetMs: Long, nowMs: Long): Boolean =
        lastResetMs < 0L ||
            nowMs - lastResetMs >= WATCHDOG_COOLDOWN_MS

    /** Capture copy is due (pure): in game and interval hit. */
    fun captureDue(
        captureOn: Boolean, playing: Boolean,
        lastCopyMs: Long, nowMs: Long
    ): Boolean =
        captureOn && playing &&
            (lastCopyMs < 0L ||
                nowMs - lastCopyMs >= CAPTURE_INTERVAL_MS)

    /** Crash auto-copy decision with the settings switches. */
    fun crashCopyAllowed(
        logEnabled: Boolean, crashCopyOn: Boolean,
        lastSeenBytes: Long, currentBytes: Long
    ): Boolean =
        logEnabled && crashCopyOn &&
            CrashLog.shouldAutoCopy(lastSeenBytes, currentBytes)
}

/**
 * Frame-time profile (v1.80.0 performance round):
 * per-phase CPU milliseconds accumulated over a
 * one-second window plus a ring of recent frame
 * times for p95/p99. Pure arithmetic on plain
 * arrays — no allocation in the frame path; the
 * percentile sort runs once a second on a copy.
 * Phases: update (tick), stream (install/upload/
 * scan), draw (cull + submit), entityUi (entity
 * draws + HUD). Loading vs steady state is judged
 * by loaded < target at report time.
 */
class FrameStats {
    private val frameMs = FloatArray(RING)
    private var frameCount = 0
    private var phaseNs = LongArray(PHASES)
    private var phaseMaxNs = LongArray(PHASES)
    private var phaseFrames = 0

    fun recordFrame(ms: Float) {
        if (!ms.isFinite() || ms < 0f) return
        frameMs[frameCount % RING] = ms
        frameCount++
    }

    fun recordPhases(
        updateNs: Long, streamNs: Long,
        drawNs: Long, entityUiNs: Long
    ) {
        phaseNs[0] += maxOf(0L, updateNs)
        phaseNs[1] += maxOf(0L, streamNs)
        phaseNs[2] += maxOf(0L, drawNs)
        phaseNs[3] += maxOf(0L, entityUiNs)
        // Window maxima (v1.82.0): means hid the
        // 15-18ms update spikes; the max attributes
        // a spike to its phase in one log line.
        if (updateNs > phaseMaxNs[0]) phaseMaxNs[0] = updateNs
        if (streamNs > phaseMaxNs[1]) phaseMaxNs[1] = streamNs
        if (drawNs > phaseMaxNs[2]) phaseMaxNs[2] = drawNs
        if (entityUiNs > phaseMaxNs[3]) {
            phaseMaxNs[3] = entityUiNs
        }
        phaseFrames++
    }

    /** Mean ms per phase over the window; resets it. */
    fun drainPhaseMeansMs(): FloatArray {
        val out = FloatArray(PHASES)
        if (phaseFrames > 0) {
            for (i in 0 until PHASES) {
                out[i] = phaseNs[i] / 1e6f / phaseFrames
            }
        }
        phaseNs = LongArray(PHASES)
        phaseFrames = 0
        return out
    }

    /** Max ms per phase over the window; resets it. */
    fun drainPhaseMaxMs(): FloatArray {
        val out = FloatArray(PHASES)
        for (i in 0 until PHASES) {
            out[i] = phaseMaxNs[i] / 1e6f
        }
        phaseMaxNs = LongArray(PHASES)
        return out
    }

    fun percentile(p: Float): Float =
        percentiles()[when {
            p <= 0.5f -> 0
            p <= 0.95f -> 1
            else -> 2
        }]

    /**
     * p50/p95/p99 from one sort (v6.87.0): the perf
     * line used to copy+sort the ring per percentile
     * every second.
     */
    fun percentiles(): FloatArray {
        val n = minOf(frameCount, RING)
        if (n == 0) return FloatArray(3)
        val copy = frameMs.copyOf(n)
        copy.sort()
        fun rank(p: Float): Float {
            val idx = (kotlin.math.ceil(p * n)
                .toInt() - 1).coerceIn(0, n - 1)
            return copy[idx]
        }
        return floatArrayOf(
            rank(0.5f), rank(0.95f), rank(0.99f)
        )
    }

    fun perfLine(
        loaded: Int, total: Int,
        drawCalls: Int, drawnFaces: Int,
        genInFlight: Int, meshInFlight: Int,
        farInFlight: Int,
        heapUsedMb: Long, heapMaxMb: Long,
        workers: Int = 0, pendingUploads: Int = 0,
        // Stream sub-counters for the last second
        // (v1.81.0): which part of stream actually
        // ran, so the next log can falsify suspects.
        genInstalls: Int = 0, meshUploads: Int = 0,
        uploadFloatsK: Int = 0, dupSkip: Int = 0,
        coalesced: Int = 0, farSubmits: Int = 0,
        farUploads: Int = 0, farSkips: Int = 0,
        scanned: Int = 0, unloaded: Int = 0,
        // Deep-band faces skipped last frame and
        // pending upload floats (v1.82.0).
        deepCullFaces: Int = 0, pendingFloatsK: Int = 0,
        // Backlog counters (v1.83.0): dirty edit
        // keys, coalesced neighbour remeshes waiting,
        // unload deletions queued, visible bands.
        dirtyBacklog: Int = 0, neighbourDue: Int = 0,
        unloadQueued: Int = 0, visibleBands: Int = 0,
        // Intake-cap hits and water-wake backlog
        // (v1.84.0).
        drainCapHits: Int = 0, flowWakeBacklog: Int = 0,
        saves: Int = 0, panelKind: Int = 0,
        heapDeltaMb: Long = 0,
        // Stop-the-spike calibration (v1.84.0):
        // upload bytes/time/worst slice, worker
        // snapshot bytes/worst copy/retries, scan
        // passes, tex readback cost. faceBytes and
        // packedPath pin the vertex format in every
        // log (44 packed, 112 float fallback).
        upBytesK: Int = 0, uploadUs: Long = 0,
        upSliceMax: Int = 0, snapBytesK: Long = 0,
        snapMaxUs: Long = 0, snapRetry: Int = 0,
        scanPasses: Int = 0, texReadUs: Long = 0,
        // Packed vertex format (v1.85.0): pending
        // off-heap / heap mesh MB, VAO binds last
        // frame, float-fallback uploads this second.
        directMeshMB: Long = 0, meshAllocMB: Long = 0,
        vaoBinds: Int = 0, packedFallback: Int = 0,
        gpuMeshMB: Long = 0, guardHits: Int = 0,
        packedOom: Int = 0,
        packedPath: Int = 1,
        // Stage-5 counters (v3.9.0), appended at
        // the tail so every older field keeps its
        // position for same-settings comparison.
        meshWait: Int = 0, waitReady: Int = 0,
        waitTimeout: Int = 0, borderSkip: Int = 0
    ): String {
        val means = drainPhaseMeansMs()
        val maxes = drainPhaseMaxMs()
        val loading = total > 0 && loaded < total
        val pct = percentiles()
        return "perf " +
            (if (loading) "loading" else "steady") +
            " update=" + fmt(means[0]) +
            " stream=" + fmt(means[1]) +
            " draw=" + fmt(means[2]) +
            " entityUi=" + fmt(means[3]) +
            " updMax=" + fmt(maxes[0]) +
            " streamMax=" + fmt(maxes[1]) +
            " drawMax=" + fmt(maxes[2]) +
            " entityUiMax=" + fmt(maxes[3]) +
            " p50=" + fmt(pct[0]) +
            " p95=" + fmt(pct[1]) +
            " p99=" + fmt(pct[2]) +
            " draws=" + drawCalls +
            " faces=" + drawnFaces +
            " loaded=" + loaded + "/" + total +
            " queue=" + genInFlight + "/" +
            meshInFlight + "/" + farInFlight +
            " workers=" + workers +
            " pending=" + pendingUploads +
            " genInstall=" + genInstalls +
            " meshUpload=" + meshUploads +
            " upFloatsK=" + uploadFloatsK +
            " dupSkip=" + dupSkip +
            " coalesced=" + coalesced +
            " farSub=" + farSubmits +
            " farUp=" + farUploads +
            " farSkip=" + farSkips +
            " scanned=" + scanned +
            " unloaded=" + unloaded +
            " deepCull=" + deepCullFaces +
            " pendingFloatsK=" + pendingFloatsK +
            " dirty=" + dirtyBacklog +
            " due=" + neighbourDue +
            " unloadQ=" + unloadQueued +
            " visBands=" + visibleBands +
            " drainCap=" + drainCapHits +
            " flowWake=" + flowWakeBacklog +
            " saves=" + saves +
            " panel=" + panelKind +
            " heapDelta=" + heapDeltaMb +
            " faceBytes=" +
            (if (packedPath == 1) 44 else 112) +
            " packedPath=" + packedPath +
            " vtxFetchMB=" +
            (drawnFaces.toLong() *
                (if (packedPath == 1) 44L else 112L) /
                1048576L) +
            " directMeshMB=" + directMeshMB +
            " meshAllocMB=" + meshAllocMB +
            " vaoBinds=" + vaoBinds +
            " packedFallback=" + packedFallback +
            " gpuMeshMB=" + gpuMeshMB +
            " guardHits=" + guardHits +
            " packedOom=" + packedOom +
            " upBytesK=" + upBytesK +
            " uploadUs=" + uploadUs +
            " upSliceMax=" + upSliceMax +
            " snapBytesK=" + snapBytesK +
            " snapMaxUs=" + snapMaxUs +
            " snapRetry=" + snapRetry +
            " scanPasses=" + scanPasses +
            " texReadUs=" + texReadUs +
            " heapMb=" + heapUsedMb + "/" + heapMaxMb +
            " meshWait=" + meshWait +
            " waitReady=" + waitReady +
            " waitTimeout=" + waitTimeout +
            " borderSkip=" + borderSkip
    }

    private fun fmt(v: Float): String =
        String.format("%.2f", v)

    companion object {
        const val RING = 240
        const val PHASES = 4
    }
}
