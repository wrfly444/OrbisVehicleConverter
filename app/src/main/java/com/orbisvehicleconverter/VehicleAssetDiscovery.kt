package com.orbisvehicleconverter

/**
 * Groups files discovered in a vehicle-mod archive into likely vehicle packages.
 * This is discovery only: it does not claim that PC resources are console-ready.
 */
object VehicleAssetDiscovery {
    data class VehicleGroup(
        val key: String,
        val models: List<String>,
        val textures: List<String>,
        val metadata: List<String>,
        val supporting: List<String>
    ) {
        val score: Int
            get() = (models.size * 4) + (textures.size * 2) + metadata.size + supporting.size
    }

    data class Result(
        val groups: List<VehicleGroup>,
        val ungrouped: List<String>,
        val nestedArchives: List<String>
    )

    private val modelExtensions = setOf("yft", "ydr", "ydd")
    private val textureExtensions = setOf("ytd", "otd")
    private val metadataExtensions = setOf("meta", "xml")
    private val supportingExtensions = setOf("ybn", "ymap", "ytyp", "rpf")
    private val archiveExtensions = setOf("zip", "rar", "7z")
    private val recognizedExtensions =
        modelExtensions + textureExtensions + metadataExtensions + supportingExtensions

    fun discover(paths: List<String>): Result {
        val grouped = linkedMapOf<String, MutableGroup>()
        val ungrouped = mutableListOf<String>()
        val nested = mutableListOf<String>()

        paths.distinct().forEach { raw ->
            val normalized = raw.replace('\\', '/').trimStart('/')
            val file = normalized.substringAfterLast('/')
            val ext = file.substringAfterLast('.', "").lowercase()
            if (ext in archiveExtensions) nested += normalized
            if (ext !in recognizedExtensions) {
                ungrouped += normalized
                return@forEach
            }

            val stem = file.substringBeforeLast('.', file).lowercase()
                .removeSuffix("_hi")
                .removeSuffix("_lod")
            val parent = normalized.substringBeforeLast('/', "")
            val key = listOf(parent.lowercase(), stem).filter { it.isNotBlank() }.joinToString("/")
                .ifBlank { stem }
            val bucket = grouped.getOrPut(key) { MutableGroup(key) }
            when (ext) {
                in modelExtensions -> bucket.models += normalized
                in textureExtensions -> bucket.textures += normalized
                in metadataExtensions -> bucket.metadata += normalized
                in supportingExtensions -> bucket.supporting += normalized
            }
        }

        // Generic files such as vehicles.meta belong to the only model package in
        // their directory when that relationship is unambiguous.
        val genericBuckets = grouped.values.filter { it.models.isEmpty() && it.textures.isEmpty() }
        genericBuckets.forEach { generic ->
            val parent = generic.key.substringBeforeLast('/', "")
            val candidates = grouped.values.filter {
                it !== generic && it.models.isNotEmpty() &&
                    it.key.substringBeforeLast('/', "") == parent
            }
            if (candidates.size == 1) {
                candidates.single().metadata += generic.metadata
                candidates.single().supporting += generic.supporting
                grouped.remove(generic.key)
            }
        }

        val groups = grouped.values.map { it.freeze() }
            .sortedWith(compareByDescending<VehicleGroup> { it.score }.thenBy { it.key })
        return Result(groups, ungrouped.distinct(), nested.distinct())
    }

    private class MutableGroup(val key: String) {
        val models = mutableListOf<String>()
        val textures = mutableListOf<String>()
        val metadata = mutableListOf<String>()
        val supporting = mutableListOf<String>()

        fun freeze() = VehicleGroup(
            key,
            models.distinct(),
            textures.distinct(),
            metadata.distinct(),
            supporting.distinct()
        )
    }
}
