package com.tuxunworld.android

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Giant ground pattern (v1.86.0): a perfect ring plus two
 * horizontal bars inside it, carved into the land in
 * obsidian. Pure integer geometry: one pattern per
 * 16384x16384 region, centre at least [EDGE_MARGIN] from
 * every region edge, so neighbouring centres are at least
 * 5800 apart and the 4950-wide bounding circles can never
 * overlap or cross. The spawn region's centre is moved
 * onto an annulus around the spawn centre so a pattern is
 * always reachable on foot from a new world.
 */
object GiantPattern {
    const val REGION = 16384

    /**
     * Region index of one coordinate (v1.93.0):
     * REGION is 2^14, so the arithmetic shift is
     * Math.floorDiv(coord, REGION) exactly for every
     * Int, negatives and extremes included. The
     * pattern lookup runs per terrain column on
     * generator v14, where two floorDiv calls plus a
     * synchronized cache lookup per column added up
     * over a 576-cell generation grid.
     */
    inline fun regionOf(coord: Int): Int = coord shr 14
    const val EDGE_MARGIN = 2900
    const val OUTER_R = 2475
    const val INNER_R = 2310
    const val LINE_HALF = 82
    const val LINE_OFFSET = 165
    const val SKIRT = 8
    /** Minimum centre distance the construction guarantees. */
    const val MIN_CENTER_DIST = 5462
    const val SPAWN_MIN_DIST = 6800
    const val SPAWN_MAX_DIST = 11200

    /**
     * True when offset (dx, dz) from a pattern centre lies
     * in the carved band: ring [INNER_R]..[OUTER_R] (line
     * width 165) or one of the two bars at dz = +/-165
     * (width 165, ends meeting the ring's inner edge).
     * Long arithmetic: exact at +/-10M coordinates.
     */
    inline fun inBand(dx: Int, dz: Int): Boolean {
        val adx = abs(dx)
        val adz = abs(dz)
        if (adx > OUTER_R || adz > OUTER_R) return false
        if (adx <= INNER_R &&
            (abs(adz - LINE_OFFSET) <= LINE_HALF)
        ) {
            return true
        }
        val r2 = dx.toLong() * dx + dz.toLong() * dz
        return r2 >= INNER_R.toLong() * INNER_R &&
            r2 <= OUTER_R.toLong() * OUTER_R
    }

    /** Band widened by [pad] on every side (skirt/exclusion). */
    inline fun inBandPadded(dx: Int, dz: Int, pad: Int): Boolean {
        val adx = abs(dx)
        val adz = abs(dz)
        if (adx > OUTER_R + pad || adz > OUTER_R + pad) {
            return false
        }
        if (adx <= INNER_R + pad &&
            abs(adz - LINE_OFFSET) <= LINE_HALF + pad
        ) {
            return true
        }
        val r2 = dx.toLong() * dx + dz.toLong() * dz
        val inner = (INNER_R - pad).toLong()
        val outer = (OUTER_R + pad).toLong()
        return r2 >= inner * inner && r2 <= outer * outer
    }

    /**
     * Centre of the pattern in region (rx, rz). [hashX] /
     * [hashZ] are deterministic 0..1 rolls; the centre is
     * clamped [EDGE_MARGIN] inside the region. When the
     * region holds the spawn centre, the centre is moved
     * (staying inside the margin box) so its distance from
     * the spawn centre lands in
     * [SPAWN_MIN_DIST]..[SPAWN_MAX_DIST]; the actual spawn
     * point is within 512 of the spawn centre, so the
     * pattern centre is 6000..12000 from spawn.
     */
    fun center(
        rx: Int, rz: Int, hashX: Float, hashZ: Float,
        spawnCenterX: Int, spawnCenterZ: Int
    ): IntArray {
        val span = REGION - 2 * EDGE_MARGIN
        var cx = rx * REGION + EDGE_MARGIN +
            (hashX.coerceIn(0f, 0.99999f) * span).toInt()
        var cz = rz * REGION + EDGE_MARGIN +
            (hashZ.coerceIn(0f, 0.99999f) * span).toInt()
        val spawnRx = Math.floorDiv(spawnCenterX, REGION)
        val spawnRz = Math.floorDiv(spawnCenterZ, REGION)
        if (rx == spawnRx && rz == spawnRz) {
            val dx = (cx - spawnCenterX).toDouble()
            val dz = (cz - spawnCenterZ).toDouble()
            val dist = sqrt(dx * dx + dz * dz)
            if (dist < SPAWN_MIN_DIST || dist > SPAWN_MAX_DIST) {
                val moved = moveToAnnulus(
                    rx, rz, spawnCenterX, spawnCenterZ,
                    hashX * 6.2831855f
                )
                cx = moved[0]
                cz = moved[1]
            }
        }
        return intArrayOf(cx, cz)
    }

    /**
     * Deterministic search for a point inside the region's
     * margin box at annulus distance from the spawn centre.
     * Tries points on circles of radius 9000, 8000, 10000,
     * 7200, 10800 (all inside the annulus) at 720 angles
     * starting from [startAngle], clamped into the box; the
     * box always intersects the annulus (its farthest
     * corner is at least 7485 from any in-region spawn
     * centre and its nearest point at most ~4101), and the
     * clamped circle samples cover that intersection.
     */
    private fun moveToAnnulus(
        rx: Int, rz: Int, sx: Int, sz: Int, startAngle: Float
    ): IntArray {
        val x0 = rx * REGION + EDGE_MARGIN
        val x1 = rx * REGION + REGION - EDGE_MARGIN
        val z0 = rz * REGION + EDGE_MARGIN
        val z1 = rz * REGION + REGION - EDGE_MARGIN
        for (radius in intArrayOf(9000, 8000, 10000, 7200, 10800)) {
            for (i in 0 until 720) {
                val a = startAngle + i * (6.2831855f / 720f)
                val px = (sx + cos(a) * radius).toInt()
                    .coerceIn(x0, x1)
                val pz = (sz + sin(a) * radius).toInt()
                    .coerceIn(z0, z1)
                val dx = (px - sx).toDouble()
                val dz = (pz - sz).toDouble()
                val dist = sqrt(dx * dx + dz * dz)
                if (dist >= SPAWN_MIN_DIST &&
                    dist <= SPAWN_MAX_DIST
                ) {
                    return intArrayOf(px, pz)
                }
            }
        }
        // Unreachable by the intersection argument above;
        // fall back to the box corner farthest from spawn.
        var best = intArrayOf(x0, z0)
        var bestDist = -1.0
        for (px in intArrayOf(x0, x1)) {
            for (pz in intArrayOf(z0, z1)) {
                val dx = (px - sx).toDouble()
                val dz = (pz - sz).toDouble()
                val d = dx * dx + dz * dz
                if (d > bestDist) {
                    bestDist = d
                    best = intArrayOf(px, pz)
                }
            }
        }
        return best
    }

    /**
     * Map sampling at coarse cells (v1.86.0): true when any
     * of a 3x3 sub-sample of the [cell]-wide map cell at
     * (x, z) lies in the band of the pattern centred at
     * (cx, cz), so the ring and bars stay recognisable at
     * minimum map zoom (cell 128, line width 165).
     */
    inline fun mapCoverage(
        x: Int, z: Int, cell: Int, cx: Int, cz: Int
    ): Boolean {
        val step = maxOf(1, cell / 3)
        for (dz in -step..step step step) {
            for (dx in -step..step step step) {
                if (inBand(x + dx - cx, z + dz - cz)) return true
            }
        }
        return false
    }
}

/**
 * Forest mansion layout (v1.86.0): a 73x53 manor, main
 * block 34 tall, corner tower 46, basement plus three
 * floors, 40+ rooms. The plan is a pure function of the
 * layout variant (0..2): room rectangles, partition
 * walls, doors, furniture, chest spots with loot tiers,
 * guard anchors and light spots, all in local coordinates
 * (u 0..72 east, v 0..52 south, dy relative to the ground
 * floor slab). [blockAt] answers every cell of the
 * footprint so chunk stamps agree from either side of a
 * chunk border.
 */
object Mansion {
    const val W = 73
    const val D = 53
    const val MAIN_HEIGHT = 34
    const val TOWER_HEIGHT = 46
    /** Local cell sentinel: leave the terrain as it is. */
    const val LEAVE = -1

    /** Floor slab dy: basement, ground, second, third. */
    val FLOOR_SLAB = intArrayOf(-7, 0, 8, 16)
    const val ROOF_DY = 24

    class Room(
        val name: String,
        val floor: Int,
        val u0: Int, val v0: Int, val u1: Int, val v1: Int,
        val kind: Int
    )

    // Room kinds (furniture + chest assignment).
    const val K_STORAGE = 0
    const val K_BEDROOM = 1
    const val K_LIBRARY = 2
    const val K_KITCHEN = 3
    const val K_GUARD = 4
    const val K_HALL = 5
    const val K_STUDY = 6
    const val K_SECRET = 7
    const val K_TREASURY = 8
    const val K_CELLAR = 9
    const val K_WELL = 10
    const val K_GREENHOUSE = 11
    const val K_MASTER = 12
    const val K_STAIR = 13
    const val K_BATH = 14
    const val K_DINING = 15

