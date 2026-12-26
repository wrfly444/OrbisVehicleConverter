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

    data class GeometryInfo(
        val address: Long,
        val indicesCount: Long,
        val verticesCount: Int,
        val vertexBufferValid: Boolean,
        val indexBufferValid: Boolean,
        val vertexBufferSegment: String?,
        val vertexBufferOffset: Int?,
        val vertexBufferAvailableBytes: Int?,
        val indexBufferSegment: String?,
        val indexBufferOffset: Int?,
        val indexBufferAvailableBytes: Int?,
        val valid: Boolean
    )

    data class LodInfo(
        val level: String,
        val modelCount: Int,
        val geometryCount: Int,
        val valid: Boolean,
        val geometries: List<GeometryInfo> = emptyList()
    )

    data class DrawableReport(
        val lods: List<LodInfo>,
        val warnings: List<String>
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
        val drawable: DrawableReport?,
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
        val drawable = if (mainInfo?.valid == true) {
            inspectDrawable(pointers, mainAddress, warnings)
        } else null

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
            drawable,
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


    /**
     * Inspects only the fixed Drawable -> LOD -> Model -> Geometry pointer
     * lists. Geometry buffers, vertex declarations and shader data are not decoded.
     */
    private fun inspectDrawable(
        pointers: Rsc7PointerReader,
        drawableAddress: Long,
        fragmentWarnings: MutableList<String>
    ): DrawableReport {
        val warnings = mutableListOf<String>()
        val drawable = pointers.resolve(drawableAddress, FRAG_DRAWABLE_MIN_SIZE)
        if (drawable == null) {
            warnings.add("Main FragDrawable header is outside the declared RSC7 segments.")
            fragmentWarnings.addAll(warnings)
            return DrawableReport(emptyList(), warnings)
        }

        val lodOffsets = listOf(
            "High" to 0x50,
            "Medium" to 0x58,
            "Low" to 0x60,
            "VeryLow" to 0x68
        )
        val lods = mutableListOf<LodInfo>()
        for ((level, offset) in lodOffsets) {
            val listAddress = u64(drawable.bytes, offset)
            if (listAddress == 0L) continue
            val list = pointers.resolve(listAddress, LOD_LIST_HEADER_SIZE)
            if (list == null) {
                warnings.add("$level LOD list header is outside the declared RSC7 segments.")
                lods.add(LodInfo(level, 0, 0, false))
                continue
            }
            val modelsAddress = u64(list.bytes, 0)
            val modelCount = u16(list.bytes, 0x08)
            if (modelCount > MAX_MODELS_PER_LOD) {
                warnings.add("$level LOD model count exceeds the safety limit.")
                lods.add(LodInfo(level, 0, 0, false))
                continue
            }
            if (modelCount == 0) {
                lods.add(LodInfo(level, 0, 0, true))
                continue
            }
            val models = pointers.resolve(modelsAddress, modelCount * POINTER_SIZE)
            if (models == null) {
                warnings.add("$level LOD model pointer array is outside the declared RSC7 segments.")
                lods.add(LodInfo(level, modelCount, 0, false))
                continue
            }

            var geometryTotal = 0
            var valid = true
            val geometryDetails = mutableListOf<GeometryInfo>()
            repeat(modelCount) { index ->
                val modelAddress = u64(models.bytes, index * POINTER_SIZE)
                val model = pointers.resolve(modelAddress, MODEL_MIN_SIZE)
                if (model == null) {
                    warnings.add("$level model #${index + 1} header is outside the declared RSC7 segments.")
                    valid = false
                } else {
                    val geometryAddress = u64(model.bytes, MODEL_GEOMETRIES_POINTER_OFFSET)
                    val geometryCount = u16(model.bytes, MODEL_GEOMETRY_COUNT_OFFSET)
                    if (geometryCount > MAX_GEOMETRIES_PER_MODEL) {
                        warnings.add("$level model #${index + 1} geometry count exceeds the safety limit.")
                        valid = false
                    } else if (geometryCount > 0) {
                        val geometryArray = pointers.resolve(geometryAddress, geometryCount * POINTER_SIZE)
                        if (geometryArray == null) {
                            warnings.add("$level model #${index + 1} geometry pointer array is outside the declared RSC7 segments.")
                            valid = false
                        } else {
                            repeat(geometryCount) { geometryIndex ->
                                val geometryAddressValue = u64(geometryArray.bytes, geometryIndex * POINTER_SIZE)
                                val geometry = pointers.resolve(geometryAddressValue, GEOMETRY_MIN_SIZE)
                                if (geometry == null) {
                                    warnings.add("$level model #${index + 1} geometry #${geometryIndex + 1} header is outside the declared RSC7 segments.")
                                    geometryDetails.add(GeometryInfo(geometryAddressValue, 0L, 0, false, false, null, null, null, null, null, null, false))
                                    valid = false
                                } else {
                                    val vertexBufferAddress = u64(geometry.bytes, GEOMETRY_VERTEX_BUFFER_OFFSET)
                                    val indexBufferAddress = u64(geometry.bytes, GEOMETRY_INDEX_BUFFER_OFFSET)
                                    val indicesCount = u32(geometry.bytes, GEOMETRY_INDICES_COUNT_OFFSET)
                                    val verticesCount = u16(geometry.bytes, GEOMETRY_VERTICES_COUNT_OFFSET)
                                    val vertexResolved = if (vertexBufferAddress == 0L) null else pointers.resolve(vertexBufferAddress, 1)
                                    val indexResolved = if (indexBufferAddress == 0L) null else pointers.resolve(indexBufferAddress, 1)
                                    val vertexBufferValid = vertexResolved != null
                                    val indexBufferValid = indexResolved != null
                                    val geometryValid = (verticesCount == 0 || vertexBufferValid) && (indicesCount == 0L || indexBufferValid)
                                    if (!geometryValid) {
                                        warnings.add("$level model #${index + 1} geometry #${geometryIndex + 1} has a missing or invalid buffer pointer.")
                                        valid = false
                                    }
                                    geometryDetails.add(
                                        GeometryInfo(
                                            geometryAddressValue, indicesCount, verticesCount,
                                            vertexBufferValid, indexBufferValid,
                                            vertexResolved?.segment?.name, vertexResolved?.offset,
                                            if (vertexBufferValid) pointers.availableBytes(vertexBufferAddress) else null,
                                            indexResolved?.segment?.name, indexResolved?.offset,
                                            if (indexBufferValid) pointers.availableBytes(indexBufferAddress) else null,
                                            geometryValid
                                        )
                                    )
                                    geometryTotal++
                                }
                            }
                        }
                    }
                }
            }
            lods.add(LodInfo(level, modelCount, geometryTotal, valid, geometryDetails))
        }
        fragmentWarnings.addAll(warnings)
        return DrawableReport(lods, warnings)
    }

    private fun u16(data: ByteArray, offset: Int): Int =
        (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8)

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
    private const val FRAG_DRAWABLE_MIN_SIZE = 0x150
    private const val LOD_LIST_HEADER_SIZE = 0x0A
    private const val MODEL_MIN_SIZE = 0x12
    private const val MODEL_GEOMETRIES_POINTER_OFFSET = 0x08
    private const val MODEL_GEOMETRY_COUNT_OFFSET = 0x10
    private const val GEOMETRY_MIN_SIZE = 0x62
    private const val GEOMETRY_VERTEX_BUFFER_OFFSET = 0x18
    private const val GEOMETRY_INDEX_BUFFER_OFFSET = 0x38
    private const val GEOMETRY_INDICES_COUNT_OFFSET = 0x58
    private const val GEOMETRY_VERTICES_COUNT_OFFSET = 0x60
    private const val MAX_MODELS_PER_LOD = 1024
    private const val MAX_GEOMETRIES_PER_MODEL = 4096
}
