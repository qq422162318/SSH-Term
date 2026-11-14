package com.sshterm.fido

import java.io.ByteArrayOutputStream

/**
 * Minimal SSH wire-format writer (big-endian length-prefixed strings, byte,
 * uint32, mpint). Used to build the OpenSSH security-key signature structure
 * from a CTAP2 assertion.
 */
class SshWriter {
    private val out = ByteArrayOutputStream()

    fun putString(b: ByteArray): SshWriter {
        putUInt32(b.size)
        out.write(b)
        return this
    }

    fun putString(s: String): SshWriter = putString(s.toByteArray(Charsets.UTF_8))

    fun putByte(v: Int): SshWriter {
        out.write(v and 0xff)
        return this
    }

    fun putUInt32(v: Int): SshWriter {
        out.write((v ushr 24) and 0xff)
        out.write((v ushr 16) and 0xff)
        out.write((v ushr 8) and 0xff)
        out.write(v and 0xff)
        return this
    }

    /** Encode a positive big integer as an SSH mpint (minimal two's complement). */
    fun putMpInt(v: ByteArray): SshWriter {
        var start = 0
        while (start < v.size - 1 && v[start] == 0.toByte()) start++
        var bytes = v.copyOfRange(start, v.size)
        if (bytes.isNotEmpty() && (bytes[0].toInt() and 0x80) != 0) {
            bytes = byteArrayOf(0) + bytes
        }
        putUInt32(bytes.size)
        out.write(bytes)
        return this
    }

    fun toByteArray(): ByteArray = out.toByteArray()
}

/** Minimal DER parser for the ECDSA signature an authenticator returns. */
object Der {
    data class RS(val r: ByteArray, val s: ByteArray)

    /** Decode a DER-encoded ECDSA signature into its (r, s) integers. */
    fun decodeEcdsa(sig: ByteArray): RS {
        var p = 0
        fun byte(): Int {
            if (p >= sig.size) throw IllegalArgumentException("Malformed DER signature")
            return sig[p++].toInt() and 0xff
        }

        fun readLen(): Int {
            val first = byte()
            if ((first and 0x80) == 0) return first
            val n = first and 0x7f
            if (n == 0 || n > 4) throw IllegalArgumentException("Malformed DER length")
            var len = 0
            repeat(n) { len = (len shl 8) or byte() }
            return len
        }

        fun readInt(): ByteArray {
            if (byte() != 0x02) throw IllegalArgumentException("Malformed DER integer")
            val len = readLen()
            if (len <= 0 || p + len > sig.size) throw IllegalArgumentException("Malformed DER length")
            val v = sig.copyOfRange(p, p + len)
            p += len
            return v
        }

        if (byte() != 0x30) throw IllegalArgumentException("Malformed DER sequence")
        val seqLen = readLen()
        val end = p + seqLen
        val r = readInt()
        val s = readInt()
        if (p != end || end != sig.size) throw IllegalArgumentException("Malformed DER length")
        return RS(r, s)
    }
}
