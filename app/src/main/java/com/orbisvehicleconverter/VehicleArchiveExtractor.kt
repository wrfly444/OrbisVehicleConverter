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
     * Existing files are never overwritten. If an entry fails, files and
     * directories created by this extraction are removed on a best-effort basis.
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
        val createdFiles = mutableListOf<File>()
        val createdDirectories = mutableListOf<File>()
        var entries = 0
        var files = 0
        var directories = 0
        var total = 0L

        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries++
                    require(entries <= MAX_ENTRIES) { "Archive contains more than $MAX_ENTRIES entries." }
                    val normalized = normalizeEntryPath(entry.name)
                    require(seenPaths.add(normalized.lowercase())) { "Duplicate archive path rejected: $normalized" }

                    val output = File(root, normalized).canonicalFile
                    require(output.path.startsWith(rootPrefix)) {
                        "Unsafe archive path rejected: ${entry.name}"
                    }

                    if (entry.isDirectory) {
                        ensureDirectory(output, root, createdDirectories)
                        directories++
                    } else {
                        val parent = output.parentFile
                            ?: throw IllegalArgumentException("Archive entry has no parent directory.")
                        ensureDirectory(parent, root, createdDirectories)
                        require(!output.exists()) { "Output file already exists: $normalized" }
                        require(output.createNewFile()) { "Could not create output file: $normalized" }
                        createdFiles.add(output)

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
        } catch (failure: Exception) {
            createdFiles.asReversed().forEach { it.delete() }
            createdDirectories.asReversed().forEach { it.delete() }
            throw failure
        }
        return VehicleArchiveExtractionResult(files, directories, total, extracted)
    }

    private fun ensureDirectory(directory: File, root: File, created: MutableList<File>) {
        val canonicalRoot = root.canonicalFile
        val target = directory.canonicalFile
        val prefix = canonicalRoot.path + File.separator
        require(target.path == canonicalRoot.path || target.path.startsWith(prefix)) {
            "Unsafe extraction directory rejected: ${directory.path}"
        }
        if (target.exists()) {
            require(target.isDirectory) { "A file blocks directory creation: ${target.path}" }
            return
        }
        val parent = target.parentFile
            ?: throw IllegalArgumentException("Extraction directory has no parent.")
        if (parent != target) ensureDirectory(parent, canonicalRoot, created)
        require(target.mkdir() || target.isDirectory) {
            "Could not create directory: ${target.path}"
        }
        if (target !in created) created.add(target)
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
