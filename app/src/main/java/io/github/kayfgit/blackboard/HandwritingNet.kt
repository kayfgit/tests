package io.github.kayfgit.blackboard

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The character classifier trained by tools/handwriting/train.py, run with plain loops:
 * three 3x3 convolutions (each followed by ReLU and 2x2 max pooling) and two dense layers.
 * Input is a 28x28 image (row-major, 0..1); output is one score per character class.
 */
class HandwritingNet(bytes: ByteArray) {
    /** The character each output stands for; lower case also stands for look-alike capitals. */
    val classes: String
    private val conv1: Layer
    private val conv2: Layer
    private val conv3: Layer
    private val fc1: Layer
    private val fc2: Layer

    private class Layer(val weights: FloatArray, val bias: FloatArray)

    init {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = ByteArray(4).also { buffer.get(it) }
        require(String(magic, Charsets.US_ASCII) == "BBHW") { "Not a handwriting model" }
        require(buffer.int == 1) { "Unsupported handwriting model version" }
        val classCount = buffer.int
        classes = String(ByteArray(buffer.int).also { buffer.get(it) }, Charsets.UTF_8)
        require(classes.length == classCount)
        fun tensor(): FloatArray = FloatArray(buffer.int) { halfToFloat(buffer.short.toInt() and 0xFFFF) }
        fun layer() = Layer(tensor(), tensor())
        conv1 = layer()
        conv2 = layer()
        conv3 = layer()
        fc1 = layer()
        fc2 = layer()
        require(fc2.bias.size == classCount && !buffer.hasRemaining()) { "Malformed handwriting model" }
    }

    fun scores(image: FloatArray): FloatArray {
        require(image.size == SIZE * SIZE)
        var x = pool(conv(image, 1, SIZE, conv1), conv1.bias.size, SIZE)
        x = pool(conv(x, conv1.bias.size, SIZE / 2, conv2), conv2.bias.size, SIZE / 2)
        x = pool(conv(x, conv2.bias.size, SIZE / 4, conv3), conv3.bias.size, SIZE / 4)
        val hidden = dense(x, fc1).also { relu(it) }
        return dense(hidden, fc2)
    }

    /** 3x3 convolution with zero padding of 1 and ReLU; input is channels x size x size. */
    private fun conv(input: FloatArray, inChannels: Int, size: Int, layer: Layer): FloatArray {
        val outChannels = layer.bias.size
        val out = FloatArray(outChannels * size * size)
        val w = layer.weights
        for (o in 0 until outChannels) {
            val outBase = o * size * size
            for (y in 0 until size) {
                for (x in 0 until size) {
                    var sum = layer.bias[o]
                    for (c in 0 until inChannels) {
                        val inBase = c * size * size
                        val wBase = (o * inChannels + c) * 9
                        for (ky in 0 until 3) {
                            val iy = y + ky - 1
                            if (iy < 0 || iy >= size) continue
                            for (kx in 0 until 3) {
                                val ix = x + kx - 1
                                if (ix < 0 || ix >= size) continue
                                sum += w[wBase + ky * 3 + kx] * input[inBase + iy * size + ix]
                            }
                        }
                    }
                    out[outBase + y * size + x] = if (sum > 0f) sum else 0f
                }
            }
        }
        return out
    }

    /** 2x2 max pooling, rounding odd sizes down. */
    private fun pool(input: FloatArray, channels: Int, size: Int): FloatArray {
        val half = size / 2
        val out = FloatArray(channels * half * half)
        for (c in 0 until channels) {
            for (y in 0 until half) {
                for (x in 0 until half) {
                    val i = c * size * size + 2 * y * size + 2 * x
                    out[c * half * half + y * half + x] =
                        maxOf(maxOf(input[i], input[i + 1]), maxOf(input[i + size], input[i + size + 1]))
                }
            }
        }
        return out
    }

    private fun dense(input: FloatArray, layer: Layer): FloatArray {
        val outSize = layer.bias.size
        return FloatArray(outSize) { o ->
            var sum = layer.bias[o]
            val base = o * input.size
            for (i in input.indices) sum += layer.weights[base + i] * input[i]
            sum
        }
    }

    private fun relu(values: FloatArray) {
        for (i in values.indices) if (values[i] < 0f) values[i] = 0f
    }

    companion object {
        const val SIZE = 28

        /** IEEE 754 half precision to float. */
        fun halfToFloat(half: Int): Float {
            val sign = if (half and 0x8000 != 0) -1f else 1f
            val exponent = (half ushr 10) and 0x1F
            val mantissa = half and 0x3FF
            return when (exponent) {
                0 -> sign * mantissa * SUBNORMAL
                0x1F -> if (mantissa == 0) sign * Float.POSITIVE_INFINITY else Float.NaN
                else -> Float.fromBits(
                    ((half and 0x8000) shl 16) or ((exponent - 15 + 127) shl 23) or (mantissa shl 13),
                )
            }
        }

        private const val SUBNORMAL = 5.9604645e-8f // 2^-24
    }
}
