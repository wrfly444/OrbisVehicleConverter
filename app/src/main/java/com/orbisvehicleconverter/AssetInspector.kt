package com.orbisvehicleconverter

object AssetInspector {
    fun inspect(bytes: ByteArray, fileName: String): String {
        if (bytes.isEmpty()) return "The selected file is empty."
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            ext == "meta" || ext == "xml" -> inspectMeta(bytes)
            bytes.size >= 4 && bytes.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "RPF7" -> inspectRpf(bytes)
            bytes.size >= 4 && bytes.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "RSC7" -> inspectRsc7(bytes, ext)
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
            appendLine("Resource entries are indexed as raw data only; YFT/YTD decoding and console conversion are not implemented.")
            appendLine()
            val meta = Rpf7MetaScanner.scan(bytes)
            appendLine("Vehicle META discovery")
            appendLine("META/XML files scanned: ${meta.findings.size}")
            appendLine("META bytes scanned: ${meta.scannedBytes}")
            if (meta.skipped > 0) appendLine("Skipped entries: ${meta.skipped}")
            meta.findings.forEach { finding ->
                appendLine()
                appendLine(finding.path)
                appendLine("  Root: ${finding.report.root ?: "not detected"}")
                finding.report.values.forEach { (key, values) ->
                    appendLine("  $key: ${values.joinToString(", ")}")
                }
            }
        }
    }

    private fun inspectRsc7(bytes: ByteArray, ext: String): String = try {
        val resource = Rsc7ResourceReader.parse(bytes)
        buildString {
            appendLine("RSC7 resource container parsed.")
            appendLine("Extension: .$ext")
            appendLine("Version: ${resource.header.version}")
            appendLine("Resource type: ${resourceTypeName(resource.header.version)}")
            appendLine("System segment: ${resource.system.size} bytes")
            appendLine("Graphics segment: ${resource.graphics.size} bytes")
            appendLine("System flags: 0x${resource.header.systemFlags.toString(16)}")
            appendLine("Graphics flags: 0x${resource.header.graphicsFlags.toString(16)}")
            if (ext == "ytd") {
                appendLine("Container decompression completed.")
                appendLine()
                try {
                    append(YtdInspector.inspect(bytes).format())
                } catch (e: IllegalArgumentException) {
                    append("YTD structure inspection failed: ${e.message}")
                }
            } else if (ext == "otd") {
                appendLine("Container decompression completed.")
                appendLine()
                try {
                    append(OrbisTextureDictionaryInspector.inspect(bytes).format())
                } catch (e: IllegalArgumentException) {
                    append("Orbis OTD structure inspection failed: ${e.message}")
                }
            } else if (ext == "yft") {
                appendLine("Container decompression completed.")
                appendLine()
                try {
                    val fragment = YftInspector.inspect(bytes)
                    appendLine("YFT fragment metadata (read-only)")
                    appendLine("Name: ${fragment.name ?: "not present"}")
                    appendLine("Bounds center: ${fragment.boundCenter.joinToString(", ")}")
                    appendLine("Bounds radius: ${fragment.boundRadius}")
                    appendLine("Main drawable pointer: ${if (fragment.hasMainDrawable) "present" else "not present"}")
                    fragment.mainDrawable?.let {
                        appendLine("Main drawable target: ${it.segment ?: "invalid"} segment, offset ${it.offset ?: "unresolved"}")
                    }
                    appendLine("Extra drawable count: ${fragment.extraDrawableCount}")
                    fragment.extraDrawables.forEachIndexed { index, drawable ->
                        appendLine("  Extra #${index + 1}: ${drawable.segment ?: "invalid"} segment, offset ${drawable.offset ?: "unresolved"}")
                    }
                    fragment.drawable?.let { drawable ->
                        appendLine("Drawable LOD inspection (pointer lists only)")
                        drawable.lods.forEach { lod ->
                            appendLine("  ${lod.level}: ${lod.modelCount} model(s), ${lod.geometryCount} geometry(s), valid=${lod.valid}")
                            lod.geometries.forEachIndexed { index, geometry ->
                                appendLine("    Geometry #${index + 1}: ${geometry.verticesCount} vertices, ${geometry.indicesCount} indices")
                                appendLine("      Vertex buffer: ${geometry.vertexBufferSegment ?: "invalid"} offset=${geometry.vertexBufferOffset ?: "?"}, remaining=${geometry.vertexBufferAvailableBytes ?: "?"} bytes")
                                appendLine("      Index buffer: ${geometry.indexBufferSegment ?: "invalid"} offset=${geometry.indexBufferOffset ?: "?"}, remaining=${geometry.indexBufferAvailableBytes ?: "?"} bytes")
                                appendLine("      Valid pointers: vertex=${geometry.vertexBufferValid}, index=${geometry.indexBufferValid}")
                                geometry.vertexBuffer?.let { vertex ->
                                    appendLine("      Vertex data: stride=${vertex.stride}, count=${vertex.count}, required=${vertex.requiredBytes} bytes, available=${vertex.availableBytes ?: "?"}, valid=${vertex.valid}")
                                    vertex.declaration?.let { declaration ->
                                        appendLine("      Vertex declaration: channels=${declaration.channelCount}, present=${declaration.presentChannels}, declared stride=${declaration.stride}, computed stride=${declaration.computedStride}, valid=${declaration.valid}")
                                    }
                                }
                                geometry.indexBuffer?.let { index ->
                                    appendLine("      Index data: count=${index.count} (16-bit), required=${index.requiredBytes} bytes, available=${index.availableBytes ?: "?"}, max index=${index.maximumIndex ?: "?"}, out-of-range indices=${index.invalidIndexCount}, valid=${index.valid}")
                                }
                            }
                        }
                        drawable.warnings.forEach { appendLine("Drawable warning: $it") }
                    }
                    appendLine("Physics child count: ${fragment.physicsChildCount?.toString() ?: "unavailable"}")
                    fragment.warnings.forEach { appendLine("Warning: $it") }
                    append("Geometry decoding, texture parsing and PS4 conversion are not implemented.")
                } catch (e: IllegalArgumentException) {
                    append("YFT structure inspection failed: ${e.message}")
                }
            } else {
                appendLine("Generic RSC7 resource inspection (read-only)")
                appendLine("Resource type: ${resourceTypeName(resource.header.version)}")
                appendLine("Container version: ${resource.header.version}")
                appendLine("Decompressed system bytes: ${resource.system.size}")
                appendLine("Decompressed graphics bytes: ${resource.graphics.size}")
                when (ext) {
                    "ydr", "ydd" -> if (resource.header.version != 165L) appendLine("Warning: .${ext} commonly uses resource version 165; this file reports ${resource.header.version}.")
                    "ybn" -> if (resource.header.version != 43L) appendLine("Warning: .ybn commonly uses resource version 43; this file reports ${resource.header.version}.")
                }
                append("Container decompression only. Drawable, collision, map and material structures are not decoded; no PS4 conversion is performed.")
            }
        }
    } catch (e: IllegalArgumentException) {
        "RSC7 inspection failed: ${e.message}"
    }

    private fun resourceTypeName(version: Long): String = when (version) {
        13L -> "Texture Dictionary (YTD)"
        43L -> "Bounds / Collision (YBN)"
        162L -> "Fragment (YFT)"
        165L -> "Drawable / Drawable Dictionary (YDR/YDD)"
        2L -> "Map or archetype metadata resource"
        else -> "Unknown RSC7 resource version"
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
