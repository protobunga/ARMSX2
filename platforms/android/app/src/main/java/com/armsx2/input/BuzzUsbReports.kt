package com.armsx2.input

/** The wired Logitech Buzz! V1's five-byte, report-id-less USB HID input report.
 *
 * The 20 buttons are ordered red, yellow, green, orange, blue for each of four players.
 * Bits 0-19 occupy bytes 2-4, least-significant bit first. The two axes stay at 0x7f.
 */
internal object BuzzUsbReports {
    const val REPORT_SIZE = 5
    const val BUTTON_MASK = 0xFFFFF

    /** Null for a truncated or unexpected report; otherwise the complete 20-button bitmask. */
    fun buttons(report: ByteArray, length: Int = report.size): Int? {
        if (length < REPORT_SIZE || report.size < REPORT_SIZE ||
            (report[0].toInt() and 0xFF) != 0x7F ||
            (report[1].toInt() and 0xFF) != 0x7F ||
            (report[4].toInt() and 0xF0) != 0xF0
        ) return null
        return ((report[2].toInt() and 0xFF) or
            ((report[3].toInt() and 0xFF) shl 8) or
            ((report[4].toInt() and 0x0F) shl 16)) and BUTTON_MASK
    }
}
