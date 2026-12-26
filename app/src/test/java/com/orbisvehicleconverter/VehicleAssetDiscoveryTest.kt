package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleAssetDiscoveryTest {
    @Test fun groupsModelLodsTexturesAndSupportingAssetsByVehicleName() {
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
        assertTrue(result.groups.any { it.metadata.contains("dlc/adder/vehicles.meta") })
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
        assertEquals(2, result.groups.first().score)
    }
}
