package com.orbisvehicleconverter

/**
 * Read-only structural inspector for GTA V PS4 Orbis texture dictionaries.
 *
 * Orbis texture dictionaries use an RSC7 v13 container but their internal
 * grcTextureGNM layout and tiled GPU payloads differ from PC YTD files.
 * This inspector validates the directory, names, mip records and graphics
 * ranges. It deliberately does not decode/untile image pixels.
 */
object OrbisTextureDictionaryInspector {
    data class TextureInfo(
        val name: String,
        val dxgiFormat: Int,
        val format: String,
        val width: Int,
        val height: Int,
        val mipLevels: Int,
        val storedBytes: Long,
        val rowPitches: List<Int>,
        val mipOffsets: List<Long>,
        val dataOffset: Int?,
        val dataValid: Boolean,
        val warnings: List<String>
    )

    data class Report(
        val textureCount: Int,
        val textures: List<TextureInfo>,
        val warnings: List<String>
    ) {
        fun format(): String = buildString {
            appendLine("Orbis OTD texture dictionary (read-only)")
            appendLine("Resource: RSC7 version 13")
            appendLine("Textures: $textureCount")
            textures.forEachIndexed { index, texture ->
                appendLine()
                appendLine("#${index + 1}: ${texture.name}")
                appendLine("  Size: ${texture.width} × ${texture.height}")
                appendLine("  DXGI: ${texture.dxgiFormat} (${texture.format})")
                appendLine("  Mip levels: ${texture.mipLevels}")
                appendLine("  Stored texture bytes: ${texture.storedBytes}")
                appendLine("  Graphics offset: ${texture.dataOffset ?: "invalid"}")
                appendLine("  Graphics range valid: ${texture.dataValid}")
                if (texture.rowPitches.isNotEmpty()) appendLine("  Mip row pitches: ${texture.rowPitches.joinToString(", ")}")
                if (texture.mipOffsets.isNotEmpty()) appendLine("  Mip offsets: ${texture.mipOffsets.joinToString(", ")}")
                texture.warnings.forEach { appendLine("  Warning: $it") }
            }
            warnings.forEach { appendLine("Warning: $it") }
            appendLine()
            append("Metadata and bounds only: PS4 texture tiling has not been decoded and no image was exported.")
        }
    }

    fun inspect(bytes: ByteArray): Report {
        val resource = Rsc7ResourceReader.parse(bytes)
        require(resource.header.version == RESOURCE_VERSION) {
            "Expected Orbis texture dictionary resource version $RESOURCE_VERSION, found ${resource.header.version}."
        }
        val system = resource.system
        require(system.size >= DICTIONARY_HEADER_SIZE) { "Orbis texture dictionary header is truncated." }
        val pointers = Rsc7PointerReader(resource.system, resource.graphics)
        val hashCount = u16(system, HASH_COUNT_OFFSET)
        val capacity = u16(system, HASH_CAPACITY_OFFSET)
        val count = u16(system, TEXTURE_COUNT_OFFSET)
        val textureCapacity = u16(system, TEXTURE_CAPACITY_OFFSET)
        require(count <= MAX_TEXTURES && hashCount <= MAX_TEXTURES) {
            "Orbis texture dictionary exceeds the $MAX_TEXTURES entry inspection limit."
        }
        require(count == hashCount && count <= capacity && count <= textureCapacity) {
            "Orbis texture dictionary has inconsistent texture/hash array counts."
        }
        if (count == 0) return Report(0, emptyList(), emptyList())

        val hashArray = pointers.resolve(u64(system, HASH_POINTER_OFFSET), count * 4)
            ?: throw IllegalArgumentException("Orbis texture hash array is outside the system segment.")
        require(hashArray.segment == Rsc7PointerReader.Segment.SYSTEM) {
            "Orbis texture hash array must be in the system segment."
        }
        val pointerArray = pointers.resolve(u64(system, TEXTURE_POINTER_OFFSET), count * 8)
            ?: throw IllegalArgumentException("Orbis texture pointer array is outside the system segment.")
        require(pointerArray.segment == Rsc7PointerReader.Segment.SYSTEM) {
            "Orbis texture pointer array must be in the system segment."
        }

        val warnings = mutableListOf<String>()
        val textures = ArrayList<TextureInfo>(count)
        repeat(count) { index ->
            val hash = u32(hashArray.bytes, index * 4)
            val address = u64(pointerArray.bytes, index * 8)
            textures.add(inspectTexture(pointers, address, "0x${hash.toString(16).uppercase()}", index, warnings))
        }
        return Report(count, textures, warnings)
    }

