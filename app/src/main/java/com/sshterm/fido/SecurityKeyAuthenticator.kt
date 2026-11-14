package com.sshterm.fido

import com.yubico.yubikit.core.YubiKeyConnection
import com.yubico.yubikit.core.fido.FidoConnection
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.fido.ctap.Ctap2Session
import java.io.IOException

/** Opens a transport to a physical security key, blocking until one is available. */
fun interface SkTransportOpener {
    /** @return an open [SmartCardConnection] or [FidoConnection]; caller closes it. */
    fun open(): YubiKeyConnection
}

/**
 * Turns an [SkKey] stub into a working sshj [AuthSecurityKey] by driving the
 * CTAP2 ceremony on every signature request.
 */
class SecurityKeyAuthenticator(
    private val opener: SkTransportOpener,
    private val pinProvider: SkPinProvider,
    private val onStatus: (String) -> Unit = {},
) {

    /** Build an sshj auth method for [skKey]. */
    fun authMethod(skKey: SkKey): AuthSecurityKey =
        AuthSecurityKey(skKey) { signData -> signWithKey(skKey, signData) }

    private fun signWithKey(skKey: SkKey, signData: ByteArray): ByteArray {
        val conn = try {
            opener.open()
        } catch (e: IOException) {
            throw FidoException("无法打开安全密钥: ${e.message}", e)
        }
        try {
            val session = when (conn) {
                is SmartCardConnection -> Ctap2Session(conn)
                is FidoConnection -> Ctap2Session(conn)
                else -> throw FidoException("不支持的密钥连接类型")
            }
            val signer = SecurityKeySigner(session)
            return signer.sign(skKey, signData, object : SkPinProvider {
                override fun requestPin(key: SkKey): CharArray? = pinProvider.requestPin(key)
                override fun onStatus(message: String) {
                    this@SecurityKeyAuthenticator.onStatus(message)
                }
            })
        } finally {
            runCatching { conn.close() }
        }
    }
}
