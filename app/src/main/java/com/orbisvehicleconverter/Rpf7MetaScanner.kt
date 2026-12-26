package com.orbisvehicleconverter

/**
 * Read-only vehicle META discovery inside open RPF7 archives.
 * Only plain, bounded .meta/.xml binary entries are decoded as UTF-8.
 */
object Rpf7MetaScanner {
    private const val MAX_DEPTH = 5
    private const val MAX_TOTAL_BYTES = 128L * 1024L * 1024L
    private const val MAX_META_FILE_BYTES = 8L * 1024L * 1024L
    private const val MAX_TOTAL_META_BYTES = 16L * 1024L * 1024L
    private const val MAX_RESULTS = 500

    data class Finding(
        val path: String,
        val byteCount: Int,
        val report: MetaInspector.Report
    )

    data class ScanReport(
        val findings: List<Finding>,
        val skipped: Int,
        val scannedBytes: Long
    )

    fun scan(rootBytes: ByteArray, rootName: String = "root.rpf"): ScanReport {
        val findings = mutableListOf<Finding>()
        var skipped = 0
        var expandedBytes = 0L
        var metaBytes = 0L
        val visited = mutableSetOf<String>()

        fun visit(bytes: ByteArray, path: String, depth: Int) {
            if (findings.size >= MAX_RESULTS) return
            if (!visited.add(path)) {
                skipped++
                return
            }
            val archive = try {
                Rpf7Parser.parse(bytes)
            } catch (_: IllegalArgumentException) {
                skipped++
                return
            }
            for (item in archive.items) {
                if (findings.size >= MAX_RESULTS) break
                when (item) {
                    is Rpf7Parser.Item.Directory -> Unit
                    is Rpf7Parser.Item.Resource -> Unit
                    is Rpf7Parser.Item.Binary -> {
                        val childPath = "$path/${item.name}"
                        val lowerName = item.name.lowercase()
                        val isMeta = lowerName.endsWith(".meta") || lowerName.endsWith(".xml")
                        val isArchive = lowerName.endsWith(".rpf") || lowerName.endsWith(".rpf7")

                        if (isMeta) {
                            if (item.encrypted || item.unpacked <= 0L ||
                                item.unpacked > MAX_META_FILE_BYTES ||
                                item.unpacked > MAX_TOTAL_META_BYTES - metaBytes) {
                                skipped++
                            } else {
                                try {
                                    val content = Rpf7Parser.extractBinary(bytes, item)
                                    metaBytes += content.size
                                    findings.add(Finding(
                                        childPath,
                                        content.size,
                                        MetaInspector.inspect(content.toString(Charsets.UTF_8))
                                    ))
                                } catch (_: IllegalArgumentException) {
                                    skipped++
                                }
                            }
                        } else if (isArchive && depth < MAX_DEPTH && !item.encrypted &&
                            item.unpacked > 0L &&
                            item.unpacked <= MAX_TOTAL_BYTES - expandedBytes) {
                            try {
                                val nested = Rpf7Parser.extractBinary(bytes, item)
                                if (nested.size >= 4 &&
                                    nested.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "RPF7") {
                                    expandedBytes += nested.size
                                    visit(nested, childPath, depth + 1)
                                }
                            } catch (_: IllegalArgumentException) {
                                skipped++
                            }
                        }
                    }
                }
            }
        }

        visit(rootBytes, rootName, 0)
        return ScanReport(findings.toList(), skipped, metaBytes)
    }
}
