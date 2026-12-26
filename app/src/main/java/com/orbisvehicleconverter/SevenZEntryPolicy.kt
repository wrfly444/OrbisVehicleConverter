package com.orbisvehicleconverter

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry

/** Validates 7z entry metadata before any output file is created. */
internal object SevenZEntryPolicy {
    fun validate(entry: SevenZArchiveEntry) {
        require(!entry.isAntiItem) {
            "7Z anti-items are not supported: ${entry.name}"
        }
    }
}
