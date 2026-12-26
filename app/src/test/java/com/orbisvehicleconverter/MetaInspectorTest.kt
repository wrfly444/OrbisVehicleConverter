package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Test

class MetaInspectorTest {
    @Test fun extractsCommonVehicleFields() {
        val text = "<CVehicleModelInfo__InitDataList><Item><modelName>examplecar</modelName><handlingId>SPORT</handlingId></Item></CVehicleModelInfo__InitDataList>"
        val report = MetaInspector.inspect(text)
        assertEquals("CVehicleModelInfo__InitDataList", report.root)
        assertEquals("examplecar", report.values["modelName"]?.first())
        assertEquals("SPORT", report.values["handlingId"]?.first())
    }
}
