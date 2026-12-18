package com.tuxunworld.android

/**
 * Star-glow signal contraptions (v1.23.0), original design:
 * a lever or a stepped-on pressure plate is a power source,
 * signal wire carries power to neighbouring wire, and a lamp
 * lights when it touches a source or a lit wire. State lives in
 * the block id variants (off/on), so it rides along in chunk
 * edits, saves and LAN EDIT sync with no new format.
 *
 * Propagation is a pure function over a block getter: flood-fill
 * the connected signal component (capped), work out which wires
 * and lamps should be lit, and report only real changes through
 * the apply callback. No signal-strength decay (documented
 * simplification): everything in the component within the cap
 * lights fully. Recompute runs on edits/toggles/plate changes
 * only, never per frame.
 */
object Signal {
    /** Hard cap on one connected component scan. */
    const val MAX_COMPONENT = 1024

    inline fun isWire(b: Int): Boolean =
        b == Blocks.SIGNAL_WIRE || b == Blocks.SIGNAL_WIRE_ON

    inline fun isLever(b: Int): Boolean =
        b == Blocks.SIGNAL_LEVER || b == Blocks.SIGNAL_LEVER_ON

    inline fun isPlate(b: Int): Boolean =
        b == Blocks.SIGNAL_PLATE || b == Blocks.SIGNAL_PLATE_ON

    inline fun isLamp(b: Int): Boolean =
        b == Blocks.SIGNAL_LAMP || b == Blocks.SIGNAL_LAMP_ON

    inline fun isSignalBlock(b: Int): Boolean =
        isWire(b) || isLever(b) || isPlate(b) || isLamp(b) ||
            Piston.isPiston(b) || Rail.isPoweredRail(b)

    /** A source currently supplying power. */
    inline fun isSourceOn(b: Int): Boolean =
        b == Blocks.SIGNAL_LEVER_ON || b == Blocks.SIGNAL_PLATE_ON

    /** Bag item a signal block drops as (state variants collapse). */
    inline fun baseItem(b: Int): Int = when {
        isWire(b) -> Blocks.SIGNAL_WIRE.toInt()
        isLever(b) -> Blocks.SIGNAL_LEVER.toInt()
        isPlate(b) -> Blocks.SIGNAL_PLATE.toInt()
        isLamp(b) -> Blocks.SIGNAL_LAMP.toInt()
        Rail.isPoweredRail(b) -> Items.POWERED_RAIL
        else -> b.toInt()
    }

    private data class Cell(val x: Int, val y: Int, val z: Int)

    private val DIRS = arrayOf(
        intArrayOf(1, 0, 0), intArrayOf(-1, 0, 0),
        intArrayOf(0, 1, 0), intArrayOf(0, -1, 0),
        intArrayOf(0, 0, 1), intArrayOf(0, 0, -1)
    )

    // One-block step adjacency: wire laid up a step sits diagonally
    // above the lower wire, so conduction (and component gathering)
    // includes horizontal-plus-vertical neighbours. Same-level
    // diagonals are NOT connected, so parallel circuits stay apart.
    private val STEP_DIRS = arrayOf(
        intArrayOf(1, 1, 0), intArrayOf(1, -1, 0),
        intArrayOf(-1, 1, 0), intArrayOf(-1, -1, 0),
        intArrayOf(0, 1, 1), intArrayOf(0, -1, 1),
        intArrayOf(0, 1, -1), intArrayOf(0, -1, -1)
    )

    private val ALL_DIRS = DIRS + STEP_DIRS

