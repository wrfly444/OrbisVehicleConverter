package com.orbisvehicleconverter

/**
 * Linear BC2/DXT3 and BC3/DXT5 block decoder.
 *
 * Input must already be in linear block order. This does not untile PS4 Orbis
 * GPU payloads; it is a bounded codec primitive for later pipeline stages.
 */
object Bc23TextureDecoder {
    fun decodeBc2Linear(data: ByteArray, width: Int, height: Int): ByteArray =
        decode(data, width, height, 16, ::decodeBc2Block)

    fun decodeBc3Linear(data: ByteArray, width: Int, height: Int): ByteArray =
        decode(data, width, height, 16, ::decodeBc3Block)

    private fun decode(
        data: ByteArray,
        width: Int,
        height: Int,
        bytesPerBlock: Int,
        decodeBlock: (ByteArray, Int) -> Array<IntArray>
    ): ByteArray {
        require(width in 1..16384 && height in 1..16384) { "BC2/BC3 dimensions are outside the supported range." }
        val blocksWide = (width + 3) / 4
        val blocksHigh = (height + 3) / 4
        val required = blocksWide.toLong() * blocksHigh.toLong() * bytesPerBlock
        require(required <= data.size.toLong()) { "BC2/BC3 source is too short: need $required bytes, have ${data.size}." }
        val outputSize = width.toLong() * height.toLong() * 4L
        require(outputSize <= MAX_OUTPUT_BYTES) { "Decoded BC2/BC3 image exceeds the 128 MiB safety limit." }
        val output = ByteArray(outputSize.toInt())
        var offset = 0
        for (by in 0 until blocksHigh) {
            for (bx in 0 until blocksWide) {
                val pixels = decodeBlock(data, offset)
                for (py in 0 until 4) {
                    val y = by * 4 + py
                    if (y >= height) continue
                    for (px in 0 until 4) {
                        val x = bx * 4 + px
                        if (x >= width) continue
                        val color = pixels[py * 4 + px]
                        val dst = (y * width + x) * 4
                        for (c in 0..3) output[dst + c] = color[c].toByte()
                    }
                }
                offset += bytesPerBlock
            }
        }
        return output
    }

    private fun decodeBc2Block(data: ByteArray, offset: Int): Array<IntArray> {
        val colors = decodeColorBlock(data, offset + 8)
        for (i in 0 until 16) {
            val packed = data[offset + i / 2].toInt() and 0xFF
            val alpha4 = if (i and 1 == 0) packed and 0x0F else packed ushr 4
            colors[i][3] = alpha4 * 17
        }
        return colors
    }

    private fun decodeBc3Block(data: ByteArray, offset: Int): Array<IntArray> {
        val colors = decodeColorBlock(data, offset + 8)
        val alpha0 = data[offset].toInt() and 0xFF
        val alpha1 = data[offset + 1].toInt() and 0xFF
        val palette = IntArray(8)
        palette[0] = alpha0
        palette[1] = alpha1
        if (alpha0 > alpha1) {
            for (i in 1..6) palette[i + 1] = ((7 - i) * alpha0 + i * alpha1) / 7
        } else {
            for (i in 1..4) palette[i + 1] = ((5 - i) * alpha0 + i * alpha1) / 5
            palette[6] = 0
            palette[7] = 255
        }
        var indices = 0L
        for (i in 0 until 6) indices = indices or ((data[offset + 2 + i].toLong() and 0xFFL) shl (8 * i))
        for (i in 0 until 16) {
            val index = ((indices ushr (3 * i)) and 7L).toInt()
            colors[i][3] = palette[index]
        }
        return colors
    }

    /** BC2/BC3 color blocks always use the four-color interpolation mode. */
    private fun decodeColorBlock(data: ByteArray, offset: Int): Array<IntArray> {
        val c0 = u16(data, offset)
        val c1 = u16(data, offset + 2)
        val a = rgb565(c0)
        val b = rgb565(c1)
        val palette = arrayOf(
            a, b,
            mix(a, b, 2, 1, 3),
            mix(a, b, 1, 2, 3)
        )
        val indices = u32(data, offset + 4)
        return Array(16) { i -> palette[((indices ushr (2 * i)) and 3L).toInt()].copyOf() }
    }

    private fun rgb565(v: Int): IntArray {
        val r = (v ushr 11) and 31
        val g = (v ushr 5) and 63
        val b = v and 31
        return intArrayOf((r * 255 + 15) / 31, (g * 255 + 31) / 63, (b * 255 + 15) / 31, 255)
    }

    private fun mix(a: IntArray, b: IntArray, wa: Int, wb: Int, d: Int) =
        intArrayOf((a[0] * wa + b[0] * wb) / d, (a[1] * wa + b[1] * wb) / d, (a[2] * wa + b[2] * wb) / d, 255)

    private fun u16(d: ByteArray, o: Int) = (d[o].toInt() and 255) or ((d[o + 1].toInt() and 255) shl 8)
    private fun u32(d: ByteArray, o: Int): Long =
        (d[o].toLong() and 255L) or ((d[o + 1].toLong() and 255L) shl 8) or
            ((d[o + 2].toLong() and 255L) shl 16) or ((d[o + 3].toLong() and 255L) shl 24)

    private const val MAX_OUTPUT_BYTES = 128L * 1024L * 1024L
}
