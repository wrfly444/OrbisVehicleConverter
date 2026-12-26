package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleAssetDiscoveryTest {
    @Test fun groupsModelLodsTexturesAndGenericMetadataByVehicleFolder() {
        val result = VehicleAssetDiscovery.discover(
            listOf(
                "dlc/adder/adder.yft",
                "dlc/adder/adder_hi.yft",
                "dlc/adder/adder.ytd",
                "dlc/adder/adder.ybn",
                "dlc/adder/vehicles.meta",
                "dlc/readme.txt"
            )
        )
        val group = result.groups.first { it.key == "dlc/adder/adder" }
        assertEquals(2, group.models.size)
        assertEquals(1, group.textures.size)
        assertEquals(1, group.supporting.size)
        assertEquals(listOf("dlc/adder/vehicles.meta"), group.metadata)
        assertEquals(listOf("dlc/readme.txt"), result.ungrouped)
    }

    @Test fun normalizesWindowsSeparatorsAndRanksCompleteGroupsFirst() {
        val result = VehicleAssetDiscovery.discover(
            listOf(
                "cars\\adder.yft",
                "cars\\adder.ytd",
                "cars\\lonely.yft"
            )
        )
        assertEquals("cars/adder", result.groups.first().key)
        assertEquals(6, result.groups.first().score)
    }

    @Test fun keepsGenericMetadataUnassignedWhenFolderHasMultipleVehicles() {
        val result = VehicleAssetDiscovery.discover(
            listOf("pack/a.yft", "pack/b.yft", "pack/vehicles.meta")
        )
        assertTrue(result.groups.any { it.metadata.contains("pack/vehicles.meta") })
        assertEquals(3, result.groups.size)
    }

    @Test fun detectsNestedArchivesWithoutCallingThemUnsupported() {
        val result = VehicleAssetDiscovery.discover(
            listOf("cars/inner.zip", "cars/parts.rar", "cars/extras.7z", "cars/adder.yft")
        )
        assertEquals(
            listOf("cars/inner.zip", "cars/parts.rar", "cars/extras.7z"),
            result.nestedArchives
        )
        assertTrue(result.ungrouped.contains("cars/inner.zip"))
    }

    @Test fun recognizesYddAndOrbisOtdAssets() {
        val result = VehicleAssetDiscovery.discover(
            listOf("cars/sultan.ydd", "cars/sultan.otd")
        )
        val group = result.groups.single()
        assertEquals(listOf("cars/sultan.ydd"), group.models)
        assertEquals(listOf("cars/sultan.otd"), group.textures)
    }
}
