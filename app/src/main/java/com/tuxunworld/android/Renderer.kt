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
import kotlin.random.Random

/** Mutable game state shared between the UI thread (input) and GL thread. */
class GameState(var world: World) {
    @Volatile var playing = false
    /** Frozen = paused / inventory open: world stops, camera stays in first person. */
    @Volatile var frozen = false
    val inventory = Inventory().apply { resetStarter() }
    /** Hotbar item ids (block ids for now); the player can swap entries from the bag. */
    @Volatile var hotbar: List<Int> = Blocks.HOTBAR.map { it.toInt() }
    @Volatile var px = world.spawnX()
    @Volatile var py = world.spawnY()
    @Volatile var pz = world.spawnZ()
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

    fun resetPlayerToSpawn() {
        px = world.spawnX(); py = world.spawnY(); pz = world.spawnZ()
        vx = 0f; vy = 0f; vz = 0f
        yaw = 0.6f; pitch = -0.08f
    }

    fun eyeY(): Float = py + 1.62f

    fun lookDir(): FloatArray {
        val cp = cos(pitch)
        return floatArrayOf(sin(yaw) * cp, sin(pitch), -cos(yaw) * cp)
    }
}

private class FloatList(capacity: Int = 8192) {
    var arr = FloatArray(capacity)
    var size = 0
    fun add(v: Float) {
        if (size == arr.size) arr = arr.copyOf(arr.size * 2)
        arr[size++] = v
    }
    fun clear() { size = 0 }
}

private class ChunkMesh {
    var opaqueVbo = 0
    var opaqueCount = 0
    var transVbo = 0
    var transCount = 0
}

private class DropItem(
    var x: Float, var y: Float, var z: Float,
    var vx: Float, var vy: Float, var vz: Float,
    val item: Int, var age: Float = 0f
)

private class Particle(
    var x: Float, var y: Float, var z: Float,
    var vx: Float, var vy: Float, var vz: Float,
    var life: Float, val r: Float, val g: Float, val b: Float
)

class Renderer(val state: GameState) : GLSurfaceView.Renderer {
    var onEdit: (() -> Unit)? = null
    var onBreak: ((Byte) -> Unit)? = null
    var onPlace: (() -> Unit)? = null
    var onPickup: ((Int) -> Unit)? = null
    var onPlaceDenied: ((Int) -> Unit)? = null

    private var program = 0
    private var lineProgram = 0
    private var textureId = 0
    private val chunks = HashMap<Long, ChunkMesh>()
    private val dirty = HashSet<Long>()
    private val particles = ArrayList<Particle>()
    private val drops = ArrayList<DropItem>()
    private val rnd = Random(42)
    private var lastNs = 0L
    private var menuAngle = 0f
    private var digKey = Long.MIN_VALUE
    private var placeCooldown = 0f
    private var particleTimer = 0f

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val mvp = FloatArray(16)

    fun markAllDirty() {
        synchronized(dirty) {
            for (cx in 0 until World.SX / World.CHUNK) {
                for (cz in 0 until World.SZ / World.CHUNK) dirty.add(key(cx, cz))
            }
        }
    }

    fun markDirtyAt(x: Int, z: Int) {
        synchronized(dirty) {
            val cx = x / World.CHUNK
            val cz = z / World.CHUNK
            dirty.add(key(cx, cz))
            if (x % World.CHUNK == 0) dirty.add(key(cx - 1, cz))
            if (x % World.CHUNK == World.CHUNK - 1) dirty.add(key(cx + 1, cz))
            if (z % World.CHUNK == 0) dirty.add(key(cx, cz - 1))
            if (z % World.CHUNK == World.CHUNK - 1) dirty.add(key(cx, cz + 1))
        }
    }

