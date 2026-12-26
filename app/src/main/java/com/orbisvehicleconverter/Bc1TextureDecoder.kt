package com.orbisvehicleconverter

/**
 * Decodes linear BC1/DXT1 blocks into row-major RGBA8888 pixels.
 *
 * This is deliberately a codec primitive, not a PS4 texture untile routine.
 * Orbis tiled payloads must be untiled into linear block order before calling it.
 */
object Bc1TextureDecoder {
    fun decodeLinear(
        data: ByteArray,
        width: Int,
        height: Int,
        dataOffset: Int = 0,
        dataLength: Int = data.size - dataOffset
    ): ByteArray {
        require(width in 1..16384 && height in 1..16384) { "BC1 dimensions are outside the supported range." }
        require(dataOffset >= 0 && dataLength >= 0 && dataOffset <= data.size - dataLength) {
            "BC1 source range is outside the input buffer."
        }
        val blocksWide = (width + 3) / 4
        val blocksHigh = (height + 3) / 4
        val required = blocksWide.toLong() * blocksHigh.toLong() * 8L
        require(required <= dataLength.toLong()) {
            "BC1 source is too short: need $required bytes, have $dataLength."
        }
        val outputBytes = width.toLong() * height.toLong() * 4L
        require(outputBytes <= MAX_OUTPUT_BYTES) {
            "Decoded BC1 image exceeds the 128 MiB safety limit."
        }
        val output = ByteArray(outputBytes.toInt())
        var blockOffset = dataOffset
        for (blockY in 0 until blocksHigh) {
            for (blockX in 0 until blocksWide) {
                val c0 = u16(data, blockOffset)
                val c1 = u16(data, blockOffset + 2)
                val palette = palette(c0, c1)
                val indices = u32(data, blockOffset + 4)
                for (py in 0 until 4) {
                    val y = blockY * 4 + py
                    if (y >= height) continue
                    for (px in 0 until 4) {
                        val x = blockX * 4 + px
                        if (x >= width) continue
                        val index = ((indices ushr (2 * (py * 4 + px))) and 3L).toInt()
                        val color = palette[index]
                        val target = (y * width + x) * 4
                        output[target] = color[0].toByte()
                        output[target + 1] = color[1].toByte()
                        output[target + 2] = color[2].toByte()
                        output[target + 3] = color[3].toByte()
                    }
                }
                blockOffset += 8
            }
        }
        return output
    }

    private fun palette(c0: Int, c1: Int): Array<IntArray> {
        val a = rgb565(c0)
        val b = rgb565(c1)
        return if (c0 > c1) {
            arrayOf(
                a, b,
                mix(a, b, 2, 1, 3, 255),
                mix(a, b, 1, 2, 3, 255)
            )
        } else {
            arrayOf(
                a, b,
                mix(a, b, 1, 1, 2, 255),
                intArrayOf(0, 0, 0, 0)
            )
        }
    }

    private fun rgb565(value: Int): IntArray {
        val r = (value ushr 11) and 31
        val g = (value ushr 5) and 63
        val b = value and 31
        return intArrayOf((r * 255 + 15) / 31, (g * 255 + 31) / 63, (b * 255 + 15) / 31, 255)
    }

    private fun mix(a: IntArray, b: IntArray, wa: Int, wb: Int, divisor: Int, alpha: Int): IntArray =
        intArrayOf(
            (a[0] * wa + b[0] * wb) / divisor,
            (a[1] * wa + b[1] * wb) / divisor,
            (a[2] * wa + b[2] * wb) / divisor,
            alpha
        )

    private const val MAX_OUTPUT_BYTES = 128L * 1024L * 1024L

    private fun u16(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)

    private fun u32(data: ByteArray, offset: Int): Long =
        (data[offset].toLong() and 0xFFL) or
            ((data[offset + 1].toLong() and 0xFFL) shl 8) or
            ((data[offset + 2].toLong() and 0xFFL) shl 16) or
            ((data[offset + 3].toLong() and 0xFFL) shl 24)
}
