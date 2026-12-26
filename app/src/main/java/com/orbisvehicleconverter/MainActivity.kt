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
    private val scanExecutor: ExecutorService = Executors.newSingleThreadExecutor()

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
            text = "Choose a vehicle ZIP package to inspect its contents, or select an RPF7, YFT, YTD or META file."
            textSize = 14f
            setPadding(0, 16, 0, 24)
        }
        chooseButton = Button(this).apply {
            text = "Choose vehicle archive or file"
            setOnClickListener { openPicker() }
        }
        report = TextView(this).apply {
            textSize = 14f
            setPadding(0, 24, 0, 0)
            text = "Ready. ZIP inventory and read-only asset inspection are available. PS4 conversion/export is not implemented yet."
        }
        layout.addView(title)
        layout.addView(note)
        layout.addView(chooseButton)
        layout.addView(report)
        setContentView(ScrollView(this).apply { addView(layout) })
    }

    private fun openPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, 1001)
    }

    @Deprecated("Uses the platform document picker for this prototype.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001 && resultCode == RESULT_OK) {
            data?.data?.let(::inspect)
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

    private fun inspect(uri: Uri) {
        val name = displayName(uri)
        chooseButton.isEnabled = false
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
                    chooseButton.isEnabled = true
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
}
