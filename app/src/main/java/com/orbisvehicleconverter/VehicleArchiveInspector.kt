package com.orbisvehicleconverter

import java.io.InputStream
import java.util.zip.ZipInputStream

data class VehicleArchiveReport(
    val entryCount: Int,
    val expandedBytes: Long,
    val modelFiles: List<String>,
    val textureFiles: List<String>,
    val metaFiles: List<String>,
    val otherFiles: List<String>
) {
    fun format(): String = buildString {
        appendLine("ZIP archive scan completed")
        appendLine("Entries: $entryCount")
        appendLine("Expanded data scanned: $expandedBytes bytes")
        appendLine()
        appendLine("Vehicle model files (.yft/.ydr/.ydd): ${modelFiles.size}")
        modelFiles.take(80).forEach { appendLine("  $it") }
        appendLine("Texture files (.ytd/.otd): ${textureFiles.size}")
        textureFiles.take(80).forEach { appendLine("  $it") }
        appendLine("Metadata files: ${metaFiles.size}")
        metaFiles.take(80).forEach { appendLine("  $it") }
        appendLine("Other files: ${otherFiles.size}")
        otherFiles.take(40).forEach { appendLine("  $it") }
        appendLine()
        val discovery = VehicleAssetDiscovery.discover(modelFiles + textureFiles + metaFiles + otherFiles)
        appendLine("Automatically grouped vehicle packages: ${discovery.groups.size}")
        discovery.groups.take(40).forEach { group ->
            val assessment = VehiclePackageAssessment.evaluate(group)
            appendLine()
            appendLine("Package: ${group.key} (priority ${group.score})")
            appendLine("  Assessment: ${assessment.label}")
            appendLine("  Models: ${group.models.size}")
            group.models.take(12).forEach { appendLine("    $it") }
            appendLine("  Textures: ${group.textures.size}")
            group.textures.take(12).forEach { appendLine("    $it") }
            appendLine("  Metadata: ${group.metadata.size}")
            group.metadata.take(8).forEach { appendLine("    $it") }
            appendLine("  Supporting assets: ${group.supporting.size}")
            group.supporting.take(8).forEach { appendLine("    $it") }
            assessment.recommendations.forEach { appendLine("  Next: $it") }
        }
        if (discovery.nestedArchives.isNotEmpty()) {
            appendLine()
            appendLine("Nested archives detected (not extracted automatically):")
            discovery.nestedArchives.take(20).forEach { appendLine("  $it") }
        }
        appendLine()
        append("Discovery only: the app identifies and groups likely vehicle assets. PC-to-PS4 conversion and DLC.RPF building are not implemented yet; no PS4 DLC.RPF was created.")
    }
}

object VehicleArchiveInspector {
    private const val MAX_ENTRIES = 5_000
    private const val MAX_ENTRY_BYTES = 32L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 128L * 1024 * 1024

    fun inspectZip(input: InputStream): VehicleArchiveReport {
        val models = mutableListOf<String>()
        val textures = mutableListOf<String>()
        val metadata = mutableListOf<String>()
        val other = mutableListOf<String>()
        var entries = 0
        var total = 0L

        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++entries > MAX_ENTRIES) {
                    throw IllegalArgumentException("Archive contains more than $MAX_ENTRIES entries.")
                }
                val name = entry.name.replace('\\', '/')
                val segments = name.split('/')
                if (name.startsWith("/") || segments.any { it == ".." } ||
                    segments.any { it.contains(':') }) {
                    throw IllegalArgumentException("Unsafe archive path rejected: $name")
                }
                if (!entry.isDirectory) {
                    var entryBytes = 0L
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        entryBytes += count
                        total += count
                        if (entryBytes > MAX_ENTRY_BYTES) {
                            throw IllegalArgumentException("Entry exceeds 32 MiB limit: $name")
                        }
                        if (total > MAX_TOTAL_BYTES) {
                            throw IllegalArgumentException("Expanded archive exceeds 128 MiB scan limit.")
                        }
                    }
                    when (name.substringAfterLast('.', "").lowercase()) {
                        "yft", "ydr", "ydd" -> models.add(name)
                        "ytd", "otd" -> textures.add(name)
                        "meta", "xml" -> metadata.add(name)
                        else -> other.add(name)
                    }
                }
                zip.closeEntry()
            }
        }
        return VehicleArchiveReport(entries, total, models, textures, metadata, other)
    }
}
