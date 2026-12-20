package com.tuxunworld.android

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Rails and minecarts (v1.27.0), original design: rail shape
 * (straight / curve / slope), kind (plain / powered) and powered
 * state are encoded in the block id variant, so they ride along
 * in chunk edits, saves and LAN EDIT sync with no new format.
 * Piston variants occupy 128..163, so rails live in 164..193.
 *
 * Layout: plain rail 164+shape, powered rail off 174+shape,
 * powered rail on 184+shape. Shapes: 0 straight north-south,
 * 1 straight east-west, 2..5 curves (north+east, east+south,
 * south+west, west+north), 6..9 slopes ascending north / east /
 * south / west. A slope occupies the low cell; its high end
 * connects to the rail one cell up. Bag items are plain Int ids
 * ([Items.RAIL] / [Items.POWERED_RAIL] / [Items.MINECART]).
 *
 * Cart physics is a pure function over a block getter: the cart
 * is constrained to the track centreline (quarter-circle arc on
 * curves, interpolated height on slopes), powered rails boost,
 * unpowered powered rails brake and park, and a missing next
 * rail stops the cart at the rail end instead of flying off.
 */
object Rail {
    /** Most carts in one world (frame-rate discipline). */
    const val MAX_CARTS = 24
    /** Top speed a powered rail boosts a cart to (blocks/sec). */
    const val MAX_SPEED = 11f
    /** Absolute speed cap, downhill included. */
    const val HARD_MAX_SPEED = 14f
    const val POWER_ACCEL = 7f
    const val BRAKE_ACCEL = 9f
    /** Effective gravity along a slope (simplified, blocks/sec^2). */
    const val SLOPE_ACCEL = 5.2f
    const val ROLL_FRICTION = 0.35f
    const val DRAG = 0.012f
    const val RIDER_ACCEL = 3.2f
    /** Cart base height above the rail cell floor on flat track. */
    const val BASE_LIFT = 0.10f

    // Directions: 0 south(+z) 1 east(+x) 2 north(-z) 3 west(-x).
    val DIR_X = intArrayOf(0, 1, 0, -1)
    val DIR_Z = intArrayOf(1, 0, -1, 0)

    const val SHAPE_NS = 0
    const val SHAPE_EW = 1
    // Curves 2..5, slopes 6..9 (see header).
    @PublishedApi internal const val BASE_UNSIGNED = 164
    @PublishedApi internal const val SHAPE_COUNT = 10

    inline fun id(powered: Boolean, on: Boolean, shape: Int): Int {
        val group = when {
            !powered -> 0
            on -> 2
            else -> 1
        }
        return (BASE_UNSIGNED + group * SHAPE_COUNT +
            shape.coerceIn(0, SHAPE_COUNT - 1))
    }

    /** Every rail variant id (for name/variant tables). */
    fun allIds(): List<Int> =
        (0 until 3 * SHAPE_COUNT).map { (BASE_UNSIGNED + it) }

    private inline fun unsigned(b: Int): Int = b

    // Direct bounds (v6.358.0): no range object.
    inline fun isRail(b: Int): Boolean =
        b >= BASE_UNSIGNED && b < BASE_UNSIGNED + 3 * SHAPE_COUNT

    inline fun isPoweredRail(b: Int): Boolean =
        b >= BASE_UNSIGNED + SHAPE_COUNT &&
            b < BASE_UNSIGNED + 3 * SHAPE_COUNT

    inline fun isPoweredOn(b: Int): Boolean =
        b >= BASE_UNSIGNED + 2 * SHAPE_COUNT &&
            b < BASE_UNSIGNED + 3 * SHAPE_COUNT

    /** Shape 0..9 of a rail variant, 0 for anything else. */
    inline fun shapeOf(b: Int): Int =
        if (isRail(b)) (b - BASE_UNSIGNED) % SHAPE_COUNT else 0

    inline fun isCurve(shape: Int): Boolean = shape >= 2 && shape <= 5
    inline fun isSlope(shape: Int): Boolean = shape >= 6 && shape <= 9

    /** Ascending direction of a slope shape (6=N 7=E 8=S 9=W). */
    inline fun slopeDir(shape: Int): Int = when (shape) {
        6 -> 2
        7 -> 1
        8 -> 0
        else -> 3
    }

