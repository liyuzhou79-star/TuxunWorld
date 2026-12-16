package com.tuxunworld.android

/**
 * Fishing (v1.12.0) pure state machine, unit tested on the JVM.
 *
 * Cast -> wait 3..9s (rain shortens the wait) -> bite window ~1.2s.
 * Reeling inside the window catches a fish; reeling early is an empty
 * cast; letting the window pass loses the fish. Moving too far,
 * switching items or opening a panel cancels the cast.
 */
object Fishing {
    const val MIN_WAIT = 3f
    const val MAX_WAIT = 9f
    const val BITE_WINDOW = 1.2f
    const val MAX_DISTANCE = 12f
    const val RAIN_WAIT_FACTOR = 0.7f

    enum class Phase { IDLE, WAITING, BITING }
    enum class Reel { CAUGHT, TOO_EARLY, NONE }

    /**
     * Catch loot for a 0..1 [roll] (v6.58.0): mostly
     * fish, rarely a gold block or a crystal.
     */
    inline fun lootFor(roll: Float): Int = when {
        roll < 0.92f -> Items.RAW_FISH
        roll < 0.97f -> Blocks.GOLD.toInt()
        else -> Blocks.CRYSTAL.toInt()
    }

    /** Wait seconds for a cast; [roll] is a 0..1 random value. */
    inline fun waitSeconds(roll: Float, raining: Boolean): Float {
        val base = MIN_WAIT + (MAX_WAIT - MIN_WAIT) * roll.coerceIn(0f, 1f)
        return if (raining) base * RAIN_WAIT_FACTOR else base
    }

    class Session {
        var phase: Phase = Phase.IDLE
            private set
        var bobberX = 0f
            private set
        var bobberY = 0f
            private set
        var bobberZ = 0f
            private set
        private var waitLeft = 0f
        private var biteLeft = 0f
        /** Seconds since the cast, for bobber animation. */
        var age = 0f
            private set

        val active: Boolean get() = phase != Phase.IDLE

        fun cast(x: Float, y: Float, z: Float, roll: Float, raining: Boolean) {
            bobberX = x; bobberY = y; bobberZ = z
            waitLeft = waitSeconds(roll, raining)
            biteLeft = 0f
            age = 0f
            phase = Phase.WAITING
        }

        fun cancel() {
            phase = Phase.IDLE
            waitLeft = 0f
            biteLeft = 0f
        }

        /**
         * Advance time. Returns true on the frame the fish starts
         * biting (caller plays the splash + prompt), and [expired]
         * via [tickExpired] when the bite window ran out.
         */
        fun tick(dt: Float): Boolean {
            if (phase == Phase.IDLE) return false
            age += dt
            if (phase == Phase.WAITING) {
                waitLeft -= dt
                if (waitLeft <= 0f) {
                    phase = Phase.BITING
                    biteLeft = BITE_WINDOW
                    return true
                }
            } else if (phase == Phase.BITING) {
                biteLeft -= dt
                if (biteLeft <= 0f) {
                    phase = Phase.IDLE
                }
            }
            return false
        }

        /** True once the bite window expired without a reel. */
        inline fun expired(): Boolean = phase == Phase.IDLE && age > 0f

        /** Reel in now. */
        fun reel(): Reel {
            val result = when (phase) {
                Phase.BITING -> Reel.CAUGHT
                Phase.WAITING -> Reel.TOO_EARLY
                Phase.IDLE -> Reel.NONE
            }
            if (phase != Phase.IDLE) cancel()
            return result
        }

        /** Bobber dip depth for rendering (biting pulls it under). */
        inline fun dip(): Float = when (phase) {
            Phase.BITING -> 0.16f
            Phase.WAITING -> 0.03f
            Phase.IDLE -> 0f
        }
    }
}
