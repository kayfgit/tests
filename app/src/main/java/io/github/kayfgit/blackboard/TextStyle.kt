package io.github.kayfgit.blackboard

import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.sqrt

/** How text on the board looks, and how big a piece of text is. */
object TextStyle {
    /**
     * Font size (dp) for text typed with chalk of [thickness] dp. Grows gently, so thick chalk
     * still gives text that fits on a phone: about 11, 20 and 52 dp for the thinnest, the
     * default and the thickest chalk.
     */
    fun sizeFor(thickness: Float): Float = SIZE_PER_ROOT_THICKNESS * sqrt(thickness)

    private const val SIZE_PER_ROOT_THICKNESS = 13f

    /** Cap height of a typical sans-serif, as a fraction of font size, if the font can't say. */
    private const val TYPICAL_CAP_HEIGHT = 0.71f

    fun paint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

    /** Width and height of [text] at font [size]: the box a [TextItem] occupies. */
    fun measure(text: String, size: Float, paint: Paint = paint()): Pair<Float, Float> {
        paint.textSize = size
        val lines = text.split('\n')
        val width = lines.maxOf { paint.measureText(it) }
        return width to paint.fontSpacing * lines.size
    }

    /** Cap height as a fraction of font size: used to size recognized text like the handwriting. */
    fun capHeightRatio(paint: Paint = paint()): Float {
        val measuring = Paint(paint).apply { textSize = 100f }
        val bounds = android.graphics.Rect()
        measuring.getTextBounds("H", 0, 1, bounds)
        return if (bounds.height() > 0) bounds.height() / 100f else TYPICAL_CAP_HEIGHT
    }

    fun text(color: Int, anchor: WorldPoint, zoomLog2: Double, rotation: Double, size: Float, text: String): TextItem {
        val (width, height) = measure(text, size)
        return TextItem(color, anchor, zoomLog2, rotation, size, text, width, height)
    }
}
