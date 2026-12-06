package io.github.kayfgit.blackboard

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow

/**
 * Conversions between exact world coordinates ([BigDecimal]) and screen-space doubles.
 *
 * Scales are passed as base-2 logarithms so that zoom factors far outside the range of a
 * double (2^±1024) still work: that is what makes the zoom "infinite".
 */
internal object BigMath {
    const val LOG2_10 = 3.321928094887362
    const val LOG10_2 = 0.3010299956639812

    /** Screen-space resolution kept when converting to world coordinates: 1e-9 pixel. */
    private const val SCREEN_DIGITS = 9

    private val TO_DOUBLE = MathContext(18, RoundingMode.HALF_EVEN)

    /** Returns `value * 2^log2Factor` as a double (±Infinity or ±0 when out of range). */
    fun scaledToDouble(value: BigDecimal, log2Factor: Double): Double {
        if (value.signum() == 0) return 0.0
        val rounded = value.round(TO_DOUBLE)
        val unscaled = rounded.unscaledValue().toDouble()
        return scalb(unscaled, log2Factor - rounded.scale() * LOG2_10)
    }

    /**
     * Returns `value * 2^log2Factor` as an exact decimal, rounded to [SCREEN_DIGITS] digits of
     * the unit `value` is expressed in (a screen pixel).
     */
    fun scaledToBig(value: Double, log2Factor: Double): BigDecimal {
        if (value == 0.0 || !value.isFinite()) return BigDecimal.ZERO
        val scale = decimalPlaces(-log2Factor)
        val unscaled = BigDecimal(scalb(value, log2Factor + scale * LOG2_10))
            .setScale(0, RoundingMode.HALF_EVEN)
            .unscaledValue()
        return BigDecimal(unscaled, scale)
    }

    /** Decimal places that resolve 1e-9 of a screen pixel at zoom `2^zoomLog2`. */
    fun decimalPlaces(zoomLog2: Double): Int = ceil(SCREEN_DIGITS + zoomLog2 * LOG10_2).toInt()

    /** `x * 2^exp` for a non-integer and possibly huge exponent. */
    fun scalb(x: Double, exp: Double): Double = when {
        exp.isNaN() || x.isNaN() -> Double.NaN
        x == 0.0 -> x
        exp > MAX_EXP -> Math.copySign(Double.POSITIVE_INFINITY, x)
        exp < -MAX_EXP -> Math.copySign(0.0, x)
        else -> {
            val whole = floor(exp)
            Math.scalb(x * 2.0.pow(exp - whole), whole.toInt())
        }
    }

    private const val MAX_EXP = 4096.0
}