    private fun inspectTexture(
        pointers: Rsc7PointerReader,
        address: Long,
        hashName: String,
        index: Int,
        reportWarnings: MutableList<String>
    ): TextureInfo {
        val warnings = mutableListOf<String>()
        val resolved = pointers.resolve(address, TEXTURE_HEADER_SIZE)
        if (resolved == null || resolved.segment != Rsc7PointerReader.Segment.SYSTEM) {
            val message = "Texture #${index + 1} structure pointer is outside the system segment."
            reportWarnings.add(message)
            return TextureInfo(hashName, -1, "unknown", 0, 0, 0, 0, emptyList(), emptyList(), null, false, listOf(message))
        }
        val block = resolved.bytes
        val dxgi = block[DXGI_OFFSET].toInt() and 0xFF
        val levels = block[MIP_COUNT_OFFSET].toInt() and 0xFF
        val width = u16(block, WIDTH_OFFSET)
        val height = u16(block, HEIGHT_OFFSET)
        val namePointer = u64(block, NAME_POINTER_OFFSET)
        val storedBytes = u32(block, STORED_SIZE_OFFSET)
        val dataPointer = u64(block, DATA_POINTER_OFFSET)
        val mipPointer = u64(block, MIP_POINTER_OFFSET)
        val name = if (namePointer == 0L) hashName else pointers.readCString(namePointer, MAX_NAME_BYTES) ?: run {
            warnings.add("Texture name pointer is invalid or not NUL-terminated.")
            hashName
        }
        val format = FORMATS[dxgi] ?: "unsupported"
        if (format == "unsupported") warnings.add("DXGI format $dxgi is not recognized by this inspector.")
        if (width !in 1..MAX_DIMENSION || height !in 1..MAX_DIMENSION) {
            warnings.add("Texture dimensions are zero or exceed $MAX_DIMENSION.")
        }
        if (levels !in 1..MAX_MIPS) warnings.add("Mip count is outside the supported inspection range.")

        val pitches = mutableListOf<Int>()
        val offsets = mutableListOf<Long>()
        if (levels in 1..MAX_MIPS) {
            val mipBytes = pointers.resolve(mipPointer, levels * MIP_RECORD_SIZE)
            if (mipBytes == null || mipBytes.segment != Rsc7PointerReader.Segment.SYSTEM) {
                warnings.add("Mip-record array is outside the system segment.")
            } else {
                repeat(levels) { mip ->
                    val offset = mip * MIP_RECORD_SIZE
                    pitches.add(u16(mipBytes.bytes, offset))
                    offsets.add(u32(mipBytes.bytes, offset + 2) ushr 4)
                }
            }
        }
        val data = if (storedBytes in 1..MAX_TEXTURE_BYTES) pointers.resolve(dataPointer, storedBytes.toInt()) else null
        val valid = data != null && data.segment == Rsc7PointerReader.Segment.GRAPHICS
        if (!valid) warnings.add("Texture payload is null, oversized, or outside the graphics segment.")
        if (storedBytes == 0L || storedBytes > MAX_TEXTURE_BYTES) warnings.add("Stored texture byte count is invalid.")
        if (offsets.any { it >= storedBytes }) warnings.add("At least one mip offset is outside the stored texture payload.")
        if (offsets.zipWithNext().any { (current, next) -> next <= current }) {
            warnings.add("Mip offsets are not strictly increasing; mip records may overlap or be out of order.")
        }
        if (pitches.size == levels && offsets.size == levels && width > 0 && height > 0) {
            val bytesPerBlock = when (dxgi) {
                71, 80 -> 8
                74, 77, 83, 98 -> 16
                28, 87 -> 4
                61, 65 -> 1
                85, 86 -> 2
                else -> 0
            }
            if (bytesPerBlock == 0) {
                warnings.add("Minimum mip footprint cannot be checked for DXGI format $dxgi.")
            } else {
                var mipWidth = width
                var mipHeight = height
                repeat(levels) { mip ->
                    val blocksWide = if (dxgi in setOf(71, 74, 77, 80, 83, 98)) (mipWidth + 3) / 4 else mipWidth
                    val blockRows = if (dxgi in setOf(71, 74, 77, 80, 83, 98)) (mipHeight + 3) / 4 else mipHeight
                    val minimumPitch = blocksWide.toLong() * bytesPerBlock
                    val pitch = pitches[mip].toLong()
                    val mipOffset = offsets[mip]
                    if (pitch < minimumPitch) {
                        warnings.add("Mip #${mip + 1} row pitch ($pitch) is below the minimum linear footprint ($minimumPitch).")
                    } else if (mipOffset > storedBytes || pitch * blockRows > storedBytes - mipOffset) {
                        warnings.add("Mip #${mip + 1} row-pitch range exceeds the stored texture payload.")
                    }
                    mipWidth = (mipWidth / 2).coerceAtLeast(1)
                    mipHeight = (mipHeight / 2).coerceAtLeast(1)
                }
            }
        }
        return TextureInfo(
            name, dxgi, format, width, height, levels, storedBytes, pitches, offsets,
            data?.offset, valid, warnings
        )
    }

