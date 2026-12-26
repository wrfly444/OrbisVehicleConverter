package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Rpf7MetaScannerTest {
    private fun putU32(data: ByteArray, p: Int, value: Int) {
        repeat(4) { data[p + it] = (value ushr (8 * it)).toByte() }
    }

    private fun putU24(data: ByteArray, p: Int, value: Int) {
        repeat(3) { data[p + it] = (value ushr (8 * it)).toByte() }
    }

    private fun archiveWithMeta(): ByteArray {
        val payload = "<CVehicleModelInfo><modelName>TESTCAR</modelName><handlingId>TEST</handlingId></CVehicleModelInfo>"
            .toByteArray()
        val name = "car.meta\u0000".toByteArray()
        val data = ByteArray(512 + payload.size)
        "RPF7".toByteArray().copyInto(data, 0)
        putU32(data, 4, 1)
        putU32(data, 8, name.size)
        putU32(data, 12, 0)
        putU24(data, 18, 0) // stored=0 means uncompressed
        putU24(data, 21, 1) // payload begins at 512-byte block 1
        putU32(data, 24, payload.size)
        putU32(data, 28, 0)
        name.copyInto(data, 32)
        payload.copyInto(data, 512)
        return data
    }

    @Test fun findsAndScansVehicleMetaInsideRpf() {
        val result = Rpf7MetaScanner.scan(archiveWithMeta())
        assertEquals(1, result.findings.size)
        assertTrue(result.findings[0].path.endsWith("/car.meta"))
        assertEquals(listOf("TESTCAR"), result.findings[0].report.values["modelName"])
        assertEquals(listOf("TEST"), result.findings[0].report.values["handlingId"])
        assertEquals(0, result.skipped)
    }
}
