package io.github.kayfgit.blackboard

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeTest {
    private val viewport = Viewport(800, 600)

    private fun draw(camera: Camera, points: List<ScreenPoint>): Stroke {
        val builder = StrokeBuilder(Chalk.colors[1], camera, viewport, 4f, points[0].x, points[0].y)
        points.drop(1).forEach { builder.add(it.x, it.y) }
        return builder.build()
    }

    @Test
    fun `a stroke lands exactly where it was drawn, whatever the camera`() {
        val points = listOf(ScreenPoint(100.0, 100.0), ScreenPoint(150.0, 120.0), ScreenPoint(400.0, 380.5))
        for (camera in listOf(
            Camera(),
            Camera(BigDecimal("1e40"), BigDecimal("-3"), 77.0, 2.0),
            Camera(BigDecimal.ONE, BigDecimal.ONE, -1234.5, -0.4),
            Camera(BigDecimal("0.5"), BigDecimal("0.25"), 4000.0, 1.0),
        )) {
            val stroke = draw(camera, points)
            assertEquals(3, stroke.pointCount)
            val placement = Placement.of(stroke, camera, viewport)
            assertEquals(1.0, placement.ratio, 0.0)
            for ((i, point) in points.withIndex()) {
                val lx = stroke.points[2 * i].toDouble()
                val ly = stroke.points[2 * i + 1].toDouble()
                assertEquals(point.x, placement.mapX(lx, ly), 1e-3)
                assertEquals(point.y, placement.mapY(lx, ly), 1e-3)
            }
        }
    }

    @Test
    fun `strokes scale and turn with the board`() {
        val camera = Camera()
        val stroke = draw(camera, listOf(ScreenPoint(400.0, 300.0), ScreenPoint(500.0, 300.0)))
        val zoomed = Camera(zoomLog2 = 3.0, rotation = Math.PI / 2)
        val placement = Placement.of(stroke, zoomed, viewport)
        assertEquals(8.0, placement.ratio, 1e-12)
        // 100 px to the right, 8x bigger, turned a quarter: 800 px down from the center.
        assertEquals(400.0, placement.mapX(100.0, 0.0), 1e-9)
        assertEquals(1100.0, placement.mapY(100.0, 0.0), 1e-9)
    }

    @Test
    fun `samples closer than a pixel are skipped`() {
        val builder = StrokeBuilder(0, Camera(), viewport, 2f, 10.0, 10.0)
        assertFalse(builder.add(10.2, 10.2))
        assertTrue(builder.add(12.0, 10.0))
        assertEquals(2, builder.build().pointCount)
        assertEquals(2.0, builder.travelled, 1e-9)
    }

    @Test
    fun `radius covers the farthest point plus the chalk`() {
        val stroke = Stroke(0, WorldPoint(BigDecimal.ZERO, BigDecimal.ZERO), 0.0, 2f, floatArrayOf(0f, 0f, 3f, 4f))
        assertEquals(7f, stroke.radius, 1e-6f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a stroke needs a point`() {
        Stroke(0, WorldPoint(BigDecimal.ZERO, BigDecimal.ZERO), 0.0, 2f, FloatArray(0))
    }
}
