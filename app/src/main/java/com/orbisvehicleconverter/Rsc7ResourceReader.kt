package com.orbisvehicleconverter

import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * Bounded RSC7 container reader. It exposes the decompressed system and graphics
 * segments but deliberately does not interpret YFT/YTD structures or pointers yet.
 */
object Rsc7ResourceReader {
    private const val HEADER_SIZE = 16
    private const val MAX_SEGMENT_BYTES = 128L * 1024L * 1024L
    private const val RSC7 = "RSC7"
    private const val RSC8 = "RSC8"
    private const val FXAP = "FXAP"

    data class Header(
        val version: Long,
        val systemFlags: Long,
        val graphicsFlags: Long,
        val systemSize: Long,
        val graphicsSize: Long
    )

    data class Resource(val header: Header, val system: ByteArray, val graphics: ByteArray)

    fun parseHeader(data: ByteArray): Header {
        require(data.size >= HEADER_SIZE) { "RSC7 header is truncated." }
        val magic = data.copyOfRange(0, 4).toString(Charsets.US_ASCII)
        require(magic != RSC8) { "RSC8/Gen9 resource is not supported by this RSC7 reader." }
        require(magic != FXAP) { "FXAP escrow-wrapped content is not a plain RSC7 resource." }
        require(magic == RSC7) { "RSC7 signature not found." }

        val version = u32(data, 4)
        val systemFlags = u32(data, 8)
        val graphicsFlags = u32(data, 12)
        val systemSize = resourceSizeFromFlags(systemFlags)
        val graphicsSize = resourceSizeFromFlags(graphicsFlags)
        require(systemSize > 0L) { "RSC7 system segment size is zero or invalid." }
        require(systemSize + graphicsSize <= MAX_SEGMENT_BYTES) {
            "RSC7 declared segments exceed the 128 MiB safety limit."
        }
        return Header(version, systemFlags, graphicsFlags, systemSize, graphicsSize)
    }

    fun parse(data: ByteArray): Resource {
        val header = parseHeader(data)
        val expected = (header.systemSize + header.graphicsSize).toInt()
        val inflated = inflateRaw(data.copyOfRange(HEADER_SIZE, data.size), expected)
        require(inflated.size >= header.systemSize.toInt()) {
            "RSC7 stream is shorter than the declared system segment."
        }
        require(inflated.size >= expected) {
            "RSC7 stream is shorter than the declared system and graphics segments."
        }
        val systemEnd = header.systemSize.toInt()
        val graphicsEnd = expected
        return Resource(
            header,
            inflated.copyOfRange(0, systemEnd),
            inflated.copyOfRange(systemEnd, graphicsEnd)
        )
    }

    /** RAGE page-count encoding, decoded from the two RSC7 flag words. */
    fun resourceSizeFromFlags(flags: Long): Long {
        val s0 = (flags ushr 27) and 0x1L
        val s1 = (flags ushr 26) and 0x1L
        val s2 = (flags ushr 25) and 0x1L
        val s3 = (flags ushr 24) and 0x1L
        val s4 = (flags ushr 17) and 0x7FL
        val s5 = (flags ushr 11) and 0x3FL
        val s6 = (flags ushr 7) and 0x0FL
        val s7 = (flags ushr 5) and 0x03L
        val s8 = (flags ushr 4) and 0x01L
        val pageUnits = s0 + s1 * 2 + s2 * 4 + s3 * 8 + s4 * 16 +
            s5 * 32 + s6 * 64 + s7 * 128 + s8 * 256
        val baseSize = 0x200L shl (flags and 0x0FL).toInt()
        return baseSize * pageUnits
    }

    private fun inflateRaw(source: ByteArray, expected: Int): ByteArray {
        require(source.isNotEmpty()) { "RSC7 compressed body is empty." }
        val inflater = Inflater(true)
        val output = ByteArrayOutputStream(expected.coerceAtMost(1024 * 1024))
        try {
            inflater.setInput(source)
            val buffer = ByteArray(8192)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count > 0) {
                    require(output.size().toLong() + count <= MAX_SEGMENT_BYTES) {
                        "Inflated RSC7 data exceeds the 128 MiB safety limit."
                    }
                    output.write(buffer, 0, count)
                } else if (inflater.needsDictionary()) {
                    throw IllegalArgumentException("RSC7 DEFLATE stream requires a dictionary.")
                } else if (inflater.needsInput()) {
                    break
                } else {
                    throw IllegalArgumentException("RSC7 inflater made no progress.")
                }
            }
            if (!inflater.finished() && output.size() == 0 && source.size == expected) return source.copyOf()
            require(inflater.finished()) { "RSC7 DEFLATE stream is truncated or invalid." }
            val result = output.toByteArray()
            require(result.size >= expected) { "RSC7 decompressed data is shorter than declared." }
            return result
        } catch (e: DataFormatException) {
            if (source.size == expected && output.size() == 0) return source.copyOf()
            throw IllegalArgumentException("Invalid raw DEFLATE data in RSC7 resource.", e)
        } finally {
            inflater.end()
        }
    }

    private fun u32(data: ByteArray, offset: Int): Long =
        (data[offset].toLong() and 0xFFL) or
            ((data[offset + 1].toLong() and 0xFFL) shl 8) or
            ((data[offset + 2].toLong() and 0xFFL) shl 16) or
            ((data[offset + 3].toLong() and 0xFFL) shl 24)
}