    class ChestSpot(
        val u: Int, val v: Int, val dy: Int, val tier: Int
    )

    class Plan(val variant: Int) {
        val rooms = ArrayList<Room>()
        /** Partition wall cells per floor (W*D). */
        val walls = Array(4) { BooleanArray(W * D) }
        /** Door cells per floor: 0 none, 1 door in u-wall,
         *  2 door in v-wall, 3 secret (bookshelf) door. */
        val doors = Array(4) { ByteArray(W * D) }
        /** Furniture at slab+1 / slab+2 per floor (W*D). */
        val furnitureLow = Array(4) { IntArray(W * D) }
        val furnitureHigh = Array(4) { IntArray(W * D) }
        val chests = ArrayList<ChestSpot>()
        /** Chest cell keys (u, v, dy) for O(1) stamping. */
        val chestCells = HashSet<Int>()
        /** Guard anchors: (u, v, dy) local. */
        val guards = ArrayList<IntArray>()
        /** Light spots: (u, v, dy) local. */
        val lights = ArrayList<IntArray>()
        var blockCount = 0
    }

    private val plans = arrayOfNulls<Plan>(3)

    fun plan(variant: Int): Plan {
        val v = variant.coerceIn(0, 2)
        synchronized(plans) {
            plans[v]?.let { return it }
            val built = buildPlan(v)
            plans[v] = built
            return built
        }
    }

    /**
     * Quadrant room rectangles before merging. Corridor
     * cross at u 34..38 and v 24..28; quadrants split at
     * their midlines into four rooms each.
     */
    private fun quadrantRooms(floor: Int): List<Room> {
        val names = when (floor) {
            0 -> listOf(
                "楼梯间", "储藏室", "储藏室", "守卫房",
                "储藏室", "密室", "水井房", "储藏室",
                "储藏室", "守卫房", "酒窖", "储藏室",
                "储藏室", "储藏室", "守卫房", "楼梯间"
            )
            1 -> listOf(
                "楼梯间", "守卫房", "书房", "储藏室",
                "大厅", "宴会厅", "厨房", "储藏室",
                "守卫房", "温室", "储藏室", "厨房",
                "书房", "储藏室", "守卫房", "楼梯间"
            )
            2 -> listOf(
                "楼梯间", "卧室", "图书馆", "卧室",
                "卧室", "储藏室", "卧室", "水房",
                "卧室", "图书馆", "储藏室", "卧室",
                "卧室", "水房", "储藏室", "楼梯间"
            )
            else -> listOf(
                "楼梯间", "卧室", "藏宝阁", "卧室",
                "主人卧室", "主人书房", "卧室", "储藏室",
                "卧室", "密室", "书房", "卧室",
                "储藏室", "卧室", "守卫房", "楼梯间"
            )
        }
        val kinds = when (floor) {
            0 -> intArrayOf(
                K_STAIR, K_STORAGE, K_STORAGE, K_GUARD,
                K_STORAGE, K_SECRET, K_WELL, K_STORAGE,
                K_STORAGE, K_GUARD, K_CELLAR, K_STORAGE,
                K_STORAGE, K_STORAGE, K_GUARD, K_STAIR
            )
            1 -> intArrayOf(
                K_STAIR, K_GUARD, K_STUDY, K_STORAGE,
                K_HALL, K_DINING, K_KITCHEN, K_STORAGE,
                K_GUARD, K_GREENHOUSE, K_STORAGE, K_KITCHEN,
                K_STUDY, K_STORAGE, K_GUARD, K_STAIR
            )
            2 -> intArrayOf(
                K_STAIR, K_BEDROOM, K_LIBRARY, K_BEDROOM,
                K_BEDROOM, K_STORAGE, K_BEDROOM, K_BATH,
                K_BEDROOM, K_LIBRARY, K_STORAGE, K_BEDROOM,
                K_BEDROOM, K_BATH, K_STORAGE, K_STAIR
            )
            else -> intArrayOf(
                K_STAIR, K_BEDROOM, K_TREASURY, K_BEDROOM,
                K_MASTER, K_STUDY, K_BEDROOM, K_STORAGE,
                K_BEDROOM, K_SECRET, K_STUDY, K_BEDROOM,
                K_STORAGE, K_BEDROOM, K_GUARD, K_STAIR
            )
        }
        // Quadrant bounds (interior, walls on the borders
        // between rooms/corridor/perimeter).
        val quads = arrayOf(
            intArrayOf(1, 1, 33, 23),   // NW
            intArrayOf(39, 1, 71, 23),  // NE
            intArrayOf(1, 29, 33, 51),  // SW
            intArrayOf(39, 29, 71, 51)  // SE
        )
        val rooms = ArrayList<Room>()
        var idx = 0
        for (q in quads) {
            val um = (q[0] + q[2]) / 2
            val vm = (q[1] + q[3]) / 2
            val rects = arrayOf(
                intArrayOf(q[0], q[1], um, vm),
                intArrayOf(um + 1, q[1], q[2], vm),
                intArrayOf(q[0], vm + 1, um, q[3]),
                intArrayOf(um + 1, vm + 1, q[2], q[3])
            )
            for (r in rects) {
                rooms.add(
                    Room(
                        names[idx], floor,
                        r[0], r[1], r[2], r[3], kinds[idx]
                    )
                )
                idx++
            }
        }
        return rooms
    }

    private fun buildPlan(variant: Int): Plan {
        val plan = Plan(variant)
        // Variant merges: pairs of adjacent room indices
        // (per floor list) whose shared partition is dropped,
        // making a few double-size rooms. Stair/secret/
        // treasury rooms never merge.
        val merges = when (variant) {
            0 -> listOf(4 to 5, 8 to 9)
            1 -> listOf(1 to 2, 12 to 13, 5 to 6)
            else -> listOf(6 to 7, 9 to 10, 13 to 14)
        }
        for (floor in 0..3) {
            val rooms = quadrantRooms(floor)
            val mergedAway = HashSet<Int>()
            val mergedRect = HashMap<Int, Room>()
            for ((a, b) in merges) {
                val ra = rooms[a]
                val rb = rooms[b]
                if (ra.kind == K_STAIR || rb.kind == K_STAIR ||
                    ra.kind == K_SECRET || rb.kind == K_SECRET ||
                    ra.kind == K_TREASURY ||
                    rb.kind == K_TREASURY
                ) {
                    continue
                }
                mergedAway.add(b)
                mergedRect[a] = Room(
                    ra.name, floor,
                    minOf(ra.u0, rb.u0), minOf(ra.v0, rb.v0),
                    maxOf(ra.u1, rb.u1), maxOf(ra.v1, rb.v1),
                    ra.kind
                )
            }
            val floorRooms = ArrayList<Room>()
            // Room scan hoist (v6.278.0): count
            // once, no indices range.
            val roomCount = rooms.size
            var i = -1
            while (++i < roomCount) {
                if (i in mergedAway) continue
                floorRooms.add(mergedRect[i] ?: rooms[i])
            }
            plan.rooms.addAll(floorRooms)
            buildFloor(plan, floor, floorRooms)
        }
        assignChests(plan, variant)
        assignGuards(plan)
        // Tower top chest (grand tier) + torch ring.
        plan.chests.add(ChestSpot(64, 8, 34, 3))
        for ((u, v) in listOf(
            58 to 2, 70 to 2, 58 to 14, 70 to 14, 64 to 2, 64 to 14
        )) {
            plan.lights.add(intArrayOf(u, v, 35))
        }
        for (chest in plan.chests) {
            plan.chestCells.add(
                (chest.dy + 16) * W * D + chest.v * W + chest.u
            )
        }
        // Count stamped blocks for the performance budget.
        var count = 0
        for (v in -2..D + 2) {
            for (u in -2..W + 2) {
                for (dy in -8..TOWER_HEIGHT + 4) {
                    val b = blockAt(plan, u, v, dy)
                    if (b != LEAVE && b != Blocks.AIR) count++
                }
            }
        }
        plan.blockCount = count
        return plan
    }

