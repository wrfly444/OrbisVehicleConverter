package com.orbisvehicleconverter

/**
 * Bounded, read-only recursive indexer for nested RPF7 archives.
 * It only descends into unencrypted binary entries whose names end in .rpf/.rpf7.
 */
object Rpf7ArchiveWalker {
    private const val MAX_TOTAL_NESTED_BYTES = 128L * 1024L * 1024L
    private const val MAX_INDEXED_NODES = 20_000

    data class Node(
        val path: String,
        val depth: Int,
        val kind: String,
        val storedBytes: Long,
        val unpackedBytes: Long? = null,
        val note: String? = null
    )

    fun scan(rootBytes: ByteArray, rootName: String = "root.rpf", maxDepth: Int = 3): List<Node> {
        require(maxDepth in 0..5) { "Maximum nested archive depth must be between 0 and 5." }
        val output = mutableListOf<Node>()
        val visited = mutableSetOf<String>()
        var expandedBytes = 0L

        fun add(node: Node) {
            if (output.size < MAX_INDEXED_NODES) output.add(node)
        }

        fun visit(bytes: ByteArray, name: String, depth: Int) {
            if (output.size >= MAX_INDEXED_NODES) return
            if (!visited.add(name)) {
                add(Node(name, depth, "skipped", bytes.size.toLong(), note = "Duplicate archive path; recursion stopped."))
                return
            }
            val archive = try {
                Rpf7Parser.parse(bytes)
            } catch (e: IllegalArgumentException) {
                add(Node(name, depth, "invalid-rpf", bytes.size.toLong(), note = e.message))
                return
            }
            archive.items.forEach { item ->
                if (output.size >= MAX_INDEXED_NODES) return@forEach
                when (item) {
                    is Rpf7Parser.Item.Directory ->
                        add(Node("$name/${item.name}", depth, "directory", 0, note = "${item.count} child entries"))
                    is Rpf7Parser.Item.Binary -> {
                        val path = "$name/${item.name}"
                        add(Node(path, depth, "binary", item.stored, item.unpacked))
                        val nested = item.name.endsWith(".rpf", true) || item.name.endsWith(".rpf7", true)
                        if (nested && depth < maxDepth && !item.encrypted &&
                            item.unpacked <= MAX_TOTAL_NESTED_BYTES - expandedBytes) {
                            try {
                                val payload = Rpf7Parser.extractBinary(bytes, item)
                                if (payload.size >= 4 && payload.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "RPF7") {
                                    // Only valid nested RPF7 payloads consume the aggregate traversal budget.
                                    expandedBytes += item.unpacked
                                    visit(payload, path, depth + 1)
                                }
                            } catch (e: IllegalArgumentException) {
                                add(Node(path, depth + 1, "nested-archive-skipped", item.stored, item.unpacked, e.message))
                            }
                        } else if (nested && item.encrypted) {
                            add(Node(path, depth + 1, "nested-archive-skipped", item.stored, item.unpacked, "Encrypted binary entry."))
                        } else if (nested && depth >= maxDepth) {
                            add(Node(path, depth + 1, "nested-archive-skipped", item.stored, item.unpacked, "Maximum recursion depth reached."))
                        } else if (nested && item.unpacked > MAX_TOTAL_NESTED_BYTES - expandedBytes) {
                            add(Node(path, depth + 1, "nested-archive-skipped", item.stored, item.unpacked, "Total nested extraction budget reached."))
                        }
                    }
                    is Rpf7Parser.Item.Resource ->
                        add(Node("$name/${item.name}", depth, "resource", item.stored, note = "Raw resource only; not decoded."))
                }
            }
        }

        visit(rootBytes, rootName, 0)
        if (output.size >= MAX_INDEXED_NODES) {
            output.add(Node(rootName, 0, "index-truncated", 0, note = "Index capped at $MAX_INDEXED_NODES entries."))
        }
        return output
    }
}
