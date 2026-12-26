package com.orbisvehicleconverter

/** Structural reader for unencrypted RPF7 archive tables. */
object Rpf7Parser {
    private const val HEADER = 16
    private const val ENTRY = 16
    private const val DIR_MARKER = 0x7FFFFF00L
    private const val OPEN_TAG = 0x4E45504FL

    data class Header(val count: Long, val namesLength: Long, val encryption: Long)
    sealed class Item {
        abstract val name: String
        data class Directory(override val name: String, val first: Long, val count: Long) : Item()
        data class Binary(override val name: String, val stored: Long, val offset: Long, val unpacked: Long, val encrypted: Boolean) : Item()
        data class Resource(override val name: String, val stored: Long, val offset: Long, val systemFlags: Long, val graphicsFlags: Long) : Item()
    }
    data class Archive(val header: Header, val items: List<Item>)

    fun parse(data: ByteArray): Archive {
        require(data.size >= HEADER) { "RPF7 header is truncated." }
        require(data.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "RPF7") { "RPF7 signature not found." }
        val count = u32(data, 4)
        val namesLength = u32(data, 8) and 0x0FFFFFFFL
        val encryption = u32(data, 12)
        require(count in 1..1_000_000L) { "Invalid entry count: $count" }
        require(HEADER.toLong() + count * ENTRY + namesLength <= data.size.toLong()) { "RPF7 table or names are truncated." }
        require(encryption == 0L || encryption == OPEN_TAG) {
            "Encrypted or unsupported RPF7 table (0x" + encryption.toString(16) + "). Matching game keys are required."
        }
        val namesStart = HEADER + (count * ENTRY).toInt()
        val result = ArrayList<Item>(count.toInt())
        repeat(count.toInt()) { i ->
            val p = HEADER + i * ENTRY
            val second = u32(data, p + 4)
            if (second == DIR_MARKER) {
                val name = readName(data, namesStart, namesLength.toInt(), u32(data, p))
                val first = u32(data, p + 8)
                val children = u32(data, p + 12)
                require(first <= count && children <= count - first) { "Directory $name points outside the entry table." }
                result.add(Item.Directory(name, first, children))
            } else {
                val nameOffset = u16(data, p)
                val name = readName(data, namesStart, namesLength.toInt(), nameOffset)
                val stored = u24(data, p + 2)
                val rawOffset = u24(data, p + 5)
                if ((second and 0x80000000L) == 0L) {
                    val encrypted = u32(data, p + 12)
                    require(encrypted <= 1L) { "Unknown binary file encryption value: $encrypted" }
                    result.add(Item.Binary(name, stored, rawOffset * 512L, u32(data, p + 8), encrypted == 1L))
                } else {
                    result.add(Item.Resource(name, stored, (rawOffset and 0x7FFFFFL) * 512L, u32(data, p + 8), u32(data, p + 12)))
                }
            }
        }
        return Archive(Header(count, namesLength, encryption), result)
    }


    /**
     * Extracts a plain binary entry. Compressed payloads use raw DEFLATE.
     * Encrypted entries and resource entries are intentionally unsupported.
     */
    fun extractBinary(archiveBytes: ByteArray, entry: Item.Binary): ByteArray {
        require(!entry.encrypted) { "This binary entry is encrypted." }
        require(entry.unpacked <= 128L * 1024L * 1024L) { "Entry exceeds the 128 MiB extraction safety limit." }
        val expected = entry.unpacked.toInt()
        val start = entry.offset
        val storedLength = if (entry.stored == 0L) entry.unpacked else entry.stored
        require(start >= 0L && storedLength >= 0L && start <= archiveBytes.size.toLong() &&
            storedLength <= archiveBytes.size.toLong() - start) {
            "Binary entry payload points outside the archive."
        }
        val end = start + storedLength // Safe after the subtraction-based bounds check.
        val source = archiveBytes.copyOfRange(start.toInt(), end.toInt())
        if (entry.stored == 0L) {
            require(source.size == expected) { "Uncompressed entry size does not match its metadata." }
            return source
        }

        val inflater = java.util.zip.Inflater(true)
        val output = java.io.ByteArrayOutputStream(expected.coerceAtMost(1024 * 1024))
        try {
            inflater.setInput(source)
            val buffer = ByteArray(8192)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count > 0) {
                    require(output.size().toLong() + count <= 128L * 1024L * 1024L) { "Inflated entry exceeds the safety limit." }
                    output.write(buffer, 0, count)
                } else if (inflater.needsDictionary()) {
                    throw IllegalArgumentException("DEFLATE stream requires a dictionary.")
                } else if (inflater.needsInput()) {
                    break
                } else {
                    throw IllegalArgumentException("DEFLATE decoder made no progress.")
                }
            }
            require(inflater.finished()) { "Compressed binary entry is truncated or invalid." }
            val result = output.toByteArray()
            require(result.size == expected) { "Inflated size does not match the entry metadata." }
            return result
        } catch (e: java.util.zip.DataFormatException) {
            throw IllegalArgumentException("Invalid raw DEFLATE payload.", e)
        } finally {
            inflater.end()
        }
    }


    /** Copies the stored bytes of a resource entry without claiming to decode its RSC data. */
    fun extractRawResource(archiveBytes: ByteArray, entry: Item.Resource): ByteArray {
        require(entry.stored <= 128L * 1024L * 1024L) { "Resource entry exceeds the 128 MiB extraction safety limit." }
        val start = entry.offset
        val length = entry.stored
        require(start >= 0L && length >= 0L && start <= archiveBytes.size.toLong() &&
            length <= archiveBytes.size.toLong() - start) {
            "Resource payload points outside the archive."
        }
        return archiveBytes.copyOfRange(start.toInt(), (start + length).toInt())
    }

    private fun readName(data: ByteArray, start: Int, length: Int, offset: Long): String {
        require(offset < length.toLong()) { "Name offset is outside the name table." }
        val from = start + offset.toInt()
        val limit = start + length
        var end = from
        while (end < limit && data[end].toInt() != 0) end++
        require(end < limit) { "Name is not NUL-terminated." }
        return data.copyOfRange(from, end).toString(Charsets.UTF_8)
    }
    private fun u16(d: ByteArray, p: Int) = (d[p].toLong() and 255) or ((d[p + 1].toLong() and 255) shl 8)
    private fun u24(d: ByteArray, p: Int) = u16(d, p) or ((d[p + 2].toLong() and 255) shl 16)
    private fun u32(d: ByteArray, p: Int) = (d[p].toLong() and 255) or ((d[p + 1].toLong() and 255) shl 8) or ((d[p + 2].toLong() and 255) shl 16) or ((d[p + 3].toLong() and 255) shl 24)
}