    private fun key(cx: Int, cz: Int): Long =
        ((cx.toLong() + 64) shl 32) or (cz.toLong() + 64)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        program = buildProgram(VERT, FRAG)
        lineProgram = buildProgram(LINE_VERT, LINE_FRAG)
        textureId = uploadTexture()
        chunks.clear()
        markAllDirty()
        lastNs = 0L
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = if (height == 0) 1f else width.toFloat() / height.toFloat()
        Matrix.perspectiveM(proj, 0, 72f, aspect, 0.1f, 220f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        var dt = if (lastNs == 0L) 0.016f else (now - lastNs) / 1e9f
        lastNs = now
        dt = dt.coerceIn(0.001f, 0.05f)
        if (dt > 0f) {
            val instant = 1f / dt
            state.fps = if (state.fps == 0f) instant else state.fps * 0.92f + instant * 0.08f
        }

        if (state.playing && !state.frozen) {
            tick(dt)
        } else if (!state.playing) {
            menuAngle += dt * 0.05f
            state.timeOfDay = 0.12f
        }
        processDirty(3)
        if (!state.frozen) {
            updateParticles(dt)
            if (state.playing) tickDrops(dt)
        }

        val sky = skyColor()
        GLES30.glClearColor(sky[0], sky[1], sky[2], 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        setupCamera()
        Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)
        drawSkyObjects(dt)

        GLES30.glUseProgram(program)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uTex"), 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(program, "uMvp"), 1, false, mvp, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uBright"), brightness())
        GLES30.glUniform3f(
            GLES30.glGetUniformLocation(program, "uFogColor"), sky[0], sky[1], sky[2]
        )
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uFogDensity"), 0.011f)
        val eye = cameraPos()
        GLES30.glUniform3f(GLES30.glGetUniformLocation(program, "uCam"), eye[0], eye[1], eye[2])

        val aPos = GLES30.glGetAttribLocation(program, "aPos")
        val aUv = GLES30.glGetAttribLocation(program, "aUv")
        val aShade = GLES30.glGetAttribLocation(program, "aShade")

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)
        for (mesh in chunks.values) drawMesh(mesh.opaqueVbo, mesh.opaqueCount, aPos, aUv, aShade)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        for (mesh in chunks.values) drawMesh(mesh.transVbo, mesh.transCount, aPos, aUv, aShade)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)

        GLES30.glDisableVertexAttribArray(aPos)
        GLES30.glDisableVertexAttribArray(aUv)
        GLES30.glDisableVertexAttribArray(aShade)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        if (state.playing) state.hit?.let { drawHighlight(it) }
        drawParticles()
        drawDrops()
    }

    private fun drawMesh(vbo: Int, count: Int, aPos: Int, aUv: Int, aShade: Int) {
        if (vbo == 0 || count == 0) return
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        val stride = 6 * 4
        GLES30.glEnableVertexAttribArray(aPos)
        GLES30.glVertexAttribPointer(aPos, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(aUv)
        GLES30.glVertexAttribPointer(aUv, 2, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(aShade)
        GLES30.glVertexAttribPointer(aShade, 1, GLES30.GL_FLOAT, false, stride, 20)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, count)
    }

    private fun cameraPos(): FloatArray {
        return if (state.playing) {
            floatArrayOf(state.px, state.eyeY(), state.pz)
        } else {
            val cx = World.SX / 2f
            val cz = World.SZ / 2f
            floatArrayOf(
                cx + cos(menuAngle) * 42f,
                34f,
                cz + sin(menuAngle) * 42f
            )
        }
    }

    private fun setupCamera() {
        if (state.playing) {
            Matrix.setIdentityM(view, 0)
            Matrix.rotateM(view, 0, -Math.toDegrees(state.pitch.toDouble()).toFloat(), 1f, 0f, 0f)
            Matrix.rotateM(view, 0, Math.toDegrees(state.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.translateM(view, 0, -state.px, -state.eyeY(), -state.pz)
        } else {
            val eye = cameraPos()
            Matrix.setLookAtM(
                view, 0,
                eye[0], eye[1], eye[2],
                World.SX / 2f, 16f, World.SZ / 2f,
                0f, 1f, 0f
            )
        }
    }

    // ---- day / night ---------------------------------------------------

    private fun daylight(): Float {
        // timeOfDay: 0 sunrise, 0.25 noon, 0.5 sunset, 0.75 midnight
        val s = sin(state.timeOfDay * Math.PI.toFloat() * 2f)
        return ((s + 0.25f) / 1.1f).coerceIn(0f, 1f)
    }

    private fun brightness(): Float = 0.34f + 0.66f * daylight()

    private fun skyColor(): FloatArray {
        val d = daylight()
        val s = sin(state.timeOfDay * Math.PI.toFloat() * 2f)
        val dawn = max(0f, 1f - abs(s) * 3.2f) // warm band near sunrise/sunset
        val r = 0.03f + d * 0.50f + dawn * 0.34f
        val g = 0.05f + d * 0.66f + dawn * 0.13f
        val b = 0.13f + d * 0.80f - dawn * 0.10f
        return floatArrayOf(min(1f, r), min(1f, g), min(1f, b))
    }

    // ---- gameplay tick ---------------------------------------------------

    private fun tick(dt: Float) {
        state.timeOfDay = (state.timeOfDay + dt / 600f) % 1f
        val w = state.world
        val inWater = w.get(
            floor(state.px).toInt(), floor(state.py + 0.4f).toInt(), floor(state.pz).toInt()
        ) == Blocks.WATER

        val speed = when {
            state.fly -> if (state.sprintHeld) 17f else 11f
            inWater -> 3.4f
            state.sprintHeld -> 8.4f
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
        state.vx = wishX * speed
        state.vz = wishZ * speed

        if (state.fly) {
            state.vy = when {
                state.jumpHeld -> 8.5f
                state.downHeld -> -8.5f
                else -> 0f
            }
        } else if (inWater) {
            state.vy += -7f * dt
            state.vy *= 0.86f
            if (state.jumpHeld) state.vy = 3.6f
            state.vy = state.vy.coerceIn(-3.5f, 3.6f)
        } else {
            state.vy -= 26f * dt
            if (state.vy < -44f) state.vy = -44f
            if (state.jumpHeld && state.onGround) {
                state.vy = 8.9f
                state.onGround = false
            }
        }

        moveAxis(0, state.vx * dt)
        moveAxis(2, state.vz * dt)
        state.onGround = false
        moveAxis(1, state.vy * dt)
        if (state.py < 1f) { // safety net, should not happen on the island
            state.py = w.spawnY()
            state.vy = 0f
        }

        val dir = state.lookDir()
        val hit = w.raycast(state.px, state.eyeY(), state.pz, dir[0], dir[1], dir[2], 7f)
        state.hit = hit
        tickDig(dt, hit)
        tickPlace(dt, hit)
    }

    private fun tickDig(dt: Float, hit: Hit?) {
        if (!state.digHeld || hit == null || hit.block == Blocks.BEDROCK) {
            state.digProgress = 0f
            digKey = Long.MIN_VALUE
            return
        }
        val key = (hit.x.toLong() shl 42) or (hit.y.toLong() shl 21) or hit.z.toLong()
        if (key != digKey) {
            digKey = key
            state.digProgress = 0f
        }
        val heldItem = state.hotbar[state.selected.coerceIn(0, state.hotbar.size - 1)]
        val speedMul = Items.digMultiplier(heldItem, hit.block)
        state.digProgress += dt * speedMul / Blocks.hardness(hit.block)
        particleTimer -= dt
        if (particleTimer <= 0f) {
            particleTimer = 0.09f
            spawnParticles(hit.x, hit.y, hit.z, hit.block, 3)
        }
        if (state.digProgress >= 1f) {
            state.world.set(hit.x, hit.y, hit.z, Blocks.AIR)
            markDirtyAt(hit.x, hit.z)
            spawnParticles(hit.x, hit.y, hit.z, hit.block, 26)
            Drops.yieldFor(hit.block)?.let { item ->
                drops.add(
                    DropItem(
                        hit.x + 0.5f, hit.y + 0.55f, hit.z + 0.5f,
                        (rnd.nextFloat() - 0.5f) * 1.6f, 3.2f,
                        (rnd.nextFloat() - 0.5f) * 1.6f, item
                    )
                )
            }
            state.digProgress = 0f
            digKey = Long.MIN_VALUE
            onBreak?.invoke(hit.block)
            onEdit?.invoke()
        }
    }

    private fun tickPlace(dt: Float, hit: Hit?) {
        placeCooldown -= dt
        if (!state.placeHeld) {
            placeCooldown = min(placeCooldown, 0f)
            return
        }
        if (hit == null || placeCooldown > 0f) return
        val x = hit.x + hit.nx
        val y = hit.y + hit.ny
        val z = hit.z + hit.nz
        val existing = state.world.get(x, y, z)
        if (existing != Blocks.AIR && existing != Blocks.WATER) return
        val item = state.hotbar[state.selected.coerceIn(0, state.hotbar.size - 1)]
        if (item > 100) { // tools/sticks are not placeable blocks
            placeCooldown = 0.35f
            onPlaceDenied?.invoke(item)
            return
        }
        val block = item.toByte()
        if (!state.inventory.canPlace(item)) {
            placeCooldown = 0.35f
            onPlaceDenied?.invoke(item)
            return
        }
        // Do not place a solid block inside the player.
        if (Blocks.isSolid(block)) {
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
        state.world.set(x, y, z, block)
        markDirtyAt(x, z)
        placeCooldown = 0.22f
        onPlace?.invoke()
        onEdit?.invoke()
    }

    private fun collides(): Boolean {
        val minX = floor(state.px - 0.3f).toInt()
        val maxX = floor(state.px + 0.3f).toInt()
        val minY = floor(state.py).toInt()
        val maxY = floor(state.py + 1.8f).toInt()
        val minZ = floor(state.pz - 0.3f).toInt()
        val maxZ = floor(state.pz + 0.3f).toInt()
        for (y in minY..maxY) for (z in minZ..maxZ) for (x in minX..maxX) {
            if (!state.world.solidAt(x, y, z)) continue
            val overlapX = x + 1 > state.px - 0.3f && x < state.px + 0.3f
            val overlapY = y + 1 > state.py && y < state.py + 1.8f
            val overlapZ = z + 1 > state.pz - 0.3f && z < state.pz + 0.3f
            if (overlapX && overlapY && overlapZ) return true
        }
        return false
    }

    private fun moveAxis(axis: Int, delta: Float) {
        if (delta == 0f) return
        val steps = max(1, (abs(delta) / 0.2f).toInt() + 1)
        val step = delta / steps
        repeat(steps) {
            when (axis) {
                0 -> state.px += step
                1 -> state.py += step
                else -> state.pz += step
            }
            if (collides()) {
                when (axis) {
                    0 -> state.px -= step
                    1 -> {
                        state.py -= step
                        if (step < 0) state.onGround = true
                        state.vy = 0f
                    }
                    else -> state.pz -= step
                }
                return
            }
        }
        state.px = state.px.coerceIn(1f, World.SX - 1f)
        state.pz = state.pz.coerceIn(1f, World.SZ - 1f)
        state.py = state.py.coerceIn(1f, World.SY + 24f)
    }

    // ---- dropped items -----------------------------------------------------

    private fun tickDrops(dt: Float) {
        val it = drops.iterator()
        while (it.hasNext()) {
            val d = it.next()
            d.age += dt
            if (d.age > 240f) { it.remove(); continue }
            val dx = state.px - d.x
            val dy = (state.py + 0.9f) - d.y
            val dz = state.pz - d.z
            val dist = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
            if (d.age > 0.35f && dist < 3.4f) {
                // Magnet: accelerate toward the player, faster as it nears.
                val pull = 14f + (3.4f - dist) * 16f
                if (dist > 0.001f) {
                    d.vx += dx / dist * pull * dt
                    d.vy += dy / dist * pull * dt
                    d.vz += dz / dist * pull * dt
                }
                d.vx *= 0.86f; d.vy *= 0.86f; d.vz *= 0.86f
            } else {
                d.vy -= 18f * dt
                d.vx *= 0.98f; d.vz *= 0.98f
            }
            d.x += d.vx * dt
            d.y += d.vy * dt
            d.z += d.vz * dt
            // Rest on top of solid blocks with a little bounce.
            val below = state.world.get(
                floor(d.x).toInt(), floor(d.y - 0.22f).toInt(), floor(d.z).toInt()
            )
            if (Blocks.isSolid(below) && d.vy < 0f) {
                d.y = floor(d.y - 0.22f) + 1.22f
                d.vy = if (d.vy < -2.5f) -d.vy * 0.32f else 0f
                d.vx *= 0.7f; d.vz *= 0.7f
            }
            if (d.age > 0.3f && dist < 0.95f) {
                state.inventory.add(d.item, 1)
                onPickup?.invoke(d.item)
                it.remove()
            }
        }
    }

    private fun drawDrops() {
        if (drops.isEmpty()) return
        val rx = cos(state.yaw)
        val rz = sin(state.yaw)
        val data = FloatList(drops.size * 36)
        for (d in drops) {
            val bob = sin(d.age * 4.2f) * 0.05f
            val size = 0.17f + sin(d.age * 6f) * 0.015f
            val c = Items.color(d.item)
            val r = ((c shr 16) and 0xFF) / 255f
            val g = ((c shr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            val corners = arrayOf(
                floatArrayOf(-1f, -1f), floatArrayOf(1f, -1f),
                floatArrayOf(1f, 1f), floatArrayOf(-1f, 1f)
            )
            for (idx in intArrayOf(0, 1, 2, 0, 2, 3)) {
                val corner = corners[idx]
                data.add(d.x + rx * corner[0] * size)
                data.add(d.y + bob + corner[1] * size)
                data.add(d.z + rz * corner[0] * size)
                data.add(r); data.add(g); data.add(b)
            }
        }
        GLES30.glUseProgram(lineProgram)
        drawColored(data.arr.copyOf(data.size), GLES30.GL_TRIANGLES, 1f)
    }

    // ---- particles -------------------------------------------------------

    private fun spawnParticles(bx: Int, by: Int, bz: Int, block: Byte, count: Int) {
        val c = Blocks.color(block)
        val r = ((c shr 16) and 0xFF) / 255f
        val g = ((c shr 8) and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        repeat(count) {
            if (particles.size > 420) return
            particles.add(
                Particle(
                    bx + 0.2f + rnd.nextFloat() * 0.6f,
                    by + 0.2f + rnd.nextFloat() * 0.6f,
                    bz + 0.2f + rnd.nextFloat() * 0.6f,
                    (rnd.nextFloat() - 0.5f) * 3.4f,
                    rnd.nextFloat() * 3.6f,
                    (rnd.nextFloat() - 0.5f) * 3.4f,
                    0.45f + rnd.nextFloat() * 0.4f, r, g, b
                )
            )
        }
    }

    private fun updateParticles(dt: Float) {
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.life -= dt
            if (p.life <= 0f) { it.remove(); continue }
            p.vy -= 13f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
        }
    }

    private fun drawParticles() {
        if (particles.isEmpty()) return
        GLES30.glUseProgram(lineProgram)
        GLES30.glUniformMatrix4fv(
            GLES30.glGetUniformLocation(lineProgram, "uMvp"), 1, false, mvp, 0
        )
        GLES30.glUniform1f(GLES30.glGetUniformLocation(lineProgram, "uAlpha"), 1f)
        val aPos = GLES30.glGetAttribLocation(lineProgram, "aPos")
        val aColor = GLES30.glGetAttribLocation(lineProgram, "aColor")
        val data = FloatArray(particles.size * 6)
        var i = 0
        for (p in particles) {
            data[i++] = p.x; data[i++] = p.y; data[i++] = p.z
            data[i++] = p.r; data[i++] = p.g; data[i++] = p.b
        }
        val buf = ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        buf.put(data).position(0)
        GLES30.glEnableVertexAttribArray(aPos)
        GLES30.glVertexAttribPointer(aPos, 3, GLES30.GL_FLOAT, false, 24, buf)
        buf.position(3)
        GLES30.glEnableVertexAttribArray(aColor)
        GLES30.glVertexAttribPointer(aColor, 3, GLES30.GL_FLOAT, false, 24, buf)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, particles.size)
        GLES30.glDisableVertexAttribArray(aPos)
        GLES30.glDisableVertexAttribArray(aColor)
    }

    private fun drawHighlight(hit: Hit) {
        val e = 0.002f
        val x0 = hit.x - e
        val y0 = hit.y - e
        val z0 = hit.z - e
        val x1 = hit.x + 1 + e
        val y1 = hit.y + 1 + e
        val z1 = hit.z + 1 + e
        val corners = arrayOf(
            floatArrayOf(x0, y0, z0), floatArrayOf(x1, y0, z0),
            floatArrayOf(x1, y0, z1), floatArrayOf(x0, y0, z1),
            floatArrayOf(x0, y1, z0), floatArrayOf(x1, y1, z0),
            floatArrayOf(x1, y1, z1), floatArrayOf(x0, y1, z1)
        )
        val edges = intArrayOf(
            0, 1, 1, 2, 2, 3, 3, 0,
            4, 5, 5, 6, 6, 7, 7, 4,
            0, 4, 1, 5, 2, 6, 3, 7
        )
        val data = FloatArray(edges.size * 6)
        var i = 0
        for (idx in edges) {
            val c = corners[idx]
            data[i++] = c[0]; data[i++] = c[1]; data[i++] = c[2]
            data[i++] = 0.08f; data[i++] = 0.08f; data[i++] = 0.08f
        }
        GLES30.glUseProgram(lineProgram)
        GLES30.glUniformMatrix4fv(
            GLES30.glGetUniformLocation(lineProgram, "uMvp"), 1, false, mvp, 0
        )
        GLES30.glUniform1f(GLES30.glGetUniformLocation(lineProgram, "uAlpha"), 1f)
        val aPos = GLES30.glGetAttribLocation(lineProgram, "aPos")
        val aColor = GLES30.glGetAttribLocation(lineProgram, "aColor")
        val buf = ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        buf.put(data).position(0)
        GLES30.glEnableVertexAttribArray(aPos)
        GLES30.glVertexAttribPointer(aPos, 3, GLES30.GL_FLOAT, false, 24, buf)
        buf.position(3)
        GLES30.glEnableVertexAttribArray(aColor)
        GLES30.glVertexAttribPointer(aColor, 3, GLES30.GL_FLOAT, false, 24, buf)
        GLES30.glLineWidth(3f)
        GLES30.glDrawArrays(GLES30.GL_LINES, 0, edges.size)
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
        val angle = state.timeOfDay * Math.PI.toFloat() * 2f
        val sunDir = floatArrayOf(cos(angle) * 0.55f, sin(angle), -0.62f)
        drawBillboard(eye, sunDir, 13f, 1f, 0.86f, 0.42f, 0.95f)
        val moonDir = floatArrayOf(-sunDir[0], -sunDir[1], sunDir[2])
        drawBillboard(eye, moonDir, 9f, 0.88f, 0.92f, 1f, 0.9f)

        // Stars fade in at night.
        val night = (1f - daylight() * 1.6f).coerceIn(0f, 1f)
        if (night > 0.03f) {
            val stars = starData ?: buildStars().also { starData = it }
            val placed = FloatArray(stars.size)
            var i = 0
            while (i < stars.size) {
                placed[i] = eye[0] + stars[i]
                placed[i + 1] = eye[1] + stars[i + 1]
                placed[i + 2] = eye[2] + stars[i + 2]
                placed[i + 3] = stars[i + 3] * night
                placed[i + 4] = stars[i + 4] * night
                placed[i + 5] = stars[i + 5] * night
                i += 6
            }
            drawColored(placed, GLES30.GL_POINTS, night)
        }

        // Blocky clouds drifting overhead.
        val clouds = cloudData ?: buildClouds().also { cloudData = it }
        val cloudMvp = FloatArray(16)
        val model = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, cloudOffset - 64f, 0f, 0f)
        val vm = FloatArray(16)
        Matrix.multiplyMM(vm, 0, view, 0, model, 0)
        Matrix.multiplyMM(cloudMvp, 0, proj, 0, vm, 0)
        GLES30.glUniformMatrix4fv(
            GLES30.glGetUniformLocation(lineProgram, "uMvp"), 1, false, cloudMvp, 0
        )
        drawColored(clouds, GLES30.GL_TRIANGLES, 0.5f, keepMvp = true)

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)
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
        val corners = arrayOf(
            floatArrayOf(-1f, -1f), floatArrayOf(1f, -1f),
            floatArrayOf(1f, 1f), floatArrayOf(-1f, 1f)
        )
        val order = intArrayOf(0, 1, 2, 0, 2, 3)
        val data = FloatArray(36)
        var i = 0
        for (idx in order) {
            val c = corners[idx]
            data[i++] = cx + (rx * c[0] + ux * c[1]) * size
            data[i++] = cy + uy * c[1] * size
            data[i++] = cz + (rz * c[0] + uz * c[1]) * size
            data[i++] = r; data[i++] = g; data[i++] = b
        }
        GLES30.glUniformMatrix4fv(
            GLES30.glGetUniformLocation(lineProgram, "uMvp"), 1, false, mvp, 0
        )
        drawColored(data, GLES30.GL_TRIANGLES, alpha, keepMvp = true)
    }

    private fun drawColored(
        data: FloatArray, mode: Int, alpha: Float, keepMvp: Boolean = false
    ) {
        if (!keepMvp) {
            GLES30.glUniformMatrix4fv(
                GLES30.glGetUniformLocation(lineProgram, "uMvp"), 1, false, mvp, 0
            )
        }
        GLES30.glUniform1f(GLES30.glGetUniformLocation(lineProgram, "uAlpha"), alpha)
        val aPos = GLES30.glGetAttribLocation(lineProgram, "aPos")
        val aColor = GLES30.glGetAttribLocation(lineProgram, "aColor")
        val buf = ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        buf.put(data).position(0)
        GLES30.glEnableVertexAttribArray(aPos)
        GLES30.glVertexAttribPointer(aPos, 3, GLES30.GL_FLOAT, false, 24, buf)
        buf.position(3)
        GLES30.glEnableVertexAttribArray(aColor)
        GLES30.glVertexAttribPointer(aColor, 3, GLES30.GL_FLOAT, false, 24, buf)
        GLES30.glDrawArrays(mode, 0, data.size / 6)
        GLES30.glDisableVertexAttribArray(aPos)
        GLES30.glDisableVertexAttribArray(aColor)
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
        val y = World.SY + 9f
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
                val corners = arrayOf(
                    floatArrayOf(x0, y, z0), floatArrayOf(x0 + cell, y, z0),
                    floatArrayOf(x0 + cell, y, z0 + cell), floatArrayOf(x0, y, z0 + cell)
                )
                val order = intArrayOf(0, 1, 2, 0, 2, 3)
                for (idx in order) {
                    val c = corners[idx]
                    out.add(c[0]); out.add(c[1]); out.add(c[2])
                    out.add(shade); out.add(shade); out.add(1f)
                }
            }
        }
        return out.arr.copyOf(out.size)
    }

    // ---- chunk meshing ---------------------------------------------------

    private fun processDirty(maxChunks: Int) {
        var done = 0
        while (done < maxChunks) {
            val k: Long
            synchronized(dirty) {
                if (dirty.isEmpty()) return
                k = dirty.first()
                dirty.remove(k)
            }
            val cx = (k shr 32).toInt() - 64
            val cz = (k and 0xFFFFFFFFL).toInt() - 64
            if (cx !in 0 until World.SX / World.CHUNK) continue
            if (cz !in 0 until World.SZ / World.CHUNK) continue
            buildChunk(cx, cz)
            done++
        }
    }

    private fun buildChunk(cx: Int, cz: Int) {
        val w = state.world
        val opaque = FloatList(32768)
        val trans = FloatList(4096)
        val x0 = cx * World.CHUNK
        val z0 = cz * World.CHUNK
        for (y in 0 until World.SY) {
            for (z in z0 until z0 + World.CHUNK) {
                for (x in x0 until x0 + World.CHUNK) {
                    val b = w.get(x, y, z)
                    if (b == Blocks.AIR) continue
                    val target = if (b == Blocks.WATER || b == Blocks.GLASS) trans else opaque
                    for (dir in 0..5) {
                        val n = DIRS[dir]
                        val nb = w.get(x + n[0], y + n[1], z + n[2])
                        if (!faceVisible(b, nb)) continue
                        emitFace(target, x, y, z, dir, Textures.tileFor(b, dir))
                    }
                }
            }
        }
        val mesh = chunks.getOrPut(key(cx, cz)) { ChunkMesh() }
        mesh.opaqueCount = upload(mesh.opaqueVbo, opaque).also { mesh.opaqueVbo = it }
            .let { opaque.size / 6 }
        mesh.transCount = upload(mesh.transVbo, trans).also { mesh.transVbo = it }
            .let { trans.size / 6 }
    }

    private fun faceVisible(block: Byte, neighbor: Byte): Boolean {
        if (neighbor == Blocks.AIR) return true
        if (block == Blocks.WATER) return neighbor != Blocks.WATER && Blocks.isTransparent(neighbor)
        if (block == Blocks.GLASS) return neighbor != Blocks.GLASS && Blocks.isTransparent(neighbor)
        return Blocks.isTransparent(neighbor)
    }

    private fun emitFace(out: FloatList, x: Int, y: Int, z: Int, dir: Int, tile: Int) {
        val corners = FACES[dir]
        val uv = Textures.uv(tile)
        val shade = SHADES[dir]
        val order = intArrayOf(0, 1, 2, 0, 2, 3)
        val uvs = arrayOf(
            floatArrayOf(uv[0], uv[3]), floatArrayOf(uv[2], uv[3]),
            floatArrayOf(uv[2], uv[1]), floatArrayOf(uv[0], uv[1])
        )
        for (i in order) {
            val c = corners[i]
            out.add(x + c[0]); out.add(y + c[1]); out.add(z + c[2])
            out.add(uvs[i][0]); out.add(uvs[i][1])
            out.add(shade)
        }
    }

    private fun upload(oldVbo: Int, data: FloatList): Int {
        var vbo = oldVbo
        if (vbo == 0) {
            val ids = IntArray(1)
            GLES30.glGenBuffers(1, ids, 0)
            vbo = ids[0]
        }
        val buf: FloatBuffer = ByteBuffer.allocateDirect(max(4, data.size * 4))
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        buf.put(data.arr, 0, data.size).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER, data.size * 4, buf, GLES30.GL_DYNAMIC_DRAW
        )
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return vbo
    }

    // ---- GL helpers --------------------------------------------------------

    private fun buildProgram(vert: String, frag: String): Int {
        fun shader(type: Int, src: String): Int {
            val id = GLES30.glCreateShader(type)
            GLES30.glShaderSource(id, src)
            GLES30.glCompileShader(id)
            return id
        }
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, shader(GLES30.GL_VERTEX_SHADER, vert))
        GLES30.glAttachShader(p, shader(GLES30.GL_FRAGMENT_SHADER, frag))
        GLES30.glLinkProgram(p)
        return p
    }

    private fun uploadTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        val bmp = Textures.buildAtlas()
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        return ids[0]
    }

    companion object {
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
out vec2 vUv;
out float vShade;
out float vDist;
void main() {
    vUv = aUv;
    vShade = aShade;
    vDist = distance(aPos, uCam);
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""
        private const val FRAG = """#version 300 es
precision mediump float;
uniform sampler2D uTex;
uniform float uBright;
uniform vec3 uFogColor;
uniform float uFogDensity;
in vec2 vUv;
in float vShade;
in float vDist;
out vec4 fragColor;
void main() {
    vec4 c = texture(uTex, vUv);
    if (c.a < 0.05) discard;
    vec3 col = c.rgb * vShade * uBright;
    float fog = 1.0 - exp(-uFogDensity * uFogDensity * vDist * vDist);
    col = mix(col, uFogColor, clamp(fog, 0.0, 1.0));
    fragColor = vec4(col, c.a);
}
"""
        private const val LINE_VERT = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aColor;
uniform mat4 uMvp;
out vec3 vColor;
void main() {
    vColor = aColor;
    gl_PointSize = 9.0;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""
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
