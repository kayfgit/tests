package io.github.kayfgit.blackboard

import org.junit.Assert.assertEquals
import org.junit.Test

class TurnTest {
    @Test
    fun `icons counter-turn the phone so they stay upright`() {
        assertEquals(0, Turn.upright(0, 0, 0))
        // Turned clockwise onto its left side: icons turn a quarter anticlockwise.
        assertEquals(270, Turn.upright(90, 0, 0))
        assertEquals(90, Turn.upright(270, 0, 0))
        assertEquals(180, Turn.upright(180, 0, 0))
    }

    @Test
    fun `small wobbles near the halfway point do not flip the icons`() {
        assertEquals(0, Turn.upright(50, 0, 0))
        assertEquals(0, Turn.upright(64, 0, 0))
        assertEquals(270, Turn.upright(70, 0, 0))
        // ...and once turned, coming back a little keeps them turned.
        assertEquals(270, Turn.upright(30, 0, 270))
        assertEquals(0, Turn.upright(20, 0, 270))
        assertEquals(0, Turn.upright(350, 0, 0))
    }

    @Test
    fun `lying flat keeps whatever was there`() {
        assertEquals(90, Turn.upright(Turn.UNKNOWN, 0, 90))
    }

    @Test
    fun `when the display itself rotated (tablets) nothing needs turning`() {
        // Phone turned anticlockwise (270) and the display followed (90): already upright.
        assertEquals(0, Turn.upright(270, 90, 0))
        assertEquals(0, Turn.upright(90, 270, 0))
    }

    @Test
    fun `animations take the short way round`() {
        assertEquals(-90f, Turn.shortestTarget(0f, 270), 0f)
        assertEquals(90f, Turn.shortestTarget(0f, 90), 0f)
        assertEquals(0f, Turn.shortestTarget(-90f, 0), 0f)
        assertEquals(360f, Turn.shortestTarget(270f, 0), 0f)
    }
}