    private fun buildFloor(
        plan: Plan, floor: Int, rooms: List<Room>
    ) {
        val walls = plan.walls[floor]
        val doors = plan.doors[floor]
        // Partition walls: every cell on a room border that
        // is not the perimeter. Corridor cells stay open.
        for (room in rooms) {
            for (u in room.u0..room.u1) {
                for (v in intArrayOf(room.v0, room.v1)) {
                    if ((u >= 1 && u < W - 1) && (v >= 1 && v < D - 1)) {
                        walls[v * W + u] = true
                    }
                }
            }
            for (v in room.v0..room.v1) {
                for (u in intArrayOf(room.u0, room.u1)) {
                    if ((u >= 1 && u < W - 1) && (v >= 1 && v < D - 1)) {
                        walls[v * W + u] = true
                    }
                }
            }
        }
        // Corridor spine stays clear of partition walls.
        for (v in 1 until D - 1) {
            for (u in 34..38) {
                if (v < 24 || v > 28) walls[v * W + u] = false
            }
        }
        for (u in 1 until W - 1) {
            for (v in 24..28) walls[v * W + u] = false
        }
        // One door per room on the border facing the
        // corridor cross (secret rooms get a bookshelf door).
        for (room in rooms) {
            val cu = (room.u0 + room.u1) / 2
            val cv = (room.v0 + room.v1) / 2
            val secret = room.kind == K_SECRET
            if (abs(cu - 36) >= abs(cv - 26)) {
                val u = if (cu < 36) room.u1 else room.u0
                val v = cv.coerceIn(room.v0 + 2, room.v1 - 2)
                doors[v * W + u] = if (secret) 3 else 1
                walls[v * W + u] = true
            } else {
                val v = if (cv < 26) room.v1 else room.v0
                val u = cu.coerceIn(room.u0 + 2, room.u1 - 2)
                doors[v * W + u] = if (secret) 3 else 2
                walls[v * W + u] = true
            }
        }
        furnish(plan, floor, rooms)
        // Corridor lanterns every 8 cells on both spines.
        val slab = FLOOR_SLAB[floor]
        for (v in 4 until D - 2 step 12) {
            plan.lights.add(intArrayOf(36, v, slab + 6))
        }
        for (u in 4 until W - 2 step 12) {
            if ((u >= 32 && u <= 40)) continue
            plan.lights.add(intArrayOf(u, 26, slab + 6))
        }
    }

    private fun furnish(
        plan: Plan, floor: Int, rooms: List<Room>
    ) {
        val low = plan.furnitureLow[floor]
        val high = plan.furnitureHigh[floor]
        val slab = FLOOR_SLAB[floor]
        fun put(u: Int, v: Int, b: Int, upper: Boolean = false) {
            if (u < 1 || u >= W - 1 || v < 1 || v >= D - 1) return
            val i = v * W + u
            if (plan.walls[floor][i]) return
            if (upper) high[i] = b else low[i] = b
        }
        for ((index, room) in rooms.withIndex()) {
            val x0 = room.u0 + 2
            val z0 = room.v0 + 2
            val x1 = room.u1 - 2
            val z1 = room.v1 - 2
            val cu = (room.u0 + room.u1) / 2
            val cv = (room.v0 + room.v1) / 2
            // One torch per room, on the floor by a corner.
            put(x0, z0, Blocks.TORCH)
            plan.lights.add(intArrayOf(x0, z0, slab + 1))
            when (room.kind) {
                K_BEDROOM, K_MASTER -> {
                    put(x1, z0, Blocks.bedFootId(0))
                    put(x1, z0 + 1, Blocks.bedHeadId(0))
                    if (room.kind == K_MASTER) {
                        put(x1 - 2, z0, Blocks.bedFootId(0))
                        put(x1 - 2, z0 + 1, Blocks.bedHeadId(0))
                    }
                    put(cu, cv, Building.placedId(Items.TABLE, 0))
                    put(cu - 1, cv, Building.placedId(Items.CHAIR, 1))
                    put(x0, z1, Building.placedId(Items.CABINET, 0))
                }
                K_LIBRARY, K_STUDY -> {
                    for (u in x0..x1 step 1) {
                        if (u % 2 == 0) {
                            put(
                                u, z0,
                                Building.placedId(Items.BOOKSHELF, 0)
                            )
                            put(
                                u, z0,
                                Building.placedId(Items.BOOKSHELF, 0),
                                upper = true
                            )
                        }
                    }
                    put(cu, cv, Building.placedId(Items.TABLE, 0))
                    put(cu + 1, cv, Building.placedId(Items.CHAIR, 3))
                    put(x1, z1, Blocks.TORCH)
                    plan.lights.add(intArrayOf(x1, z1, slab + 1))
                }
                K_KITCHEN -> {
                    put(x0 + 1, z0, Blocks.CAMPFIRE)
                    put(x0 + 3, z0, Blocks.CAMPFIRE)
                    plan.lights.add(intArrayOf(x0 + 1, z0, slab + 1))
                    put(cu, cv, Building.placedId(Items.TABLE, 0))
                    put(cu, cv + 2, Building.placedId(Items.BENCH, 1))
                    put(x1, z1, Building.placedId(Items.CABINET, 2))
                }
                K_HALL, K_DINING -> {
                    for (u in cu - 4..cu + 4 step 2) {
                        put(u, cv, Building.placedId(Items.TABLE, 0))
                        put(
                            u, cv - 2,
                            Building.placedId(Items.BENCH, 1)
                        )
                        put(
                            u, cv + 2,
                            Building.placedId(Items.BENCH, 1)
                        )
                    }
                    put(x0, z1, Blocks.CAMPFIRE)
                    plan.lights.add(intArrayOf(x0, z1, slab + 1))
                    put(x1, z0, Building.placedId(Items.FRAME, 0))
                }
                K_GUARD -> {
                    put(x1, z0, Blocks.bedFootId(0))
                    put(x1, z0 + 1, Blocks.bedHeadId(0))
                    put(cu, cv, Building.placedId(Items.TABLE, 0))
                    put(x0, z1, Blocks.CAMPFIRE)
                    plan.lights.add(intArrayOf(x0, z1, slab + 1))
                }
                K_STORAGE, K_CELLAR -> {
                    put(x1, z0, Building.placedId(Items.CABINET, 0))
                    put(x1, z0 + 2, Building.placedId(Items.CABINET, 0))
                    put(x0, z1, Blocks.PLANKS)
                    put(x0, z1, Blocks.PLANKS, upper = true)
                    if (room.kind == K_CELLAR) {
                        put(cu, cv, Blocks.CAMPFIRE)
                    }
                }
                K_GREENHOUSE -> {
                    for (u in x0..x1 step 3) {
                        for (v in z0..z1 step 3) {
                            put(
                                u, v,
                                if ((u + v) % 2 == 0) {
                                    Blocks.FLOWER
                                } else {
                                    Blocks.BERRY_BUSH
                                }
                            )
                        }
                    }
                    put(cu, cv, Blocks.WATER)
                }
                K_WELL -> {
                    for (du in -1..1) {
                        for (dv in -1..1) {
                            put(
                                cu + du, cv + dv,
                                if (du == 0 && dv == 0) {
                                    Blocks.WATER
                                } else {
                                    Blocks.STONE_BRICK
                                }
                            )
                        }
                    }
                }
                K_BATH -> {
                    for (du in -2..2) {
                        for (dv in -1..1) {
                            put(
                                cu + du, cv + dv,
                                if (abs(du) == 2 || abs(dv) == 1) {
                                    Blocks.STONE_BRICK
                                } else {
                                    Blocks.WATER
                                }
                            )
                        }
                    }
                }
                K_SECRET, K_TREASURY -> {
                    put(cu, cv, Building.placedId(Items.TABLE, 0))
                    put(x1, z1, Blocks.TORCH)
                    plan.lights.add(intArrayOf(x1, z1, slab + 1))
                    put(
                        x0, z1,
                        Building.placedId(Items.DISPLAY_CABINET, 0)
                    )
                }
                K_STAIR -> {
                    put(x1, z1, Blocks.TORCH)
                    plan.lights.add(intArrayOf(x1, z1, slab + 1))
                }
                else -> {
                    put(cu, cv, Building.placedId(Items.TABLE, 0))
                }
            }
            // Deterministic extra lantern in larger rooms.
            if ((index + floor) % 3 == 0) {
                // Decorative lantern; not a structure-light
                // spot (the room torch already lights it).
                put(x1, z0, Building.placedId(Items.LANTERN, 0))
            }
        }
    }

    private fun assignChests(plan: Plan, variant: Int) {
        // Candidates in priority order: grand tier first
        // (secret rooms, treasury, tower added later), then
        // rare, then common. Total 20/22/24 by variant,
        // inside the 18..26 design band.
        val target = 20 + variant * 2
        val grand = ArrayList<ChestSpot>()
        val rare = ArrayList<ChestSpot>()
        val common = ArrayList<ChestSpot>()
        for (room in plan.rooms) {
            val slab = FLOOR_SLAB[room.floor]
            val x0 = room.u0 + 2
            val z0 = room.v0 + 2
            val x1 = room.u1 - 2
            val z1 = room.v1 - 2
            when (room.kind) {
                K_SECRET, K_TREASURY -> {
                    grand.add(ChestSpot(x0 + 1, z1, slab + 1, 3))
                    grand.add(ChestSpot(x1 - 1, z1, slab + 1, 3))
                }
                K_MASTER -> {
                    rare.add(ChestSpot(x0 + 1, z1, slab + 1, 2))
                    rare.add(ChestSpot(x1 - 1, z1, slab + 1, 2))
                }
                K_LIBRARY, K_STUDY -> {
                    rare.add(ChestSpot(x1 - 1, z1, slab + 1, 2))
                }
                K_BEDROOM -> {
                    if ((room.u0 + room.v0) % 2 == 0) {
                        common.add(
                            ChestSpot(x0 + 1, z1, slab + 1, 1)
                        )
                    } else {
                        rare.add(ChestSpot(x0 + 1, z1, slab + 1, 2))
                    }
                }
                K_KITCHEN, K_STORAGE, K_CELLAR, K_GUARD,
                K_HALL, K_DINING -> {
                    common.add(ChestSpot(x1, z1 - 1, slab + 1, 1))
                    if (room.kind == K_STORAGE &&
                        room.floor == 0
                    ) {
                        common.add(
                            ChestSpot(x0 + 1, z1, slab + 1, 1)
                        )
                    }
                }
                else -> Unit
            }
        }
        // Dedupe by cell (v1.86.0): merged rooms can
        // nominate the same corner twice, which made
        // the plan claim one more chest than stamps.
        val seen = HashSet<Long>()
        val ordered = (grand + rare + common).filter {
            seen.add(
                (it.u.toLong() shl 42) or
                    (it.v.toLong() shl 21) or
                    (it.dy + 16).toLong()
            )
        }
        // Tower chest is added by the caller; keep room for it.
        plan.chests.addAll(ordered.take(target - 1))
    }

