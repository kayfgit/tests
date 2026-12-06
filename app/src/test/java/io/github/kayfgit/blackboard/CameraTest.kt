package io.github.kayfgit.blackboard

import java.math.BigDecimal
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraTest {
    private val viewport = Viewport(1080, 2400)

    private fun assertScreen(expected: ScreenPoint, actual: ScreenPoint, tolerance: Double = 1e-6) {
        assertEquals("x", expected.x, actual.x, tolerance)
        assertEquals("y", expected.y, actual.y, tolerance)
    }

    @Test
    fun `screen and world coordinates round trip at any zoom and rotation`() {
        for (zoom in listOf(-5000.0, -40.0, 0.0, 13.7, 40.0, 5000.0)) {
            for (rotation in listOf(0.0, 0.7, -2.5, PI)) {
                val camera = Camera(BigDecimal("123.456"), BigDecimal("-98765.4321"), zoom, rotation)
                for (point in listOf(ScreenPoint(0.0, 0.0), ScreenPoint(540.0, 1200.0), ScreenPoint(1079.5, 3.25))) {
                    val world = camera.screenToWorld(point.x, point.y, viewport)
                    assertScreen(point, camera.worldToScreen(world, viewport))
                }
            }
        }
    }

    @Test
    fun `the screen center shows the camera center`() {
        val camera = Camera(BigDecimal("5"), BigDecimal("-7"), 3.0, 1.0)
        assertEquals(WorldPoint(BigDecimal("5"), BigDecimal("-7")), camera.screenToWorld(540.0, 1200.0, viewport))
    }

    @Test
    fun `a pixel stays distinct even zoomed in 2^10000 times`() {
        val camera = Camera(zoomLog2 = 10_000.0)
        val a = camera.screenToWorld(100.0, 100.0, viewport)
        val b = camera.screenToWorld(101.0, 100.0, viewport)
        assertNotEquals(a, b)
        assertEquals(1.0, BigMath.scaledToDouble(b.x - a.x, 10_000.0), 1e-9)
    }

    @Test
    fun `spreading two fingers zooms in around them`() {
        val camera = Camera(rotation = 0.3)
        val p1 = ScreenPoint(400.0, 1000.0)
        val p2 = ScreenPoint(600.0, 1000.0)
        val q1 = ScreenPoint(300.0, 1000.0)
        val q2 = ScreenPoint(700.0, 1000.0)
        val moved = camera.transformedBy(p1, p2, q1, q2, viewport)
        assertEquals(1.0, moved.zoomLog2, 1e-12)
        assertEquals(0.3, moved.rotation, 1e-12)
        // What was under each finger is still under it.
        assertScreen(q1, moved.worldToScreen(camera.screenToWorld(p1.x, p1.y, viewport), viewport))
        assertScreen(q2, moved.worldToScreen(camera.screenToWorld(p2.x, p2.y, viewport), viewport))
    }

    @Test
    fun `twisting two fingers rotates the board freely`() {
        val camera = Camera()
        val p1 = ScreenPoint(500.0, 1000.0)
        val p2 = ScreenPoint(700.0, 1000.0)
        val q1 = ScreenPoint(600.0, 900.0)
        val q2 = ScreenPoint(600.0, 1100.0)
        val moved = camera.transformedBy(p1, p2, q1, q2, viewport)
        assertEquals(PI / 2, moved.rotation, 1e-12)
        assertEquals(0.0, moved.zoomLog2, 1e-12)
        assertScreen(q1, moved.worldToScreen(camera.screenToWorld(p1.x, p1.y, viewport), viewport))
        assertScreen(q2, moved.worldToScreen(camera.screenToWorld(p2.x, p2.y, viewport), viewport))
    }

    @Test
    fun `rotation keeps going past a full turn`() {
        var camera = Camera()
        val center = ScreenPoint(540.0, 1200.0)
        val step = PI / 8
        repeat(40) { i ->
            fun finger(angle: Double, sign: Double) =
                ScreenPoint(center.x + sign * 200 * cos(angle), center.y + sign * 200 * sin(angle))
            val before = i * step
            val after = (i + 1) * step
            camera =
                camera.transformedBy(
                    finger(before, 1.0),
                    finger(before, -1.0),
                    finger(after, 1.0),
                    finger(after, -1.0),
                    viewport,
                )
        }
        // 40 * 22.5 degrees = 900 degrees = 2.5 turns -> half a turn.
        assertEquals(PI, Math.abs(camera.rotation), 1e-9)
        assertTrue(camera.rotation in -PI..PI)
    }

    @Test
    fun `moving two fingers together pans`() {
        val camera = Camera(zoomLog2 = 2.0)
        val moved = camera.transformedBy(
            ScreenPoint(100.0, 100.0),
            ScreenPoint(300.0, 100.0),
            ScreenPoint(140.0, 180.0),
            ScreenPoint(340.0, 180.0),
            viewport,
        )
        assertEquals(2.0, moved.zoomLog2, 1e-12)
        assertEquals(0.0, moved.rotation, 1e-12)
        // 40 px right and 80 px down at 4x zoom moves the view 10 and 20 world units the other way.
        assertEquals(-10.0, moved.centerX.toDouble(), 1e-9)
        assertEquals(-20.0, moved.centerY.toDouble(), 1e-9)
    }

    @Test
    fun `fingers almost on top of each other only pan`() {
        val moved = Camera().transformedBy(
            ScreenPoint(100.0, 100.0),
            ScreenPoint(101.0, 100.0),
            ScreenPoint(110.0, 100.0),
            ScreenPoint(110.0, 103.0),
            viewport,
        )
        assertEquals(0.0, moved.zoomLog2, 0.0)
        assertEquals(0.0, moved.rotation, 0.0)
    }

    @Test
    fun `zoom has no practical limit in either direction`() {
        val focus = ScreenPoint(321.0, 654.0)
        var deep = Camera()
        val target = deep.screenToWorld(focus.x, focus.y, viewport)
        repeat(3000) {
            deep = deep.transformedBy(
                ScreenPoint(focus.x - 100, focus.y),
                ScreenPoint(focus.x + 100, focus.y),
                ScreenPoint(focus.x - 200, focus.y),
                ScreenPoint(focus.x + 200, focus.y),
                viewport,
            )
        }
        assertEquals(3000.0, deep.zoomLog2, 1e-6)
        assertScreen(focus, deep.worldToScreen(target, viewport), 1e-3)

        var far = Camera()
        repeat(3000) {
            far = far.transformedBy(
                ScreenPoint(440.0, 1200.0),
                ScreenPoint(640.0, 1200.0),
                ScreenPoint(490.0, 1200.0),
                ScreenPoint(590.0, 1200.0),
                viewport,
            )
        }
        assertEquals(-3000.0, far.zoomLog2, 1e-6)
    }

    @Test
    fun `normalized drops only digits finer than a billionth of a pixel`() {
        val camera = Camera(BigDecimal("1.123456789012345678901234567890"), BigDecimal.ONE, 0.0, 0.0).normalized()
        assertEquals(9, camera.centerX.scale())
        assertEquals(1.123456789, camera.centerX.toDouble(), 1e-12)
    }
}
