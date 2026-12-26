package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbisTargetProfileTest {
    @Test
    fun requestedTargetIsExplicitlyUnverified() {
        val target = OrbisTargetProfile.WRFLY_PS4_156
        assertEquals("CUSA00419", target.titleId)
        assertEquals("01.56", target.update)
        assertFalse(target.verified)
    }

    @Test
    fun upstreamProfileCannotBeConfusedWithRequestedTarget() {
        val upstream = OrbisTargetProfile.UPSTREAM_CUSA00411_0157
        assertEquals("CUSA00411", upstream.titleId)
        assertEquals("01.57", upstream.update)
        assertFalse(upstream.verified)
        assertTrue(upstream.id != OrbisTargetProfile.WRFLY_PS4_156.id)
    }

    @Test
    fun exportIsBlockedUntilEveryGatePasses() {
        val validation = OrbisTargetProfile.Validation(
            profile = OrbisTargetProfile.WRFLY_PS4_156,
            templatesMatched = true,
            modelRoundTripPassed = true,
            textureRoundTripPassed = true,
            packValidationPassed = true
        )
        assertFalse(validation.canExport)
        assertTrue(validation.blockers().contains("ملف الهدف غير موثّق بعد."))
    }

    @Test
    fun exportRequiresAllValidationGates() {
        val verifiedProfile = OrbisTargetProfile.WRFLY_PS4_156.copy(verified = true)
        val validation = OrbisTargetProfile.Validation(
            profile = verifiedProfile,
            templatesMatched = true,
            modelRoundTripPassed = true,
            textureRoundTripPassed = true,
            packValidationPassed = true
        )
        assertTrue(validation.canExport)
    }
}