    private fun assignGuards(plan: Plan) {
        // Twelve anchors spread over the floors: corridor
        // crossings and guard rooms. Count is inside the
        // 8..14 design band and inside the monster cap.
        val spots = listOf(
            intArrayOf(36, 26, FLOOR_SLAB[0] + 1),
            intArrayOf(10, 26, FLOOR_SLAB[0] + 1),
            intArrayOf(36, 26, FLOOR_SLAB[1] + 1),
            intArrayOf(62, 26, FLOOR_SLAB[1] + 1),
            intArrayOf(10, 26, FLOOR_SLAB[1] + 1),
            intArrayOf(36, 10, FLOOR_SLAB[1] + 1),
            intArrayOf(36, 26, FLOOR_SLAB[2] + 1),
            intArrayOf(62, 42, FLOOR_SLAB[2] + 1),
            intArrayOf(10, 42, FLOOR_SLAB[2] + 1),
            intArrayOf(36, 26, FLOOR_SLAB[3] + 1),
            intArrayOf(62, 10, FLOOR_SLAB[3] + 1),
            intArrayOf(62, 8, 34)
        )
        plan.guards.addAll(spots)
    }

    /** True for the two stacked stair rooms (NW and SE). */
    // Bounds hoist (v6.340.0): direct comparisons.
    private inline fun inStairRun(u: Int, v: Int): Int {
        // Returns step index 0..7 or -1. NW stair climbs
        // east along v 2..3; SE stair climbs west along
        // v 49..50. Both stack identically on every floor.
        if ((v >= 2 && v <= 3) && (u >= 2 && u <= 9)) return u - 2
        if ((v >= 49 && v <= 50) && (u >= 63 && u <= 70)) return 70 - u
        return -1
    }

    private inline fun inStairOpening(u: Int, v: Int): Boolean =
        ((v >= 2 && v <= 3) && (u >= 2 && u <= 13)) || ((v >= 49 && v <= 50) && (u >= 59 && u <= 70))

    private inline fun isTower(u: Int, v: Int): Boolean =
        (u >= 57 && u <= 71) && (v >= 1 && v <= 15)

    /**
     * Block at local (u, v, dy), or [LEAVE] outside the
     * structure's claim. Interior and above-roof cells
     * return AIR so trees and hillsides are cleared.
     */
    fun blockAt(plan: Plan, u: Int, v: Int, dy: Int): Int {
        // Porch (south, v 53..56) and balcony (v 53..55).
        if ((v >= 53 && v <= 56) && (u >= 28 && u <= 44)) {
            return porchBalcony(u, v, dy)
        }
        // Roof eaves overhang.
        if (dy == ROOF_DY && (v == -1 || v == D) &&
            (u >= -1 && u <= W)
        ) {
            return Building.placedId(Items.ROOF_TILE, 0)
        }
        if (u < 0 || u >= W || v < 0 || v >= D) return LEAVE
        if (dy < -8) return LEAVE
        if (dy == -8) return Blocks.STONE_BRICK
        if (dy > TOWER_HEIGHT + 4) return LEAVE
        if (dy >= TOWER_HEIGHT) return Blocks.AIR
        // Tower above the main roof.
        if (dy >= ROOF_DY && isTower(u, v)) {
            return towerBlock(u, v, dy)
        }
        if (dy >= ROOF_DY) return roofBlock(plan, u, v, dy)
        // Floors.
        for (floor in 0..3) {
            val slab = FLOOR_SLAB[floor]
            if (dy == slab) {
                if (floor > 0 && inStairOpening(u, v)) {
                    return Blocks.AIR
                }
                if (floor == 3 && isTower(u, v) &&
                    u == 58 && (v >= 6 && v <= 13)
                ) {
                    return Blocks.AIR
                }
                return when (floor) {
                    0 -> Blocks.STONE_BRICK
                    1 -> if ((u >= 34 && u <= 38) || (v >= 24 && v <= 28)) {
                        Blocks.STONE_BRICK
                    } else {
                        Blocks.PLANKS
                    }
                    else -> Blocks.PLANKS
                }
            }
            if ((dy >= slab + 1 && dy <= slab + 7)) {
                return floorBlock(plan, floor, u, v, dy - slab)
            }
        }
        return Blocks.AIR
    }

    private fun floorBlock(
        plan: Plan, floor: Int, u: Int, v: Int, rel: Int
    ): Int {
        val slab = FLOOR_SLAB[floor]
        // Stair steps (also the way down to the basement).
        val step = inStairRun(u, v)
        if (step >= 0 && floor < 3) {
            // Seven steps; the eighth position is the
            // landing at the next floor's slab level.
            if (step == 7) return Blocks.AIR
            val stepTop = step + 1
            if (rel == stepTop) {
                return Blocks.stairsId(
                    floor == 0,
                    if (v <= 3) 1 else 3
                )
            }
            if (rel < stepTop) return Blocks.STONE_BRICK
            return Blocks.AIR
        }
        // Tower stair from the third floor.
        if (floor == 3 && isTower(u, v)) {
            if (u == 58 && (v >= 6 && v <= 13)) {
                val s = 13 - v
                if (rel == s + 1) return Blocks.stairsId(false, 2)
                if (rel < s + 1) return Blocks.PLANKS
                return Blocks.AIR
            }
        }
        // Entrance: three-wide, four-high south doorway.
        if (floor == 1 && v == D - 1 && (u >= 35 && u <= 37) && rel <= 4) {
            return if (u == 36 && rel <= 2) {
                Blocks.doorId(false, rel == 2, 0)
            } else {
                Blocks.AIR
            }
        }
        // Balcony door on the third floor south wall.
        if (floor == 3 && v == D - 1 && u == 36 && rel <= 3) {
            return if (rel <= 2) {
                Blocks.doorId(false, rel == 2, 0)
            } else {
                Blocks.AIR
            }
        }
        val perimeter = u == 0 || u == W - 1 ||
            v == 0 || v == D - 1
        if (perimeter) {
            return perimeterBlock(floor, u, v, rel)
        }
        val i = v * W + u
        val door = plan.doors[floor][i].toInt()
        if (door != 0 && rel <= 3) {
            return when {
                door == 3 ->
                    Building.placedId(Items.BOOKSHELF, 0)
                rel == 3 -> Blocks.AIR
                door == 1 -> Blocks.doorId(false, rel == 2, 1)
                else -> Blocks.doorId(false, rel == 2, 0)
            }
        }
        if (plan.walls[floor][i]) {
            return if (floor == 0) {
                Blocks.STONE_BRICK
            } else if ((u + v) % 9 == 0) {
                Blocks.LOG
            } else {
                Blocks.PLANKS
            }
        }
        // Corridor carpet runner + hanging lanterns.
        if (rel == 1 && (u == 36 || v == 26)) {
            return Building.placedId(
                if (plan.variant == 1) {
                    Items.CARPET_BLUE
                } else {
                    Items.CARPET_RED
                }, 0
            )
        }
        if (rel == 6 &&
            ((u == 36 && v % 12 == 4) ||
                (v == 26 && u % 12 == 4 && (u < 32 || u > 40)))
        ) {
            return Building.placedId(Items.LANTERN, 0)
        }
        // Furniture.
        if (rel == 1) {
            val b = plan.furnitureLow[floor][i]
            if (b != 0) return b
        }
        if (rel == 2) {
            val b = plan.furnitureHigh[floor][i]
            if (b != 0) return b
        }
        // Chest spots sit on the floor.
        if (rel == 1 && plan.chestCells.contains(
                (slab + 17) * W * D + v * W + u
            )
        ) {
            return Blocks.CHEST
        }
        return Blocks.AIR
    }

