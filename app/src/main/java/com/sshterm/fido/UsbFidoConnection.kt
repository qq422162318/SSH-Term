package com.sshterm.fido

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import com.yubico.yubikit.core.fido.FidoConnection
import java.io.IOException

/**
 * A USB HID transport for a FIDO security key.
 *
 * Mirrors yubikit-android's `UsbFidoConnection`/`FidoConnectionHandler`:
 * interrupt endpoints (bulk fallback), 64-byte reports, FIDO usage-page
 * (0xF1D0) detection via the HID report descriptor.
 *
 * CTAP2-over-HID framing (channel negotiation, packetization) is handled by
 * yubikit's `FidoProtocol`, so this transport only moves raw 64-byte reports.
 */
class UsbFidoConnection(
    private val usbConnection: UsbDeviceConnection,
    private val usbInterface: UsbInterface,
    private val endpointIn: UsbEndpoint,
    private val endpointOut: UsbEndpoint,
) : FidoConnection {

    override fun send(packet: ByteArray) {
        val sent = usbConnection.bulkTransfer(endpointOut, packet, packet.size, TIMEOUT_MS)
        if (sent != FidoConnection.PACKET_SIZE) throw IOException("Failed to send full HID packet (sent $sent)")
    }

    override fun receive(packet: ByteArray) {
        val read = usbConnection.bulkTransfer(endpointIn, packet, packet.size, TIMEOUT_MS)
        if (read != FidoConnection.PACKET_SIZE) throw IOException("Failed to read full HID packet (read $read)")
    }

    override fun close() {
        usbConnection.releaseInterface(usbInterface)
        usbConnection.close()
    }

    companion object {
        private const val TIMEOUT_MS = 3000
        private const val USB_RECIPIENT_INTERFACE = 0x01
        private const val HID_GET_DESCRIPTOR = 0x06
        private const val HID_DESCRIPTOR_TYPE_REPORT = 0x22
        private const val HID_DESCRIPTOR_SIZE = 9
        private const val DEFAULT_REPORT_DESC_SIZE = 256
        private const val USAGE_PAGE_TAG = 0x06
        private const val FIDO_USAGE_PAGE_LOW = 0xD0
        private const val FIDO_USAGE_PAGE_HIGH = 0xF1

        /** True if [device] exposes a HID interface (class HID, subclass 0). */
        fun hasFidoInterface(device: UsbDevice): Boolean =
            (0 until device.interfaceCount).any { i ->
                val itf = device.getInterface(i)
                itf.interfaceClass == UsbConstants.USB_CLASS_HID && itf.interfaceSubclass == 0
            }

        /** First connected device that looks like a FIDO key, or null. */
        fun findFidoDevice(usbManager: UsbManager): UsbDevice? =
            usbManager.deviceList.values.firstOrNull { hasFidoInterface(it) }

        /**
         * Open a FIDO connection on [device]. Caller must have USB permission
         * ([UsbManager.hasPermission]).
         *
         * @throws IOException if the device can't be opened, no FIDO interface
         *   is found, or the interface can't be claimed.
         */
        fun open(usbManager: UsbManager, device: UsbDevice): UsbFidoConnection {
            val usbConnection = usbManager.openDevice(device)
                ?: throw IOException("无法打开 USB 设备 ${device.deviceName}")
            try {
                val itf = findAndClaimFidoInterface(device, usbConnection)
                val (inEp, outEp) = findEndpoints(itf)
                return UsbFidoConnection(usbConnection, itf, inEp, outEp)
            } catch (e: Exception) {
                usbConnection.close()
                throw e
            }
        }

        private fun findAndClaimFidoInterface(
            device: UsbDevice,
            connection: UsbDeviceConnection,
        ): UsbInterface {
            for (i in 0 until device.interfaceCount) {
                val itf = device.getInterface(i)
                if (itf.interfaceClass != UsbConstants.USB_CLASS_HID) continue
                if (!connection.claimInterface(itf, true)) continue
                val isFido = try {
                    val descLen = runCatching { getReportDescriptorLength(connection, itf.id) }
                        .getOrDefault(DEFAULT_REPORT_DESC_SIZE)
                    val desc = readReportDescriptor(connection, itf.id, descLen)
                    hasFidoUsagePage(desc)
                } finally {
                    // Released below only if not FIDO; otherwise left claimed.
                }
                if (isFido) return itf
                connection.releaseInterface(itf)
            }
            throw IOException("未找到带 FIDO usage page 的 HID 接口")
        }

        private fun hasFidoUsagePage(desc: ByteArray): Boolean {
            if (desc.size < 3) return false
            for (i in 0..desc.size - 3) {
                if ((desc[i].toInt() and 0xff) == USAGE_PAGE_TAG &&
                    (desc[i + 1].toInt() and 0xff) == FIDO_USAGE_PAGE_LOW &&
                    (desc[i + 2].toInt() and 0xff) == FIDO_USAGE_PAGE_HIGH
                ) return true
            }
            return false
        }

        private fun findEndpoints(itf: UsbInterface): Pair<UsbEndpoint, UsbEndpoint> {
            var inEp: UsbEndpoint? = null
            var outEp: UsbEndpoint? = null
            var bulkIn: UsbEndpoint? = null
            var bulkOut: UsbEndpoint? = null
            for (i in 0 until itf.endpointCount) {
                val ep = itf.getEndpoint(i)
                val isIn = ep.direction == UsbConstants.USB_DIR_IN
                when (ep.type) {
                    UsbConstants.USB_ENDPOINT_XFER_INT -> {
                        if (isIn) inEp = ep else outEp = ep
                    }
                    UsbConstants.USB_ENDPOINT_XFER_BULK -> {
                        if (isIn) bulkIn = ep else bulkOut = ep
                    }
                }
            }
            // Prefer interrupt (CTAP2 HID default), fall back to bulk.
            val chosenIn = inEp ?: bulkIn
            val chosenOut = outEp ?: bulkOut
            if (chosenIn == null || chosenOut == null) {
                throw IOException("FIDO HID 接口缺少 IN/OUT 端点")
            }
            return chosenIn to chosenOut
        }

        private fun getReportDescriptorLength(
            connection: UsbDeviceConnection,
            interfaceId: Int,
        ): Int {
            val buf = ByteArray(HID_DESCRIPTOR_SIZE)
            val read = hidControlTransfer(connection, 0x21, interfaceId, buf, buf.size)
            if (read != HID_DESCRIPTOR_SIZE) throw IOException("无法读取 HID descriptor")
            return ((buf[8].toInt() and 0xff) shl 8) or (buf[7].toInt() and 0xff)
        }

        private fun readReportDescriptor(
            connection: UsbDeviceConnection,
            interfaceId: Int,
            length: Int,
        ): ByteArray {
            val buf = ByteArray(length)
            val read = hidControlTransfer(
                connection, HID_DESCRIPTOR_TYPE_REPORT, interfaceId, buf, buf.size,
            )
            if (read <= 0) throw IOException("无法读取 HID report descriptor")
            return if (read < buf.size) buf.copyOf(read) else buf
        }

        private fun hidControlTransfer(
            connection: UsbDeviceConnection,
            descriptorType: Int,
            interfaceId: Int,
            buffer: ByteArray,
            length: Int,
        ): Int {
            val wValue = descriptorType shl 8
            return connection.controlTransfer(
                UsbConstants.USB_DIR_IN or
                    UsbConstants.USB_TYPE_STANDARD or
                    USB_RECIPIENT_INTERFACE,
                HID_GET_DESCRIPTOR,
                wValue,
                interfaceId,
                buffer,
                length,
                1000,
            )
        }
    }
}
