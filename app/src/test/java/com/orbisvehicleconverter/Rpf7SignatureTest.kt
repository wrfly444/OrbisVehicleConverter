package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Rpf7SignatureTest {
    @Test fun detectsRpf7Magic() {
        val header = byteArrayOf(0x52, 0x50, 0x46, 0x37)
        assertTrue(AssetInspector.inspectHeader(header, 4).contains("RPF7 archive signature detected"))
    }

    @Test fun rejectsOtherMagic() {
        val header = "TEST".toByteArray(Charsets.US_ASCII)
        assertTrue(AssetInspector.inspectHeader(header, 4).contains("No recognized RPF7 signature"))
    }
}
