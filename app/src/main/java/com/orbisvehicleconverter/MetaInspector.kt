package com.orbisvehicleconverter

/** Read-only scanner for common GTA vehicle META tags; not a full schema validator. */
object MetaInspector {
    private val ignoredMarkup = Regex("""<!--[\\s\\S]*?-->|<!\\[CDATA\\[[\\s\\S]*?]]>|<\\?[\\s\\S]*?\\?>|<!DOCTYPE[\\s\\S]*?>""", RegexOption.IGNORE_CASE)
    private val tagRegex = Regex("<([A-Za-z_][A-Za-z0-9_.:-]*)\\b[^>]*>")
    private val fields = listOf("modelName", "txdName", "handlingId", "gameName", "vehicleMakeName", "audioNameHash")

    data class Report(val root: String?, val elementCount: Int, val values: Map<String, List<String>>, val warnings: List<String>)

    fun inspect(text: String): Report {
        // Ignore comments, CDATA, declarations and the XML prolog so tag-like text inside
        // those regions is not mistaken for actual vehicle metadata.
        val scanText = text.replace(ignoredMarkup, " ")
        val tags = tagRegex.findAll(scanText).map { it.groupValues[1] }.toList()
        val found = linkedMapOf<String, List<String>>()
        fields.forEach { tag ->
            val regex = Regex("<$tag\\\\b[^>]*>(.*?)</$tag\\\\s*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            val values = regex.findAll(scanText).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.take(100).toList()
            if (values.isNotEmpty()) found[tag] = values
        }
        val warnings = mutableListOf<String>()
        if (tags.isEmpty()) warnings.add("No XML-style tags found.")
        if (!scanText.trimStart().startsWith("<")) warnings.add("Content does not begin with an XML element.")
        if (Regex("""<!DOCTYPE\\\\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) warnings.add("DOCTYPE declarations are skipped.")
        return Report(tags.firstOrNull { it != "Item" && it != "item" }, tags.size, found, warnings)
    }
}
