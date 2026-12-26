package com.orbisvehicleconverter

/**
 * Read-only structural inspector for legacy GTA V RSC7 v13 texture dictionaries.
 * It reports dictionary entries and validates texture metadata/data pointers;
 * it does not decode or export image pixels.
 */
object YtdInspector {
    data class TextureInfo(
        val name: String?,
        val width: Int,
        val height: Int,
        val format: String,
        val mipLevels: Int,
        val dataSegment: String?,
        val dataOffset: Int?,
        val estimatedDataBytes: Long?,
        val dataValid: Boolean,
        val warnings: List<String>
    )

    data class Report(
        val textureCount: Int,
        val hashCount: Int,
        val textures: List<TextureInfo>,
        val warnings: List<String>
    ) {
        fun format(): String = buildString {
            appendLine("YTD texture dictionary (read-only)")
            appendLine("Textures: $textureCount")
            appendLine("Name hashes: $hashCount")
            textures.forEachIndexed { index, texture ->
                appendLine()
                appendLine("#${index + 1}: ${texture.name ?: "(unnamed)"}")
                appendLine("  Size: ${texture.width} × ${texture.height}")
                appendLine("  Format: ${texture.format}")
                appendLine("  Mip levels: ${texture.mipLevels}")
                appendLine("  Pixel data: ${texture.dataSegment ?: "invalid"} segment, offset ${texture.dataOffset ?: "?"}")
                appendLine("  Estimated mip bytes: ${texture.estimatedDataBytes ?: "unknown"}")
                appendLine("  Data pointer valid: ${texture.dataValid}")
                texture.warnings.forEach { appendLine("  Warning: $it") }
            }
            warnings.forEach { appendLine("Warning: $it") }
            appendLine()
            append("Metadata only: texture pixels have not been decoded or exported.")
        }
    }

    data class DecodedTexture(val name: String?, val width: Int, val height: Int, val format: String, val rgba: ByteArray)

    /** Decode first mip from linear BC block order; Orbis console tiling is not handled. */
    fun decodeFirstMip(bytes: ByteArray, textureIndex: Int): DecodedTexture {
        val resource = Rsc7ResourceReader.parse(bytes)
        require(resource.header.version == YTD_VERSION) { "Expected legacy YTD resource version $YTD_VERSION, found ${resource.header.version}." }
        val system = resource.system
        require(system.size >= DICTIONARY_MIN_SIZE) { "YTD dictionary header is truncated." }
        val pointers = Rsc7PointerReader(resource.system, resource.graphics)
        val count = u16(system, TEXTURE_COUNT_OFFSET)
        require(count <= MAX_TEXTURES) { "YTD texture count exceeds the $MAX_TEXTURES safety limit." }
        require(textureIndex in 0 until count) { "Texture index is outside the YTD dictionary." }
        val array = pointers.resolve(u64(system, TEXTURE_POINTER_OFFSET), count * POINTER_SIZE)
            ?: throw IllegalArgumentException("YTD texture pointer array is invalid.")
        require(array.segment == Rsc7PointerReader.Segment.SYSTEM) { "YTD texture pointer array must be in the system segment." }
        val texture = pointers.resolve(u64(array.bytes, textureIndex * POINTER_SIZE), TEXTURE_MIN_SIZE)
            ?: throw IllegalArgumentException("YTD texture structure is invalid.")
        require(texture.segment == Rsc7PointerReader.Segment.SYSTEM) { "YTD texture structure must be in the system segment." }
        val data = texture.bytes
        val width = u16(data, WIDTH_OFFSET)
        val height = u16(data, HEIGHT_OFFSET)
        require(width in 1..MAX_DIMENSION && height in 1..MAX_DIMENSION) { "Texture dimensions are invalid." }
        val format = data.copyOfRange(FORMAT_OFFSET, FORMAT_OFFSET + 4).toString(Charsets.US_ASCII)
        val blockBytes = when (format) {
            "DXT1" -> 8
            "DXT3", "DXT5" -> 16
            else -> throw IllegalArgumentException("Texture format $format is not supported by the linear BC decoder.")
        }
        val required = ((width + 3L) / 4L) * ((height + 3L) / 4L) * blockBytes
        require(required <= 128L * 1024L * 1024L) { "First mip exceeds the 128 MiB decode limit." }
        val resolved = pointers.resolve(u64(data, DATA_POINTER_OFFSET), required.toInt())
            ?: throw IllegalArgumentException("Texture first-mip data is outside the graphics segment.")
        require(resolved.segment == Rsc7PointerReader.Segment.GRAPHICS) { "Texture first-mip data must be in the graphics segment." }
        val namePointer = u64(data, NAME_POINTER_OFFSET)
        val name = if (namePointer == 0L) null else pointers.readCString(namePointer, 128)
        val rgba = when (format) {
            "DXT1" -> Bc1TextureDecoder.decodeLinear(resolved.bytes, width, height)
            "DXT3" -> Bc23TextureDecoder.decodeBc2Linear(resolved.bytes, width, height)
            else -> Bc23TextureDecoder.decodeBc3Linear(resolved.bytes, width, height)
        }
        return DecodedTexture(name, width, height, format, rgba)
    }

