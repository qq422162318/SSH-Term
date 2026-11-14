package com.sshterm.fido

import com.yubico.yubikit.core.fido.CtapException
import com.yubico.yubikit.fido.ctap.ClientPin
import com.yubico.yubikit.fido.ctap.Ctap2Session
import com.yubico.yubikit.fido.ctap.PinUvAuthProtocol
import com.yubico.yubikit.fido.ctap.PinUvAuthProtocolV1
import com.yubico.yubikit.fido.ctap.PinUvAuthProtocolV2
import com.yubico.yubikit.fido.webauthn.AuthenticatorData
import java.nio.ByteBuffer
import java.security.MessageDigest

/** A user-facing FIDO error with a friendly message. */
class FidoException(
    message: String,
    cause: Throwable? = null,
    /** True if a different credential/key could still succeed (e.g. not on this token). */
    val retryable: Boolean = false,
) : Exception(message, cause)

/**
 * Prompts the user for data during a security-key operation.
 */
interface SkPinProvider {
    /** Called when the authenticator needs a PIN. Return null/empty to abort. */
    fun requestPin(key: SkKey): CharArray?

    /** Reports transient progress (e.g. "touch the key"). */
    fun onStatus(message: String)
}

/**
 * Performs the CTAP2 ceremony for an OpenSSH security-key (`*_sk`) signature.
 *
 * Wraps a [Ctap2Session] bound to an open transport (USB or NFC). Produces the
 * OpenSSH SK signature structure:
 *
 * ```
 * string(keyType) string(sig) byte(flags) uint32(counter)
 * ```
 *
 * where for ed25519 `sig` is the raw 64-byte signature, and for ecdsa `sig` is
 * `string("ecdsa-sha2-nistp256") mpint(r) mpint(s)`.
 */
class SecurityKeySigner(private val session: Ctap2Session) {

    /**
     * Sign [signData] with the hardware key behind [key].
     *
     * @return the SK signature structure (without the outer `string(keyType)` prefix)
     * @throws FidoException on user-facing errors (cancel, wrong PIN, etc.)
     */
    fun sign(key: SkKey, signData: ByteArray, pinProvider: SkPinProvider): ByteArray {
        val clientDataHash = sha256(signData)
        val rpId = key.application

        val allowList = listOf(
            mapOf(
                "type" to "public-key",
                "id" to key.keyHandle,
            ),
        )
        val options = HashMap<String, Any>()
        options["up"] = true
        if (key.requiresUserVerification) options["uv"] = true

        var pinToken: ByteArray? = null
        var pinUvAuth: PinUvAuthProtocol? = null
        var pinUvAuthVersion: Int? = null

        while (true) {
            try {
                val pinUvAuthParam = if (pinToken != null) {
                    pinUvAuth!!.authenticate(pinToken, clientDataHash)
                } else {
                    null
                }
                pinProvider.onStatus(if (pinToken != null) "触摸安全密钥(需 PIN)..." else "触摸安全密钥...")
                val assertions = session.getAssertions(
                    rpId,
                    clientDataHash,
                    allowList,
                    null, // extensions
                    options,
                    pinUvAuthParam,
                    pinUvAuthVersion,
                    null, // state
                )
                val assertion = assertions.first()
                return buildSigStruct(key, assertion)
            } catch (e: CtapException) {
                when (e.ctapError) {
                    CtapException.ERR_NO_CREDENTIALS ->
                        throw FidoException(
                            "这个安全密钥上没有对应的凭据(credential)。请确认密钥文件是用 ssh-keygen 生成、且令牌未被重置。",
                            e,
                            retryable = true,
                        )
                    CtapException.ERR_USER_ACTION_TIMEOUT,
                    CtapException.ERR_ACTION_TIMEOUT,
                    CtapException.ERR_KEEPALIVE_CANCEL,
                    -> throw FidoException("等待触摸安全密钥超时,已取消。", e)
                    CtapException.ERR_PIN_BLOCKED ->
                        throw FidoException("PIN 已被锁定,需要重置安全密钥。", e)
                    CtapException.ERR_NOT_ALLOWED,
                    CtapException.ERR_OPERATION_DENIED,
                    -> throw FidoException("安全密钥拒绝了操作。", e)
                    CtapException.ERR_UNSUPPORTED_OPTION,
                    CtapException.ERR_INVALID_OPTION,
                    -> throw FidoException("安全密钥不支持所请求的选项(可能需要升级固件)。", e)

                    // PIN errors → fall through to prompt.
                    CtapException.ERR_PIN_INVALID,
                    CtapException.ERR_PIN_AUTH_INVALID,
                    CtapException.ERR_PUAT_REQUIRED,
                    -> {
                        pinToken = null
                        pinUvAuthVersion = null
                    }
                    else -> throw FidoException(
                        "安全密钥错误: ${e.message ?: "0x" + (e.ctapError.toInt() and 0xff).toString(16)}",
                        e,
                    )
                }

                val auth = acquirePinAuth(key, pinProvider)
                    ?: throw FidoException("未输入 PIN,认证已取消。")
                pinUvAuth = auth.first
                pinToken = auth.second
                pinUvAuthVersion = auth.first.getVersion()
            }
        }
    }

