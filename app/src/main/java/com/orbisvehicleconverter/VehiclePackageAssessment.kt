package com.orbisvehicleconverter

/**
 * Read-only completeness assessment for discovered PC vehicle assets.
 * A positive assessment never means that the files are converted for Orbx.
 */
object VehiclePackageAssessment {
    data class Assessment(
        val label: String,
        val hasModel: Boolean,
        val hasTexture: Boolean,
        val hasMetadata: Boolean,
        val recommendations: List<String>
    )

    fun evaluate(group: VehicleAssetDiscovery.VehicleGroup): Assessment {
        val hasModel = group.models.isNotEmpty()
        val hasTexture = group.textures.isNotEmpty()
        val hasMetadata = group.metadata.isNotEmpty()
        val recommendations = buildList {
            if (!hasModel) add("لم يتم العثور على ملف موديل YFT/YDR/YDD مرتبط بهذه المجموعة.")
            if (!hasTexture) add("لم يتم العثور على خامة YTD/OTD مرتبطة؛ افحص ملفات المود إذا كانت الخامات مدمجة أو باسم مختلف.")
            if (!hasMetadata) add("لا توجد ملفات META/XML مرتبطة؛ قد تكون مطلوبة حسب نوع المود.")
            add("يلزم فحص بنية الموارد والخامات وإعادة بنائها قبل اعتبارها متوافقة مع Orbx.")
        }
        val label = when {
            hasModel && hasTexture -> "موديل وخامات مكتشفة — تحتاج فحص توافق"
            hasModel -> "موديل مكتشف — الخامات غير مؤكدة"
            hasTexture -> "خامات فقط — الموديل غير موجود"
            else -> "ملفات بيانات/مساعدة فقط"
        }
        return Assessment(label, hasModel, hasTexture, hasMetadata, recommendations)
    }
}
