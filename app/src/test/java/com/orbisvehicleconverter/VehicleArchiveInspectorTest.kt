package com.orbisvehicleconverter

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleArchiveInspectorTest {
    private fun zipOf(vararg files: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            files.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    @Test fun inventoriesVehicleAssetsInZipAndFormatsRealCounts() {
        val archive = zipOf(
            "car/adder.yft" to byteArrayOf(1, 2),
            "car/adder_hi.yft" to byteArrayOf(3),
            "car/adder.ytd" to byteArrayOf(4),
            "car/vehicles.meta" to "<meta/>".toByteArray()
        )
        val report = VehicleArchiveInspector.inspectZip(ByteArrayInputStream(archive))
        assertEquals(4, report.entryCount)
        assertEquals(11L, report.expandedBytes)
        assertEquals(2, report.modelFiles.size)
        assertEquals(1, report.textureFiles.size)
        assertEquals(1, report.metaFiles.size)
        val formatted = report.format()
        assertTrue(formatted.contains("Vehicle model files (.yft/.ydr/.ydd): 2"))
        assertTrue(formatted.contains("Texture files (.ytd/.otd): 1"))
        assertTrue(formatted.contains("Metadata files: 1"))
        assertTrue(formatted.contains("no PS4 DLC.RPF was created"))
    }

    @Test fun rejectsZipSlipPaths() {
        val archive = zipOf("../outside.yft" to byteArrayOf(1))
        try {
            VehicleArchiveInspector.inspectZip(ByteArrayInputStream(archive))
            throw AssertionError("Expected unsafe path rejection")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("Unsafe archive path"))
        }
    }

    @Test fun rejectsWindowsStyleTraversalPaths() {
        val archive = zipOf("folder\\..\\outside.yft" to byteArrayOf(1))
        try {
            VehicleArchiveInspector.inspectZip(ByteArrayInputStream(archive))
            throw AssertionError("Expected unsafe path rejection")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("Unsafe archive path"))
        }
    }
}
