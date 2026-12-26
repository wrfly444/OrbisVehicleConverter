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
    private fun inspectRpf(bytes: ByteArray): String {
        val nodes = Rpf7ArchiveWalker.scan(bytes)
        return buildString {
            appendLine("RPF7 archive scan")
            appendLine("Indexed items: ${nodes.size}")
            appendLine("Nested archive traversal: enabled (maximum depth 3)")
            appendLine()
            nodes.take(100).forEach { node ->
                val indent = "  ".repeat(node.depth.coerceAtMost(5))
                appendLine("$indent[${node.kind.uppercase()}] ${node.path} (${node.storedBytes} stored bytes)")
                node.note?.let { appendLine("$indent  Note: $it") }
            }
            if (nodes.size > 100) appendLine("...and ${nodes.size - 100} more entries.")
            appendLine()
            append("Resource entries are indexed as raw data only; YFT/YTD decoding and console conversion are not implemented.")
        }
    }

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