    /**
     * Prompt for a PIN and fetch a pinToken, retrying on wrong-PIN errors.
     * Returns null if the user cancels.
     */
    private fun acquirePinAuth(
        key: SkKey,
        pinProvider: SkPinProvider,
    ): Pair<PinUvAuthProtocol, ByteArray>? {
        var attempts = 0
        while (attempts < 5) {
            val pin = pinProvider.requestPin(key) ?: return null
            if (pin.isEmpty()) {
                pin.fill('\u0000')
                return null
            }
            try {
                val proto = selectPinProtocol()
                val clientPin = ClientPin(session, proto)
                val token = clientPin.getPinToken(pin, ClientPin.PIN_PERMISSION_GA, key.application)
                pin.fill('\u0000')
                return proto to token
            } catch (e: CtapException) {
                pin.fill('\u0000')
                when (e.ctapError) {
                    CtapException.ERR_PIN_INVALID,
                    CtapException.ERR_PIN_AUTH_INVALID,
                    -> {
                        attempts++
                        pinProvider.onStatus("PIN 错误,请重试(${5 - attempts} 次机会)")
                    }
                    CtapException.ERR_PIN_BLOCKED ->
                        throw FidoException("PIN 已被锁定,需要重置安全密钥。", e)
                    CtapException.ERR_NO_CREDENTIALS ->
                        throw FidoException("令牌上没有此凭据。", e, retryable = true)
                    else -> throw FidoException("获取 PIN token 失败: ${e.message ?: "0x" + (e.ctapError.toInt() and 0xff).toString(16)}", e)
                }
            } catch (e: java.io.IOException) {
                throw FidoException("与安全密钥通信失败: ${e.message}", e)
            } catch (e: FidoException) {
                throw e
            } catch (e: Exception) {
                throw FidoException("获取 PIN token 失败: ${e.message}", e)
            }
        }
        return null
    }

    /** Pick the highest PIN/UV auth protocol the authenticator advertises (V2 then V1). */
    private fun selectPinProtocol(): PinUvAuthProtocol {
        val info = session.getInfo()
        val protocols = info.getPinUvAuthProtocols()
        for (p in protocols) {
            if (p == PinUvAuthProtocolV1.VERSION) return PinUvAuthProtocolV1()
            if (p == PinUvAuthProtocolV2.VERSION) return PinUvAuthProtocolV2()
        }
        // Some authenticators don't advertise protocols; assume V1.
        return PinUvAuthProtocolV1()
    }

    /** Build the OpenSSH SK signature structure from a CTAP2 assertion. */
    private fun buildSigStruct(key: SkKey, assertion: Ctap2Session.AssertionData): ByteArray {
        val sig = assertion.getSignature()
        val authData = AuthenticatorData.parseFrom(ByteBuffer.wrap(assertion.getAuthenticatorData()))
        val flags = authData.getFlags().toInt() and 0xff
        val counter = authData.getSignCount()

        val w = SshWriter()
        w.putString(key.keyType)
        if (key.isEd25519) {
            if (sig.size != 64) throw FidoException("安全密钥返回了异常的 ed25519 签名(${sig.size} 字节)。")
            w.putString(sig)
        } else {
            val rs = Der.decodeEcdsa(sig)
            val inner = SshWriter()
            inner.putString("ecdsa-sha2-nistp256").putMpInt(rs.r).putMpInt(rs.s)
            w.putString(inner.toByteArray())
        }
        w.putByte(flags)
        w.putUInt32(counter)
        return w.toByteArray()
    }

    private fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)
}
