package com.sshterm.ssh

import com.sshterm.data.AuthMethod
import com.sshterm.data.Host
import com.sshterm.data.SettingsStore
import com.sshterm.data.TrustedKey
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import net.schmizz.sshj.userauth.keyprovider.OpenSSHKeyFile
import net.schmizz.sshj.userauth.password.PasswordFinder
import net.schmizz.sshj.userauth.password.Resource
import java.security.MessageDigest
import java.security.PublicKey
import android.util.Base64

/**
 * Builds a connected SSHClient for [host] using the same auth path as the
 * terminal, including the curve25519 workaround (Android's stripped BC lacks
 * X25519, so drop curve25519 from the KEX list and negotiate ecdh/DH).
 * The caller owns the client and must close it.
 */
object SshConnector {

    fun connect(host: Host): SSHClient {
        // Android's stripped BouncyCastle (the "BC" provider) lacks X25519, so
        // sshj's curve25519-sha256 always fails here. Drop it from the KEX list
        // and negotiate ecdh-sha2-nistp256 / diffie-hellman instead.
        val cfg = net.schmizz.sshj.DefaultConfig()
        cfg.keyExchangeFactories = cfg.keyExchangeFactories.filterNot {
            it.name == "curve25519-sha256" || it.name == "curve25519-sha256@libssh.org"
        }
        val c = SSHClient(cfg)
        c.addHostKeyVerifier(TrustPromptVerifier(host))
        c.connectTimeout = host.connectionTimeoutSeconds * 1000
        c.connect(host.host, host.port)
        when (host.authMethod) {
            AuthMethod.password -> c.authPassword(host.username, host.password)
            AuthMethod.privateKey -> {
                val kf = OpenSSHKeyFile()
                kf.init(host.privateKey, host.passphrase, object : PasswordFinder {
                    override fun reqPassword(resource: Resource<*>?): CharArray? = null
                    override fun shouldRetry(resource: Resource<*>?): Boolean = false
                })
                c.authPublickey(host.username, kf)
            }
        }
        return c
    }
}

/**
 * Accepts a host key only if it matches a stored trusted key. Unknown keys
 * prompt the user (via [HostKeyPrompt]); a key that conflicts with a stored
 * fingerprint is rejected outright. Mirrors Conduit's SecureHostKeyVerifier.
 */
class TrustPromptVerifier(private val host: Host) : HostKeyVerifier {

    override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
        val fp = fingerprint(key)
        val keyType = keyTypeName(key)

        val stored = SettingsStore.trustedKeys.firstOrNull {
            it.host == hostname && it.port == port
        }
        if (stored != null) {
            // Known host: accept only if the fingerprint still matches.
            return stored.fingerprint == fp
        }

        // Unknown host: ask the user to trust it.
        val req = HostKeyPrompt.request(hostname, port, fp, keyType)
        val trusted = req.await()
        if (trusted) {
            SettingsStore.addTrustedKey(TrustedKey(hostname, port, keyType, fp))
        }
        return trusted
    }

    override fun findExistingAlgorithms(hostname: String, port: Int): List<String> =
        SettingsStore.trustedKeys
            .filter { it.host == hostname && it.port == port }
            .map { it.keyType }

    private fun fingerprint(key: PublicKey): String {
        return runCatching {
            val enc = key.encoded ?: return "unknown"
            val digest = MessageDigest.getInstance("SHA-256").digest(enc)
            "SHA256:" + Base64.encodeToString(digest, Base64.NO_WRAP)
        }.getOrDefault("unknown")
    }

    private fun keyTypeName(key: PublicKey): String =
        runCatching { key.algorithm }.getOrDefault(key.javaClass.simpleName)
}
