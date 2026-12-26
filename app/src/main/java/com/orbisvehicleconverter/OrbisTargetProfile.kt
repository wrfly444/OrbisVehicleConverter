package com.orbisvehicleconverter

/**
 * Explicit target profiles for Orbis/PS4 vehicle-pack preparation.
 *
 * A profile is descriptive until matching retail templates and real converted
 * samples have passed target-specific validation. Never infer compatibility
 * from a nearby title ID or game update.
 */
object OrbisTargetProfile {
    data class Profile(
        val id: String,
        val titleId: String,
        val update: String,
        val label: String,
        val verified: Boolean,
        val notes: String
    )

    data class Validation(
        val profile: Profile,
        val templatesMatched: Boolean,
        val modelRoundTripPassed: Boolean,
        val textureRoundTripPassed: Boolean,
        val packValidationPassed: Boolean
    ) {
        val canExport: Boolean
            get() = profile.verified &&
                templatesMatched &&
                modelRoundTripPassed &&
                textureRoundTripPassed &&
                packValidationPassed

        fun blockers(): List<String> = buildList {
            if (!profile.verified) add("ملف الهدف غير موثّق بعد.")
            if (!templatesMatched) add("قوالب اللعبة المطابقة غير متوفرة أو لم تُطابق.")
            if (!modelRoundTripPassed) add("اختبار حفظ/قراءة الموديل لم ينجح.")
            if (!textureRoundTripPassed) add("اختبار حفظ/قراءة الخامات لم ينجح.")
            if (!packValidationPassed) add("فحص حزمة Orbis النهائية لم ينجح.")
        }
    }

    /** Requested target. This remains locked until CUSA00419 / 01.56 is verified. */
    val WRFLY_PS4_156 = Profile(
        id = "wrfly-ps4-cusa00419-0156",
        titleId = "CUSA00419",
        update = "01.56",
        label = "PS4 • GTA V • CUSA00419 • 01.56",
        verified = false,
        notes = "الهدف المطلوب؛ يحتاج قوالب وملفات عيّنة مطابقة واختبارات على هذا الإصدار."
    )

    /** Kept separate: this is the public upstream profile, not the requested target. */
    val UPSTREAM_CUSA00411_0157 = Profile(
        id = "upstream-ps4-cusa00411-0157",
        titleId = "CUSA00411",
        update = "01.57",
        label = "Upstream reference • CUSA00411 • 01.57",
        verified = false,
        notes = "مرجع خارجي فقط؛ لا يجوز اعتباره متوافقاً مع CUSA00419 / 01.56."
    )

    fun requestedTarget(validation: Validation): Validation {
        require(validation.profile.id == WRFLY_PS4_156.id) {
            "Validation must use the requested CUSA00419 / 01.56 profile."
        }
        return validation
    }
}
