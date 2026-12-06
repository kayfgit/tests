package io.github.kayfgit.blackboard

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The app must draw strokes for the model exactly as the training data was drawn. */
@RunWith(RobolectricTestRunner::class)
class RasterParityTest {
    @Test
    fun `strokes are drawn exactly like the training data`() {
        // Written by tools/handwriting/raster_fixture.py from raster.py, which drew the training set.
        val json = javaClass.classLoader!!.getResource("raster-vectors.json")!!.readText()
        val cases = JSONArray(json)
        assertTrue(cases.length() >= 5)
        for (c in 0 until cases.length()) {
            val case = cases.getJSONObject(c)
            val strokes = case.getJSONArray("strokes").let { list ->
                List(list.length()) { s ->
                    list.getJSONArray(s).let { p -> DoubleArray(p.length()) { p.getDouble(it) } }
                }
            }
            val expected = case.getJSONArray("image")
            val actual = Recognizer.rasterize(strokes)
            for (i in actual.indices) {
                assertEquals("case $c pixel $i", expected.getDouble(i).toFloat(), actual[i], 0.01f)
            }
        }
    }
}
