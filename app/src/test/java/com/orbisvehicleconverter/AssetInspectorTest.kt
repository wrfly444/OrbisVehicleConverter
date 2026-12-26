package com.orbisvehicleconverter

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.Deflater

class AssetInspectorTest {
    @Test fun recognizesRpf7Magic() {
        val bytes = "RPF7".toByteArray(Charsets.US_ASCII)
        assertTrue(AssetInspector.inspectHeader(bytes, bytes.size).contains("RPF7 archive signature detected"))
    }

    @Test fun handlesEmptyFile() {
        assertTrue(AssetInspector.inspectHeader(byteArrayOf(), 0).contains("empty"))
    }

    private fun rsc7Resource(version: Int): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(ByteArray(1024))
        deflater.finish()
        val compressed = ByteArray(2048)
        val length = deflater.deflate(compressed)
        deflater.end()
        val result = ByteArray(16 + length)
        "RSC7".toByteArray(Charsets.US_ASCII).copyInto(result, 0)
        repeat(4) { result[4 + it] = (version ushr (8 * it)).toByte() }
        repeat(4) { result[8 + it] = (0x08000000 ushr (8 * it)).toByte() }
        repeat(4) { result[12 + it] = (0x08000000 ushr (8 * it)).toByte() }
        compressed.copyInto(result, 16, 0, length)
        return result
    }

    @Test fun inspectsGenericDrawableResourceContainer() {
        val report = AssetInspector.inspect(rsc7Resource(165), "vehicle.ydr")
        assertTrue(report.contains("Drawable / Drawable Dictionary (YDR/YDD)"))
        assertTrue(report.contains("Container version: 165"))
        assertTrue(report.contains("structures are not decoded"))
    }
}