    private fun u16(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)

    private fun u32(data: ByteArray, offset: Int): Long =
        (data[offset].toLong() and 0xFFL) or
            ((data[offset + 1].toLong() and 0xFFL) shl 8) or
            ((data[offset + 2].toLong() and 0xFFL) shl 16) or
            ((data[offset + 3].toLong() and 0xFFL) shl 24)

    private fun u64(data: ByteArray, offset: Int): Long =
        u32(data, offset) or (u32(data, offset + 4) shl 32)

    private val FORMATS = mapOf(
        28 to "R8G8B8A8_UNORM", 61 to "R8_UNORM", 65 to "A8_UNORM",
        71 to "BC1/DXT1", 74 to "BC2/DXT3", 77 to "BC3/DXT5",
        80 to "BC4/ATI1", 83 to "BC5/ATI2", 85 to "B5G6R5",
        86 to "B5G5R5A1", 87 to "B8G8R8A8", 98 to "BC7"
    )

    private const val RESOURCE_VERSION = 13L
    private const val DICTIONARY_HEADER_SIZE = 0x40
    private const val HASH_POINTER_OFFSET = 0x20
    private const val HASH_COUNT_OFFSET = 0x28
    private const val HASH_CAPACITY_OFFSET = 0x2A
    private const val TEXTURE_POINTER_OFFSET = 0x30
    private const val TEXTURE_COUNT_OFFSET = 0x38
    private const val TEXTURE_CAPACITY_OFFSET = 0x3A
    private const val TEXTURE_HEADER_SIZE = 0x60
    private const val DXGI_OFFSET = 0x10
    private const val MIP_COUNT_OFFSET = 0x11
    private const val WIDTH_OFFSET = 0x18
    private const val HEIGHT_OFFSET = 0x1A
    private const val NAME_POINTER_OFFSET = 0x28
    private const val STORED_SIZE_OFFSET = 0x50
    private const val DATA_POINTER_OFFSET = 0x48
    private const val MIP_POINTER_OFFSET = 0x58
    private const val MIP_RECORD_SIZE = 8
    private const val MAX_TEXTURES = 4096
    private const val MAX_DIMENSION = 16384
    private const val MAX_MIPS = 16
    private const val MAX_NAME_BYTES = 128
    private const val MAX_TEXTURE_BYTES = 128L * 1024L * 1024L
}
