package com.orbisvehicleconverter

import org.junit.Assert.assertTrue
import org.junit.Test

class AssetInspectorTest {
    @Test fun recognizesRpf7Magic() {
        val bytes = "RPF7".toByteArray(Charsets.US_ASCII)
        assertTrue(AssetInspector.inspectHeader(bytes, bytes.size).contains("RPF7 archive signature detected"))
    }

    @Test fun handlesEmptyFile() {
        assertTrue(AssetInspector.inspectHeader(byteArrayOf(), 0).contains("empty"))
    }
}
