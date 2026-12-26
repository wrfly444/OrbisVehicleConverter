package com.orbisvehicleconverter

/** Read-only scanner for common GTA vehicle META tags; not a full schema validator. */
object MetaInspector {
    private val tagRegex = Regex("<([A-Za-z_][A-Za-z0-9_.:-]*)\\b[^>]*>")
    private val fields = listOf("modelName", "txdName", "handlingId", "gameName", "vehicleMakeName", "audioNameHash")

    data class Report(val root: String?, val elementCount: Int, val values: Map<String, List<String>>, val warnings: List<String>)

    fun inspect(text: String): Report {
        val tags = tagRegex.findAll(text).map { it.groupValues[1] }.toList()
        val found = linkedMapOf<String, List<String>>()
        fields.forEach { tag ->
            val regex = Regex("<$tag\\b[^>]*>(.*?)</$tag\\s*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            val values = regex.findAll(text).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.take(100).toList()
            if (values.isNotEmpty()) found[tag] = values
        }
        val warnings = mutableListOf<String>()
        if (tags.isEmpty()) warnings.add("No XML-style tags found.")
        if (!text.trimStart().startsWith("<")) warnings.add("Content does not begin with an XML element.")
        if (text.contains("<!")) warnings.add("XML declarations are not interpreted.")
        return Report(tags.firstOrNull { it != "Item" && it != "item" }, tags.size, found, warnings)
    }
}
