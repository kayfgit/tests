package io.github.kayfgit.blackboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The recogniser's own logic (splitting, spacing, case, digits, punctuation, placement), with a
 * scripted classifier that "reads" each character it is asked about in order.
 */
class RecognizerTest {
    private val classes = "0123456789ABDEFGHIJLMNQRTYabcdefghijklmnopqrstuvwxyz?!"

    /** A page of handwriting; letters are boxes because the scripted classifier ignores shapes. */
    private class Page {
        val strokes = ArrayList<DoubleArray>()
        val script = StringBuilder()

        /** The classifier's second choice for some characters, by position in [script]. */
        val runnerUp = HashMap<Int, Char>()
        var x = 0.0

        /** A letter of [height] sitting on [baseline], read as [char]. */
        fun letter(
            char: Char,
            height: Double = 100.0,
            width: Double = 40.0,
            baseline: Double = 100.0,
            below: Double = 0.0,
        ) {
            val top = baseline - height
            val bottom = baseline + below
            strokes += doubleArrayOf(x, top, x + width, top, x + width, bottom, x, bottom, x, top)
            script.append(char)
            x += width + LETTER_GAP
        }

        /** An "i": a stem and a dot above it. */
        fun i(baseline: Double = 100.0) {
            strokes += doubleArrayOf(x + 5, baseline - 60, x + 5, baseline)
            strokes += doubleArrayOf(x + 4, baseline - 80, x + 6, baseline - 76)
            script.append('i')
            x += 10 + LETTER_GAP
        }

        fun dot(baseline: Double = 100.0) {
            strokes += doubleArrayOf(x, baseline - 6, x + 6, baseline)
            x += 6 + LETTER_GAP
        }

        fun comma(baseline: Double = 100.0) {
            strokes += doubleArrayOf(x + 6, baseline - 6, x, baseline + 14)
            x += 6 + LETTER_GAP
        }

        fun space() {
            x += WORD_GAP - LETTER_GAP
        }

        fun word(text: String, baseline: Double = 100.0) {
            for (c in text) {
                when {
                    c == ' ' -> space()
                    c == 'i' -> i(baseline)
                    c.isUpperCase() || c.isDigit() || c in "bdfhklt" -> letter(c, 100.0, baseline = baseline)
                    c in "gjpqy" -> letter(c, 60.0, baseline = baseline, below = 35.0)
                    else -> letter(c, 60.0, baseline = baseline)
                }
            }
        }
    }

    private fun read(page: Page): RecognizedText? {
        var next = 0
        val recognizer = Recognizer(classes) { image ->
            assertEquals(HandwritingNet.SIZE * HandwritingNet.SIZE, image.size)
            val second = page.runnerUp[next]
            val char = page.script[next++]
            FloatArray(classes.length) {
                when (classes[it]) {
                    char -> 1f
                    second -> 0.5f
                    else -> 0f
                }
            }
        }
        return recognizer.recognize(page.strokes).also {
            assertEquals("every character was read once", page.script.length, next)
        }
    }

    @Test
    fun `nothing written reads as nothing`() {
        assertNull(Recognizer(classes) { FloatArray(classes.length) }.recognize(emptyList()))
    }

    @Test
    fun `letters are read in order, and wide gaps are spaces`() {
        val page = Page().apply { word("Hi there") }
        assertEquals("Hi there", read(page)!!.text)
    }

    @Test
    fun `the dot of an i belongs to the i`() {
        val page = Page().apply { word("iii") }
        assertEquals("iii", read(page)!!.text)
    }

    @Test
    fun `letters that look the same in both cases take their case from their height`() {
        // The classifier only knows small o, s, w; their height next to H and n decides.
        val small = Page().apply { word("Hnosw") }
        assertEquals("Hnosw", read(small)!!.text)
        val big = Page().apply {
            word("Hn")
            letter('o', 100.0)
            letter('s', 95.0)
            letter('w', 100.0)
        }
        assertEquals("HnOSW", read(big)!!.text)
    }

    @Test
    fun `look-alikes follow the rest of the word`() {
        val number = Page().apply {
            letter('1')
            letter('o', 100.0)
            letter('5')
            letter('8')
        }
        assertEquals("1058", read(number)!!.text)
        val word = Page().apply { word("he11o") }
        assertEquals("hello", read(word)!!.text)
    }

    @Test
    fun `in a number every character is read as its likeliest digit`() {
        val page = Page().apply {
            letter('1')
            runnerUp[script.length] = '7'
            letter('T')
            letter('3')
        }
        assertEquals("173", read(page)!!.text)
    }

    @Test
    fun `a digit on its own or among letters stays as read when nothing looks alike`() {
        val page = Page().apply {
            letter('7')
            space()
            letter('A')
            runnerUp[script.length] = 'a'
            letter('4')
        }
        assertEquals("7 A4", read(page)!!.text)
    }

    @Test
    fun `small marks are punctuation`() {
        val page = Page().apply {
            word("Hi")
            comma()
            space()
            word("yes")
            dot()
        }
        assertEquals("Hi, yes.", read(page)!!.text)
    }

    @Test
    fun `lines written below each other become lines of text`() {
        val page = Page().apply {
            word("ab")
            x = 0.0
            word("cd", baseline = 260.0)
        }
        assertEquals("ab\ncd", read(page)!!.text)
    }

    @Test
    fun `it says where the text was written and how big`() {
        val page = Page().apply {
            x = 30.0
            word("Hey", baseline = 400.0)
        }
        val result = read(page)!!
        assertEquals(30.0, result.left, 1e-9)
        assertEquals("the y's tail does not move the baseline", 400.0, result.baseline, 1e-9)
        assertEquals(100.0, result.capHeight, 1e-9)
    }

    @Test
    fun `characters are drawn centred into the network's picture`() {
        val image = Recognizer.rasterize(listOf(doubleArrayOf(0.0, 0.0, 500.0, 0.0)))
        val size = HandwritingNet.SIZE
        fun at(x: Int, y: Int) = image[y * size + x]
        assertEquals(1f, at(size / 2, size / 2), 0f)
        assertEquals(1f, at(5, size / 2), 0f)
        assertEquals("the line spans 20 of 28 pixels", 0f, at(1, size / 2), 0f)
        assertEquals(0f, at(size / 2, size / 2 - 3), 0f)
        assertTrue(image.all { it in 0f..1f })
    }

    @Test
    fun `strokes keep their shape when drawn into the picture`() {
        val tall = Recognizer.rasterize(listOf(doubleArrayOf(0.0, 0.0, 0.0, 80.0)))
        val size = HandwritingNet.SIZE
        val inkedRows = (0 until size).count { y -> (0 until size).any { tall[y * size + it] > 0.5f } }
        val inkedCols = (0 until size).count { x -> (0 until size).any { tall[it * size + x] > 0.5f } }
        assertTrue("rows $inkedRows", inkedRows in 20..22)
        assertTrue("cols $inkedCols", inkedCols <= 3)
    }

    companion object {
        const val LETTER_GAP = 10.0
        const val WORD_GAP = 60.0
    }
}
