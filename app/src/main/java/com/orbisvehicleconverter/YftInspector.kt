package com.orbisvehicleconverter

/**
 * Bounded, read-only reader for the top-level legacy GTA V YFT FragType.
 *
 * It validates drawable virtual pointers and extra-drawable pointer arrays, but
 * deliberately does not interpret drawable objects, geometry, shaders or physics.
 */
object YftInspector {
    data class PointerInfo(
        val address: Long,
        val segment: String?,
        val offset: Int?,
        val valid: Boolean
    )

    data class Report(
        val version: Long,
        val name: String?,
        val boundCenter: List<Float>,
        val boundRadius: Float,
        val hasMainDrawable: Boolean,
        val extraDrawableCount: Long,
        val physicsChildCount: Int?,
        val mainDrawable: PointerInfo?,
        val extraDrawables: List<PointerInfo>,
        val warnings: List<String>
    )

    fun inspect(bytes: ByteArray): Report {
        val resource = Rsc7ResourceReader.parse(bytes)
        require(resource.header.version == LEGACY_YFT_VERSION) {
            "Unsupported YFT resource version ${resource.header.version}; this reader currently supports legacy version $LEGACY_YFT_VERSION only."
        }

        val pointers = Rsc7PointerReader(resource.system, resource.graphics)
        val root = pointers.resolve(Rsc7PointerReader.SYSTEM_BASE, ROOT_MIN_SIZE)
            ?: throw IllegalArgumentException("YFT system segment is too small for a FragType header.")

        val center = listOf(
            f32(root.bytes, 0x20),
            f32(root.bytes, 0x24),
            f32(root.bytes, 0x28)
        )
        val radius = f32(root.bytes, 0x2C)
        require(center.all { it.isFinite() } && radius.isFinite() && radius >= 0f) {
            "YFT fragment bounds contain invalid floating-point values."
        }

        val mainAddress = u64(root.bytes, 0x30)
        val extraPointer = u64(root.bytes, 0x38)
        val extraCount = u32(root.bytes, 0x48)
        require(extraCount <= MAX_EXTRA_DRAWABLES) {
            "YFT extra drawable count exceeds the safety limit."
        }
        require(extraCount == 0L || extraPointer != 0L) {
            "YFT extra drawable array is missing its pointer."
        }

        val warnings = mutableListOf<String>()
        val mainInfo = if (mainAddress == 0L) null else pointerInfo(pointers, mainAddress)
        if (mainInfo != null && !mainInfo.valid) {
            warnings.add("Main drawable pointer is outside the declared RSC7 segments.")
        }

        val extras = readExtraDrawables(pointers, extraPointer, extraCount, warnings)

        val namePointer = u64(root.bytes, 0x58)
        val name = if (namePointer == 0L) null else pointers.readCString(namePointer, 128)
        if (namePointer != 0L && name == null) warnings.add("Fragment name pointer is outside the system segment or is not NUL-terminated.")

        val physicsPointer = pointers.resolve(Rsc7PointerReader.SYSTEM_BASE, ROOT_EXTENDED_SIZE)
            ?.let { u64(it.bytes, 0xF0) } ?: 0L
        val childCount = readPhysicsChildCount(pointers, physicsPointer, warnings)

        return Report(
            resource.header.version,
            name,
            center,
            radius,
            mainAddress != 0L,
            extraCount,
            childCount,
            mainInfo,
            extras,
            warnings
        )
    }

    private fun readExtraDrawables(
        pointers: Rsc7PointerReader,
        arrayAddress: Long,
        count: Long,
        warnings: MutableList<String>
    ): List<PointerInfo> {
        if (count == 0L) return emptyList()
        val byteCount = count * POINTER_SIZE
        val array = pointers.resolve(arrayAddress, byteCount.toInt())
        if (array == null) {
            warnings.add("Extra drawable pointer array is outside the declared RSC7 segments.")
            return emptyList()
        }
        return List(count.toInt()) { index ->
            val address = u64(array.bytes, index * POINTER_SIZE)
            val info = if (address == 0L) PointerInfo(0L, null, null, false)
                else pointerInfo(pointers, address)
            if (!info.valid) warnings.add("Extra drawable pointer #${index + 1} is null or outside the declared RSC7 segments.")
            info
        }
    }

    private fun pointerInfo(pointers: Rsc7PointerReader, address: Long): PointerInfo {
        val resolved = pointers.resolve(address, 1)
        return PointerInfo(
            address,
            resolved?.segment?.name,
            resolved?.offset,
            resolved != null
        )
    }

    private fun readPhysicsChildCount(
        pointers: Rsc7PointerReader,
        physicsPointer: Long,
        warnings: MutableList<String>
    ): Int? {
        if (physicsPointer == 0L) return 0
        val group = pointers.resolve(physicsPointer, PHYSICS_GROUP_SIZE)
        if (group == null) {
            warnings.add("Physics LOD group pointer is outside the system segment.")
            return null
        }
        val lodPointer = u64(group.bytes, 0x10)
        if (lodPointer == 0L) return 0
        val lod = pointers.resolve(lodPointer, PHYSICS_LOD_SIZE)
        if (lod == null) {
            warnings.add("Physics LOD pointer is outside the system segment.")
            return null
        }
        val count = lod.bytes[0x11D].toInt() and 0xFF
        val childrenPointer = u64(lod.bytes, 0xD0)
        if (count > 0 && pointers.resolve(childrenPointer, count * 8) == null) {
            warnings.add("Physics child pointer array is outside the system segment.")
            return null
        }
        return count
    }

    private fun f32(data: ByteArray, offset: Int): Float =
        java.lang.Float.intBitsToFloat(u32(data, offset).toInt())

    private fun u32(data: ByteArray, offset: Int): Long =
        (data[offset].toLong() and 0xFFL) or
            ((data[offset + 1].toLong() and 0xFFL) shl 8) or
            ((data[offset + 2].toLong() and 0xFFL) shl 16) or
            ((data[offset + 3].toLong() and 0xFFL) shl 24)

    private fun u64(data: ByteArray, offset: Int): Long =
        u32(data, offset) or (u32(data, offset + 4) shl 32)

    private const val LEGACY_YFT_VERSION = 162L
    private const val ROOT_MIN_SIZE = 0x60
    private const val ROOT_EXTENDED_SIZE = 0xF8
    private const val PHYSICS_GROUP_SIZE = 0x30
    private const val PHYSICS_LOD_SIZE = 0x130
    private const val MAX_EXTRA_DRAWABLES = 4096L
    private const val POINTER_SIZE = 8
}