    fun inspect(bytes: ByteArray): Report {
        val resource = Rsc7ResourceReader.parse(bytes)
        require(resource.header.version == YTD_VERSION) {
            "Expected legacy YTD resource version $YTD_VERSION, found ${resource.header.version}."
        }
        val system = resource.system
        require(system.size >= DICTIONARY_MIN_SIZE) { "YTD dictionary header is truncated." }
        val pointers = Rsc7PointerReader(resource.system, resource.graphics)
        val hashPointer = u64(system, HASH_POINTER_OFFSET)
        val hashCount = u16(system, HASH_COUNT_OFFSET)
        val texturePointer = u64(system, TEXTURE_POINTER_OFFSET)
        val textureCount = u16(system, TEXTURE_COUNT_OFFSET)
        require(hashCount <= MAX_TEXTURES && textureCount <= MAX_TEXTURES) {
            "YTD texture/hash count exceeds the $MAX_TEXTURES safety limit."
        }

        val warnings = mutableListOf<String>()
        if (hashCount != textureCount) {
            warnings.add("Name-hash count ($hashCount) differs from texture count ($textureCount).")
        }
        if (hashCount > 0) {
            val bytesNeeded = hashCount * 4
            val hashArray = pointers.resolve(hashPointer, bytesNeeded)
            if (hashArray == null || hashArray.segment != Rsc7PointerReader.Segment.SYSTEM) {
                warnings.add("Name-hash pointer array is outside the system segment.")
            }
        }
        if (textureCount == 0) {
            return Report(0, hashCount, emptyList(), warnings)
        }

        val pointerBytes = textureCount * POINTER_SIZE
        val pointerArray = pointers.resolve(texturePointer, pointerBytes)
            ?: throw IllegalArgumentException("YTD texture pointer array is outside the system segment.")
        require(pointerArray.segment == Rsc7PointerReader.Segment.SYSTEM) {
            "YTD texture pointer array must be in the system segment."
        }
        val textures = ArrayList<TextureInfo>(textureCount)
        repeat(textureCount) { index ->
            val address = u64(pointerArray.bytes, index * POINTER_SIZE)
            textures.add(inspectTexture(pointers, address, index, warnings))
        }
        return Report(textureCount, hashCount, textures, warnings)
    }