    /** The two directions a shape connects to. */
    inline fun connections(shape: Int): IntArray = when (shape) {
        SHAPE_NS -> intArrayOf(2, 0)
        SHAPE_EW -> intArrayOf(1, 3)
        2 -> intArrayOf(2, 1)
        3 -> intArrayOf(1, 0)
        4 -> intArrayOf(0, 3)
        5 -> intArrayOf(3, 2)
        6 -> intArrayOf(2, 0)
        7 -> intArrayOf(1, 3)
        8 -> intArrayOf(0, 2)
        else -> intArrayOf(3, 1)
    }

    inline fun connectsTo(shape: Int, dir: Int): Boolean =
        // Zero-alloc pair check (v6.155.0): same table
        // as connections(), no IntArray per call.
        when (shape) {
            SHAPE_NS, 6 -> dir == 2 || dir == 0
            SHAPE_EW, 7 -> dir == 1 || dir == 3
            2 -> dir == 2 || dir == 1
            3 -> dir == 1 || dir == 0
            4 -> dir == 0 || dir == 3
            5 -> dir == 3 || dir == 2
            8 -> dir == 0 || dir == 2
            else -> dir == 3 || dir == 1
        }

    inline fun opposite(dir: Int): Int = (dir + 2) % 4

    /** Same rail with a new shape (kind/power preserved). */
    inline fun withShape(b: Int, shape: Int): Int =
        if (isRail(b)) id(isPoweredRail(b), isPoweredOn(b), shape) else b

    /** Same powered rail with a new power state. */
    inline fun withPower(b: Int, on: Boolean): Int =
        if (isPoweredRail(b)) id(true, on, shapeOf(b)) else b

    /** Bag item a rail variant drops as. */
    inline fun itemOf(b: Int): Int =
        if (isPoweredRail(b)) Items.POWERED_RAIL else Items.RAIL

    inline fun nameOf(b: Int): String =
        if (isPoweredRail(b)) "动力轨" else "轨道"

    /** A rail needs a solid block underneath (not another rail). */
    inline fun canSupport(below: Int): Boolean =
        Blocks.isSolid(below) && !isRail(below)

    @PublishedApi internal inline fun curveShape(a: Int, b: Int): Int {
        // Zero-alloc pair match (v6.155.0): same
        // mapping as the old setOf table.
        val lo = minOf(a, b)
        val hi = maxOf(a, b)
        return when {
            lo == 1 && hi == 2 -> 2
            lo == 0 && hi == 1 -> 3
            lo == 0 && hi == 3 -> 4
            else -> 5
        }
    }

    @PublishedApi internal inline fun slopeShape(dir: Int): Int = when (dir) {
        2 -> 6
        1 -> 7
        0 -> 8
        else -> 9
    }

