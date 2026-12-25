package com.armsx2.input

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbRequest
import android.util.Log
import java.nio.ByteBuffer
import kr.co.iefriends.pcsx2.NativeApp

/** Direct Android USB-host input for the wired Logitech four-player Buzz! buzzer set.
 *
 * This is intentionally separate from UsbPadInput: Buzz is one emulated USB device with
 * 20 buttons, not four ordinary Android gamepads. No root or Android gamepad mapping needed.
 */
internal class BuzzUsbInput private constructor(
    private val connection: UsbDeviceConnection,
    private val iface: UsbInterface,
    private val request: UsbRequest,
    endpoint: UsbEndpoint,
    val port: Int,
    private val onReaderExit: (BuzzUsbInput) -> Unit,
) {
    @Volatile private var active = true
    private val buffer = ByteBuffer.allocateDirect(maxOf(BuzzUsbReports.REPORT_SIZE, endpoint.maxPacketSize))
    private val report = ByteArray(BuzzUsbReports.REPORT_SIZE)
    private var lastMask = 0
    private val lightLock = Any()

    fun start() {
        Thread(::driveLights, "buzz-led-${port + 1}").apply { isDaemon = true; start() }
        Thread(::read, "buzz-usb-${port + 1}").apply { isDaemon = true; start() }
    }

    // Input can block indefinitely while no one presses a button. Service lights independently.
    private fun driveLights() {
        var sent = -1
        val report = ByteArray(7)
        while (active) {
            val lights = NativeApp.usbBuzzLights(port)
            if (lights != sent) {
                for (player in 0..3)
                    report[player + 1] = if ((lights and (1 shl player)) != 0) 0xFF.toByte() else 0
                synchronized(lightLock) {
                    if (!active) return
                    if (writeLights(report)) sent = lights
                }
            }
            Thread.sleep(if (lights == sent) 16L else 250L)
        }
    }

    // HID SET_REPORT, output type, report ID zero. A failed transfer must not stop input.
    private fun writeLights(report: ByteArray): Boolean = runCatching {
        connection.controlTransfer(0x21, 0x09, 0x0200, iface.id, report, report.size, 50) == report.size
    }.getOrDefault(false)

    private fun read() {
        try {
            while (active) {
                buffer.clear()
                if (!request.queue(buffer)) break
                val completed = connection.requestWait()
                if (completed !== request) break
                val length = buffer.position()
                if (length < BuzzUsbReports.REPORT_SIZE) continue
                buffer.flip()
                buffer.get(report)
                val mask = BuzzUsbReports.buttons(report) ?: continue
                publish(mask)
            }
        } catch (error: RuntimeException) {
            if (active) Log.w(TAG, "Buzz! USB reader stopped on port ${port + 1}", error)
        } finally {
            stop()
            runCatching { request.close() }
            onReaderExit(this)
        }
    }

    @Synchronized private fun publish(mask: Int) {
        if (!active || mask == lastMask) return
        lastMask = mask
        NativeApp.usbBuzzReport(port, mask)
    }

    @Synchronized fun stop() {
        if (!active) return
        active = false
        // Prevent a held key surviving unplug, a USB reset or leaving the app.
        NativeApp.usbBuzzReport(port, 0)
        runCatching { request.cancel() }
        synchronized(lightLock) { writeLights(ByteArray(7)) }
        runCatching { connection.releaseInterface(iface) }
        connection.close()
    }

    companion object {
        private const val TAG = "ARMSX2Buzz"
        const val VENDOR_ID = 0x054C
        const val PRODUCT_ID = 0x0002

        fun matches(device: UsbDevice) =
            device.vendorId == VENDOR_ID && device.productId == PRODUCT_ID

        fun open(
            usb: UsbManager,
            device: UsbDevice,
            port: Int,
            onReaderExit: (BuzzUsbInput) -> Unit,
        ): BuzzUsbInput? {
            val iface = (0 until device.interfaceCount).asSequence().map(device::getInterface)
                .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_HID } ?: return null
            val endpoint = (0 until iface.endpointCount).asSequence().map(iface::getEndpoint)
                .firstOrNull {
                    it.direction == UsbConstants.USB_DIR_IN &&
                        it.type == UsbConstants.USB_ENDPOINT_XFER_INT
                } ?: return null
            val connection = usb.openDevice(device) ?: return null
            val request = UsbRequest()
            var opened = false
            try {
                if (!connection.claimInterface(iface, true)) return null
                if (!request.initialize(connection, endpoint)) return null
                val reader = BuzzUsbInput(connection, iface, request, endpoint, port, onReaderExit)
                opened = true
                return reader
            } finally {
                if (!opened) {
                    runCatching { request.close() }
                    runCatching { connection.releaseInterface(iface) }
                    connection.close()
                }
            }
        }
    }
}
