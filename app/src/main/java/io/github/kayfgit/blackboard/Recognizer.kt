package io.github.kayfgit.blackboard

import kotlin.math.max
import kotlin.math.min

/** Text read from handwriting, with where it was written (upright screen pixels, y down). */
data class RecognizedText(
    val text: String,
    val left: Double,
    /** Baseline of the first line: where letters without descenders sit. */
    val baseline: Double,
    /** Height of capital letters in the handwriting. */
    val capHeight: Double,
)

/**
 * Reads printed handwriting: splits the strokes into lines and characters, classifies each
 * character with [classify] and tidies the result (letter case from heights, digits next to
 * digits, punctuation from size and position).
 *
 * Strokes are polylines (x, y interleaved) in an upright frame: reading left to right, y down.
 */
class Recognizer(private val classes: String, private val classify: (FloatArray) -> FloatArray) {
    constructor(net: HandwritingNet) : this(net.classes, net::scores)

    private class Box(var left: Double, var top: Double, var right: Double, var bottom: Double) {
        val width get() = right - left
        val height get() = bottom - top
        val size get() = max(width, height)
        val centerX get() = (left + right) / 2
        val centerY get() = (top + bottom) / 2

        fun add(other: Box) {
            left = min(left, other.left)
            top = min(top, other.top)
            right = max(right, other.right)
            bottom = max(bottom, other.bottom)
        }
    }

    private class Glyph(val strokes: List<DoubleArray>, val box: Box) {
        var char = ' '
        var scores = FloatArray(0)
    }

    fun recognize(strokes: List<DoubleArray>): RecognizedText? {
        if (strokes.isEmpty()) return null
        val boxes = strokes.map(::boxOf)
        // Upper quartile, not the median: in "iii" half the strokes are dots.
        val typical = percentile(boxes.map { it.size }, 0.75).coerceAtLeast(1.0)
        val lines = splitLines(strokes.indices.toList(), boxes, typical)
        val texts = ArrayList<String>()
        var first: Triple<Double, Double, Double>? = null
        for (line in lines) {
            val glyphs = splitGlyphs(line, strokes, boxes)
            if (glyphs.isEmpty()) continue
            gapThreshold = spaceThreshold(glyphs)
            val metrics = read(glyphs)
            texts += spaced(glyphs)
            if (first == null) first = Triple(glyphs.minOf { it.box.left }, metrics.first, metrics.second)
        }
        val (left, baseline, capHeight) = first ?: return null
        val text = texts.joinToString("\n").trim()
        return if (text.isEmpty()) null else RecognizedText(text, left, baseline, capHeight)
    }

    /** Groups strokes into lines by vertical overlap; small marks (dots, commas) join the nearest line. */
    private fun splitLines(indices: List<Int>, boxes: List<Box>, typical: Double): List<List<Int>> {
        val (big, small) = indices.partition { boxes[it].size >= SMALL_MARK * typical }
        val lines = ArrayList<Pair<Box, MutableList<Int>>>()
        for (i in big.sortedBy { boxes[it].centerY }) {
            val b = boxes[i]
            val line = lines.firstOrNull { (span, _) ->
                val overlap = min(span.bottom, b.bottom) - max(span.top, b.top)
                overlap >= LINE_OVERLAP * min(b.height, span.height) || b.centerY in span.top..span.bottom
            }
            if (line == null) {
                lines += Box(b.left, b.top, b.right, b.bottom) to mutableListOf(i)
            } else {
                line.first.add(b)
                line.second += i
            }
        }
        if (lines.isEmpty()) return listOf(indices)
        for (i in small) {
            val b = boxes[i]
            val line = lines.minBy { (span, _) ->
                when {
                    b.centerY < span.top -> span.top - b.centerY
                    b.centerY > span.bottom -> b.centerY - span.bottom
                    else -> 0.0
                }
            }
            line.second += i
        }
        return lines.sortedBy { it.first.top }.map { it.second }
    }

    /** Groups a line's strokes into characters: strokes that overlap sideways belong together. */
    private fun splitGlyphs(line: List<Int>, strokes: List<DoubleArray>, boxes: List<Box>): List<Glyph> {
        val lineHeight = line.maxOf { boxes[it].bottom } - line.minOf { boxes[it].top }
        val parent = line.associateWith { it }.toMutableMap()
        fun root(i: Int): Int {
            var r = i
            while (parent.getValue(r) != r) r = parent.getValue(r)
            return r
        }
        // Thin strokes (the stem of an i, its dot) count as at least this wide, so a dot right
        // above a perfectly straight stem still overlaps it.
        val minWidth = SKINNY * lineHeight
        fun left(i: Int) = min(boxes[i].left, boxes[i].centerX - minWidth / 2)
        fun right(i: Int) = max(boxes[i].right, boxes[i].centerX + minWidth / 2)
        for (a in line) {
            for (b in line) {
                if (a >= b) continue
                val overlap = min(right(a), right(b)) - max(left(a), left(b))
                val narrower = min(right(a) - left(a), right(b) - left(b))
                if (overlap >= GLYPH_OVERLAP * narrower) parent[root(a)] = root(b)
            }
        }
        return line.groupBy(::root).values.map { members ->
            val box = members.map {
                boxes[it]
            }.reduce { acc, b -> Box(acc.left, acc.top, acc.right, acc.bottom).also { it.add(b) } }
            Glyph(members.map { strokes[it] }, box)
        }.sortedBy { it.box.left }
    }