    /**
     * Recompute the signal component touching ([x], [y], [z]) or
     * any of its six neighbours (so digging a wire out of the
     * middle still re-evaluates both sides). [apply] is called
     * once per cell whose state actually changes, with the new
     * block id. Returns the number of changed cells.
     */
    fun recomputeAround(
        get: (Int, Int, Int) -> Int,
        x: Int, y: Int, z: Int,
        apply: (Int, Int, Int, Int) -> Unit
    ): Int {
        // 1) Flood-fill the connected signal component from every
        //    seed cell that is a signal block.
        val component = HashMap<Cell, Int>()
        val queue = ArrayDeque<Cell>()
        fun seed(cx: Int, cy: Int, cz: Int) {
            val cell = Cell(cx, cy, cz)
            if (cell in component) return
            val b = get(cx, cy, cz)
            if (!isSignalBlock(b)) return
            component[cell] = b
            queue.addLast(cell)
        }
        seed(x, y, z)
        for (d in ALL_DIRS) seed(x + d[0], y + d[1], z + d[2])
        while (queue.isNotEmpty()) {
            if (component.size >= MAX_COMPONENT) break
            val cell = queue.removeFirst()
            // Pistons are leaves (v1.26.0): they receive power but
            // do not conduct, so circuits never connect through one.
            // Powered rails (v1.27.0) are leaves the same way.
            val cellBlock = component[cell] ?: Blocks.AIR
            if (Piston.isPiston(cellBlock) ||
                Rail.isPoweredRail(cellBlock)
            ) {
                continue
            }
            for (d in ALL_DIRS) {
                val n = Cell(cell.x + d[0], cell.y + d[1], cell.z + d[2])
                if (n in component) continue
                val b = get(n.x, n.y, n.z)
                if (!isSignalBlock(b)) continue
                component[n] = b
                queue.addLast(n)
                if (component.size >= MAX_COMPONENT) break
            }
        }
        if (component.isEmpty()) return 0

        // 2) Powered wires: BFS from sources through wire only.
        //    A wire touching a source or a powered wire is lit;
        //    lamps and sources do not conduct further.
        val poweredWire = HashSet<Cell>()
        val wireQueue = ArrayDeque<Cell>()
        for ((cell, b) in component) {
            if (!isWire(b)) continue
            val touchesSource = ALL_DIRS.any { d ->
                val n = Cell(cell.x + d[0], cell.y + d[1], cell.z + d[2])
                val nb = component[n]
                nb != null && isSourceOn(nb)
            }
            if (touchesSource) {
                poweredWire.add(cell)
                wireQueue.addLast(cell)
            }
        }
        while (wireQueue.isNotEmpty()) {
            val cell = wireQueue.removeFirst()
            for (d in ALL_DIRS) {
                val n = Cell(cell.x + d[0], cell.y + d[1], cell.z + d[2])
                if (n in poweredWire) continue
                val nb = component[n] ?: continue
                if (!isWire(nb)) continue
                poweredWire.add(n)
                wireQueue.addLast(n)
            }
        }

        // 3) Apply desired states, only where they differ. Piston
        //    changes go last (v1.26.0): wire/lamp states settle
        //    first, then the push carries the settled states, and
        //    a pushed block is never overwritten at its old cell.
        var changes = 0
        // Two-pass settle (v6.384.0): non-pistons first,
        // pistons last, same order as the old stable sort
        // without building a sorted list.
        for (pass in 0..1) {
        for ((cell, b) in component.entries) {
            if (Piston.isPiston(b) != (pass == 1)) continue
            val want: Int = when {
                Rail.isPoweredRail(b) -> {
                    val powered = ALL_DIRS.any { d ->
                        val n = Cell(
                            cell.x + d[0], cell.y + d[1], cell.z + d[2]
                        )
                        val nb = component[n]
                        (nb != null && isSourceOn(nb)) ||
                            n in poweredWire
                    }
                    Rail.withPower(b, powered)
                }
                Piston.isPiston(b) -> {
                    val powered = ALL_DIRS.any { d ->
                        val n = Cell(
                            cell.x + d[0], cell.y + d[1], cell.z + d[2]
                        )
                        val nb = component[n]
                        (nb != null && isSourceOn(nb)) ||
                            n in poweredWire
                    }
                    Piston.desiredId(b, powered)
                }
                isWire(b) -> if (cell in poweredWire) {
                    Blocks.SIGNAL_WIRE_ON
                } else {
                    Blocks.SIGNAL_WIRE
                }
                isLamp(b) -> {
                    val lit = ALL_DIRS.any { d ->
                        val n = Cell(
                            cell.x + d[0], cell.y + d[1], cell.z + d[2]
                        )
                        val nb = component[n]
                        (nb != null && isSourceOn(nb)) || n in poweredWire
                    }
                    if (lit) Blocks.SIGNAL_LAMP_ON else Blocks.SIGNAL_LAMP
                }
                else -> b // levers/plates keep their own state
            }
            if (want != b) {
                apply(cell.x, cell.y, cell.z, want)
                changes++
            }
        }
        }
        return changes
    }
}
