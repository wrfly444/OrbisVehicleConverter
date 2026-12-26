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

    @Test fun inventoriesVehicleAssetsInZip() {
        val archive = zipOf(
            "car/adder.yft" to byteArrayOf(1, 2),
            "car/adder_hi.yft" to byteArrayOf(3),
            "car/adder.ytd" to byteArrayOf(4),
            "car/vehicles.meta" to "<meta/>".toByteArray()
        )
        val report = VehicleArchiveInspector.inspectZip(ByteArrayInputStream(archive))
        assertEquals(4, report.entryCount)
        assertEquals(2, report.modelFiles.size)
        assertEquals(1, report.textureFiles.size)
        assertEquals(1, report.metaFiles.size)
        assertTrue(report.format().contains("no PC-to-PS4 conversion"))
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
}
