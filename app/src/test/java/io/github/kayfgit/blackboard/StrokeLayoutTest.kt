package io.github.kayfgit.blackboard

import java.math.BigDecimal
import kotlin.math.PI
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeLayoutTest {
    private val viewport = Viewport(1000, 2000)

    /** A horizontal stroke 200 local units long, 4 units thick, anchored at the world origin. */
    private val line = Stroke(
        color = 0,
        anchor = WorldPoint(BigDecimal.ZERO, BigDecimal.ZERO),
        zoomLog2 = 0.0,
        halfWidth = 2f,
        points = floatArrayOf(0f, 0f, 100f, 0f, 200f, 0f),
    )

    /** The camera that shows world (x, y) at the screen center, zoomed 2^zoom and turned. */
    private fun lookAt(x: Double, y: Double, zoom: Double, rotation: Double = 0.0) =
        Camera(BigDecimal(x), BigDecimal(y), zoom, rotation)

    private fun classify(camera: Camera) = StrokeLayout.classify(line, Placement.of(line, camera, viewport), viewport)

    private fun precise(camera: Camera) = StrokeLayout.precise(line, Placement.of(line, camera, viewport), viewport)

    @Test
    fun `an ordinary stroke on screen takes the fast path`() {
        assertEquals(Visibility.FAST, classify(lookAt(100.0, 0.0, 0.0)))
        assertEquals(Visibility.FAST, classify(lookAt(100.0, 0.0, 5.0, 1.0)))
    }

    @Test
    fun `a stroke off screen is skipped`() {
        assertEquals(Visibility.HIDDEN, classify(lookAt(10_000.0, 0.0, 0.0)))
        assertEquals(Visibility.HIDDEN, classify(lookAt(100.0, 5000.0, 2.0)))
    }

    @Test
    fun `a stroke shrunk below a pixel is skipped`() {
        assertEquals(Visibility.HIDDEN, classify(lookAt(100.0, 0.0, -12.0)))
        assertEquals(Visibility.FAST, classify(lookAt(100.0, 0.0, -6.0)))
    }

    @Test
    fun `a hugely magnified stroke takes the precise path`() {
        assertEquals(Visibility.PRECISE, classify(lookAt(100.0, 0.0, 20.0)))
        assertEquals(Visibility.PRECISE, classify(lookAt(100.0, 0.0, 200.0)))
    }

    @Test
    fun `zoomed deep into the chalk the whole screen is its color`() {
        assertEquals(listOf(Shape.FillScreen), precise(lookAt(100.0, 0.5, 30.0)))
        assertEquals(listOf(Shape.FillScreen), precise(lookAt(150.0, -1.0, 200.0, 0.6)))
    }

    @Test
    fun `zoomed deep onto the edge of the chalk only the chalk side is painted`() {
        // The stroke's top edge is at world y = -2. Look exactly at it, magnified 2^30 times.
        for (rotation in listOf(0.0, 0.8)) {
            val camera = lookAt(100.0, -2.0, 30.0, rotation)
            val shapes = precise(camera)
            assertFalse(shapes.contains(Shape.FillScreen))
            val c = Math.cos(rotation)
            val s = Math.sin(rotation)
            // Screen points 300 px toward the chalk (+y in world) and away from it.
            val inside = ScreenPoint(500 - s * 300, 1000 + c * 300)
            val outside = ScreenPoint(500 + s * 300, 1000 - c * 300)
            assertTrue("rotation $rotation inside", shapes.paints(inside.x, inside.y))
            assertFalse("rotation $rotation outside", shapes.paints(outside.x, outside.y))
            assertShapesNearScreen(shapes)
        }
    }

    @Test
    fun `zoomed deep onto the round end of the chalk the cap is painted`() {
        // The left end is a half-disc of radius 2 around the origin. Look at its leftmost point.
        val shapes = precise(lookAt(-2.0, 0.0, 30.0))
        assertTrue(shapes.paints(800.0, 1000.0))
        assertFalse(shapes.paints(200.0, 1000.0))
        assertShapesNearScreen(shapes)
    }

    @Test
    fun `moderately magnified strokes are clipped to near the screen`() {
        // 2^16 magnification: the chalk is ~260k px thick... use a thin stroke so it stays a line.
        val thin = Stroke(0, line.anchor, 0.0, 0.001f, line.points)
        val camera = lookAt(100.0, 0.0, 16.0)
        val placement = Placement.of(thin, camera, viewport)
        assertEquals(Visibility.PRECISE, StrokeLayout.classify(thin, placement, viewport))
        val shapes = StrokeLayout.precise(thin, placement, viewport)
        assertTrue(shapes.isNotEmpty())
        assertTrue(shapes.all { it is Shape.Line })
        assertTrue(shapes.paints(500.0, 1000.0))
        assertFalse(shapes.paints(500.0, 1100.0))
        assertShapesNearScreen(shapes)
    }

    private fun assertShapesNearScreen(shapes: List<Shape>) {
        val limit = 5 * Math.hypot(viewport.width.toDouble(), viewport.height.toDouble())
        for (shape in shapes) {
            val coords = when (shape) {
                is Shape.Line -> floatArrayOf(shape.x0, shape.y0, shape.x1, shape.y1)
                is Shape.Dot -> floatArrayOf(shape.x, shape.y)
                is Shape.Polygon -> shape.points
                is Shape.Contours -> shape.contours.flatMap { it.toList() }.toFloatArray()
                Shape.FillScreen -> floatArrayOf()
            }
            for (v in coords) {
                assertTrue(
                    "coordinate $v is too far from the screen for float precision",
                    Math.abs(v) < limit,
                )
            }
        }
    }

    // Outlines (text)

    /** A square ring: outer square 0..10 clockwise, hole 3..7 the other way round. */
    private val ring = listOf(
        floatArrayOf(0f, 0f, 10f, 0f, 10f, 10f, 0f, 10f),
        floatArrayOf(3f, 3f, 3f, 7f, 7f, 7f, 7f, 3f),
    )
    private val screen = Viewport(400, 400)

    @Test
    fun `outlines map to the screen with holes kept`() {
        val shape = StrokeLayout.preciseOutlines(ring, Placement(100.0, 100.0, 10.0, 0.0), screen)!!
        assertTrue(shape.paints(110.0, 110.0))
        assertTrue(shape.paints(190.0, 190.0))
        assertFalse("the hole", shape.paints(150.0, 150.0))
        assertFalse(shape.paints(90.0, 150.0))
        assertFalse(shape.paints(210.0, 150.0))
    }

    @Test
    fun `outlines turn with the placement`() {
        val shape = StrokeLayout.preciseOutlines(ring, Placement(200.0, 200.0, 10.0, PI / 2), screen)!!
        // A quarter turn clockwise around the anchor: local (1, 5) lands at (150, 210).
        assertTrue(shape.paints(150.0, 210.0))
        assertFalse(shape.paints(250.0, 210.0))
    }

    @Test
    fun `magnified a trillion times, outlines are clipped to the screen exactly`() {
        // The ring's left edge (x = 0) sits exactly in the middle of the screen.
        val ratio = 1e12
        val shape = StrokeLayout.preciseOutlines(ring, Placement(200.0, 200.0 - 1.5 * ratio, ratio, 0.0), screen)
            as Shape.Contours
        assertTrue(shape.contours.all { c -> c.all { abs(it) < 1000f } })
        assertTrue(shape.paints(201.0, 10.0))
        assertTrue(shape.paints(399.0, 390.0))
        assertFalse(shape.paints(199.0, 200.0))
    }

    @Test
    fun `magnified into the hole there is nothing to paint on screen`() {
        val ratio = 1e12
        val shape = StrokeLayout.preciseOutlines(
            ring,
            Placement(200.0 - 5 * ratio, 200.0 - 5 * ratio, ratio, 0.0),
            screen,
        )
        val paints =
            shape != null && (0..400 step 40).any { x -> (0..400 step 40).any { y -> shape.paints(x + 0.5, y + 0.5) } }
        assertFalse(paints)
    }

    @Test
    fun `outlines off screen give nothing`() {
        assertNull(StrokeLayout.preciseOutlines(ring, Placement(5000.0, 100.0, 10.0, 0.0), screen))
    }
}
