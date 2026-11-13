package com.sshterm.ssh

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Coordinates the host-key trust prompt. sshj's host-key verifier runs on the
 * connect thread and blocks until the user decides; the Compose UI observes
 * [pending] and shows a Trust/Reject dialog, then resolves the request.
 * Mirrors Conduit's HostKeyPromptCoordinator + SecureHostKeyVerifier.
 */
object HostKeyPrompt {
    class Request(val host: String, val port: Int, val fingerprint: String, val keyType: String) {
        private val latch = CountDownLatch(1)
        @Volatile private var accepted: Boolean? = null

        fun resolve(accept: Boolean) {
            accepted = accept
            if (pending === this) pending = null
            latch.countDown()
        }

        /** Block the connect thread until the user decides (or timeout). */
        fun await(): Boolean {
            return try {
                latch.await(120, TimeUnit.SECONDS)
                accepted ?: false
            } catch (_: InterruptedException) {
                false
            }
        }
    }

    var pending by mutableStateOf<Request?>(null)

    /** Called by the verifier when it meets an unknown host key. */
    fun request(host: String, port: Int, fingerprint: String, keyType: String): Request {
        val req = Request(host, port, fingerprint, keyType)
        pending = req
        return req
    }
}
