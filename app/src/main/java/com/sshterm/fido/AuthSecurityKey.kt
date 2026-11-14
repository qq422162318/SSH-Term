package com.sshterm.fido

import net.schmizz.sshj.common.Buffer
import net.schmizz.sshj.common.Message
import net.schmizz.sshj.common.SSHPacket
import net.schmizz.sshj.userauth.UserAuthException
import net.schmizz.sshj.userauth.method.AbstractAuthMethod

/**
 * An sshj [AuthMethod] that authenticates with an OpenSSH security-key (`*_sk`).
 *
 * Mirrors sshj's [net.schmizz.sshj.userauth.method.AuthPublickey] but bypasses the
 * JCA [java.security.Signature] path (which cannot sign with a hardware key) and
 * instead asks [signer] to produce the OpenSSH SK signature structure via CTAP2.
 *
 * The signData the [signer] receives is exactly what sshj hashes for a normal
 * publickey signature:
 *
 * ```
 * string(sessionID) + SSH_MSG_USERAUTH_REQUEST + user + service + "publickey"
 *     + TRUE + keyType + pubBlob
 * ```
 */
class AuthSecurityKey(
    private val skKey: SkKey,
    private val signer: (ByteArray) -> ByteArray,
) : AbstractAuthMethod("publickey") {

    override fun handle(cmd: Message, buf: SSHPacket) {
        if (cmd == Message.USERAUTH_60) sendSignedReq() else super.handle(cmd, buf)
    }

    /** Feeler request (no signature). */
    override fun buildReq(): SSHPacket = buildReq(false)

    private fun buildReq(signed: Boolean): SSHPacket =
        putPubKey(super.buildReq().putBoolean(signed))

    private fun putPubKey(req: SSHPacket): SSHPacket =
        req.putString(skKey.keyType).putString(skKey.encodedPublicBlob)

    private fun sendSignedReq() {
        val req = buildReq(true)
        // Exactly what sshj's KeyedAuthMethod.putSig hashes: sessionID + the
        // request body (message type byte included via the packet's rpos).
        val signData = Buffer.PlainBuffer()
            .putString(params.getTransport().getSessionID())
            .putBuffer(req)
            .getCompactData()
        val sigStruct = try {
            signer(signData)
        } catch (e: Exception) {
            throw UserAuthException(e.message ?: "安全密钥签名失败", e)
        }
        params.getTransport().write(req.putString(skKey.keyType).putString(sigStruct))
    }
}
