package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.Deflater

class YftInspectorTest {
    private fun putU32(data: ByteArray, offset: Int, value: Int) {
        repeat(4) { data[offset + it] = (value ushr (8 * it)).toByte() }
    }

    private fun putU64(data: ByteArray, offset: Int, value: Long) {
        repeat(8) { data[offset + it] = (value ushr (8 * it)).toByte() }
    }

    private fun putU16(data: ByteArray, offset: Int, value: Int) {
        data[offset] = value.toByte()
        data[offset + 1] = (value ushr 8).toByte()
    }

    private fun putF32(data: ByteArray, offset: Int, value: Float) =
        putU32(data, offset, java.lang.Float.floatToRawIntBits(value))

    private fun sampleYft(version: Int = 162, withExtra: Boolean = false): ByteArray {
        val system = ByteArray(2048)
        putF32(system, 0x20, 1f)
        putF32(system, 0x24, 2f)
        putF32(system, 0x28, 3f)
        putF32(system, 0x2C, 8.5f)
        putU64(system, 0x30, 0x50000180L)
        // Minimal synthetic FragDrawable with one High LOD, one model, two geometry pointers.
        putU64(system, 0x180 + 0x50, 0x50000300L)
        putU64(system, 0x300, 0x50000320L)
        putU16(system, 0x308, 1)
        putU64(system, 0x320, 0x50000360L)
        putU64(system, 0x368, 0x50000380L)
        putU16(system, 0x370, 2)
        putU64(system, 0x380, 0x50000400L)
        putU64(system, 0x388, 0x50000480L)
        // Synthetic Geometry headers and one-byte-valid buffer targets.
        putU64(system, 0x400 + 0x18, 0x50000500L)
        putU64(system, 0x400 + 0x38, 0x50000510L)
        putU32(system, 0x400 + 0x58, 6)
        putU16(system, 0x400 + 0x60, 4)
        putU64(system, 0x480 + 0x18, 0x50000520L)
        putU64(system, 0x480 + 0x38, 0x50000530L)
        putU32(system, 0x480 + 0x58, 12)
        putU16(system, 0x480 + 0x60, 8)
        if (withExtra) {
            putU64(system, 0x38, 0x50000120L)
            putU32(system, 0x48, 1)
            putU64(system, 0x120, 0x50000190L)
        }
        putU64(system, 0x58, 0x50000100L)
        "test_vehicle".toByteArray().copyInto(system, 0x100)
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(system)
        deflater.finish()
        val compressed = ByteArray(1024)
        val length = deflater.deflate(compressed)
        deflater.end()
        return ByteArray(16 + length).also {
            "RSC7".toByteArray().copyInto(it, 0)
            putU32(it, 4, version)
            putU32(it, 8, 0x02000000)
            putU32(it, 12, 0)
            compressed.copyInto(it, 16, 0, length)
        }
    }

    @Test fun readsLegacyFragmentRootMetadata() {
        val report = YftInspector.inspect(sampleYft())
        assertEquals("test_vehicle", report.name)
        assertEquals(listOf(1f, 2f, 3f), report.boundCenter)
        assertEquals(8.5f, report.boundRadius)
        assertTrue(report.hasMainDrawable)
        assertEquals(0L, report.extraDrawableCount)
        assertEquals(0, report.physicsChildCount)
        assertTrue(report.warnings.isEmpty())
        assertEquals("SYSTEM", report.mainDrawable?.segment)
        assertEquals(0x180, report.mainDrawable?.offset)
        assertTrue(report.mainDrawable?.valid == true)
        assertTrue(report.extraDrawables.isEmpty())
    }



    @Test fun readsDrawableLodModelAndGeometryPointerCounts() {
        val report = YftInspector.inspect(sampleYft())
        val high = report.drawable!!.lods.single()
        assertEquals("High", high.level)
        assertEquals(1, high.modelCount)
        assertEquals(2, high.geometryCount)
        assertEquals(2, high.geometries.size)
        assertEquals(6L, high.geometries[0].indicesCount)
        assertEquals(4, high.geometries[0].verticesCount)
        assertTrue(high.geometries.all { it.vertexBufferValid && it.indexBufferValid && it.valid })
        assertEquals("SYSTEM", high.geometries[0].vertexBufferSegment)
        assertEquals(0x500, high.geometries[0].vertexBufferOffset)
        assertEquals(2048 - 0x500, high.geometries[0].vertexBufferAvailableBytes)
        assertEquals("SYSTEM", high.geometries[0].indexBufferSegment)
        assertEquals(0x510, high.geometries[0].indexBufferOffset)
        assertEquals(2048 - 0x510, high.geometries[0].indexBufferAvailableBytes)
        assertTrue(high.valid)
        assertTrue(report.drawable.warnings.isEmpty())
    }

    @Test fun warnsWhenGeometryBufferPointerIsOutOfBounds() {
        val resource = Rsc7ResourceReader.parse(sampleYft())
        putU64(resource.system, 0x400 + 0x18, 0x5000FFFFL)
        val report = YftInspector.inspect(packResource(resource.system))
        val high = report.drawable!!.lods.single()
        assertFalse(high.valid)
        assertFalse(high.geometries[0].vertexBufferValid)
        assertTrue(report.warnings.any { it.contains("missing or invalid buffer pointer") })
    }

    @Test fun validatesAndReportsExtraDrawablePointers() {
        val report = YftInspector.inspect(sampleYft(withExtra = true))
        assertEquals(1, report.extraDrawables.size)
        assertEquals(0x190, report.extraDrawables[0].offset)
        assertTrue(report.extraDrawables[0].valid)
        assertTrue(report.warnings.isEmpty())
    }

    @Test fun warnsWhenMainDrawablePointerIsOutOfBounds() {
        val bytes = sampleYft()
        val resource = Rsc7ResourceReader.parse(bytes)
        putU64(resource.system, 0x30, 0x5000FFFFL)
        val malformed = packResource(resource.system)
        val report = YftInspector.inspect(malformed)
        assertFalse(report.mainDrawable!!.valid)
        assertTrue(report.warnings.any { it.contains("Main drawable pointer") })
    }

    private fun packResource(system: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(system)
        deflater.finish()
        val compressed = ByteArray(1024)
        val length = deflater.deflate(compressed)
        deflater.end()
        return ByteArray(16 + length).also {
            "RSC7".toByteArray().copyInto(it, 0)
            putU32(it, 4, 162)
            putU32(it, 8, 0x02000000)
            compressed.copyInto(it, 16, 0, length)
        }
    }

    @Test fun rejectsUnsupportedYftVersion() {
        try {
            YftInspector.inspect(sampleYft(171))
            throw AssertionError("Expected unsupported version rejection")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("supports legacy version"))
        }
    }

    @Test fun rejectsNonFiniteBounds() {
        val bytes = sampleYft()
        val resource = Rsc7ResourceReader.parse(bytes)
        // Build a second fixture with a NaN bound radius.
        val system = resource.system
        putF32(system, 0x2C, Float.NaN)
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(system)
        deflater.finish()
        val compressed = ByteArray(1024)
        val length = deflater.deflate(compressed)
        deflater.end()
        val malformed = ByteArray(16 + length)
        "RSC7".toByteArray().copyInto(malformed, 0)
        putU32(malformed, 4, 162)
        putU32(malformed, 8, 0x08000000)
        compressed.copyInto(malformed, 16, 0, length)
        try {
            YftInspector.inspect(malformed)
            throw AssertionError("Expected invalid bounds rejection")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("invalid floating-point"))
        }
    }
}