    /**
     * Auto-orientation from the four neighbours. [neighborDy] has
     * one entry per direction: [Int.MIN_VALUE] = no rail that way,
     * otherwise the neighbour rail's height relative to this cell
     * (-1, 0 or +1). [currentShape] keeps an established curve or
     * slope while it still fits, so adding a third rail at a
     * junction never flips the existing track (junctions simplify
     * to straight track; there are no switches). [facingAxis]
     * 0 = north-south, 1 = east-west, used with no neighbours.
     */
    fun desiredShape(
        neighborDy: IntArray,
        currentShape: Int = -1,
        facingAxis: Int = 0
    ): Int {
        // Zero-alloc (v6.155.0): present count plus
        // first two directions in locals, same order
        // and results as the old filter list.
        var presentCount = 0
        var first = -1
        var second = -1
        for (d in 0..3) {
            if (neighborDy[d] == Int.MIN_VALUE) continue
            if (presentCount == 0) first = d
            else if (presentCount == 1) second = d
            presentCount++
        }
        // Slope: a rail one cell up in one direction, with the
        // opposite side present-or-empty and no side branches.
        for (d in 0..3) {
            if (neighborDy[d] != 1) continue
            if (neighborDy[(d + 1) % 4] != Int.MIN_VALUE ||
                neighborDy[(d + 3) % 4] != Int.MIN_VALUE
            ) continue
            val opp = neighborDy[opposite(d)]
            if (opp == Int.MIN_VALUE || opp <= 0) return slopeShape(d)
        }
        if (isSlope(currentShape)) {
            val high = slopeDir(currentShape)
            if (neighborDy[high] == 1) return currentShape
        }
        if (isCurve(currentShape)) {
            // Curve pair inline, no connections() array.
            val c0 = when (currentShape) {
                2 -> 2; 3 -> 1; 4 -> 0; else -> 3
            }
            val c1 = when (currentShape) {
                2 -> 1; 3 -> 0; 4 -> 3; else -> 2
            }
            if (neighborDy[c0] != Int.MIN_VALUE &&
                neighborDy[c1] != Int.MIN_VALUE
            ) {
                return currentShape
            }
        }
        return when (presentCount) {
            0 -> if (facingAxis == 1) SHAPE_EW else SHAPE_NS
            1 -> {
                val d = first
                if (neighborDy[d] == 1) slopeShape(d)
                else if (d == 0 || d == 2) SHAPE_NS else SHAPE_EW
            }
            2 -> {
                val a = first
                val b = second
                if (opposite(a) == b) {
                    if (a == 0 || a == 2) SHAPE_NS else SHAPE_EW
                } else {
                    curveShape(a, b)
                }
            }
            else -> {
                // Junction: straight along the axis that has both
                // sides; a full cross follows the facing axis.
                val ns = neighborDy[0] != Int.MIN_VALUE &&
                    neighborDy[2] != Int.MIN_VALUE
                val ew = neighborDy[1] != Int.MIN_VALUE &&
                    neighborDy[3] != Int.MIN_VALUE
                when {
                    ns && ew -> if (facingAxis == 1) SHAPE_EW else SHAPE_NS
                    ns -> SHAPE_NS
                    else -> SHAPE_EW
                }
            }
        }
    }

    /**
     * Shape boxes (block-local) for the mesher: sleepers plus two
     * steel rails. Curves step along the quarter arc and slopes
     * step up in three treads (axis-aligned approximation).
     */
    fun shapeBoxes(b: Int): List<FloatArray> {
        val shape = shapeOf(b)
        val boxes = ArrayList<FloatArray>()
        when {
            isCurve(shape) -> {
                val c = connections(shape)
                // Arc centre is the corner both connections point
                // around; radius 0.5 through the connection points.
                val cx = 0.5f + (DIR_X[c[0]] + DIR_X[c[1]]) * 0.5f
                val cz = 0.5f + (DIR_Z[c[0]] + DIR_Z[c[1]]) * 0.5f
                for (i in 0..3) {
                    val t = i / 3f
                    // Point on the arc between the two connection
                    // points, via the diagonal midpoint direction.
                    val mx = (DIR_X[c[0]] * (1f - t) + DIR_X[c[1]] * t)
                    val mz = (DIR_Z[c[0]] * (1f - t) + DIR_Z[c[1]] * t)
                    val len = sqrt(mx * mx + mz * mz).coerceAtLeast(0.001f)
                    val px = cx - mx / len * 0.5f
                    val pz = cz - mz / len * 0.5f
                    // Sleeper pad under the arc point.
                    boxes.add(
                        floatArrayOf(
                            px - 0.30f, 0f, pz - 0.30f,
                            px + 0.30f, 0.07f, pz + 0.30f
                        )
                    )
                    // Two rail pads either side of the centreline.
                    val rx = mx / len
                    val rz = mz / len
                    for (side in intArrayOf(-1, 1)) {
                        val qx = px + rx * 0.22f * side
                        val qz = pz + rz * 0.22f * side
                        boxes.add(
                            floatArrayOf(
                                qx - 0.09f, 0.07f, qz - 0.09f,
                                qx + 0.09f, 0.16f, qz + 0.09f
                            )
                        )
                    }
                }
            }
            isSlope(shape) -> {
                val d = slopeDir(shape)
                // Local frame: u along ascending dir (0 low, 1
                // high), v across. Three treads climb the cell.
                fun box(
                    u0: Float, v0: Float, y0: Float,
                    u1: Float, v1: Float, y1: Float
                ) {
                    val pts = arrayOf(
                        floatArrayOf(u0, v0), floatArrayOf(u1, v1)
                    ).map { (u, v) ->
                        when (d) {
                            0 -> floatArrayOf(v, u)          // asc south
                            1 -> floatArrayOf(u, v)          // asc east
                            2 -> floatArrayOf(v, 1f - u)     // asc north
                            else -> floatArrayOf(1f - u, v)  // asc west
                        }
                    }
                    boxes.add(
                        floatArrayOf(
                            min(pts[0][0], pts[1][0]), y0,
                            min(pts[0][1], pts[1][1]),
                            max(pts[0][0], pts[1][0]), y1,
                            max(pts[0][1], pts[1][1])
                        )
                    )
                }
                for (i in 0..2) {
                    val u0 = i / 3f
                    val u1 = (i + 1) / 3f
                    val y = i / 3f
                    box(u0, 0.06f, y, u1, 0.94f, y + 0.07f)
                    box(u0, 0.22f, y + 0.07f, u1, 0.34f, y + 0.16f)
                    box(u0, 0.66f, y + 0.07f, u1, 0.78f, y + 0.16f)
                }
            }
            else -> {
                val ns = shape == SHAPE_NS
                fun box(
                    a0: Float, b0: Float, y0: Float,
                    a1: Float, b1: Float, y1: Float
                ) {
                    // a = across, b = along the track.
                    boxes.add(
                        if (ns) {
                            floatArrayOf(a0, y0, b0, a1, y1, b1)
                        } else {
                            floatArrayOf(b0, y0, a0, b1, y1, a1)
                        }
                    )
                }
                for (at in floatArrayOf(0.08f, 0.42f, 0.76f)) {
                    box(0.06f, at, 0f, 0.94f, at + 0.16f, 0.07f)
                }
                box(0.22f, 0f, 0.07f, 0.34f, 1f, 0.16f)
                box(0.66f, 0f, 0.07f, 0.78f, 1f, 0.16f)
            }
        }
        return boxes
    }

