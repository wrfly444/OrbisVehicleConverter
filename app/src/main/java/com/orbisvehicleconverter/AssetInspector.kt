package com.orbisvehicleconverter

object AssetInspector {
    fun inspectHeader(bytes: ByteArray, count: Int): String {
        if (count <= 0) return "The file is empty."
        val magic = bytes.take(minOf(count, 4)).toByteArray().toString(Charsets.US_ASCII)
        val extensionHint = when (magic) {
            "RPF7" -> "RPF7 archive signature detected."
            else -> "No recognized RPF7 signature in the first four bytes."
        }
        val hex = bytes.take(count).joinToString(" ") { "%02X".format(it) }
        return "Header bytes: $hex\n$extensionHint\n\nThis prototype only identifies the archive signature; it does not extract or convert assets yet."
    }
}
