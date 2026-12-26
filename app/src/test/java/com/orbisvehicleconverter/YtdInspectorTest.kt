package com.orbisvehicleconverter

import java.util.zip.Deflater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YtdInspectorTest {
    private fun putU16(data: ByteArray, offset: Int, value: Int) {
        data[offset] = value.toByte()
        data[offset + 1] = (value ushr 8).toByte()
    }

    private fun putU32(data: ByteArray, offset: Int, value: Int) {
        repeat(4) { data[offset + it] = (value ushr (8 * it)).toByte() }
    }

    private fun putU64(data: ByteArray, offset: Int, value: Long) {
        repeat(8) { data[offset + it] = (value ushr (8 * it)).toByte() }
    }

    private fun sampleYtd(version: Int = 13, dataPointer: Long = 0x60000000L, graphicsBlock: ByteArray = ByteArray(8)): ByteArray {
        val system = ByteArray(1024)
        val graphics = ByteArray(512).also { graphicsBlock.copyInto(it, 0, 0, minOf(graphicsBlock.size, it.size)) }
        putU64(system, 0x20, 0x50000080L)
        putU16(system, 0x28, 1)
        putU32(system, 0x80, 0x12345678)
        putU64(system, 0x30, 0x50000090L)
        putU16(system, 0x38, 1)
        putU64(system, 0x90, 0x50000100L)

        putU64(system, 0x100 + 0x28, 0x50000200L)
        putU16(system, 0x100 + 0x50, 4)
        putU16(system, 0x100 + 0x52, 4)
        "DXT1".toByteArray().copyInto(system, 0x100 + 0x58)
        system[0x100 + 0x5D] = 1
        putU64(system, 0x100 + 0x70, dataPointer)
        "vehicle_diffuse".toByteArray().copyInto(system, 0x200)

        val plain = system + graphics
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(plain)
        deflater.finish()
        val compressed = ByteArray(4096)
        val length = deflater.deflate(compressed)
        deflater.end()
        return ByteArray(16 + length).also {
            "RSC7".toByteArray().copyInto(it, 0)
            putU32(it, 4, version)
            putU32(it, 8, 0x08000001)
            putU32(it, 12, 0x08000000)
            compressed.copyInto(it, 16, 0, length)
        }
    }

    @Test fun readsLegacyTextureDictionaryMetadata() {
        val report = YtdInspector.inspect(sampleYtd())
        assertEquals(1, report.textureCount)
        assertEquals(1, report.hashCount)
        val texture = report.textures.single()
        assertEquals("vehicle_diffuse", texture.name)
        assertEquals(4, texture.width)
        assertEquals(4, texture.height)
        assertEquals("DXT1", texture.format)
        assertEquals(1, texture.mipLevels)
        assertEquals(8L, texture.estimatedDataBytes)
        assertEquals("GRAPHICS", texture.dataSegment)
        assertEquals(0, texture.dataOffset)
        assertTrue(texture.dataValid)
        assertTrue(texture.warnings.isEmpty())
    }

    @Test fun warnsWhenTextureMipDataExceedsGraphicsSegment() {
        val report = YtdInspector.inspect(sampleYtd(dataPointer = 0x600001FFL))
        val texture = report.textures.single()
        assertFalse(texture.dataValid)
        assertTrue(texture.warnings.any { it.contains("extends beyond") })
    }

    @Test fun rejectsNonLegacyYtdResourceVersion() {
        try {
            YtdInspector.inspect(sampleYtd(version = 5))
            throw AssertionError("Expected unsupported YTD version rejection")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("Expected legacy YTD resource version"))
        }
    }

    @Test fun reportsYtdMetadataThroughAssetInspector() {
        val result = AssetInspector.inspect(sampleYtd(), "vehicle.ytd")
        assertTrue(result.contains("YTD texture dictionary (read-only)"))
        assertTrue(result.contains("vehicle_diffuse"))
        assertTrue(result.contains("texture pixels have not been decoded"))
    }

    @Test fun rejectsTexturePointerArrayInGraphicsSegment() {
        val bytes = sampleYtd()
        val resource = Rsc7ResourceReader.parse(bytes)
        putU64(resource.system, 0x30, 0x60000000L)
        try {
            YtdInspector.inspect(pack(resource.system, resource.graphics))
            throw AssertionError("Expected pointer segment rejection")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("must be in the system segment"))
        }
    }

    private fun pack(system: ByteArray, graphics: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(system + graphics)
        deflater.finish()
        val compressed = ByteArray(4096)
        val length = deflater.deflate(compressed)
        deflater.end()
        return ByteArray(16 + length).also {
            "RSC7".toByteArray().copyInto(it, 0)
            putU32(it, 4, 13)
            putU32(it, 8, 0x08000001)
            putU32(it, 12, 0x08000000)
            compressed.copyInto(it, 16, 0, length)
        }
    }

    @Test fun decodesFirstMipOfLinearDxt1TextureToRgba() {
        val redBlock = byteArrayOf(0x00, 0xF8.toByte(), 0, 0, 0, 0, 0, 0)
        val decoded = YtdInspector.decodeFirstMip(sampleYtd(graphicsBlock = redBlock), 0)
        assertEquals("vehicle_diffuse", decoded.name)
        assertEquals(4, decoded.width)
        assertEquals(4, decoded.height)
        assertEquals("DXT1", decoded.format)
        assertEquals(64, decoded.rgba.size)
        assertEquals(255, decoded.rgba[0].toInt() and 255)
        assertEquals(0, decoded.rgba[1].toInt() and 255)
        assertEquals(0, decoded.rgba[2].toInt() and 255)
        assertEquals(255, decoded.rgba[3].toInt() and 255)
    }

    @Test fun rejectsInvalidTextureIndexForDecode() {
        try {
            YtdInspector.decodeFirstMip(sampleYtd(), 1)
            throw AssertionError("Expected invalid texture index rejection")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("outside the YTD dictionary"))
        }
    }
}
