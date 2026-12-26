package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Bc1TextureDecoderTest {
    @Test fun decodesSolidRedBlockToRgba() {
        // RGB565 red endpoint, second endpoint black, all texels select endpoint 0.
        val block = byteArrayOf(
            0x00, 0xF8.toByte(), 0x00, 0x00,
            0, 0, 0, 0
        )
        val rgba = Bc1TextureDecoder.decodeLinear(block, 4, 4)
        assertEquals(4 * 4 * 4, rgba.size)
        for (pixel in 0 until 16) {
            assertEquals(255, rgba[pixel * 4].toInt() and 0xFF)
            assertEquals(0, rgba[pixel * 4 + 1].toInt() and 0xFF)
            assertEquals(0, rgba[pixel * 4 + 2].toInt() and 0xFF)
            assertEquals(255, rgba[pixel * 4 + 3].toInt() and 0xFF)
        }
    }

    @Test fun clipsPartialEdgeBlocks() {
        val block = byteArrayOf(0x00, 0xF8.toByte(), 0, 0, 0, 0, 0, 0)
        assertEquals(3 * 2 * 4, Bc1TextureDecoder.decodeLinear(block, 3, 2).size)
    }

    @Test fun decodesBc1TransparentIndexInThreeColorMode() {
        val block = byteArrayOf(0, 0, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
        val rgba = Bc1TextureDecoder.decodeLinear(block, 4, 4)
        assertEquals(0, rgba[3].toInt() and 0xFF)
    }

    @Test fun rejectsShortAndOutOfBoundsInput() {
        try {
            Bc1TextureDecoder.decodeLinear(ByteArray(7), 4, 4)
            throw AssertionError("Expected short source rejection")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("too short"))
        }
        try {
            Bc1TextureDecoder.decodeLinear(ByteArray(8), 4, 4, dataOffset = 2, dataLength = 8)
            throw AssertionError("Expected source range rejection")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("outside"))
        }
    }
}
