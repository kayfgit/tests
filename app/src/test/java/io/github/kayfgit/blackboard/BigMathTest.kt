package io.github.kayfgit.blackboard

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BigMathTest {
    @Test
    fun `scales a decimal by a power of two`() {
        assertEquals(3.0, BigMath.scaledToDouble(BigDecimal("1.5"), 1.0), 1e-12)
        assertEquals(0.75, BigMath.scaledToDouble(BigDecimal("1.5"), -1.0), 1e-12)
        assertEquals(0.0, BigMath.scaledToDouble(BigDecimal.ZERO, 50.0), 0.0)
    }

    @Test
    fun `works far outside the range of a double`() {
        // 10^-3000 * 2^(3000 * log2 10) == 1
        assertEquals(1.0, BigMath.scaledToDouble(BigDecimal("1E-3000"), 3000 * BigMath.LOG2_10), 1e-9)
        val tiny = BigMath.scaledToBig(1.0, -10_000.0)
        assertTrue(tiny.signum() > 0)
        assertEquals(1.0, BigMath.scaledToDouble(tiny, 10_000.0), 1e-9)
    }

    @Test
    fun `round trips at any zoom with sub-pixel precision`() {
        for (zoom in listOf(-20_000.0, -3000.5, -40.0, 0.0, 12.25, 777.7, 20_000.0)) {
            for (value in listOf(-1234.5678, -0.001, 0.5, 987.654321)) {
                val big = BigMath.scaledToBig(value, -zoom)
                assertEquals("zoom $zoom value $value", value, BigMath.scaledToDouble(big, zoom), 1e-8)
            }
        }
    }

    @Test
    fun `scalb saturates instead of failing`() {
        assertEquals(Double.POSITIVE_INFINITY, BigMath.scalb(1.0, 1e9), 0.0)
        assertEquals(Double.NEGATIVE_INFINITY, BigMath.scalb(-1.0, 1e9), 0.0)
        assertEquals(0.0, BigMath.scalb(1.0, -1e9), 0.0)
        assertEquals(8.0, BigMath.scalb(1.0, 3.0), 0.0)
        assertEquals(Math.sqrt(2.0), BigMath.scalb(1.0, 0.5), 1e-15)
    }
}