    /**
     * Classifies every glyph of a line. Returns the line's baseline, cap height and the typical
     * glyph height (used to find spaces).
     */
    private fun read(glyphs: List<Glyph>): Triple<Double, Double, Double> {
        val reference = percentile(glyphs.map { it.box.height }, 0.75).coerceAtLeast(1.0)
        val top = glyphs.minOf { it.box.top }
        val bottom = glyphs.maxOf { it.box.bottom }
        for (glyph in glyphs) {
            val box = glyph.box
            if (box.size < SMALL_MARK * reference) {
                glyph.char = when {
                    box.width > DASH_RATIO * box.height -> '-'
                    box.centerY < top + (bottom - top) * 0.4 -> '\''
                    box.height > COMMA_RATIO * box.width -> ','
                    else -> '.'
                }
            } else if (box.width > DASH_RATIO * box.height && box.height < SMALL_MARK * reference) {
                glyph.char = '-'
            } else {
                glyph.scores = classify(rasterize(glyph.strokes))
                glyph.char = classes[glyph.scores.indices.maxBy { glyph.scores[it] }]
            }
        }
        // Heights of letters whose case is unambiguous tell how tall capitals and small letters are here.
        val tall = glyphs.filter { it.char in TALL }.map { it.box.height }
        val small = glyphs.filter { it.char in X_HEIGHT }.map { it.box.height }
        val capHeight = if (tall.isNotEmpty()) {
            median(tall)
        } else if (small.isNotEmpty()) {
            median(small) * CAP_PER_X
        } else {
            reference
        }
        val xHeight = if (small.isNotEmpty()) median(small) else capHeight / CAP_PER_X
        val threshold = (capHeight + xHeight) / 2
        fixDigitsAndLetters(glyphs)
        for (glyph in glyphs) {
            if (glyph.char in SAME_SHAPE) {
                val upper = if (tall.isEmpty() && small.isEmpty()) false else glyph.box.height > threshold
                glyph.char = if (upper) glyph.char.uppercaseChar() else glyph.char
            }
        }
        val sitting = glyphs.filter { it.char !in DESCENDERS && it.char !in "'-" }.map { it.box.bottom }
        val baseline = if (sitting.isNotEmpty()) median(sitting) else bottom
        return Triple(baseline, capHeight, reference)
    }

    /**
     * A mostly-digit word is a number: each character becomes its likeliest digit. In other words,
     * digits that look like letters become those letters.
     */
    private fun fixDigitsAndLetters(glyphs: List<Glyph>) {
        for (word in words(glyphs)) {
            val readable = word.filter { it.scores.isNotEmpty() }
            if (readable.isEmpty()) continue
            val digits = readable.count { it.char.isDigit() || it.char in TO_DIGIT }
            val strongDigits = readable.count { it.char.isDigit() }
            val number = readable.size > 1 && strongDigits * 2 >= readable.size && digits * 2 > readable.size
            for (glyph in readable) {
                if (number) {
                    glyph.char = classes[digitIndices.maxBy { glyph.scores[it] }]
                } else if (readable.size > 1 || !glyph.char.isDigit()) {
                    TO_LETTER[glyph.char]?.let { glyph.char = it }
                }
            }
        }
    }

    private val digitIndices = classes.indices.filter { classes[it].isDigit() }

    /** Gap wider than this (pixels) between characters is a space; set per line. */
    private var gapThreshold = 0.0

    private fun words(glyphs: List<Glyph>): List<List<Glyph>> {
        val words = ArrayList<MutableList<Glyph>>()
        for ((i, glyph) in glyphs.withIndex()) {
            if (i == 0 ||
                glyph.box.left - glyphs[i - 1].box.right > gapThreshold
            ) {
                words += mutableListOf(glyph)
            } else {
                words.last() +=
                    glyph
            }
        }
        return words
    }