    private fun perimeterBlock(
        floor: Int, u: Int, v: Int, rel: Int
    ): Int {
        val corner = (u == 0 || u == W - 1) &&
            (v == 0 || v == D - 1)
        if (corner) return Blocks.LOG
        // Bounds hoist (v6.344.0): direct comparisons.
        // Windows: three high on above-ground floors,
        // a slit in the basement.
        val along = if (v == 0 || v == D - 1) u else v
        if (floor == 0) {
            if (rel == 6 && along % 8 == 4) return Blocks.GLASS
            return Blocks.STONE_BRICK
        }
        if ((rel >= 3 && rel <= 5) && along % 6 == 3) {
            return if (floor == 1 && v == D - 1 &&
                (u >= 30 && u <= 42)
            ) {
                Blocks.GLASS
            } else {
                Building.placedId(
                    Items.WINDOW,
                    if (v == 0 || v == D - 1) 0 else 1
                )
            }
        }
        // Timber pillars every six cells.
        if (along % 6 == 0) return Blocks.LOG
        return when {
            floor == 1 && rel <= 2 -> Blocks.STONE_BRICK
            floor == 2 -> Blocks.WOOL
            else -> Blocks.PLANKS
        }
    }

    private fun roofBlock(
        plan: Plan, u: Int, v: Int, dy: Int
    ): Int {
        // Chimneys.
        if ((u == 18 || u == 54) && v == 26) {
            return when {
                (dy >= 30 && dy <= 36) ->
                    Building.placedId(Items.CHIMNEY_BRICK, 0)
                dy == 37 -> Blocks.STONE_SLAB
                else -> Blocks.AIR
            }
        }
        val roofY = ROOF_DY + (26 - abs(v - 26)) / 3
        if (dy == roofY) {
            return Building.placedId(Items.ROOF_TILE, 0)
        }
        if (dy == MAIN_HEIGHT - 1 && v == 26) {
            return Building.placedId(Items.BEAM, 1)
        }
        // Gable ends.
        if ((u == 0 || u == W - 1) && dy < roofY) {
            if (v == 26 && dy == 28) return Blocks.GLASS
            return Blocks.PLANKS
        }
        return Blocks.AIR
    }

    private fun towerBlock(u: Int, v: Int, dy: Int): Int {
        val wall = u == 57 || u == 71 || v == 1 || v == 15
        // Stair up the east wall to the top platform.
        if (u == 70 && (v >= 6 && v <= 13) && (dy >= ROOF_DY && dy <= 32)) {
            val s = v - 6
            val stepDy = ROOF_DY + 1 + s
            return when {
                dy == stepDy -> Blocks.stairsId(false, 0)
                dy < stepDy -> Blocks.PLANKS
                else -> Blocks.AIR
            }
        }
        if (dy == 33) {
            // Top platform (stair arrives through the gap).
            return if (u == 70 && (v >= 12 && v <= 13)) {
                Blocks.AIR
            } else {
                Blocks.PLANKS
            }
        }
        if (dy == 34) {
            if (u == 64 && v == 8) return Blocks.CHEST
            if (wall) {
                return Building.placedId(Items.BALUSTRADE, 0)
            }
            if ((u == 58 || u == 70) && (v == 2 || v == 14)) {
                return Blocks.TORCH
            }
            return Blocks.AIR
        }
        if ((dy >= 35 && dy <= 38)) {
            // Corner pillars carry the spire roof.
            val pillar = (u == 57 || u == 71) &&
                (v == 1 || v == 15)
            if (pillar) return Blocks.LOG
            if (dy == 35 && wall &&
                (u == 64 || v == 8)
            ) {
                return Building.placedId(Items.LANTERN, 0)
            }
            return Blocks.AIR
        }
        if ((dy >= 39 && dy < TOWER_HEIGHT)) {
            // Pyramid spire shrinking to the finial.
            val inset = dy - 39
            val inSpire = (u >= 57 + inset && u <= 71 - inset) &&
                (v >= 1 + inset && v <= 15 - inset)
            val edge = u == 57 + inset || u == 71 - inset ||
                v == 1 + inset || v == 15 - inset
            return if (inSpire && edge) {
                Building.placedId(Items.ROOF_TILE, 0)
            } else if (dy == TOWER_HEIGHT - 1 &&
                u == 64 && v == 8
            ) {
                Building.placedId(Items.LANTERN, 0)
            } else {
                Blocks.AIR
            }
        }
        // Tower shaft walls with windows.
        if (wall) {
            val along = if (v == 1 || v == 15) u else v
            if ((dy >= 27 && dy <= 29) && along % 4 == 2) {
                return Building.placedId(
                    Items.WINDOW,
                    if (v == 1 || v == 15) 0 else 1
                )
            }
            return if ((u == 57 || u == 71) &&
                (v == 1 || v == 15)
            ) {
                Blocks.LOG
            } else {
                Blocks.PLANKS
            }
        }
        if (dy == ROOF_DY) {
            // Tower floor at roof level, gap for the stair
            // arriving from the third floor.
            return if (u == 58 && (v >= 6 && v <= 7)) {
                Blocks.AIR
            } else {
                Blocks.PLANKS
            }
        }
        return Blocks.AIR
    }

    private fun porchBalcony(u: Int, v: Int, dy: Int): Int {
        // Balcony slab + railing on the third floor.
        if (dy == 16 && (v >= 53 && v <= 55) && (u >= 28 && u <= 44)) {
            return Blocks.PLANKS
        }
        if (dy == 17 && (v >= 53 && v <= 55) && (u >= 28 && u <= 44)) {
            val edge = v == 55 || u == 28 || u == 44
            return if (edge) {
                Building.placedId(Items.BALUSTRADE, 0)
            } else {
                Blocks.AIR
            }
        }
        if ((dy >= 18 && dy <= 23) && (v >= 53 && v <= 55) && (u >= 28 && u <= 44)) {
            return Blocks.AIR
        }
        // Porch: steps, canopy, columns, lanterns.
        if ((u >= 32 && u <= 40) && (v >= 53 && v <= 56)) {
            return when {
                dy == 5 && v <= 55 ->
                    Blocks.SLAB
                (u == 32 || u == 40) && v == 55 &&
                    (dy >= 1 && dy <= 4) -> Blocks.LOG
                (u == 33 || u == 39) && v == 53 &&
                    dy == 3 ->
                    Building.placedId(Items.LANTERN, 0)
                dy == 0 && v == 53 -> Blocks.STONE_BRICK
                dy == -1 && (v >= 53 && v <= 54) -> Blocks.STONE_BRICK
                dy == -2 && (v >= 53 && v <= 55) -> Blocks.STONE_BRICK
                (dy >= 1 && dy <= 4) -> Blocks.AIR
                else -> LEAVE
            }
        }
        // Balcony support pillars.
        if ((u == 28 || u == 44) && v == 55 && (dy >= 0 && dy <= 15)) {
            return Blocks.LOG
        }
        return LEAVE
    }

    /**
     * Rotate local (u, v) to a world offset from the
     * mansion centre for facing 0..3 (0 = entrance south).
     */
    inline fun localToOffset(u: Int, v: Int, facing: Int): IntArray {
        val du = u - W / 2
        val dv = v - D / 2
        return when (facing and 3) {
            0 -> intArrayOf(du, dv)
            1 -> intArrayOf(dv, -du)
            2 -> intArrayOf(-du, -dv)
            else -> intArrayOf(-dv, du)
        }
    }

    /** Inverse of [localToOffset] for a world offset. */
    inline fun offsetToLocal(dx: Int, dz: Int, facing: Int): IntArray {
        val (du, dv) = when (facing and 3) {
            0 -> dx to dz
            1 -> -dz to dx
            2 -> -dx to -dz
            else -> dz to -dx
        }
        return intArrayOf(du + W / 2, dv + D / 2)
    }
}

/**
 * Persisted mansion state (v1.86.0): visited mansion
 * centres (first-entry toast fires once) and killed guard
 * anchor masks, encoded "cx,cz:mask;..." with mask bit i
 * = guard i killed. Bounded: at most [MAX_ENTRIES]
 * mansions are remembered, oldest dropped.
 */
object MansionState {
    const val MAX_ENTRIES = 64

    fun encode(entries: Map<Long, Int>): String {
        // Latest MAX_ENTRIES only (v6.108.0): guard
        // kills inserted without trimming, so encode
        // grew unbounded while decode kept 64.
        val skip = (entries.size - MAX_ENTRIES)
            .coerceAtLeast(0)
        val sb = StringBuilder()
        for ((key, mask) in entries.entries.drop(skip)) {
            if (sb.isNotEmpty()) sb.append(';')
            sb.append((key shr 32).toInt()).append(',')
                .append(key.toInt()).append(':').append(mask)
        }
        return sb.toString()
    }

