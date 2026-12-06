package io.github.kayfgit.blackboard

import androidx.test.core.app.ApplicationProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HandwritingNetTest {
    private val net by lazy {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        HandwritingNet(context.assets.open("handwriting.bin").use { it.readBytes() })
    }

    @Test
    fun `half precision numbers decode exactly`() {
        assertEquals(1f, HandwritingNet.halfToFloat(0x3C00), 0f)
        assertEquals(-2f, HandwritingNet.halfToFloat(0xC000), 0f)
        assertEquals(65504f, HandwritingNet.halfToFloat(0x7BFF), 0f)
        assertEquals(0.333251953125f, HandwritingNet.halfToFloat(0x3555), 0f)
        assertEquals(5.9604645e-8f, HandwritingNet.halfToFloat(0x0001), 0f)
        assertEquals(6.097555e-5f, HandwritingNet.halfToFloat(0x03FF), 1e-12f)
        assertEquals(0f, HandwritingNet.halfToFloat(0x0000), 0f)
        assertEquals(Float.POSITIVE_INFINITY, HandwritingNet.halfToFloat(0x7C00), 0f)
        assertTrue(HandwritingNet.halfToFloat(0x7E00).isNaN())
    }

    @Test
    fun `the model ships with the app and knows its characters`() {
        assertEquals("0123456789ABDEFGHIJLMNQRTYabcdefghijklmnopqrstuvwxyz?!", net.classes)
    }

    @Test
    fun `it computes the same scores as the trained model`() {
        val bytes = javaClass.classLoader!!.getResourceAsStream("handwriting-vectors.bin")!!.use { it.readBytes() }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val count = buffer.int
        val classes = buffer.int
        assertEquals(net.classes.length, classes)
        val inputs = List(count) { FloatArray(HandwritingNet.SIZE * HandwritingNet.SIZE) { buffer.float } }
        val expected = List(count) { FloatArray(classes) { buffer.float } }
        for (i in 0 until count) {
            val actual = net.scores(inputs[i])
            val scale = max(1f, expected[i].maxOf { abs(it) })
            for (c in 0 until classes) {
                assertEquals("sample $i class ${net.classes[c]}", expected[i][c], actual[c], 1e-3f * scale)
            }
        }
    }

    @Test
    fun `files that are not a model are refused`() {
        assertThrows(IllegalArgumentException::class.java) { HandwritingNet("nope, not a model".toByteArray()) }
    }

    @Test
    fun `it reads simple printed handwriting`() {
        val recognizer = Recognizer(net)
        for ((expected, strokes) in Handwriting.samples) {
            assertEquals(expected, recognizer.recognize(strokes)?.text)
        }
    }
}
