package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class VehicleArchivePathTest {
    @Test fun normalizesWindowsSeparators() {
        assertEquals("cars/adder.yft", VehicleArchiveExtractor.normalizeEntryPath("cars\\\\adder.yft"))
    }

    @Test fun rejectsTraversalAbsoluteAndDrivePaths() {
        listOf("../outside.txt", "cars/../../outside.txt", "/absolute.txt", "C:/outside.txt", "cars/./file.yft").forEach { path ->
            try {
                VehicleArchiveExtractor.normalizeEntryPath(path)
                fail("Expected unsafe path to be rejected: $path")
            } catch (_: IllegalArgumentException) {
                // Expected: archive paths must stay within the selected extraction folder.
            }
        }
    }
}