    /** Cart base height inside a rail cell at world ([x], [z]). */
    fun heightInCell(shape: Int, cellX: Int, cellZ: Int, x: Float, z: Float): Float {
        if (!isSlope(shape)) return BASE_LIFT
        val d = slopeDir(shape)
        val along = (x - (cellX + 0.5f)) * DIR_X[d] +
            (z - (cellZ + 0.5f)) * DIR_Z[d]
        return BASE_LIFT + (along + 0.5f).coerceIn(0f, 1f)
    }

    /** Double form (v1.82.0): exact at +/-10M blocks. */
    fun heightInCell(
        shape: Int, cellX: Int, cellZ: Int, x: Double, z: Double
    ): Float {
        if (!isSlope(shape)) return BASE_LIFT
        val d = slopeDir(shape)
        val along = (x - (cellX + 0.5)) * DIR_X[d] +
            (z - (cellZ + 0.5)) * DIR_Z[d]
        return BASE_LIFT + (along + 0.5).coerceIn(0.0, 1.0).toFloat()
    }

    /**
     * One minecart entity. Position is the cart base
     * centre. x/z are Double-authoritative (v1.82.0,
     * the last Float entity): at +/-10M blocks a
     * Float steps in whole blocks, so integration,
     * centreline constraint and drawing use xD/zD;
     * x/z remain Float views for legacy readers.
     */
    class Minecart(
        val id: Int,
        x0: Float, var y: Float, z0: Float,
        var vx: Float = 0f, var vz: Float = 0f,
        var dimension: Int = 0
    ) {
        var xD: Double = x0.toDouble()
        var zD: Double = z0.toDouble()
        var x: Float
            get() = xD.toFloat()
            set(v) { xD = v.toDouble() }
        var z: Float
            get() = zD.toFloat()
            set(v) { zD = v.toDouble() }
        /** Last travel direction (unit), for starting from rest. */
        var headingX = 1f
        var headingZ = 0f
        /** Facing angle for drawing, radians (atan2 style). */
        var facing = 0f

        inline fun speed(): Float = hypot(vx, vz)
    }

    /** Riding state machine: mount, dismount, forced dismount. */
    class RideSession {
        var cartId: Int = -1
            private set
        val riding: Boolean get() = cartId >= 0

        fun mount(id: Int): Boolean {
            if (riding || id < 0) return false
            cartId = id
            return true
        }

        /** Jump / tap dismount. Returns true when it dismounted. */
        fun dismount(): Boolean {
            if (!riding) return false
            cartId = -1
            return true
        }

