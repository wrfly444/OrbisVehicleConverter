package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaInspectorTest {
    @Test fun extractsCommonVehicleFields() {
        val text = "<CVehicleModelInfo__InitDataList><Item><modelName>examplecar</modelName><handlingId>SPORT</handlingId></Item></CVehicleModelInfo__InitDataList>"
        val report = MetaInspector.inspect(text)
        assertEquals("CVehicleModelInfo__InitDataList", report.root)
        assertEquals("examplecar", report.values["modelName"]?.first())
        assertEquals("SPORT", report.values["handlingId"]?.first())
    }

    @Test fun ignoresTagsInsideCommentsAndCdataAndAcceptsXmlProlog() {
        val text = """<?xml version="1.0"?>
            <!-- <modelName>fake-comment</modelName> -->
            <Vehicle>
              <modelName>real-car</modelName>
              <![CDATA[<handlingId>fake-cdata</handlingId>]]>
            </Vehicle>"""
        val report = MetaInspector.inspect(text)
        assertEquals("Vehicle", report.root)
        assertEquals(2, report.elementCount)
        assertEquals(listOf("real-car"), report.values["modelName"])
        assertFalse(report.values.containsKey("handlingId"))
        assertTrue(report.warnings.isEmpty())
    }

    @Test fun reportsDoctypeAsSkippedWithoutCountingItAsAnElement() {
        val report = MetaInspector.inspect("""<!DOCTYPE Vehicle><Vehicle><txdName>car</txdName></Vehicle>""")
        assertEquals("Vehicle", report.root)
        assertEquals(2, report.elementCount)
        assertEquals(listOf("car"), report.values["txdName"])
        assertTrue(report.warnings.any { it.contains("DOCTYPE") })
    }
}
