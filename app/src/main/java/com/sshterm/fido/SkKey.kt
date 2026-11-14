package com.sshterm.fido

import java.security.MessageDigest
import java.util.Base64

/**
 * A parsed OpenSSH security-key (`sk-*`) stub.
 *
 * A security-key stub is the private-key file `ssh-keygen -t ed25519-sk` writes
 * (`id_ed25519_sk`). It contains NO private key material (the key lives on the
 * hardware token); it only carries the public key blob, the token's credential
 * id (key handle), the application string, and flags. Because the public blob
 * is stored in cleartext even for encrypted keys, parsing never needs a
 * passphrase.
 */
data class SkKey(
    val keyType: String,               // "sk-ssh-ed25519@openssh.com" | "sk-ecdsa-sha2-nistp256@openssh.com"
    val application: String,           // e.g. "ssh:"
    val keyHandle: ByteArray,          // credential id on the token
    val flags: Int,                    // 0x01 = user-present, 0x04 = user-verification
    val publicKey: ByteArray,          // underlying public key (ed25519: 32 bytes; ecdsa: ssh blob)
    val encodedPublicBlob: ByteArray,  // full SSH-encoded public key blob (used in auth + fingerprint)
    val comment: String,
) {
    val isEd25519 get() = keyType == "sk-ssh-ed25519@openssh.com"
    val isEcdsa get() = keyType == "sk-ecdsa-sha2-nistp256@openssh.com"

    val requiresUserVerification get() = (flags and 0x04) != 0

    val fingerprintSha256: String
        get() = "SHA256:" + Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(encodedPublicBlob),
        ).trimEnd('=')

    companion object {
        /**
         * Parse the text of an OpenSSH `*_sk` stub into an [SkKey].
         * Throws [IllegalArgumentException] if the text is not a recognized
         * security-key stub.
         */
        fun parseStub(text: String): SkKey {
            val body = text.substringAfter("-----BEGIN OPENSSH PRIVATE KEY-----")
                .substringBefore("-----END OPENSSH PRIVATE KEY-----")
                .replace(Regex("\\s"), "")
            if (body.isEmpty()) throw IllegalArgumentException("Not an OpenSSH private key")
            val raw = try {
                Base64.getDecoder().decode(body)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("Not valid base64 (is it a stub file?)", e)
            }
            val r = SshReader(raw)
            val magic = String(r.readBytes(15), Charsets.US_ASCII)
            if (magic != "openssh-key-v1\u0000") {
                throw IllegalArgumentException("Not an OpenSSH private key (bad magic)")
            }
            r.readString() // ciphername (SK stubs are never encrypted)
            r.readString() // kdfname
            r.readString() // kdfoptions
            val nKeys = r.readUInt32()
            if (nKeys < 1) throw IllegalArgumentException("OpenSSH key has no keys")
            val pubBlob = r.readString() // cleartext even for encrypted keys

            val pr = SshReader(pubBlob)
            val keyType = pr.readStringAscii()
            if (!keyType.startsWith("sk-")) {
                throw IllegalArgumentException("Not a security-key stub (key type: $keyType)")
            }
            val application = pr.readStringAscii()
            val keyHandle = pr.readString()
            val flags = pr.readByte()
            val pub = pr.readString()
            if (keyType == "sk-ssh-ed25519@openssh.com" && pub.size != 32) {
                throw IllegalArgumentException("Malformed ed25519 security-key public key")
            }

            // The comment lives in the (unencrypted, for SK stubs) private
            // section; parse it best-effort.
            var comment = ""
            runCatching {
                val priv = SshReader(r.readString())
                priv.readUInt32(); priv.readUInt32() // checkints
                priv.readStringAscii()               // key type (again)
                priv.readString()                    // public blob (again)
                comment = priv.readStringAscii()     // comment
            }
            return SkKey(keyType, application, keyHandle, flags, pub, pubBlob, comment)
        }
    }
}

/** Minimal SSH wire-format reader (big-endian length-prefixed strings, uint32, byte). */
private class SshReader(private val buf: ByteArray) {
    private var pos = 0

    private fun need(n: Int) {
        if (pos + n > buf.size) throw IllegalArgumentException("SSH buffer underrun")
    }

    fun readBytes(n: Int): ByteArray {
        need(n)
        val out = buf.copyOfRange(pos, pos + n)
        pos += n
        return out
    }

    fun readUInt32(): Int {
        need(4)
        val v = ((buf[pos].toInt() and 0xff) shl 24) or
            ((buf[pos + 1].toInt() and 0xff) shl 16) or
            ((buf[pos + 2].toInt() and 0xff) shl 8) or
            (buf[pos + 3].toInt() and 0xff)
        pos += 4
        return v
    }

    fun readString(): ByteArray {
        val len = readUInt32()
        if (len < 0) throw IllegalArgumentException("Bad SSH string length")
        return readBytes(len)
    }

    fun readStringAscii(): String = String(readString(), Charsets.US_ASCII)

    fun readByte(): Int {
        need(1)
        return buf[pos++].toInt() and 0xff
    }
}