        /** Death, portal, world switch: always ends the ride. */
        fun forceDismount() {
            cartId = -1
        }
    }

    class StepResult {
        var hitEnd = false
        var offRail = false
    }

    private fun railAt(
        get: (Int, Int, Int) -> Int,
        cx: Int, cz: Int, nearY: Float
    ): Pair<Int, Int>? {
        var best: Pair<Int, Int>? = null
        var bestDist = Float.MAX_VALUE
        val baseY = floor(nearY).toInt()
        for (y in baseY - 1..baseY + 1) {
            val b = get(cx, y, cz)
            if (!isRail(b)) continue
            val dist = abs(y + BASE_LIFT - nearY)
            if (dist < bestDist) {
                bestDist = dist
                best = y to b
            }
        }
        return best
    }

    /**
     * Advance one cart by [dt] seconds. [pushX]/[pushZ] is the
     * rider's desired push direction (unit-ish, zero when none).
     * The cart never leaves the track: a missing or unconnected
     * next rail clamps it at the rail end with speed zero.
     */
    fun stepCart(
        get: (Int, Int, Int) -> Int,
        cart: Minecart,
        dt: Float,
        pushX: Float = 0f,
        pushZ: Float = 0f
    ): StepResult {
        val result = StepResult()
        if (dt <= 0f) return result
        val steps = ceil(dt / (1f / 120f)).toInt().coerceIn(1, 12)
        val h = dt / steps
        repeat(steps) {
            if (!stepOnce(get, cart, h, pushX, pushZ, result)) {
                return result
            }
        }
        return result
    }

