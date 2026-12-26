package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VehiclePackageAssessmentTest {
    @Test fun identifiesModelAndTextureButDoesNotClaimConversion() {
        val group = VehicleAssetDiscovery.discover(
            listOf("cars/sultan.yft", "cars/sultan.ytd")
        ).groups.single()

        val assessment = VehiclePackageAssessment.evaluate(group)

        assertTrue(assessment.hasModel)
        assertTrue(assessment.hasTexture)
        assertEquals("موديل وخامات مكتشفة — تحتاج فحص توافق", assessment.label)
        assertTrue(assessment.recommendations.any { it.contains("Orbx") })
    }

    @Test fun reportsMissingModelAndTexture() {
        val group = VehicleAssetDiscovery.discover(
            listOf("cars/readme.meta")
        ).groups.single()

        val assessment = VehiclePackageAssessment.evaluate(group)

        assertFalse(assessment.hasModel)
        assertFalse(assessment.hasTexture)
        assertEquals("ملفات بيانات/مساعدة فقط", assessment.label)
        assertTrue(assessment.recommendations.any { it.contains("موديل") })
        assertTrue(assessment.recommendations.any { it.contains("خامة") })
    }
}
