package com.orbisvehicleconverter

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleArchiveExtractorTest {
    private fun zipOf(vararg files: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            files.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    @Test fun extractsFilesAndCreatesDirectories() {
        val root = Files.createTempDirectory("orbis-extract-test").toFile()
        try {
            val result = VehicleArchiveExtractor.extract(
                ByteArrayInputStream(zipOf(
                    "vehicle/adder.yft" to byteArrayOf(1, 2, 3),
                    "vehicle/textures/adder.ytd" to byteArrayOf(4, 5)
                )),
                root
            )
            assertEquals(2, result.fileCount)
            assertEquals(5L, result.expandedBytes)
            assertTrue(root.resolve("vehicle/adder.yft").isFile)
            assertTrue(root.resolve("vehicle/textures/adder.ytd").isFile)
            assertEquals(3, root.resolve("vehicle/adder.yft").readBytes().size)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun rejectsTraversalWithoutWritingOutsideDestination() {
        val parent = Files.createTempDirectory("orbis-traversal-test").toFile()
        val root = parent.resolve("output")
        root.mkdirs()
        try {
            try {
                VehicleArchiveExtractor.extract(
                    ByteArrayInputStream(zipOf("../escaped.txt" to byteArrayOf(9))),
                    root
                )
                throw AssertionError("Expected traversal path rejection")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.contains("Unsafe archive path"))
            }
            assertFalse(parent.resolve("escaped.txt").exists())
        } finally {
            parent.deleteRecursively()
        }
    }

    @Test fun rollsBackFilesWhenLaterEntryIsUnsafe() {
        val root = Files.createTempDirectory("orbis-rollback-test").toFile()
        try {
            try {
                VehicleArchiveExtractor.extract(
                    ByteArrayInputStream(zipOf(
                        "first.txt" to "temporary".toByteArray(),
                        "../escape.txt" to byteArrayOf(1)
                    )),
                    root
                )
                throw AssertionError("Expected traversal path rejection")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.contains("Unsafe archive path"))
            }
            assertFalse(root.resolve("first.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun rejectsCaseInsensitiveDuplicatePathsAndRollsBack() {
        val root = Files.createTempDirectory("orbis-case-duplicate-test").toFile()
        try {
            try {
                VehicleArchiveExtractor.extract(
                    ByteArrayInputStream(zipOf(
                        "Cars/Adder.yft" to byteArrayOf(1),
                        "cars/adder.yft" to byteArrayOf(2)
                    )),
                    root
                )
                throw AssertionError("Expected duplicate path rejection")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.contains("Duplicate archive path"))
            }
            assertFalse(root.resolve("Cars/Adder.yft").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun refusesToOverwriteExistingFiles() {
        val root = Files.createTempDirectory("orbis-overwrite-test").toFile()
        root.resolve("same.txt").writeText("original")
        try {
            try {
                VehicleArchiveExtractor.extract(
                    ByteArrayInputStream(zipOf("same.txt" to "replacement".toByteArray())),
                    root
                )
                throw AssertionError("Expected existing file rejection")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.contains("already exists"))
            }
            assertEquals("original", root.resolve("same.txt").readText())
        } finally {
            root.deleteRecursively()
        }
    }
}