    /** One substep; false stops the whole step (end/off rail). */
    private fun stepOnce(
        get: (Int, Int, Int) -> Int,
        cart: Minecart,
        h: Float,
        pushX: Float,
        pushZ: Float,
        result: StepResult
    ): Boolean {
        val cx = floor(cart.xD).toInt()
        val cz = floor(cart.zD).toInt()
        val found = railAt(get, cx, cz, cart.y)
        if (found == null) {
            cart.vx = 0f
            cart.vz = 0f
            result.offRail = true
            return false
        }
        val (cellY, block) = found
        val shape = shapeOf(block)
        // Tangent basis (unit) at the cart's position.
        var tx: Float
        var tz: Float
        if (isCurve(shape)) {
            val c = connections(shape)
            val ccx = cx + 0.5 + (DIR_X[c[0]] + DIR_X[c[1]]) * 0.5
            val ccz = cz + 0.5 + (DIR_Z[c[0]] + DIR_Z[c[1]]) * 0.5
            var rx = cart.xD - ccx
            var rz = cart.zD - ccz
            val rl = hypot(rx, rz).coerceAtLeast(0.001)
            rx /= rl; rz /= rl
            tx = -rz.toFloat(); tz = rx.toFloat()
        } else if (isSlope(shape)) {
            val d = slopeDir(shape)
            tx = DIR_X[d].toFloat(); tz = DIR_Z[d].toFloat()
        } else if (shape == SHAPE_NS) {
            tx = 0f; tz = 1f
        } else {
            tx = 1f; tz = 0f
        }
        var speed = cart.vx * tx + cart.vz * tz
        val braked = isPoweredRail(block) && !isPoweredOn(block)
        if (braked) {
            // Unpowered powered rail: brake to a parked stop and
            // hold, even on a slope or under a push.
            val decel = BRAKE_ACCEL * h
            speed = when {
                speed > decel -> speed - decel
                speed < -decel -> speed + decel
                else -> 0f
            }
        } else {
            var accel = 0f
            if (isSlope(shape)) accel -= SLOPE_ACCEL
            val sign = when {
                speed > 0.01f -> 1f
                speed < -0.01f -> -1f
                else -> {
                    val hd = cart.headingX * tx + cart.headingZ * tz
                    val pd = pushX * tx + pushZ * tz
                    when {
                        abs(pd) > 0.1f -> if (pd > 0f) 1f else -1f
                        hd >= 0f -> 1f
                        else -> -1f
                    }
                }
            }
            if (isPoweredOn(block) && abs(speed) < MAX_SPEED) {
                accel += POWER_ACCEL * sign
            }
            accel += (pushX * tx + pushZ * tz) * RIDER_ACCEL
            if (abs(speed) > 0.01f) {
                accel -= (if (speed > 0f) 1f else -1f) *
                    (ROLL_FRICTION + DRAG * abs(speed))
            }
            speed += accel * h
            // Friction alone never reverses the cart.
            if (abs(speed) < 0.02f && !isSlope(shape) &&
                !isPoweredOn(block) &&
                abs(pushX * tx + pushZ * tz) < 0.1f
            ) {
                speed = 0f
            }
            speed = speed.coerceIn(-HARD_MAX_SPEED, HARD_MAX_SPEED)
        }
        cart.vx = tx * speed
        cart.vz = tz * speed
        if (abs(speed) > 0.1f) {
            cart.headingX = cart.vx / abs(speed)
            cart.headingZ = cart.vz / abs(speed)
            cart.facing = kotlin.math.atan2(cart.headingX, cart.headingZ)
        }
        val oldX = cart.xD
        val oldZ = cart.zD
        cart.xD += cart.vx.toDouble() * h
        cart.zD += cart.vz.toDouble() * h
        // Constrain to the centreline.
        if (isCurve(shape)) {
            val c = connections(shape)
            val ccx = cx + 0.5 + (DIR_X[c[0]] + DIR_X[c[1]]) * 0.5
            val ccz = cz + 0.5 + (DIR_Z[c[0]] + DIR_Z[c[1]]) * 0.5
            var rx = cart.xD - ccx
            var rz = cart.zD - ccz
            val rl = hypot(rx, rz).coerceAtLeast(0.001)
            rx /= rl; rz /= rl
            cart.xD = ccx + rx * 0.5
            cart.zD = ccz + rz * 0.5
        } else if (shape == SHAPE_NS || (isSlope(shape) &&
                (slopeDir(shape) == 0 || slopeDir(shape) == 2))
        ) {
            val k = min(1f, h * 14f)
            cart.xD += (cx + 0.5 - cart.xD) * k
        } else {
            val k = min(1f, h * 14f)
            cart.zD += (cz + 0.5 - cart.zD) * k
        }
        // Cell transition: the next cell must hold a rail that
        // connects back, at the height this shape hands over to.
        val ncx = floor(cart.xD).toInt()
        val ncz = floor(cart.zD).toInt()
        if (ncx != cx || ncz != cz) {
            val dx = ncx - cx
            val dz = ncz - cz
            val exitDir = when {
                dx == 1 && dz == 0 -> 1
                dx == -1 && dz == 0 -> 3
                dz == 1 && dx == 0 -> 0
                dz == -1 && dx == 0 -> 2
                else -> -1
            }
            var ok = false
            if (exitDir >= 0 && connectsTo(shape, exitDir)) {
                val candidates = when {
                    isSlope(shape) && exitDir == slopeDir(shape) ->
                        intArrayOf(cellY + 1)
                    isSlope(shape) -> intArrayOf(cellY)
                    else -> intArrayOf(cellY, cellY - 1)
                }
                for (ty in candidates) {
                    val tb = get(ncx, ty, ncz)
                    if (!isRail(tb)) continue
                    if (!connectsTo(shapeOf(tb), opposite(exitDir))) {
                        continue
                    }
                    // Dropping into a lower cell is only the high
                    // end of a slope ascending back toward us.
                    if (ty == cellY - 1 &&
                        !(isSlope(shapeOf(tb)) &&
                            slopeDir(shapeOf(tb)) == opposite(exitDir))
                    ) {
                        continue
                    }
                    ok = true
                    break
                }
            }
            if (!ok) {
                // Rail end: clamp at the boundary, full stop.
                cart.xD = oldX
                cart.zD = oldZ
                if (exitDir == 1) cart.xD = cx + 0.98
                if (exitDir == 3) cart.xD = cx + 0.02
                if (exitDir == 0) cart.zD = cz + 0.98
                if (exitDir == 2) cart.zD = cz + 0.02
                if (exitDir < 0) {
                    cart.xD = cx + 0.5
                    cart.zD = cz + 0.5
                }
                cart.vx = 0f
                cart.vz = 0f
                cart.y = cellY + heightInCell(shape, cx, cz, cart.xD, cart.zD)
                result.hitEnd = true
                return false
            }
        }
        val nowCx = floor(cart.xD).toInt()
        val nowCz = floor(cart.zD).toInt()
        val now = railAt(get, nowCx, nowCz, cart.y)
        if (now != null) {
            cart.y = now.first +
                heightInCell(shapeOf(now.second), nowCx, nowCz, cart.xD, cart.zD)
        }
        return true
    }

