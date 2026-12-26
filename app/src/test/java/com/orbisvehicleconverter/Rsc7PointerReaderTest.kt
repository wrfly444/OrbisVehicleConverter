package com.orbisvehicleconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class Rsc7PointerReaderTest {
    @Test fun resolvesSystemAndGraphicsAddresses() {
        val system = byteArrayOf(1, 2, 3, 4)
        val graphics = byteArrayOf(5, 6, 7, 8)
        val reader = Rsc7PointerReader(system, graphics)
        assertArrayEquals(byteArrayOf(2, 3), reader.resolve(0x50000001L, 2)!!.bytes)
        assertEquals(Rsc7PointerReader.Segment.GRAPHICS, reader.resolve(0x60000000L, 1)!!.segment)
    }

    @Test fun rejectsNullUnknownAndOutOfRangePointers() {
        val reader = Rsc7PointerReader(ByteArray(4), ByteArray(4))
        assertNull(reader.resolve(0L, 1))
        assertNull(reader.resolve(0x40000000L, 1))
        assertNull(reader.resolve(0x50000003L, 2))
        assertNull(reader.resolve(0x60000000L, -1))
    }

    @Test fun rejectsAddressesOutsideSystemAndGraphicsVirtualRanges() {
        val reader = Rsc7PointerReader(ByteArray(4), ByteArray(4))
        assertNull(reader.resolve(0x70000000L, 1))
        assertNull(reader.resolve(0xD0000000L, 1))
        assertNull(reader.resolve(0x4FFFFFFFL, 1))
    }

    @Test fun readsLittleEndianValuesAndSystemStrings() {
        val system = byteArrayOf(0x78, 0x56, 0x34, 0x12, 65, 66, 0)
        val reader = Rsc7PointerReader(system, ByteArray(8))
        assertEquals(0x12345678L, reader.readU32(0x50000000L))
        assertEquals("AB", reader.readCString(0x50000004L))
        assertNull(reader.readCString(0x60000000L))
    }
}