    private fun inspectTexture(
        pointers: Rsc7PointerReader,
        address: Long,
        index: Int,
        reportWarnings: MutableList<String>
    ): TextureInfo {
        val warnings = mutableListOf<String>()
        val texture = pointers.resolve(address, TEXTURE_MIN_SIZE)
        if (texture == null || texture.segment != Rsc7PointerReader.Segment.SYSTEM) {
            val message = "Texture #${index + 1} struct pointer is outside the system segment."
            reportWarnings.add(message)
            return TextureInfo(null, 0, 0, "unknown", 0, null, null, null, false, listOf(message))
        }

        val bytes = texture.bytes
        val namePointer = u64(bytes, NAME_POINTER_OFFSET)
        val name = if (namePointer == 0L) null else pointers.readCString(namePointer, 128)
        if (namePointer != 0L && name == null) warnings.add("Texture name pointer is invalid or not NUL-terminated.")

        val width = u16(bytes, WIDTH_OFFSET)
        val height = u16(bytes, HEIGHT_OFFSET)
        val formatBytes = bytes.copyOfRange(FORMAT_OFFSET, FORMAT_OFFSET + 4)
        val format = formatBytes.toString(Charsets.US_ASCII).map {
            if (it.toInt() in 32..126) it else '?'
        }.joinToString("")
        val mipLevels = bytes[MIP_LEVELS_OFFSET].toInt() and 0xFF
        val dataPointer = u64(bytes, DATA_POINTER_OFFSET)

        if (width !in 1..MAX_DIMENSION || height !in 1..MAX_DIMENSION) {
            warnings.add("Texture dimensions are zero or exceed $MAX_DIMENSION.")
        }
        if (mipLevels !in 1..MAX_MIP_LEVELS) {
            warnings.add("Mip level count is outside the supported inspection range.")
        }

        val estimatedBytes = if (width in 1..MAX_DIMENSION && height in 1..MAX_DIMENSION &&
            mipLevels in 1..MAX_MIP_LEVELS) {
            estimateMipBytes(width, height, mipLevels, format)
        } else null
        if (estimatedBytes == null) warnings.add("Texture format or dimensions are not recognized for size validation.")

        val resolved = if (dataPointer == 0L) null else pointers.resolve(dataPointer, 0)
        val dataSegment = resolved?.segment?.name
        val dataOffset = resolved?.offset
        val dataValid = if (estimatedBytes == null) {
            resolved?.segment == Rsc7PointerReader.Segment.GRAPHICS
        } else {
            estimatedBytes <= Int.MAX_VALUE &&
                resolved?.segment == Rsc7PointerReader.Segment.GRAPHICS &&
                estimatedBytes <= (pointers.availableBytes(dataPointer) ?: -1).toLong()
        }
        if (dataPointer == 0L || resolved?.segment != Rsc7PointerReader.Segment.GRAPHICS) {
            warnings.add("Texture pixel-data pointer is null or outside the graphics segment.")
        } else if (estimatedBytes != null && !dataValid) {
            warnings.add("Texture mip chain extends beyond the graphics segment.")
        }
        return TextureInfo(
            name, width, height, format, mipLevels,
            dataSegment, dataOffset, estimatedBytes, dataValid, warnings
        )
    }

    private fun estimateMipBytes(width: Int, height: Int, levels: Int, format: String): Long? {
        val blockBytes = when (format) {
            "DXT1", "ATI1" -> 8L
            "DXT3", "DXT5", "ATI2" -> 16L
            else -> null
        }
        // Unknown and numeric D3D format codes are deliberately not size-guessed.
        if (blockBytes == null) return null
        var w = width
        var h = height
        var total = 0L
        repeat(levels) {
            val levelBytes = ((w + 3L) / 4L) * ((h + 3L) / 4L) * blockBytes
            if (levelBytes > MAX_TEXTURE_BYTES - total) return null
            total += levelBytes
            w = maxOf(1, w / 2)
            h = maxOf(1, h / 2)
        }
        return total
    }

    private fun u16(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)

    private fun u64(data: ByteArray, offset: Int): Long =
        u32(data, offset) or (u32(data, offset + 4) shl 32)

    private fun u32(data: ByteArray, offset: Int): Long =
        (data[offset].toLong() and 0xFFL) or
            ((data[offset + 1].toLong() and 0xFFL) shl 8) or
            ((data[offset + 2].toLong() and 0xFFL) shl 16) or
            ((data[offset + 3].toLong() and 0xFFL) shl 24)

    private const val YTD_VERSION = 13L
    private const val DICTIONARY_MIN_SIZE = 0x3A
    private const val HASH_POINTER_OFFSET = 0x20
    private const val HASH_COUNT_OFFSET = 0x28
    private const val TEXTURE_POINTER_OFFSET = 0x30
    private const val TEXTURE_COUNT_OFFSET = 0x38
    private const val TEXTURE_MIN_SIZE = 0x78
    private const val NAME_POINTER_OFFSET = 0x28
    private const val WIDTH_OFFSET = 0x50
    private const val HEIGHT_OFFSET = 0x52
    private const val FORMAT_OFFSET = 0x58
    private const val MIP_LEVELS_OFFSET = 0x5D
    private const val DATA_POINTER_OFFSET = 0x70
    private const val POINTER_SIZE = 8
    private const val MAX_TEXTURES = 4096
    private const val MAX_DIMENSION = 16384
    private const val MAX_MIP_LEVELS = 16
    private const val MAX_TEXTURE_BYTES = 128L * 1024L * 1024L
}
