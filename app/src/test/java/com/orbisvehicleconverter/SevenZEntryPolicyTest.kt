package com.orbisvehicleconverter

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class SevenZEntryPolicyTest {
    @Test fun acceptsRegularFileWithinDeclaredSizeLimit() {
        val entry = SevenZArchiveEntry().apply {
            setName("cars/sultan.yft")
            setSize(1024)
        }

        SevenZEntryPolicy.validate(entry, 32L * 1024 * 1024)
        assertEquals("cars/sultan.yft", entry.name)
    }

    @Test fun rejectsEntryWhoseDeclaredSizeExceedsLimit() {
        val entry = SevenZArchiveEntry().apply {
            setName("cars/oversized.yft")
            setSize(33L * 1024 * 1024)
        }

        expectRejected { SevenZEntryPolicy.validate(entry, 32L * 1024 * 1024) }
    }

    @Test fun rejectsSevenZipAntiItems() {
        val entry = SevenZArchiveEntry().apply {
            setName("cars/removed.yft")
            setAntiItem(true)
        }

        expectRejected { SevenZEntryPolicy.validate(entry, 32L * 1024 * 1024) }
    }

    private fun expectRejected(block: () -> Unit) {
        try {
            block()
            fail("Expected archive entry to be rejected.")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
