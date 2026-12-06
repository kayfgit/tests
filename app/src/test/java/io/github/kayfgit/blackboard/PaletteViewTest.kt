package io.github.kayfgit.blackboard

import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PaletteViewTest {
    private lateinit var palette: PaletteView
    private var picked: Int? = null

    @Before
    fun setUp() {
        picked = null
        palette =
            PaletteView(ApplicationProvider.getApplicationContext(), Chalk.colors, Chalk.colors[0]) { picked = it }
        val spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        palette.measure(spec, spec)
        palette.layout(0, 0, palette.measuredWidth, palette.measuredHeight)
    }

    private fun tap(index: Int) = Touch(palette).stroke(palette.swatchCenterX(index) to palette.swatchCenterY())

    @Test
    fun `every color gets a swatch`() {
        assertEquals(Chalk.colors.size, palette.colors.size)
        assertTrue(palette.measuredWidth > palette.measuredHeight * Chalk.colors.size / 2)
        for (i in Chalk.colors.indices) {
            assertEquals(
                i,
                palette.indexAt(palette.swatchCenterX(i), palette.swatchCenterY()),
            )
        }
    }

    @Test
    fun `starts with the board's color selected`() {
        val other = PaletteView(ApplicationProvider.getApplicationContext(), Chalk.colors, Chalk.colors[4]) {}
        assertEquals(4, other.selectedIndex)
        assertEquals(0, palette.selectedIndex)
    }

    @Test
    fun `tapping a swatch picks its color`() {
        tap(3)
        assertEquals(Chalk.colors[3], picked)
        assertEquals(3, palette.selectedIndex)
        tap(Chalk.colors.lastIndex)
        assertEquals(Chalk.colors.last(), picked)
    }

    @Test
    fun `sliding off a swatch picks nothing`() {
        val touch = Touch(palette)
        touch.down(0, palette.swatchCenterX(1), palette.swatchCenterY())
        touch.move(0 to (palette.swatchCenterX(5) to palette.swatchCenterY()))
        touch.up(0)
        assertNull(picked)
        assertEquals(0, palette.selectedIndex)
    }

    @Test
    fun `touches outside the strip hit nothing`() {
        assertEquals(-1, palette.indexAt(-5f, 5f))
        assertEquals(-1, palette.indexAt(5f, palette.measuredHeight + 5f))
    }
}
