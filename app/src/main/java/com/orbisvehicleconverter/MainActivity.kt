package com.orbisvehicleconverter

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var report: TextView
    private lateinit var chooseButton: Button
    private lateinit var extractButton: Button
    private val scanExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var selectedZipUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 48, 36, 32)
        }
        val title = TextView(this).apply {
            text = "Orbis Vehicle Converter"
            textSize = 24f
            gravity = Gravity.CENTER
        }
        val note = TextView(this).apply {
            text = "Choose a vehicle ZIP package to inspect its contents and safely extract it into a folder you select."
            textSize = 14f
            setPadding(0, 16, 0, 24)
        }
        chooseButton = Button(this).apply {
            text = "Choose vehicle archive or file"
            setOnClickListener { openPicker() }
        }
        extractButton = Button(this).apply {
            text = "Extract ZIP to selected folder"
            isEnabled = false
            setOnClickListener { chooseExtractionFolder() }
        }
        report = TextView(this).apply {
            textSize = 14f
            setPadding(0, 24, 0, 0)
            text = "Ready. ZIP inventory and bounded extraction are available. PC-to-PS4 conversion/export is not implemented yet."
        }
        layout.addView(title)
        layout.addView(note)
        layout.addView(chooseButton)
        layout.addView(extractButton)
        layout.addView(report)
        setContentView(ScrollView(this).apply { addView(layout) })
    }

    private fun openPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_PICK_FILE)
    }

    private fun chooseExtractionFolder() {
        if (selectedZipUri == null) return
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        startActivityForResult(intent, REQUEST_PICK_FOLDER)
    }

    @Deprecated("Uses Android's Storage Access Framework for broad device compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        when (requestCode) {
            REQUEST_PICK_FILE -> {
                selectedZipUri = if (displayName(uri).substringAfterLast('.', "").equals("zip", true)) uri else null
                extractButton.isEnabled = selectedZipUri != null
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) {
                    // Some document providers grant only a temporary read permission.
                }
                inspect(uri)
            }
            REQUEST_PICK_FOLDER -> {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // The current activity grant remains usable for this extraction.
                }
                extractSelectedZip(uri)
            }
        }
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index) ?: "selected file"
            }
        }
        return uri.lastPathSegment ?: "selected file"
    }

    private fun setBusy(busy: Boolean) {
        chooseButton.isEnabled = !busy
        extractButton.isEnabled = !busy && selectedZipUri != null
    }

    private fun inspect(uri: Uri) {
        val name = displayName(uri)
        setBusy(true)
        report.text = "Scanning $name…"
        scanExecutor.execute {
            val result = try {
                inspectSelectedFile(uri, name)
            } catch (e: Exception) {
                "Inspection failed: ${e.message ?: e.javaClass.simpleName}"
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    report.text = result
                    setBusy(false)
                }
            }
        }
    }

    private fun extractSelectedZip(folderUri: Uri) {
        val zipUri = selectedZipUri ?: return
        val name = displayName(zipUri)
        setBusy(true)
        report.text = "Extracting $name into the selected folder…"
        scanExecutor.execute {
            val result = try {
                val input = contentResolver.openInputStream(zipUri)
                    ?: throw IllegalArgumentException("Could not open the selected ZIP archive.")
                input.use {
                    val extracted = SafVehicleArchiveExtractor.extract(this, it, folderUri)
                    buildString {
                        appendLine("ZIP extraction completed")
                        appendLine("Files written: ${extracted.fileCount}")
                        appendLine("Directory entries processed: ${extracted.directoryCount}")
                        appendLine("Expanded data written: ${extracted.expandedBytes} bytes")
                        appendLine()
                        appendLine("First extracted paths:")
                        extracted.extractedFiles.take(80).forEach { appendLine("  $it") }
                        if (extracted.fileCount > 80) appendLine("…and ${extracted.fileCount - 80} more files.")
                        appendLine()
                        append("Extraction only. PC assets have not been converted to PS4 formats.")
                    }
                }
            } catch (e: Exception) {
                "Extraction failed: ${e.message ?: e.javaClass.simpleName}"
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    report.text = result
                    setBusy(false)
                }
            }
        }
    }

    private fun inspectSelectedFile(uri: Uri, name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "zip" -> contentResolver.openInputStream(uri)?.use {
                VehicleArchiveInspector.inspectZip(it).format()
            } ?: "Could not open the selected ZIP archive."

            "rar", "7z" ->
                "Unsupported archive: .${name.substringAfterLast('.', "").lowercase()}. This build currently supports ZIP archives only."

            else -> contentResolver.openInputStream(uri)?.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > 32 * 1024 * 1024) {
                        return "File exceeds the 32 MiB read-only inspection limit."
                    }
                    output.write(buffer, 0, read)
                }
                "File: $name\n\n" + AssetInspector.inspect(output.toByteArray(), name)
            } ?: "Could not open the selected file."
        }
    }

    override fun onDestroy() {
        scanExecutor.shutdownNow()
        super.onDestroy()
    }

    private companion object {
        const val REQUEST_PICK_FILE = 1001
        const val REQUEST_PICK_FOLDER = 1002
    }
}
