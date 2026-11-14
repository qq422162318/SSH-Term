package com.sshterm.fido

import android.nfc.tech.IsoDep
import android.os.Build
import com.yubico.yubikit.core.Transport
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import java.io.IOException

/**
 * An NFC (ISO 14443-4) transport for a FIDO security key.
 *
 * Mirrors yubikit-android's `NfcSmartCardConnection`: each CTAP2 APDU is sent
 * with a single [IsoDep.transceive] and the **full** response (data + SW1SW2)
 * is returned. yubikit's protocol layer handles 61XX chaining and command
 * chaining itself, so this transport is intentionally thin.
 */
class NfcSmartCardConnection(private val isoDep: IsoDep) : SmartCardConnection {

    override fun getTransport(): Transport = Transport.NFC

    override fun isExtendedLengthApduSupported(): Boolean =
        Build.VERSION.SDK_INT >= 28 && isoDep.isExtendedLengthApduSupported

    override fun sendAndReceive(apdu: ByteArray): ByteArray =
        isoDep.transceive(apdu)

    override fun getAtr(): ByteArray {
        val historical = isoDep.historicalBytes
        return if (historical != null) historical.clone() else byteArrayOf()
    }

    override fun close() {
        try {
            isoDep.close()
        } catch (e: IOException) {
            // Closing a stale tag is not worth surfacing.
        }
    }
}
