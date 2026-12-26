package com.orbisvehicleconverter

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.Deflater

class Rsc7ResourceReaderTest {
    private fun putU32(data: ByteArray, offset: Int, value: Int) {
        repeat(4) { data[offset + it] = (value ushr (8 * it)).toByte() }
    }

    private fun sampleResource(): ByteArray {
        val system = ByteArray(512) { (it and 0x7F).toByte() }
        val graphics = ByteArray(512) { (it and 0x3F).toByte() }
        val plain = system + graphics
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(plain)
        deflater.finish()
        val compressed = ByteArray(2048)
        val length = deflater.deflate(compressed)
        deflater.end()
        val result = ByteArray(16 + length)
        "RSC7".toByteArray().copyInto(result, 0)
        putU32(result, 4, 162)
        putU32(result, 8, 0x08000000)
        putU32(result, 12, 0x08000000)
        compressed.copyInto(result, 16, 0, length)
        return result
    }

    @Test fun parsesHeaderAndDecompressesBothSegments() {
        val resource = Rsc7ResourceReader.parse(sampleResource())
        assertEquals(162L, resource.header.version)
        assertEquals(512, resource.system.size)
        assertEquals(512, resource.graphics.size)
        assertArrayEquals(ByteArray(512) { (it and 0x7F).toByte() }, resource.system)
        assertArrayEquals(ByteArray(512) { (it and 0x3F).toByte() }, resource.graphics)
    }

    @Test fun rejectsRsc8AndFxapSignatures() {
        for (magic in listOf("RSC8", "FXAP")) {
            val bytes = ByteArray(16)
            magic.toByteArray().copyInto(bytes)
            try {
                Rsc7ResourceReader.parseHeader(bytes)
                throw AssertionError("Expected unsupported signature rejection")
            } catch (e: IllegalArgumentException) {
                assertTrue(e.message!!.contains("not supported") || e.message!!.contains("FXAP"))
            }
        }
    }

    @Test fun rejectsTruncatedHeader() {
        try {
            Rsc7ResourceReader.parseHeader(byteArrayOf(1, 2, 3))
            throw AssertionError("Expected truncated header rejection")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("truncated"))
        }
    }

    @Test fun decodesPageCountSize() {
        assertEquals(512L, Rsc7ResourceReader.resourceSizeFromFlags(0x08000000L))
        assertEquals(1024L, Rsc7ResourceReader.resourceSizeFromFlags(0x08000001L))
    }

    @Test fun acceptsExactSizeStoredResourceBody() {
        val bytes = ByteArray(16 + 1024)
        "RSC7".toByteArray().copyInto(bytes, 0)
        putU32(bytes, 4, 162)
        putU32(bytes, 8, 0x08000000)
        putU32(bytes, 12, 0x08000000)
        for (i in 0 until 1024) bytes[16 + i] = (i and 0xFF).toByte()
        val resource = Rsc7ResourceReader.parse(bytes)
        assertEquals(512, resource.system.size)
        assertEquals(512, resource.graphics.size)
        assertEquals(0, resource.system[0].toInt())
        assertEquals(0xFF.toByte(), resource.graphics[255])
    }

}
