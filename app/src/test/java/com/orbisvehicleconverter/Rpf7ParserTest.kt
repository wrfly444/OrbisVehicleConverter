package com.orbisvehicleconverter

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Rpf7ParserTest {
    private fun putU32(data: ByteArray, p: Int, value: Int) {
        repeat(4) { data[p + it] = (value ushr (8 * it)).toByte() }
    }

    @Test fun parsesMinimalPlainArchive() {
        val data = ByteArray(37)
        "RPF7".toByteArray().copyInto(data, 0)
        putU32(data, 4, 1)
        putU32(data, 8, 5)
        putU32(data, 12, 0)
        putU32(data, 16, 0)
        putU32(data, 20, 0x7FFFFF00)
        putU32(data, 24, 0)
        putU32(data, 28, 0)
        "root".toByteArray().copyInto(data, 32)
        val parsed = Rpf7Parser.parse(data)
        assertEquals(1, parsed.items.size)
        assertTrue(parsed.items[0] is Rpf7Parser.Item.Directory)
        assertEquals("root", parsed.items[0].name)
    }

    @Test fun rejectsTruncatedHeader() {
        try {
            Rpf7Parser.parse(byteArrayOf(1, 2, 3))
            throw AssertionError("Expected truncated header rejection")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("truncated"))
        }
    }

    @Test fun rejectsEncryptedTableWithoutKeys() {
        val data = ByteArray(16)
        "RPF7".toByteArray().copyInto(data, 0)
        putU32(data, 4, 1)
        putU32(data, 8, 0)
        putU32(data, 12, 0x0FEFFFFF)
        try {
            Rpf7Parser.parse(data)
            throw AssertionError("Expected encrypted table rejection")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("keys"))
        }
    }

    @Test fun extractsRawDeflateBinaryEntry() {
        val original = "synthetic vehicle metadata".toByteArray()
        val deflater = java.util.zip.Deflater(java.util.zip.Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(original)
        deflater.finish()
        val compressed = ByteArray(256)
        val compressedSize = deflater.deflate(compressed)
        deflater.end()
        val archive = ByteArray(512 + compressedSize)
        compressed.copyInto(archive, 512, 0, compressedSize)
        val entry = Rpf7Parser.Item.Binary("sample.meta", compressedSize.toLong(), 512L, original.size.toLong(), false)
        assertArrayEquals(original, Rpf7Parser.extractBinary(archive, entry))
    }


    @Test fun extractsRawResourceWithinBounds() {
        val archive = byteArrayOf(0, 1, 2, 3, 4)
        val entry = Rpf7Parser.Item.Resource("model.yft", 3L, 1L, 0L, 0L)
        assertArrayEquals(byteArrayOf(1, 2, 3), Rpf7Parser.extractRawResource(archive, entry))
    }

    @Test fun rejectsResourcePayloadOutsideArchive() {
        val entry = Rpf7Parser.Item.Resource("model.yft", 10L, 4L, 0L, 0L)
        try {
            Rpf7Parser.extractRawResource(byteArrayOf(1, 2, 3, 4), entry)
            throw AssertionError("Expected bounds rejection")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("outside"))
        }
    }

}
