package com.orbisvehicleconverter

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class VehicleArchiveExtractionResult(
    val fileCount: Int,
    val directoryCount: Int,
    val expandedBytes: Long,
    val extractedFiles: List<String>
)

object VehicleArchiveExtractor {
    private const val MAX_ENTRIES = 5_000
    private const val MAX_ENTRY_BYTES = 32L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 128L * 1024 * 1024

    /**
     * Extracts a ZIP into a caller-provided, app-controlled directory.
     * Existing files are never overwritten; paths are normalized and checked
     * against the canonical destination before any output is created.
     */
    fun extract(input: InputStream, destination: File): VehicleArchiveExtractionResult {
        if (!destination.exists() && !destination.mkdirs()) {
            throw IllegalArgumentException("Could not create extraction destination.")
        }
        require(destination.isDirectory) { "Extraction destination is not a directory." }
        val root = destination.canonicalFile
        val rootPrefix = root.path + File.separator
        val extracted = mutableListOf<String>()
        val seenPaths = mutableSetOf<String>()
        var entries = 0
        var files = 0
        var directories = 0
        var total = 0L

        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                require(entries <= MAX_ENTRIES) { "Archive contains more than $MAX_ENTRIES entries." }
                val normalized = normalizeEntryPath(entry.name)
                require(seenPaths.add(normalized)) { "Duplicate archive path rejected: $normalized" }

                val output = File(root, normalized).canonicalFile
                require(output.path.startsWith(rootPrefix)) {
                    "Unsafe archive path rejected: ${entry.name}"
                }

                if (entry.isDirectory) {
                    if (!output.exists()) {
                        require(output.mkdirs()) { "Could not create directory: $normalized" }
                    }
                    require(output.isDirectory) { "A file blocks directory creation: $normalized" }
                    directories++
                } else {
                    val parent = output.parentFile
                        ?: throw IllegalArgumentException("Archive entry has no parent directory.")
                    if (!parent.exists()) {
                        require(parent.mkdirs()) { "Could not create directory for: $normalized" }
                    }
                    require(parent.isDirectory) { "Parent path is not a directory: $normalized" }
                    require(!output.exists()) { "Output file already exists: $normalized" }

                    var entryBytes = 0L
                    BufferedOutputStream(FileOutputStream(output, false)).use { sink ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            entryBytes += count
                            total += count
                            require(entryBytes <= MAX_ENTRY_BYTES) {
                                "Entry exceeds 32 MiB extraction limit: $normalized"
                            }
                            require(total <= MAX_TOTAL_BYTES) {
                                "Expanded archive exceeds 128 MiB extraction limit."
                            }
                            sink.write(buffer, 0, count)
                        }
                    }
                    files++
                    extracted.add(normalized)
                }
                zip.closeEntry()
            }
        }
        return VehicleArchiveExtractionResult(files, directories, total, extracted)
    }

    internal fun normalizeEntryPath(rawName: String): String {
        require(rawName.isNotEmpty()) { "Empty archive path rejected." }
        require(!rawName.contains('\u0000')) { "NUL byte in archive path rejected." }
        val normalized = rawName.replace('\\', '/')
        require(!normalized.startsWith("/") && !normalized.startsWith("//")) {
            "Unsafe archive path rejected: $rawName"
        }
        val segments = normalized.split('/')
        require(segments.none { it == ".." || it == "." || it.contains(':') }) {
            "Unsafe archive path rejected: $rawName"
        }
        val clean = segments.filter { it.isNotEmpty() }.joinToString(File.separator)
        require(clean.isNotEmpty()) { "Empty archive path rejected." }
        return clean
    }
}
