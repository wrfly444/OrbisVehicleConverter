package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Bc23TextureDecoderTest {
    private fun solidBlock(): ByteArray = ByteArray(16).apply {
        // BC2/BC3 color block: red endpoint, black endpoint, all indices = 0.
        this[8] = 0x00
        this[9] = 0xF8.toByte()
        this[10] = 0
        this[11] = 0
    }

    @Test fun decodesBc2ExplicitOpaqueAlpha() {
        val block = solidBlock()
        for (i in 0 until 8) block[i] = 0xFF.toByte()
        val rgba = Bc23TextureDecoder.decodeBc2Linear(block, 4, 4)
        assertEquals(64, rgba.size)
        assertEquals(255, rgba[0].toInt() and 255)
        assertEquals(255, rgba[3].toInt() and 255)
    }

    @Test fun decodesBc2FourBitAlpha() {
        val block = solidBlock()
        for (i in 0 until 8) block[i] = 0x08
        val rgba = Bc23TextureDecoder.decodeBc2Linear(block, 4, 4)
        assertEquals(136, rgba[3].toInt() and 255)
    }

    @Test fun decodesBc3EndpointAlpha() {
        val block = solidBlock()
        block[0] = 200.toByte()
        block[1] = 10
        // all 3-bit alpha indices are zero
        val rgba = Bc23TextureDecoder.decodeBc3Linear(block, 4, 4)
        assertEquals(200, rgba[3].toInt() and 255)
    }

    @Test fun clipsPartialBlocksAndRejectsShortInput() {
        assertEquals(3 * 2 * 4, Bc23TextureDecoder.decodeBc3Linear(solidBlock(), 3, 2).size)
        try {
            Bc23TextureDecoder.decodeBc2Linear(ByteArray(15), 4, 4)
            throw AssertionError("Expected short input rejection")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("too short"))
        }
    }
}
