package com.orbisvehicleconverter

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbxEngineProfileTest {
    @Test
    fun v14SupportsTheRequestedGameUpdate156() {
        assertTrue(OrbxEngineProfile.V1_4.supportsGameUpdate("1.56"))
    }

    @Test
    fun v14DoesNotClaimSupportForUnlisted157() {
        assertFalse(OrbxEngineProfile.V1_4.supportsGameUpdate("1.57"))
    }

    @Test
    fun loaderExtensionsMatchPublishedList() {
        listOf("rpf", ".RPF", "xml", "omt", "meta", "dat", "gxt2", "gfx")
            .forEach { assertTrue("$it should be listed", OrbxEngineProfile.V1_4.canLoadExtension(it)) }
        assertFalse(OrbxEngineProfile.V1_4.canLoadExtension("yft"))
        assertFalse(OrbxEngineProfile.V1_4.canLoadExtension("ytd"))
    }

    @Test
    fun dlclistXmlSupportIsExplicit() {
        assertTrue(OrbxEngineProfile.V1_4.supportsDlclistXml)
    }
}
