package com.orbisvehicleconverter

/**
 * Bounded, read-only recursive indexer for nested RPF7 archives.
 * It only descends into unencrypted binary entries whose names end in .rpf/.rpf7.
 */
object Rpf7ArchiveWalker {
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

        fun visit(bytes: ByteArray, name: String, depth: Int) {
            if (!visited.add(name)) {
                output.add(Node(name, depth, "skipped", bytes.size.toLong(), note = "Duplicate archive path; recursion stopped."))
                return
            }
            val archive = try {
                Rpf7Parser.parse(bytes)
            } catch (e: IllegalArgumentException) {
                output.add(Node(name, depth, "invalid-rpf", bytes.size.toLong(), note = e.message))
                return
            }
            archive.items.forEach { item ->
                when (item) {
                    is Rpf7Parser.Item.Directory ->
                        output.add(Node("$name/${item.name}", depth, "directory", 0, note = "${item.count} child entries"))
                    is Rpf7Parser.Item.Binary -> {
                        val path = "$name/${item.name}"
                        output.add(Node(path, depth, "binary", item.stored, item.unpacked))
                        val nested = item.name.endsWith(".rpf", true) || item.name.endsWith(".rpf7", true)
                        if (nested && depth < maxDepth && !item.encrypted) {
                            try {
                                val payload = Rpf7Parser.extractBinary(bytes, item)
                                if (payload.size >= 4 && payload.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "RPF7") {
                                    visit(payload, path, depth + 1)
                                }
                            } catch (e: IllegalArgumentException) {
                                output.add(Node(path, depth + 1, "nested-archive-skipped", item.stored, item.unpacked, e.message))
                            }
                        } else if (nested && item.encrypted) {
                            output.add(Node(path, depth + 1, "nested-archive-skipped", item.stored, item.unpacked, "Encrypted binary entry."))
                        } else if (nested && depth >= maxDepth) {
                            output.add(Node(path, depth + 1, "nested-archive-skipped", item.stored, item.unpacked, "Maximum recursion depth reached."))
                        }
                    }
                    is Rpf7Parser.Item.Resource ->
                        output.add(Node("$name/${item.name}", depth, "resource", item.stored, note = "Raw resource only; not decoded."))
                }
            }
        }

        visit(rootBytes, rootName, 0)
        return output
    }
}
