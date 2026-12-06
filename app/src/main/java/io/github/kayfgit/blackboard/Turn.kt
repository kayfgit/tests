package io.github.kayfgit.blackboard

/**
 * Which way is up for the person holding the phone. The board stays put when the phone turns;
 * only icons (and newly typed text) turn to stay upright.
 */
object Turn {
    /** OrientationEventListener's value when the phone lies flat. */
    const val UNKNOWN = -1

    /** How far past the halfway point (degrees) the phone must turn before icons follow. */
    const val HYSTERESIS = 20

    /**
     * The clockwise on-screen rotation (0, 90, 180 or 270) that shows content upright.
     *
     * @param orientation the phone's clockwise turn from its natural position, as reported by
     *   OrientationEventListener (0..359, or [UNKNOWN])
     * @param display how far the display itself is rotated (Surface rotation in degrees), e.g. on
     *   tablets that ignore the portrait lock
     * @param current the rotation in use, kept unless the phone has clearly turned further
     */
    fun upright(orientation: Int, display: Int, current: Int): Int {
        if (orientation == UNKNOWN) return current
        val relative = Math.floorMod(orientation + display, 360)
        val currentDevice = Math.floorMod(-current, 360)
        val distance = Math.floorMod(relative - currentDevice + 180, 360) - 180
        if (kotlin.math.abs(distance) <= 45 + HYSTERESIS) return current
        val snapped = Math.floorMod(Math.round(relative / 90.0).toInt() * 90, 360)
        return Math.floorMod(-snapped, 360)
    }

    /** The view rotation to animate to from [from] to reach [target], turning the short way round. */
    fun shortestTarget(from: Float, target: Int): Float {
        val delta = Math.floorMod((target - from).toInt() + 180, 360) - 180
        return from + delta
    }
}
