package com.orbisvehicleconverter

/**
 * Publicly documented Orbx Engine loader capabilities.
 *
 * This profile describes loader support only. It does not imply that arbitrary
 * PC vehicle assets are already converted or valid for a PS4 DLC pack.
 */
object OrbxEngineProfile {
    data class Profile(
        val version: String,
        val label: String,
        val supportedGameUpdates: Set<String>,
        val loadableExtensions: Set<String>,
        val supportsDlclistXml: Boolean
    ) {
        fun supportsGameUpdate(update: String): Boolean =
            update in supportedGameUpdates

        fun canLoadExtension(extension: String): Boolean =
            extension.trim().removePrefix(".").lowercase() in loadableExtensions
    }

    val V1_4 = Profile(
        version = "1.4",
        label = "Orbx Engine v1.4",
        supportedGameUpdates = setOf(
            "1.00", "1.32", "1.38", "1.46", "1.47", "1.48", "1.49",
            "1.50", "1.51", "1.52", "1.53", "1.55", "1.56"
        ),
        loadableExtensions = setOf(
            "rpf", "xml", "omt", "meta", "dat", "gxt2", "gfx"
        ),
        supportsDlclistXml = true
    )
}