    /** Save encoding "dim,x,y,z,vx,vz;..." (capped, 3 decimals). */
    fun encodeCarts(carts: List<Minecart>): String {
        // Manual build (v6.406.0): no take copy or
        // join lambda, same bytes.
        val n = minOf(carts.size, MAX_CARTS)
        if (n == 0) return ""
        val sb = StringBuilder()
        var i = 0
        while (i < n) {
            if (i > 0) sb.append(';')
            val c = carts[i]
            sb.append(
                "%d,%.3f,%.3f,%.3f,%.3f,%.3f".format(
                    java.util.Locale.US, c.dimension,
                    c.xD, c.y, c.zD, c.vx, c.vz
                )
            )
            i++
        }
        return sb.toString()
    }

    /** Decode saved carts; bad entries are dropped, never crash. */
    fun decodeCarts(text: String?, firstId: Int = 1): List<Minecart> {
        if (text.isNullOrBlank()) return emptyList()
        val out = ArrayList<Minecart>()
        var id = firstId
        // Scalar parse (v6.430.0): no drop/map lists.
        // Scalar segments (v6.440.0): indexOf scan, no
        // split lists; format and bounds unchanged.
        // Int range parse (v6.474.0): dim in place.
        var segStart = 0
        while (true) {
            if (out.size >= MAX_CARTS) break
            val semi = text.indexOf(';', segStart)
            val segEnd = if (semi < 0) text.length else semi
            val nextStart = if (semi < 0) -1 else semi + 1
            val c1 = text.indexOf(',', segStart)
            val c2 = if (c1 in segStart until segEnd) text.indexOf(',', c1 + 1) else -1
            val c3 = if (c2 in segStart until segEnd) text.indexOf(',', c2 + 1) else -1
            val c4 = if (c3 in segStart until segEnd) text.indexOf(',', c3 + 1) else -1
            val c5 = if (c4 in segStart until segEnd) text.indexOf(',', c4 + 1) else -1
            val c6 = if (c5 in segStart until segEnd) text.indexOf(',', c5 + 1) else -1
            if (c1 in segStart until segEnd && c2 in segStart until segEnd &&
                c3 in segStart until segEnd && c4 in segStart until segEnd &&
                c5 in segStart until segEnd && c6 !in segStart until segEnd
            ) {
                val dim = Inventory.parseIntRange(
                    text, segStart, c1)
                // Double range parse (v6.476.0):
                // coordinates read in place.
                val x0 = Inventory.parseDoubleRange(
                    text, c1 + 1, c2)
                val y0 = Inventory.parseDoubleRange(
                    text, c2 + 1, c3)
                val z0 = Inventory.parseDoubleRange(
                    text, c3 + 1, c4)
                val vx0 = Inventory.parseDoubleRange(
                    text, c4 + 1, c5)
                val vz0 = Inventory.parseDoubleRange(
                    text, c5 + 1, segEnd)
                if (dim != null && x0 != null && y0 != null && z0 != null &&
                    vx0 != null && vz0 != null && x0.isFinite() &&
                    y0.isFinite() && z0.isFinite() && vx0.isFinite() &&
                    vz0.isFinite()
                ) {
                    val x = x0.coerceIn(-2e7, 2e7)
                    val y = y0.toFloat().coerceIn(0f, 4096f)
                    val z = z0.coerceIn(-2e7, 2e7)
                    val vx = vx0.toFloat()
                        .coerceIn(-HARD_MAX_SPEED, HARD_MAX_SPEED)
                    val vz = vz0.toFloat()
                        .coerceIn(-HARD_MAX_SPEED, HARD_MAX_SPEED)
                    val cart = Minecart(
                        id++, x.toFloat(), y, z.toFloat(), vx, vz,
                        dim.coerceIn(0, 1)
                    )
                    cart.xD = x
                    cart.zD = z
                    out.add(cart)
                }
            }
            if (nextStart < 0) break
            segStart = nextStart
        }
        return out
    }
}
