package com.armsx2.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BuzzUsbReportsTest {
    @Test fun idleAndPlayerOneRed() {
        assertEquals(0, BuzzUsbReports.buttons(bytes(0x7F, 0x7F, 0x00, 0x00, 0xF0)))
        assertEquals(1, BuzzUsbReports.buttons(bytes(0x7F, 0x7F, 0x01, 0x00, 0xF0)))
    }

    @Test fun allFourPlayersAndSimultaneousPresses() {
        assertEquals(1 shl 4, BuzzUsbReports.buttons(bytes(0x7F, 0x7F, 0x10, 0x00, 0xF0)))
        assertEquals(1 shl 5, BuzzUsbReports.buttons(bytes(0x7F, 0x7F, 0x20, 0x00, 0xF0)))
        assertEquals(1 shl 10, BuzzUsbReports.buttons(bytes(0x7F, 0x7F, 0x00, 0x04, 0xF0)))
        assertEquals(1 shl 19, BuzzUsbReports.buttons(bytes(0x7F, 0x7F, 0x00, 0x00, 0xF8)))
        assertEquals(BuzzUsbReports.BUTTON_MASK, BuzzUsbReports.buttons(bytes(0x7F, 0x7F, 0xFF, 0xFF, 0xFF)))
    }

    @Test fun rejectsUnknownReports() {
        assertNull(BuzzUsbReports.buttons(bytes(0x7F, 0x7F, 0x01)))
        assertNull(BuzzUsbReports.buttons(bytes(0x00, 0x7F, 0x01, 0x00, 0xF0)))
        assertNull(BuzzUsbReports.buttons(bytes(0x7F, 0x7F, 0x01, 0x00, 0x00)))
    }

    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
}
