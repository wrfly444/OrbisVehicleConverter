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

class MainActivity : Activity() {
    private lateinit var report: TextView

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
            text = "Select a vehicle ZIP package to scan its contents, or inspect an RPF7 / META file."
            textSize = 14f
            setPadding(0, 16, 0, 24)
        }
        val choose = Button(this).apply {
            text = "Choose vehicle archive or file"
            setOnClickListener { openPicker() }
        }
        report = TextView(this).apply {
            textSize = 14f
            setPadding(0, 24, 0, 0)
            text = "ZIP vehicle-package scanning is available. Conversion to PS4 DLC.RPF is not implemented yet."
        }
        layout.addView(title)
        layout.addView(note)
        layout.addView(choose)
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
        try {
            when (name.substringAfterLast('.', "").lowercase()) {
                "zip" -> {
                    val result = contentResolver.openInputStream(uri)?.use {
                        VehicleArchiveInspector.inspectZip(it)
                    }
                    report.text = result?.format() ?: "Could not open the selected ZIP archive."
                    return
                }
                "rar", "7z" -> {
                    report.text = "This archive type is not supported yet. Current archive intake supports ZIP only; RAR and 7Z support is planned."
                    return
                }
            }
            contentResolver.openInputStream(uri)?.use { stream ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > 32 * 1024 * 1024) {
                        report.text = "File exceeds the 32 MiB inspection limit in this prototype."
                        return
                    }
                    output.write(buffer, 0, read)
                }
                report.text = "File: $name\\n\\n" + AssetInspector.inspect(output.toByteArray(), name)
            } ?: run {
                report.text = "Could not open the selected file."
            }
        } catch (e: Exception) {
            report.text = "Inspection failed: ${e.message ?: e.javaClass.simpleName}"
        }
    }
}