    fun decode(text: String): LinkedHashMap<Long, Int> {
        val out = LinkedHashMap<Long, Int>()
        if (text.isEmpty()) return out
        // Scalar segments (v6.450.0): indexOf scan,
        // no split lists; format/bounds unchanged.
        // Int range parse (v6.468.0): no substring.
        var segStart = 0
        while (true) {
            val semi = text.indexOf(';', segStart)
            val segEnd = if (semi < 0) text.length else semi
            val colon = text.indexOf(':', segStart)
            val comma = text.indexOf(',', segStart)
            val comma2 = if (comma < 0 || comma >= colon) -1
                else text.indexOf(',', comma + 1)
            if (colon > segStart && colon < segEnd &&
                comma > segStart && comma < colon &&
                !(comma2 >= segStart && comma2 < colon)
            ) {
                val cx = Inventory.parseIntRange(
                    text, segStart, comma)
                val cz = Inventory.parseIntRange(
                    text, comma + 1, colon)
                val rawMask = Inventory.parseIntRange(
                    text, colon + 1, segEnd)
                // Mask/coordinate bounds (v6.162.0).
                if (cx != null && cz != null &&
                    rawMask != null && rawMask >= 0 &&
                    cx >= -20_000_000 && cx <= 20_000_000 &&
                    cz >= -20_000_000 && cz <= 20_000_000
                ) {
                    val mask = rawMask and 0x30FFF
                    if (mask != 0) {
                        // Duplicate keys move to the tail
                        // (v6.121.0).
                        val k = key(cx, cz)
                        out.remove(k)
                        out[k] = mask
                        if (out.size > MAX_ENTRIES) {
                            out.remove(out.keys.first())
                        }
                    }
                }
            }
            if (semi < 0) break
            segStart = semi + 1
        }
        return out
    }
    /**
     * Record/refresh one entry as most-recent
     * (v6.121.0): revisiting a manor or killing
     * its guard used to leave the entry in its
     * old slot, so a frequently visited manor
     * was evicted as "oldest" at the 64 cap and
     * its killed guards respawned. Caller holds
     * the mansion lock.
     */
    fun touch(
        entries: LinkedHashMap<Long, Int>,
        key: Long, mask: Int
    ) {
        entries.remove(key)
        entries[key] = mask
        while (entries.size > MAX_ENTRIES) {
            entries.remove(entries.keys.first())
        }
    }

    inline fun key(cx: Int, cz: Int): Long =
        (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)
}

/**
 * Watchtower (v4.2.0, generator v16 new saves only): a
 * 9x9 stone tower about 21 blocks tall with a spiral
 * stair up the inner wall to a parapet platform, a lit
 * signal lamp and one loot chest. Pure geometry like
 * [Mansion]: [blockAt] answers every local cell so the
 * stamp is identical from every chunk side and unit
 * tests can walk the stair. Local u/v are centred
 * (-4..4), dy is above the floor slab (dy 0); the door
 * is on the +v side before facing rotation.
 */
object Watchtower {
    const val REGION = 384
    const val RADIUS = 4
    const val PLATFORM_DY = 19
    const val TOP_DY = 21
    const val CHEST_U = 2
    const val CHEST_V = -2
    const val CHEST_DY = 20

    /** Guard anchors (u, v, dy): door yard + platform. */
    val GUARDS = listOf(
        intArrayOf(0, 6, 1),
        intArrayOf(-2, 2, 20)
    )

    /** Light spots (u, v, dy): lamp + corner torches. */
    val LIGHTS = listOf(
        intArrayOf(0, 0, 20),
        intArrayOf(-4, -4, 21), intArrayOf(4, -4, 21),
        intArrayOf(-4, 4, 21), intArrayOf(4, 4, 21)
    )

    /**
     * Inner stair ring (max(|u|,|v|) == 3) in climbing
     * order from beside the door; step i is a solid block
     * at dy 1+i for i in 0..17, then the platform.
     */
    val STAIR_RING: List<IntArray> = run {
        val ring = ArrayList<IntArray>()
        for (u in 1..3) ring.add(intArrayOf(u, 3))
        for (v in 2 downTo -3) ring.add(intArrayOf(3, v))
        for (u in 2 downTo -3) ring.add(intArrayOf(u, -3))
        for (v in -2..2) ring.add(intArrayOf(-3, v))
        for (u in -3..0) ring.add(intArrayOf(u, 3))
        ring
    }

    /** Stair step index of a local cell, or -1. */
    fun stairIndex(u: Int, v: Int): Int {
        for ((i, cell) in STAIR_RING.withIndex()) {
            if (cell[0] == u && cell[1] == v) return i
        }
        return -1
    }

    private fun wallBlock(variant: Int): Int = when (variant) {
        1 -> Blocks.BRICK
        2 -> Blocks.SANDSTONE
        else -> Blocks.STONE_BRICK
    }

    /**
     * Block at local (u, v, dy), or [Mansion.LEAVE] when
     * the tower does not claim the cell. Inside the
     * footprint every cell is claimed (air included) so
     * trees and terrain never poke through the shaft.
     */
    fun blockAt(u: Int, v: Int, dy: Int, variant: Int): Int {
        val ring = maxOf(kotlin.math.abs(u), kotlin.math.abs(v))
        // Door yard apron + path.
        if (dy == 0 && (ring == 5 ||
                ((v >= 5 && v <= 6) && (u >= -1 && u <= 1)))
        ) {
            return Blocks.GRAVEL
        }
        if (ring > RADIUS || dy < 0 || dy > TOP_DY) {
            return Mansion.LEAVE
        }
        val wall = wallBlock(variant)
        return when {
            dy == 0 -> wall
            dy == PLATFORM_DY -> {
                // Stair holes so the last steps have headroom.
                val idx = stairIndex(u, v)
                if (idx == 16 || idx == 17) Blocks.AIR else wall
            }
            dy == 20 -> when {
                ring == RADIUS ->
                    if (kotlin.math.abs(u) == RADIUS &&
                        kotlin.math.abs(v) == RADIUS
                    ) {
                        wall
                    } else {
                        Blocks.STONE_WALL
                    }
                u == CHEST_U && v == CHEST_V -> Blocks.CHEST
                u == 0 && v == 0 -> Blocks.SIGNAL_LAMP_ON
                else -> Blocks.AIR
            }
            dy == TOP_DY ->
                if (kotlin.math.abs(u) == RADIUS &&
                    kotlin.math.abs(v) == RADIUS
                ) {
                    Blocks.TORCH
                } else {
                    Blocks.AIR
                }
            ring == RADIUS -> when {
                // Door opening on the +v side.
                v == RADIUS && u == 0 && dy <= 2 -> Blocks.AIR
                // Glass window slits on every side centre.
                (u == 0 || v == 0) &&
                    (dy == 5 || dy == 11 || dy == 17) ->
                    Blocks.GLASS
                kotlin.math.abs(u) == RADIUS &&
                    kotlin.math.abs(v) == RADIUS ->
                    Blocks.STONE
                else -> wall
            }
            else -> {
                val idx = stairIndex(u, v)
                if ((idx >= 0 && idx <= 17) && dy == 1 + idx) {
                    Blocks.STONE_BRICK
                } else {
                    Blocks.AIR
                }
            }
        }
    }

    /** Rotate centred local (u, v) to a world offset. */
    inline fun localToOffset(
        u: Int, v: Int, facing: Int
    ): IntArray = when (facing and 3) {
        0 -> intArrayOf(u, v)
        1 -> intArrayOf(v, -u)
        2 -> intArrayOf(-u, -v)
        else -> intArrayOf(-v, u)
    }

    /** Inverse of [localToOffset]. */
    inline fun offsetToLocal(
        dx: Int, dz: Int, facing: Int
    ): IntArray = when (facing and 3) {
        0 -> intArrayOf(dx, dz)
        1 -> intArrayOf(-dz, dx)
        2 -> intArrayOf(-dx, -dz)
        else -> intArrayOf(dz, -dx)
    }
}


/**
 * Expedition sites (v4.3.0, generator v17 new saves
 * only): seven discoverable places from the candidate
 * pool -- abandoned mine, underwater ruins, crystal
 * cave, underground river, hot spring, salt lake and
 * flower terraces. Pure geometry like [Watchtower]:
 * [blockAt] answers every claimed local cell (u/v
 * centred, dy above the surface slab dy 0, negative
 * underground) so stamps agree across chunk borders
 * and unit tests can walk the stairs. The kind is
 * chosen by terrain in World; each site has one themed
 * chest and structure lights.
 */
object ExpeditionSites {
    const val REGION = 288
    const val MINE = 0
    const val RUINS = 1
    const val CRYSTAL = 2
    const val RIVER = 3
    const val SPRING = 4
    const val SALT = 5
    const val TERRACE = 6
    const val KIND_COUNT = 7

    val NAMES = listOf(
        "废弃矿洞", "水下遗迹", "晶洞", "地下河",
        "温泉", "盐湖", "花海梯田"
    )

    private val RADII = intArrayOf(14, 11, 13, 14, 10, 13, 13)
    private val DY_MIN = intArrayOf(-15, 0, -19, -17, -2, -1, -2)
    private val DY_MAX = intArrayOf(4, 7, 3, 4, 3, 2, 8)

    /** Chest cell (u, v, dy) per kind. */
    val CHESTS = listOf(
        intArrayOf(0, -11, -13),
        intArrayOf(0, 0, 1),
        intArrayOf(3, -6, -17),
        intArrayOf(8, -6, -15),
        intArrayOf(7, 5, 1),
        intArrayOf(9, 6, 1),
        intArrayOf(-8, 10, 1)
    )

