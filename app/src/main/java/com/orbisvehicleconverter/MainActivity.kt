package com.orbisvehicleconverter

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var report: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 48, 40, 32)
        }
        val title = TextView(this).apply {
            text = "Orbis Vehicle Converter"
            textSize = 24f
            gravity = Gravity.CENTER
        }
        val intro = TextView(this).apply {
            text = "Early development build • Asset inspection only"
            textSize = 14f
            setPadding(0, 16, 0, 24)
        }
        val pick = Button(this).apply {
            text = "Choose GTA V file"
            setOnClickListener { openFilePicker() }
        }
        report = TextView(this).apply {
            textSize = 14f
            setPadding(0, 24, 0, 0)
            text = "Select an archive or metadata file to inspect."
        }
        content.addView(title)
        content.addView(intro)
        content.addView(pick)
        content.addView(report)
        setContentView(ScrollView(this).apply { addView(content) })
    }

    private fun openFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQUEST_OPEN_FILE)
    }

    @Deprecated("Kept compatible with the minimum Android API while the prototype is small.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_OPEN_FILE && resultCode == RESULT_OK) {
            data?.data?.let(::inspect)
        }
    }

    private fun inspect(uri: Uri) {
        try {
            contentResolver.openInputStream(uri)?.use { stream ->
                val header = ByteArray(16)
                val count = stream.read(header)
                val result = AssetInspector.inspectHeader(header, count)
                report.text = "File: ${uri.lastPathSegment ?: "selected file"}\n\n$result"
            } ?: run { report.text = "Could not open the selected file." }
        } catch (error: Exception) {
            report.text = "Inspection failed: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    companion object { private const val REQUEST_OPEN_FILE = 1001 }
}