    /** The line as text, with spaces where gaps are wider than letters are apart. */
    private fun spaced(glyphs: List<Glyph>): String {
        val builder = StringBuilder()
        for ((i, glyph) in glyphs.withIndex()) {
            if (i > 0 && glyph.box.left - glyphs[i - 1].box.right > gapThreshold) builder.append(' ')
            builder.append(glyph.char)
        }
        return builder.toString()
    }

    private fun boxOf(stroke: DoubleArray): Box {
        var left = Double.MAX_VALUE
        var top = Double.MAX_VALUE
        var right = -Double.MAX_VALUE
        var bottom = -Double.MAX_VALUE
        for (i in stroke.indices step 2) {
            left = min(left, stroke[i])
            right = max(right, stroke[i])
            top = min(top, stroke[i + 1])
            bottom = max(bottom, stroke[i + 1])
        }
        return Box(left, top, right, bottom)
    }

    /** How wide a gap between characters has to be to count as a space, for one line. */
    private fun spaceThreshold(glyphs: List<Glyph>): Double {
        val reference = percentile(glyphs.map { it.box.height }, 0.75)
        val gaps = glyphs.zipWithNext { a, b -> b.box.left - a.box.right }.filter { it > 0 }
        val letterGap = if (gaps.isEmpty()) 0.0 else percentile(gaps, 0.35)
        return max(SPACE_MIN * reference, SPACE_PER_GAP * letterGap)
    }

    companion object {
        /** Thickness of the line the network was trained on, in its 28 px image. */
        const val INK = 2.2f

        /** Characters are fitted into a box this many pixels wide, centred in the image. */
        const val BOX = 20.0

        private const val SMALL_MARK = 0.33
        private const val LINE_OVERLAP = 0.5
        private const val GLYPH_OVERLAP = 0.45
        private const val SKINNY = 0.15
        private const val DASH_RATIO = 2.5
        private const val COMMA_RATIO = 1.6
        private const val CAP_PER_X = 1.45
        private const val SPACE_MIN = 0.42
        private const val SPACE_PER_GAP = 2.2

        private const val TALL = "ABDEFGHIJLMNQRTYbdfhklt0123456789?!"
        private const val X_HEIGHT = "aemnr"
        private const val SAME_SHAPE = "ckopsuvwxz"
        private const val DESCENDERS = "gjpqy,"

        /** Letters that are often a digit written quickly. */
        private const val TO_DIGIT = "oODlIzsSBgqbGT"

        private val TO_LETTER = mapOf('0' to 'o', '1' to 'l', '5' to 's', '2' to 'z', '8' to 'B')

        /** Draws a glyph's strokes into the network's 28x28 input, like tools/handwriting/raster.py. */
        fun rasterize(strokes: List<DoubleArray>): FloatArray {
            var left = Double.MAX_VALUE
            var top = Double.MAX_VALUE
            var right = -Double.MAX_VALUE
            var bottom = -Double.MAX_VALUE
            for (s in strokes) {
                for (i in s.indices step 2) {
                    left = min(left, s[i])
                    right = max(right, s[i])
                    top = min(top, s[i + 1])
                    bottom = max(bottom, s[i + 1])
                }
            }
            val scale = BOX / max(max(right - left, bottom - top), 1e-6)
            val cx = (left + right) / 2
            val cy = (top + bottom) / 2
            val size = HandwritingNet.SIZE
            val image = FloatArray(size * size)
            val reach = INK / 2 + 0.5
            for (s in strokes) {
                val n = s.size / 2
                for (i in 0 until n) {
                    val ax = (s[2 * i] - cx) * scale + size / 2.0
                    val ay = (s[2 * i + 1] - cy) * scale + size / 2.0
                    val j = if (i + 1 < n) i + 1 else i
                    val bx = (s[2 * j] - cx) * scale + size / 2.0
                    val by = (s[2 * j + 1] - cy) * scale + size / 2.0
                    val x0 = max(0, (min(ax, bx) - reach).toInt())
                    val x1 = min(size - 1, (max(ax, bx) + reach).toInt())
                    val y0 = max(0, (min(ay, by) - reach).toInt())
                    val y1 = min(size - 1, (max(ay, by) + reach).toInt())
                    for (y in y0..y1) {
                        for (x in x0..x1) {
                            val d = Geometry.distanceToSegment(x + 0.5, y + 0.5, ax, ay, bx, by)
                            val v = (reach - d).toFloat().coerceIn(0f, 1f)
                            if (v > image[y * size + x]) image[y * size + x] = v
                        }
                    }
                }
            }
            return image
        }

        private fun median(values: List<Double>): Double = percentile(values, 0.5)

        private fun percentile(values: List<Double>, p: Double): Double {
            if (values.isEmpty()) return 0.0
            val sorted = values.sorted()
            return sorted[((sorted.size - 1) * p).toInt()]
        }
    }
}