    /** Structure light spots (u, v, dy) per kind. */
    val LIGHTS: List<List<IntArray>> = listOf(
        listOf(
            intArrayOf(-3, 13, 1), intArrayOf(3, 13, 1),
            intArrayOf(-2, -6, -12), intArrayOf(2, -11, -12)
        ),
        listOf(intArrayOf(0, -4, 3), intArrayOf(4, 4, 2)),
        listOf(
            intArrayOf(0, -4, -13), intArrayOf(-5, -6, -16),
            intArrayOf(2, 13, 1)
        ),
        listOf(
            intArrayOf(6, 0, -11), intArrayOf(-6, -8, -13),
            intArrayOf(9, 13, 1)
        ),
        listOf(
            intArrayOf(-7, -5, 1), intArrayOf(7, -5, 1),
            intArrayOf(5, 7, 1)
        ),
        listOf(intArrayOf(-9, 6, 1), intArrayOf(9, -6, 1)),
        listOf(
            intArrayOf(-8, -10, 6), intArrayOf(8, 10, 1),
            intArrayOf(0, 12, 1)
        )
    )

    fun radius(kind: Int): Int =
        RADII[kind.coerceIn(0, KIND_COUNT - 1)]

    fun dyMin(kind: Int): Int =
        DY_MIN[kind.coerceIn(0, KIND_COUNT - 1)]

    fun dyMax(kind: Int): Int =
        DY_MAX[kind.coerceIn(0, KIND_COUNT - 1)]

    fun name(kind: Int): String =
        NAMES[kind.coerceIn(0, KIND_COUNT - 1)]

    /** Rotate centred local (u, v) to a world offset. */
    inline fun localToOffset(
        u: Int, v: Int, facing: Int
    ): IntArray = Watchtower.localToOffset(u, v, facing)

    /** Inverse of [localToOffset]. */
    inline fun offsetToLocal(
        dx: Int, dz: Int, facing: Int
    ): IntArray = Watchtower.offsetToLocal(dx, dz, facing)

    private fun disc(u: Int, v: Int, r: Int): Boolean =
        u * u + v * v <= r * r

    /**
     * Descending stair along -v at column [u0]: floor
     * dy goes 0 at v=[vTop] down one per step to
     * [depth] (negative). Returns the block for the
     * stair shaft, or LEAVE outside it. Three wide,
     * two air cells of headroom, stone side walls with
     * log supports, plank ceiling once underground.
     */
    // Bounds hoist (v6.346.0): direct comparisons.
    private fun stairAt(
        u: Int, v: Int, dy: Int, u0: Int, vTop: Int,
        depth: Int
    ): Int {
        val steps = -depth
        if (v < vTop - steps || v > vTop) return Mansion.LEAVE
        val floor = v - vTop
        val du = u - u0
        return when {
            (du >= -1 && du <= 1) && dy == floor ->
                if ((v and 1) == 0) Blocks.PLANKS
                else Blocks.STONE
            (du >= -1 && du <= 1) && (dy >= (floor + 1) && dy <= (floor + 2)) ->
                Blocks.AIR
            (du == -2 || du == 2) &&
                (dy >= (floor + 1) && dy <= (floor + 3)) ->
                if (v % 4 == 0) Blocks.LOG else Blocks.STONE
            (du >= -2 && du <= 2) && dy == floor + 4 && floor <= -3 ->
                Blocks.PLANKS
            else -> Mansion.LEAVE
        }
    }

    private fun mineAt(
        u: Int, v: Int, dy: Int, facing: Int
    ): Int {
        // Surface apron, timber frame and torches.
        if (dy == 0 && (((v >= 13 && v <= 14) && (u >= -3 && u <= 3)) ||
                (kotlin.math.abs(u) == 3 && (v >= 10 && v <= 12)))
        ) {
            return Blocks.GRAVEL
        }
        if ((u == -2 || u == 2) && v == 12 && (dy >= 1 && dy <= 3)) {
            return Blocks.LOG
        }
        if ((u >= -2 && u <= 2) && v == 12 && dy == 4) return Blocks.LOG
        if ((u == -3 || u == 3) && v == 13 && dy == 1) {
            return Blocks.TORCH
        }
        if (u == 3 && v == 10 && dy == 1) return Blocks.CAMPFIRE
        // Cross tunnels at dy -14 floor.
        val inMain = (u >= -2 && u <= 2) && (v >= -12 && v <= -2)
        val inBranch = (u >= -10 && u <= 10) && (v >= -9 && v <= -7)
        if (inMain || inBranch) {
            val railShape = if ((facing and 1) == 0) {
                if (inMain) Rail.SHAPE_NS else Rail.SHAPE_EW
            } else {
                if (inMain) Rail.SHAPE_EW else Rail.SHAPE_NS
            }
            return when {
                dy == -14 ->
                    if ((u + v) % 3 == 0) Blocks.GRAVEL
                    else Blocks.STONE
                dy == -13 && u == 0 && v == -11 -> Blocks.CHEST
                dy == -13 && inMain && u == 0 &&
                    (v >= -10 && v <= -3) -> Rail.id(false, false, railShape)
                dy == -13 && inBranch && v == -8 &&
                    (u >= -9 && u <= 9) && !(inMain && u == 0) ->
                    Rail.id(false, false, railShape)
                dy == -12 && ((u == -2 && v == -6) ||
                    (u == 2 && v == -6) ||
                    (u == 2 && v == -11)) -> Blocks.TORCH
                (dy >= -13 && dy <= -11) -> Blocks.AIR
                dy == -10 ->
                    if (u == -2 || u == 2 || v == -9 ||
                        v == -7
                    ) {
                        Blocks.PLANKS
                    } else {
                        Blocks.STONE_BRICK
                    }
                else -> Mansion.LEAVE
            }
        }
        // Ore veins in the tunnel walls.
        if ((u == -3 || u == 3) && (v >= -12 && v <= -2) &&
            (dy >= -13 && dy <= -11)
        ) {
            val roll = ((u * 31 + v * 17 + dy * 13) % 11 + 11) % 11
            return when {
                roll == 0 -> Blocks.GOLD
                (roll >= 1 && roll <= 2) -> Blocks.IRON_ORE
                (roll >= 3 && roll <= 5) -> Blocks.COAL
                roll == 6 -> Blocks.CRYSTAL
                else -> Blocks.STONE
            }
        }
        return stairAt(u, v, dy, 0, 12, -14)
    }

    private fun ruinsAt(u: Int, v: Int, dy: Int): Int {
        if (!disc(u, v, 10)) return Mansion.LEAVE
        // Broken pillars on a ring, heights vary.
        val pillar = (u == -7 && v == -7) ||
            (u == 7 && v == -7) || (u == -7 && v == 7) ||
            (u == 7 && v == 7) || (u == 0 && v == -9) ||
            (u == -9 && v == 0) || (u == 9 && v == 0)
        val pillarTop = when {
            u == 0 && v == -9 -> 6
            u == 7 && v == 7 -> 2
            u == -9 -> 3
            else -> 4
        }
        return when {
            dy == 0 ->
                if (disc(u, v, 6)) Blocks.STONE_BRICK
                else if ((u + v) % 3 == 0) Blocks.GRAVEL
                else Blocks.SANDSTONE
            u == 0 && v == 0 && dy == 1 -> Blocks.CHEST
            u == 0 && v == -4 && (dy >= 1 && dy <= 2) -> Blocks.STONE_BRICK
            u == 0 && v == -4 && dy == 3 ->
                Blocks.SIGNAL_LAMP_ON
            u == 4 && v == 4 && dy == 1 -> Blocks.STONE_BRICK
            u == 4 && v == 4 && dy == 2 ->
                Building.placedId(Items.LANTERN, 0)
            pillar && (dy >= 1 && dy <= pillarTop) -> Blocks.STONE_BRICK
            // Partial broken walls, never sealing the ruin.
            (dy >= 1 && dy <= 2) && v == -6 && (u >= -5 && u <= -2) ->
                Blocks.SANDSTONE
            dy == 1 && v == 6 && (u >= 2 && u <= 5) -> Blocks.SANDSTONE
            dy == 1 && (u + v * 3) % 7 == 0 && disc(u, v, 8) ->
                if ((u and 1) == 0) Blocks.CORAL_PINK
                else Blocks.CORAL_ORANGE
            // Interior stays water: no air pocket.
            else -> Mansion.LEAVE
        }
    }

