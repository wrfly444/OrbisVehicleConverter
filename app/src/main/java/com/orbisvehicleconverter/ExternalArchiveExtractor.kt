package com.orbisvehicleconverter

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.github.junrar.Archive
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.io.FileOutputStream

/**
 * Imports RAR and 7Z archives into a user-selected SAF folder.
 * Archive extraction happens in an app-private temporary directory; every
 * imported path is normalized and checked before creating a SAF document.
 */
object ExternalArchiveExtractor {
    private const val MAX_ARCHIVE_BYTES = 256L * 1024 * 1024
    private const val MAX_ENTRIES = 5_000
    private const val MAX_ENTRY_BYTES = 32L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 128L * 1024 * 1024

    fun extract(
        context: Context,
        input: java.io.InputStream,
        extension: String,
        treeUri: Uri
    ): VehicleArchiveExtractionResult {
        val tempRoot = File(context.cacheDir, "archive-import-${System.nanoTime()}")
        require(tempRoot.mkdirs()) { "Could not create temporary extraction folder." }
        val archiveFile = File(tempRoot, "source.${extension.lowercase()}")
        try {
            FileOutputStream(archiveFile).use { output ->
                val buffer = ByteArray(8192)
                var copied = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    copied += count
                    require(copied <= MAX_ARCHIVE_BYTES) {
                        "Compressed archive exceeds 256 MiB import limit."
                    }
                    output.write(buffer, 0, count)
                }
            }
            val extractedRoot = File(tempRoot, "contents")
            require(extractedRoot.mkdirs()) { "Could not create extraction workspace." }
            when (extension.lowercase()) {
                "rar" -> extractRar(archiveFile, extractedRoot)
                "7z" -> extractSevenZ(archiveFile, extractedRoot)
                else -> throw IllegalArgumentException("Unsupported archive format: .$extension")
            }
            return importTree(context, extractedRoot, treeUri)
        } finally {
            tempRoot.deleteRecursively()
        }
    }


    /**
     * Extracts RAR entries one at a time with declared and observed size limits.
     * Link/redirection entries are rejected; paths are normalized before writing.
     */
    private fun extractRar(archiveFile: File, destination: File) {
        val root = destination.canonicalFile
        val rootPrefix = root.path + File.separator
        val seen = mutableSetOf<String>()
        var total = 0L

        Archive(archiveFile).use { rar ->
            require(!rar.isEncrypted) { "Encrypted RAR archives are not supported." }
            val headers = rar.fileHeaders
            require(headers.size <= MAX_ENTRIES) {
                "Archive contains more than $MAX_ENTRIES entries."
            }

            for (header in headers) {
                require(!header.isEncrypted) { "Encrypted RAR entries are not supported." }
                require(header.redirection == null) {
                    "RAR link/redirection entries are not supported: ${header.fileName}"
                }
                val relative = VehicleArchiveExtractor.normalizeEntryPath(header.fileName)
                require(seen.add(relative.lowercase())) {
                    "Duplicate archive path rejected: $relative"
                }
                val output = File(root, relative).canonicalFile
                require(output.path.startsWith(rootPrefix)) {
                    "Unsafe archive path rejected: ${header.fileName}"
                }

                if (header.isDirectory) {
                    require(output.mkdirs() || output.isDirectory) {
                        "Could not create directory: $relative"
                    }
                } else {
                    val declaredSize = header.fullUnpackSize
                    require(declaredSize in 0..MAX_ENTRY_BYTES) {
                        "Entry exceeds 32 MiB extraction limit: $relative"
                    }
                    total += declaredSize
                    require(total <= MAX_TOTAL_BYTES) {
                        "Expanded archive exceeds 128 MiB extraction limit."
                    }
                    val parent = output.parentFile
                        ?: throw IllegalArgumentException("Entry has no parent: $relative")
                    require(parent.mkdirs() || parent.isDirectory) {
                        "Could not create directory for: $relative"
                    }
                    require(!output.exists()) { "Duplicate archive path rejected: $relative" }

                    var actualBytes = 0L
                    rar.getInputStream(header).use { source ->
                        FileOutputStream(output).use { sink ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                val read = source.read(buffer)
                                if (read < 0) break
                                actualBytes += read
                                require(actualBytes <= MAX_ENTRY_BYTES) {
                                    "Entry exceeds 32 MiB extraction limit: $relative"
                                }
                                require(actualBytes <= declaredSize) {
                                    "Entry expanded beyond its declared size: $relative"
                                }
                                sink.write(buffer, 0, read)
                            }
                        }
                    }
                    require(actualBytes == declaredSize) {
                        "Extracted size does not match the RAR header: $relative"
                    }
                }
            }
        }
    }

    private fun extractSevenZ(archive: File, destination: File) {
        SevenZFile.builder().setFile(archive).get().use { sevenZ ->
            var count = 0
            var total = 0L
            val seen = mutableSetOf<String>()
            while (true) {
                val entry = sevenZ.nextEntry ?: break
                count++
                require(count <= MAX_ENTRIES) { "Archive contains more than $MAX_ENTRIES entries." }
                SevenZEntryPolicy.validate(entry, MAX_ENTRY_BYTES)
                val relative = VehicleArchiveExtractor.normalizeEntryPath(entry.name)
                require(seen.add(relative.lowercase())) {
                    "Duplicate archive path rejected: $relative"
                }
                val output = File(destination, relative).canonicalFile
                val root = destination.canonicalFile
                require(output.path.startsWith(root.path + File.separator)) {
                    "Unsafe archive path rejected: ${entry.name}"
                }
                if (entry.isDirectory) {
                    require(output.mkdirs() || output.isDirectory) {
                        "Could not create directory: $relative"
                    }
                } else {
                    val parent = output.parentFile ?: throw IllegalArgumentException("Entry has no parent.")
                    require(parent.mkdirs() || parent.isDirectory) {
                        "Could not create directory for: $relative"
                    }
                    require(!output.exists()) { "Duplicate archive path rejected: $relative" }
                    var entryBytes = 0L
                    FileOutputStream(output).use { sink ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = sevenZ.read(buffer)
                            if (read < 0) break
                            entryBytes += read
                            total += read
                            require(entryBytes <= MAX_ENTRY_BYTES) {
                                "Entry exceeds 32 MiB extraction limit: $relative"
                            }
                            require(entryBytes <= entry.size) {
                                "Entry expanded beyond its declared size: $relative"
                            }
                            require(total <= MAX_TOTAL_BYTES) {
                                "Expanded archive exceeds 128 MiB extraction limit."
                            }
                            sink.write(buffer, 0, read)
                        }
                    }
                    require(entryBytes == entry.size) {
                        "Extracted size does not match the 7Z header: $relative"
                    }
                }
            }
        }
    }

    private fun importTree(
        context: Context,
        sourceRoot: File,
        treeUri: Uri
    ): VehicleArchiveExtractionResult {
        val resolver = context.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
        val created = mutableListOf<Uri>()
        val imported = mutableListOf<String>()
        var files = 0
        var directories = 0
        var total = 0L
        try {
            val all = sourceRoot.walkTopDown().filter { it != sourceRoot }.toList()
            require(all.size <= MAX_ENTRIES) { "Archive contains more than $MAX_ENTRIES entries." }
            for (file in all) {
                val relative = file.relativeTo(sourceRoot).invariantSeparatorsPath
                val safe = VehicleArchiveExtractor.normalizeEntryPath(relative)
                val segments = safe.split('/')
                var parent = rootUri
                for (segment in segments.dropLast(1)) {
                    parent = findOrCreateDirectory(resolver, treeUri, parent, segment, created)
                }
                val leaf = segments.last()
                if (file.isDirectory) {
                    findOrCreateDirectory(resolver, treeUri, parent, leaf, created)
                    directories++
                } else {
                    val length = file.length()
                    require(length <= MAX_ENTRY_BYTES) { "Entry exceeds 32 MiB limit: $safe" }
                    total += length
                    require(total <= MAX_TOTAL_BYTES) {
                        "Expanded archive exceeds 128 MiB import limit."
                    }
                    require(findChildDocument(resolver, treeUri, parent, leaf) == null) {
                        "Output file already exists: $safe"
                    }
                    val outputUri = DocumentsContract.createDocument(
                        resolver, parent, "application/octet-stream", leaf
                    ) ?: throw IllegalArgumentException("Could not create output file: $safe")
                    created.add(outputUri)
                    resolver.openOutputStream(outputUri, "w")?.use { output ->
                        file.inputStream().use { it.copyTo(output) }
                    } ?: throw IllegalArgumentException("Could not open output file: $safe")
                    files++
                    imported.add(safe)
                }
            }
        } catch (failure: Exception) {
            created.asReversed().forEach { uri ->
                runCatching { DocumentsContract.deleteDocument(resolver, uri) }
            }
            throw failure
        }
        return VehicleArchiveExtractionResult(files, directories, total, imported)
    }


    private fun findChildDocument(
        resolver: ContentResolver,
        treeUri: Uri,
        parentUri: Uri,
        name: String
    ): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri, DocumentsContract.getDocumentId(parentUri)
        )
        resolver.query(
            children,
            arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndex(Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
            if (idColumn >= 0 && nameColumn >= 0) {
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameColumn).equals(name, ignoreCase = true)) {
                        return DocumentsContract.buildDocumentUriUsingTree(
                            treeUri, cursor.getString(idColumn)
                        )
                    }
                }
            }
        }
        return null
    }

    private fun findOrCreateDirectory(
        resolver: ContentResolver,
        treeUri: Uri,
        parentUri: Uri,
        name: String,
        created: MutableList<Uri>
    ): Uri {
        val parentId = DocumentsContract.getDocumentId(parentUri)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        resolver.query(children, arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE), null, null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndex(Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
            val mimeColumn = cursor.getColumnIndex(Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                if (idColumn >= 0 && nameColumn >= 0 && cursor.getString(nameColumn) == name) {
                    val existing = DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idColumn))
                    require(mimeColumn >= 0 && cursor.getString(mimeColumn) == Document.MIME_TYPE_DIR) {
                        "A file blocks directory creation: $name"
                    }
                    return existing
                }
            }
        }
        val result = DocumentsContract.createDocument(
            resolver, parentUri, Document.MIME_TYPE_DIR, name
        ) ?: throw IllegalArgumentException("Could not create directory: $name")
        created.add(result)
        return result
    }
}
