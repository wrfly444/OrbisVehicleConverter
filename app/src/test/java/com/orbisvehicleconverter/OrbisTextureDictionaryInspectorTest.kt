package com.orbisvehicleconverter

import java.util.zip.Deflater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbisTextureDictionaryInspectorTest {
    private fun putU16(data: ByteArray, offset: Int, value: Int) {
        data[offset] = value.toByte()
        data[offset + 1] = (value ushr 8).toByte()
    }

    private fun putU32(data: ByteArray, offset: Int, value: Long) {
        repeat(4) { data[offset + it] = (value ushr (8 * it)).toByte() }
    }

    private fun putU64(data: ByteArray, offset: Int, value: Long) {
        repeat(8) { data[offset + it] = (value ushr (8 * it)).toByte() }
    }

    private fun sampleOtd(
        version: Int = 13,
        dataPointer: Long = 0x60000000L,
        hashCount: Int = 1,
        secondMipOffset: Long = 16384L
    ): ByteArray {
        val system = ByteArray(1024)
        val graphics = ByteArray(4096)
        putU64(system, 0x20, 0x50000040L)
        putU16(system, 0x28, hashCount)
        putU16(system, 0x2A, 1)
        putU64(system, 0x30, 0x50000050L)
        putU16(system, 0x38, 1)
        putU16(system, 0x3A, 1)

        putU32(system, 0x40, 0x12345678)
        putU64(system, 0x50, 0x50000100L)
        val texture = 0x100
        system[texture + 0x10] = 71.toByte()
        system[texture + 0x11] = 2
        putU16(system, texture + 0x18, 64)
        putU16(system, texture + 0x1A, 32)
        putU64(system, texture + 0x28, 0x50000200L)
        putU64(system, texture + 0x48, dataPointer)
        putU32(system, texture + 0x50, 1280)
        putU64(system, texture + 0x58, 0x50000300L)
        "vehicle_diffuse".toByteArray().copyInto(system, 0x200)
        putU16(system, 0x300, 128)
        putU32(system, 0x302, 0)
        putU16(system, 0x308, 64)
        putU32(system, 0x30A, secondMipOffset)

        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(system + graphics)
        deflater.finish()
        val compressed = ByteArray(4096)
        val length = deflater.deflate(compressed)
        deflater.end()
        return ByteArray(16 + length).also {
            "RSC7".toByteArray().copyInto(it, 0)
            putU32(it, 4, version.toLong())
            putU32(it, 8, 0x08000001)
            putU32(it, 12, 0x01000000)
            compressed.copyInto(it, 16, 0, length)
        }
    }

    @Test fun readsOrbisTextureNamesFormatsAndMipRecords() {
        val report = OrbisTextureDictionaryInspector.inspect(sampleOtd())
        assertEquals(1, report.textureCount)
        val texture = report.textures.single()
        assertEquals("vehicle_diffuse", texture.name)
        assertEquals(71, texture.dxgiFormat)
        assertEquals("BC1/DXT1", texture.format)
        assertEquals(64, texture.width)
        assertEquals(32, texture.height)
        assertEquals(2, texture.mipLevels)
        assertEquals(1280L, texture.storedBytes)
        assertEquals(listOf(128, 64), texture.rowPitches)
        assertEquals(listOf(0L, 1024L), texture.mipOffsets)
        assertEquals(0, texture.dataOffset)
        assertTrue(texture.dataValid)
        assertTrue(texture.warnings.isEmpty())
    }

    @Test fun reportsInvalidGraphicsPayloadWithoutReadingOutsideIt() {
        val report = OrbisTextureDictionaryInspector.inspect(sampleOtd(dataPointer = 0x60000F80L))
        val texture = report.textures.single()
        assertFalse(texture.dataValid)
        assertTrue(texture.warnings.any { it.contains("outside the graphics segment") })
    }

    @Test fun warnsWhenMipOffsetsAreOutOfOrder() {
        val report = OrbisTextureDictionaryInspector.inspect(sampleOtd(secondMipOffset = 0L))
        val texture = report.textures.single()
        assertTrue(texture.warnings.any { it.contains("not strictly increasing") })
    }

    @Test fun rejectsInconsistentTextureAndHashCounts() {
        try {
            OrbisTextureDictionaryInspector.inspect(sampleOtd(hashCount = 0))
            throw AssertionError("Expected inconsistent count rejection")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("inconsistent"))
        }
    }

    @Test fun rejectsNonOrbisResourceVersion() {
        try {
            OrbisTextureDictionaryInspector.inspect(sampleOtd(version = 162))
            throw AssertionError("Expected version rejection")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("Expected Orbis texture dictionary resource version"))
        }
    }

    @Test fun routesRsc7OtdFilesToTheOrbisInspector() {
        val report = AssetInspector.inspect(sampleOtd(), "vehicle.otd")
        assertTrue(report.contains("Orbis OTD texture dictionary"))
        assertTrue(report.contains("vehicle_diffuse"))
        assertTrue(report.contains("PS4 texture tiling has not been decoded"))
    }
}
