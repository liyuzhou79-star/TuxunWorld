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
    const val MAX_LINES_DETAILED = 2000
    const val CAPTURE_INTERVAL_MS = 5000L

    /** Sustained empty drawing that counts as an anomaly. */
    const val ANOMALY_EMPTY_MS = 2000L

    /** Minimum spacing between watchdog stream resets. */
    const val WATCHDOG_COOLDOWN_MS = 5000L

    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(line: String) {
        if (!enabled) return
        lines.addLast(line)
        val cap = if (detailed) MAX_LINES_DETAILED else MAX_LINES
        while (lines.size > cap) lines.removeFirst()
    }

    /** Detailed event; a no-op unless detailed logging is on. */
    fun detail(tag: String, message: String) {
        if (!enabled || !detailed) return
        add("detail " + tag + " " + message)
    }

    @Synchronized
    fun snapshot(): String =
        if (lines.isEmpty()) {
            "暂无渲染诊断日志。进入世界后每秒记录一条。"
        } else {
            lines.joinToString("\n")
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
        weatherKind: Int = 0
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
