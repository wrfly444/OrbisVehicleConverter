package com.orbisvehicleconverter

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry

/** Validates 7z entry metadata before any output file is created. */
internal object SevenZEntryPolicy {
    fun validate(entry: SevenZArchiveEntry, maxEntryBytes: Long) {
        require(!entry.isAntiItem) {
            "7Z anti-items are not supported: ${entry.name}"
        }
        if (!entry.isDirectory) {
            require(entry.size in 0..maxEntryBytes) {
                "Entry exceeds ${maxEntryBytes / (1024 * 1024)} MiB extraction limit: ${entry.name}"
            }
        }
    }
}
