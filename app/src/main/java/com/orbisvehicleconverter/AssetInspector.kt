package com.orbisvehicleconverter

object AssetInspector {
    fun inspect(bytes: ByteArray, fileName: String): String {
        if (bytes.isEmpty()) return "The selected file is empty."
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            ext == "meta" || ext == "xml" -> inspectMeta(bytes)
            bytes.size >= 4 && bytes.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "RPF7" -> inspectRpf(bytes)
            ext == "yft" || ext == "ytd" -> "Detected .$ext file. Resource decoding is not implemented yet; file data was not modified."
            else -> inspectHeader(bytes, minOf(16, bytes.size))
        }
    }
    fun inspectHeader(bytes: ByteArray, count: Int): String {
        if (bytes.isEmpty() || count <= 0) return "The file is empty."
        val n = count.coerceAtMost(bytes.size)
        val magic = bytes.copyOfRange(0, minOf(4, n)).toString(Charsets.US_ASCII)
        val hint = if (magic == "RPF7") "RPF7 archive signature detected." else "No recognized RPF7 signature in the first four bytes."
        return "Header bytes: " + bytes.take(n).joinToString(" ") { "%02X".format(it) } + "\n" + hint
    }
    private fun inspectRpf(bytes: ByteArray): String = try {
        val archive = Rpf7Parser.parse(bytes)
        buildString {
            appendLine("RPF7 table parsed.")
            appendLine("Entries: ${archive.header.count}")
            appendLine("Name table: ${archive.header.namesLength} bytes")
            appendLine("Directories: ${archive.items.count { it is Rpf7Parser.Item.Directory }}")
            appendLine("Files: ${archive.items.count { it !is Rpf7Parser.Item.Directory }}")
            appendLine()
            archive.items.take(40).forEach { item ->
                when (item) {
                    is Rpf7Parser.Item.Directory -> appendLine("[DIR] ${item.name} (${item.count} children)")
                    is Rpf7Parser.Item.Binary -> appendLine("[FILE] ${item.name} size=${item.unpacked} offset=${item.offset} encrypted=${item.encrypted}")
                    is Rpf7Parser.Item.Resource -> appendLine("[RESOURCE] ${item.name} stored=${item.stored} offset=${item.offset}")
                }
            }
            if (archive.items.size > 40) appendLine("...and ${archive.items.size - 40} more.")
            append("Listing only. TOC decryption, extraction and YFT/YTD conversion are not implemented.")
        }
    } catch (e: IllegalArgumentException) { "RPF7 inspection failed: ${e.message}" }
    private fun inspectMeta(bytes: ByteArray): String {
        val report = MetaInspector.inspect(bytes.toString(Charsets.UTF_8))
        return buildString {
            appendLine("META text scan")
            appendLine("Root: ${report.root ?: "not detected"}")
            appendLine("Elements: ${report.elementCount}")
            report.values.forEach { (key, values) ->
                appendLine()
                appendLine("$key:")
                values.take(20).forEach { appendLine("  $it") }
                if (values.size > 20) appendLine("  ...and ${values.size - 20} more.")
            }
            report.warnings.forEach { appendLine("Warning: $it") }
            append("Read-only scan; this is not a full META schema validator.")
        }
    }
}
