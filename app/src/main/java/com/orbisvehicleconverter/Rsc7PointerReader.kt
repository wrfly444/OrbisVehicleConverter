package com.orbisvehicleconverter

/**
 * Safe resolver for the two virtual address spaces used by RSC7 resources.
 * The reader never follows a pointer without checking the target segment bounds.
 */
class Rsc7PointerReader(
    private val system: ByteArray,
    private val graphics: ByteArray
) {
    enum class Segment { SYSTEM, GRAPHICS }
    data class Resolved(val segment: Segment, val offset: Int, val bytes: ByteArray)

    fun resolve(address: Long, length: Int): Resolved? {
        if (address == 0L || length < 0) return null
        val segment: Segment
        val offset: Long
        when {
            address >= GRAPHICS_BASE && address < GRAPHICS_BASE + VIRTUAL_SEGMENT_RANGE -> {
                segment = Segment.GRAPHICS
                offset = address - GRAPHICS_BASE
            }
            address >= SYSTEM_BASE && address < SYSTEM_BASE + VIRTUAL_SEGMENT_RANGE -> {
                segment = Segment.SYSTEM
                offset = address - SYSTEM_BASE
            }
            else -> return null
        }
        val source = if (segment == Segment.SYSTEM) system else graphics
        if (offset < 0L || offset > source.size.toLong()) return null
        if (length.toLong() > source.size.toLong() - offset) return null
        val start = offset.toInt()
        return Resolved(segment, start, source.copyOfRange(start, start + length))
    }

    /** Number of bytes remaining in the target segment from a valid virtual pointer. */
    fun availableBytes(address: Long): Int? {
        val resolved = resolve(address, 0) ?: return null
        val sourceSize = if (resolved.segment == Segment.SYSTEM) system.size else graphics.size
        return sourceSize - resolved.offset
    }

    fun readU32(address: Long): Long? {
        val data = resolve(address, 4)?.bytes ?: return null
        return (data[0].toLong() and 0xFFL) or
            ((data[1].toLong() and 0xFFL) shl 8) or
            ((data[2].toLong() and 0xFFL) shl 16) or
            ((data[3].toLong() and 0xFFL) shl 24)
    }

    fun readCString(address: Long, maxLength: Int = 256): String? {
        if (maxLength !in 1..4096) return null
        val resolved = resolve(address, 1) ?: return null
        if (resolved.segment != Segment.SYSTEM) return null
        val source = system
        val count = minOf(maxLength, source.size - resolved.offset)
        val end = (resolved.offset until resolved.offset + count).firstOrNull { source[it] == 0.toByte() } ?: return null
        return source.copyOfRange(resolved.offset, end).toString(Charsets.UTF_8)
    }

    companion object {
        const val SYSTEM_BASE = 0x50000000L
        const val GRAPHICS_BASE = 0x60000000L
        private const val VIRTUAL_SEGMENT_RANGE = 0x10000000L
    }
}