    private fun crystalAt(u: Int, v: Int, dy: Int): Int {
        // Surface marker by the entrance: gravel apron,
        // a crystal cluster and a torch.
        if (dy == 0 && (((v >= 13 && v <= 14) && (u >= -3 && u <= 3)) ||
                (kotlin.math.abs(u) == 3 && (v >= 10 && v <= 12)))
        ) {
            return Blocks.GRAVEL
        }
        if (u == 3 && v == 12 && dy == 1) return Blocks.CRYSTAL
        if (u == 2 && v == 13 && dy == 1) return Blocks.TORCH
        // Chamber: ellipsoid centred (0, -4, -15).
        val du = u.toDouble() / 9.0
        val dv = (v + 4).toDouble() / 9.0
        val dd = (dy + 15).toDouble() / 4.5
        val inside = du * du + dv * dv + dd * dd <= 1.0
        // The stair shaft cuts through the chamber's
        // north side; its steps win over chamber air.
        if ((u >= -2 && u <= 2) && (v >= -6 && v <= 12)) {
            val stair = stairAt(u, v, dy, 0, 12, -18)
            if (stair != Mansion.LEAVE) return stair
        }
        if (inside && v <= 5) {
            return when {
                dy == -18 ->
                    if ((u + v) % 4 == 0) Blocks.BASALT
                    else Blocks.STONE
                u == 3 && v == -6 && dy == -17 -> Blocks.CHEST
                u == -5 && v == -6 && dy == -16 -> Blocks.TORCH
                u == 0 && v == -4 && dy == -13 ->
                    Blocks.SIGNAL_LAMP_ON
                dy == -17 && (u * 7 + v * 11) % 9 == 0 ->
                    Blocks.CRYSTAL
                dy == -12 && (u * 5 - v * 3) % 8 == 0 ->
                    Blocks.STALACTITE
                (dy >= -17 && dy <= -12) -> Blocks.AIR
                else -> Blocks.STONE
            }
        }
        return stairAt(u, v, dy, 0, 12, -18)
    }

    /** River centre column for row [v]: gentle meander. */
    fun riverCentre(v: Int): Int = when {
        v < -8 -> -3
        v < -3 -> -1
        v < 3 -> 1
        v < 8 -> 3
        else -> 1
    }

    private fun riverAt(u: Int, v: Int, dy: Int): Int {
        if (dy == 0 && (((v >= 13 && v <= 14) && (u >= 6 && u <= 10)) ||
                ((u == 6 || u == 10) && (v >= 10 && v <= 12)))
        ) {
            return Blocks.GRAVEL
        }
        if (u == 9 && v == 13 && dy == 1) return Blocks.TORCH
        if (u == 6 && v == 10 && dy == 1) return Blocks.CAMPFIRE
        // East bank platform where the stair lands.
        if ((u >= 6 && u <= 8) && (v >= -13 && v <= -5) && (dy >= -17 && dy <= -12)) {
            return when {
                dy == -17 -> Blocks.GRAVEL
                dy == -16 -> Blocks.STONE
                dy == -15 && u == 8 && v == -6 -> Blocks.CHEST
                (dy >= -15 && dy <= -13) -> Blocks.AIR
                else -> Blocks.STONE
            }
        }
        // Channel hall: v -13..13, u -8..5 (east bank
        // and stair shaft stay clear of the hall claim).
        if ((v >= -13 && v <= 13) && (u >= -8 && u <= 5) && (dy >= -17 && dy <= -12)) {
            val centre = riverCentre(v)
            val dist = kotlin.math.abs(u - centre)
            return when {
                dy == -17 -> Blocks.GRAVEL
                dy == -16 && dist <= 1 -> Blocks.WATER
                dy == -16 && dist == 2 ->
                    if ((u + v) % 2 == 0) Blocks.SAND
                    else Blocks.GRAVEL
                dy == -16 -> Blocks.STONE
                dy == -13 && u == -6 && v == -8 -> Blocks.TORCH
                dy == -16 && u == -6 && v == -8 ->
                    Blocks.CRYSTAL
                // Plank bridge over the channel at v 0..1.
                dy == -15 && (v >= 0 && v <= 1) && dist <= 3 ->
                    Blocks.PLANKS
                (dy >= -15 && dy <= -13) -> Blocks.AIR
                dy == -12 ->
                    if ((u * 3 + v) % 9 == 0) {
                        Blocks.STALACTITE
                    } else {
                        Blocks.STONE
                    }
                else -> Mansion.LEAVE
            }
        }
        if (u == 6 && v == 0 && dy == -11) return Blocks.TORCH
        return stairAt(u, v, dy, 8, 12, -16)
    }

    private fun springAt(u: Int, v: Int, dy: Int): Int {
        if (!disc(u, v, 9)) return Mansion.LEAVE
        val r2 = u * u + v * v
        return when {
            dy == -2 && r2 <= 36 -> Blocks.GRAVEL
            dy == -1 && r2 <= 25 -> Blocks.SAND
            dy == -1 && r2 <= 49 -> Blocks.STONE
            dy == 0 && r2 <= 25 -> Blocks.WATER
            dy == 0 && r2 <= 49 ->
                if ((u + v) % 3 == 0) Blocks.BASALT
                else Blocks.STONE
            dy == 0 -> Blocks.GRAVEL
            // Wooden deck on the south rim.
            dy == 1 && (v >= 6 && v <= 8) && (u >= -4 && u <= 4) -> Blocks.PLANKS
            dy == 1 && u == 7 && v == 5 -> Blocks.CHEST
            dy == 1 && ((u == -7 && v == -5) ||
                (u == 7 && v == -5) || (u == 5 && v == 7)) ->
                Building.placedId(Items.LANTERN, 0)
            dy == 1 && u == -6 && v == 6 -> Blocks.CAMPFIRE
            dy == 1 && (r2 >= 50 && r2 <= 81) && (u + v) % 4 == 0 ->
                Blocks.FENCE
            (dy >= 1 && dy <= 3) && r2 <= 49 -> Blocks.AIR
            else -> Mansion.LEAVE
        }
    }

    private fun saltAt(u: Int, v: Int, dy: Int): Int {
        if (!disc(u, v, 12)) return Mansion.LEAVE
        val r2 = u * u + v * v
        return when {
            dy == -1 && r2 <= 100 -> Blocks.SAND
            // Shallow brine pools in the middle.
            dy == 0 && r2 <= 16 && (u + v) % 2 == 0 ->
                Blocks.WATER
            dy == 0 && r2 <= 100 -> Blocks.SNOW
            dy == 0 -> Blocks.SAND
            dy == 1 && u == 9 && v == 6 -> Blocks.CHEST
            dy == 1 && ((u == -9 && v == 6) ||
                (u == 9 && v == -6)) ->
                Building.placedId(Items.LANTERN, 0)
            // Salt piles and dead bushes on the crust.
            dy == 1 && (r2 >= 20 && r2 <= 90) && (u * 5 + v * 7) % 13 == 0 ->
                Blocks.SNOW
            dy == 1 && (r2 >= 60 && r2 <= 130) &&
                (u * 3 - v * 5) % 11 == 0 -> Blocks.DEAD_BUSH
            (dy >= 1 && dy <= 2) && r2 <= 100 -> Blocks.AIR
            else -> Mansion.LEAVE
        }
    }

    private fun terraceAt(u: Int, v: Int, dy: Int): Int {
        if (u < -12 || u > 12 || v < -12 || v > 12) {
            return Mansion.LEAVE
        }
        // Six steps rising toward -v, each 4 rows deep;
        // the bottom row is a water channel.
        val step = ((12 - v) / 4).coerceIn(0, 5)
        val top = step
        val row = ((v % 4) + 4) % 4
        return when {
            v >= 11 && dy == -1 -> Blocks.SAND
            v >= 11 && dy == 0 -> Blocks.WATER
            dy < top - 1 -> Mansion.LEAVE
            dy == top - 1 -> Blocks.DIRT
            dy == top -> when {
                row == 3 -> Blocks.FARMLAND_WET
                else -> Blocks.GRASS
            }
            dy == top + 1 -> when {
                u == -8 && v == 10 -> Blocks.CHEST
                (u == -8 && v == -10) || (u == 8 && v == 10) ||
                    (u == 0 && v == 12) ->
                    Building.placedId(Items.LANTERN, 0)
                row == 3 && u % 2 == 0 ->
                    if (step % 2 == 0) Blocks.WHEAT_CROP_3
                    else Blocks.BERRY_CROP_3
                row == 1 -> when ((u + step) % 3) {
                    0 -> Blocks.FLOWER_YELLOW
                    1 -> Blocks.FLOWER_BLUE
                    else -> Blocks.RAIN_FLOWER
                }
                row == 2 && u % 3 == 0 -> Blocks.GRASS_TUFT
                u == -12 || u == 12 -> Blocks.FENCE
                else -> Blocks.AIR
            }
            dy == top + 2 -> Blocks.AIR
            else -> Mansion.LEAVE
        }
    }

    /**
     * Block at local (u, v, dy) for [kind], or
     * [Mansion.LEAVE] when the site does not claim the
     * cell. [facing] only orients mine rails.
     */
    fun blockAt(
        kind: Int, u: Int, v: Int, dy: Int, facing: Int
    ): Int {
        if (kotlin.math.abs(u) > radius(kind) + 2 ||
            kotlin.math.abs(v) > radius(kind) + 2 ||
            dy < dyMin(kind) || dy > dyMax(kind)
        ) {
            return Mansion.LEAVE
        }
        return when (kind) {
            MINE -> mineAt(u, v, dy, facing)
            RUINS -> ruinsAt(u, v, dy)
            CRYSTAL -> crystalAt(u, v, dy)
            RIVER -> riverAt(u, v, dy)
            SPRING -> springAt(u, v, dy)
            SALT -> saltAt(u, v, dy)
            else -> terraceAt(u, v, dy)
        }
    }
}
