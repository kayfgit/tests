package io.github.kayfgit.blackboard

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryTest {
    @Test
    fun `distance to a segment`() {
        assertEquals(5.0, Geometry.distanceToSegment(5.0, 5.0, 0.0, 0.0, 10.0, 0.0), 1e-12)
        assertEquals(5.0, Geometry.distanceToSegment(-3.0, 4.0, 0.0, 0.0, 10.0, 0.0), 1e-12)
        assertEquals(5.0, Geometry.distanceToSegment(3.0, 4.0, 0.0, 0.0, 0.0, 0.0), 1e-12)
    }

    @Test
    fun `distance to a rectangle`() {
        assertEquals(0.0, Geometry.distanceToRect(5.0, 5.0, 0.0, 0.0, 10.0, 10.0), 0.0)
        assertEquals(5.0, Geometry.distanceToRect(13.0, 14.0, 0.0, 0.0, 10.0, 10.0), 1e-12)
        assertEquals(2.0, Geometry.distanceToRect(5.0, -2.0, 0.0, 0.0, 10.0, 10.0), 1e-12)
    }

    @Test
    fun `clips a segment to a rectangle`() {
        assertArrayEquals(
            doubleArrayOf(0.0, 5.0, 10.0, 5.0),
            Geometry.clipSegment(-10.0, 5.0, 20.0, 5.0, 0.0, 0.0, 10.0, 10.0),
            1e-12,
        )
        assertNull(Geometry.clipSegment(-10.0, -5.0, 20.0, -5.0, 0.0, 0.0, 10.0, 10.0))
        // Far-away endpoints still clip precisely.
        val clipped = Geometry.clipSegment(-1e12, 3.0, 1e12, 3.0, 0.0, 0.0, 10.0, 10.0)!!
        assertEquals(0.0, clipped[0], 1e-3)
        assertEquals(10.0, clipped[2], 1e-3)
        assertEquals(3.0, clipped[1], 1e-9)
    }

    @Test
    fun `clips a polygon to a rectangle`() {
        val big = doubleArrayOf(-5.0, -5.0, 15.0, -5.0, 15.0, 15.0, -5.0, 15.0)
        val clipped = Geometry.clipPolygon(big, 0.0, 0.0, 10.0, 10.0)
        assertEquals(8, clipped.size)
        for (i in clipped.indices) assertTrue(clipped[i] in 0.0..10.0)
        val outside = doubleArrayOf(20.0, 20.0, 30.0, 20.0, 30.0, 30.0)
        assertEquals(0, Geometry.clipPolygon(outside, 0.0, 0.0, 10.0, 10.0).size)
    }
}
