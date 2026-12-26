package com.orbisvehicleconverter

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.BufferedOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

object SafVehicleArchiveExtractor {
    private const val MAX_ENTRIES = 5_000
    private const val MAX_ENTRY_BYTES = 32L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 128L * 1024 * 1024
    private val CHILD_COLUMNS = arrayOf(
        Document.COLUMN_DOCUMENT_ID,
        Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE
    )

    fun extract(
        context: Context,
        input: InputStream,
        treeUri: Uri
    ): VehicleArchiveExtractionResult {
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)
        val seen = mutableSetOf<String>()
        val createdDocuments = mutableListOf<Uri>()
        val files = mutableListOf<String>()
        var entryCount = 0
        var fileCount = 0
        var directoryCount = 0
        var total = 0L

        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                require(entryCount <= MAX_ENTRIES) {
                    "Archive contains more than $MAX_ENTRIES entries."
                }
                val relativePath = VehicleArchiveExtractor.normalizeEntryPath(entry.name)
                require(seen.add(relativePath.lowercase())) {
                    "Duplicate archive path rejected: $relativePath"
                }
                val segments = relativePath.split('/')
                var parentUri = rootUri
                for (segment in segments.dropLast(1)) {
                    parentUri = findOrCreateDirectory(resolver, treeUri, parentUri, segment, createdDocuments)
                }
                val leaf = segments.last()

                if (entry.isDirectory) {
                    findOrCreateDirectory(resolver, treeUri, parentUri, leaf, createdDocuments)
                    directoryCount++
                } else {
                    require(findChild(resolver, treeUri, parentUri, leaf) == null) {
                        "Output file already exists: $relativePath"
                    }
                    val fileUri = DocumentsContract.createDocument(
                        resolver, parentUri, "application/octet-stream", leaf
                    ) ?: throw IllegalArgumentException("Could not create output file: $relativePath")
                    createdDocuments.add(fileUri)
                    val output = resolver.openOutputStream(fileUri, "w")
                        ?: throw IllegalArgumentException("Could not open output file: $relativePath")
                    var entryBytes = 0L
                    BufferedOutputStream(output).use { sink ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            entryBytes += count
                            total += count
                            require(entryBytes <= MAX_ENTRY_BYTES) {
                                "Entry exceeds 32 MiB extraction limit: $relativePath"
                            }
                            require(total <= MAX_TOTAL_BYTES) {
                                "Expanded archive exceeds 128 MiB extraction limit."
                            }
                            sink.write(buffer, 0, count)
                        }
                    }
                    fileCount++
                    files.add(relativePath)
                }
                    zip.closeEntry()
                }
            }
        } catch (failure: Exception) {
            createdDocuments.asReversed().forEach { uri ->
                runCatching { DocumentsContract.deleteDocument(resolver, uri) }
            }
            throw failure
        }
        return VehicleArchiveExtractionResult(fileCount, directoryCount, total, files)
    }

    private fun findOrCreateDirectory(
        resolver: ContentResolver,
        treeUri: Uri,
        parentUri: Uri,
        name: String,
        createdDocuments: MutableList<Uri>
    ): Uri {
        val existing = findChild(resolver, treeUri, parentUri, name)
        if (existing != null) {
            val mime = resolver.query(existing, arrayOf(Document.COLUMN_MIME_TYPE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            require(mime == Document.MIME_TYPE_DIR) {
                "A file blocks directory creation: $name"
            }
            return existing
        }
        val created = DocumentsContract.createDocument(
            resolver, parentUri, Document.MIME_TYPE_DIR, name
        ) ?: throw IllegalArgumentException("Could not create output directory: $name")
        createdDocuments.add(created)
        return created
    }

    private fun findChild(
        resolver: ContentResolver,
        treeUri: Uri,
        parentUri: Uri,
        name: String
    ): Uri? {
        val parentId = DocumentsContract.getDocumentId(parentUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        resolver.query(childrenUri, CHILD_COLUMNS, null, null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndex(Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
            if (idColumn < 0 || nameColumn < 0) return null
            while (cursor.moveToNext()) {
                if (cursor.getString(nameColumn) == name) {
                    return DocumentsContract.buildDocumentUriUsingTree(
                        treeUri, cursor.getString(idColumn)
                    )
                }
            }
        }
        return null
    }
}
