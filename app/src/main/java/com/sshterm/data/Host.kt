package com.sshterm.data

import org.json.JSONArray
import org.json.JSONObject

enum class AuthMethod { password, privateKey, hardwareKey }

/**
 * A hardware security-key credential stored on a host.
 *
 * [privateKey] holds the OpenSSH `*_sk` **stub** file text (the file
 * `ssh-keygen -t ed25519-sk` wrote). The stub carries no private key material —
 * the key lives on the token — so it is parsed with [com.sshterm.fido.SkKey]
 * at connect time with no crypto deps.
 */
data class HardwareKey(
    val id: String,
    val label: String = "",
    val privateKey: String,
    val passphrase: String = "",
) {
    val isValid: Boolean get() = id.isNotEmpty() && privateKey.isNotBlank()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("label", label)
        put("privateKey", privateKey)
        put("passphrase", passphrase)
    }

    companion object {
        fun fromJson(json: JSONObject): HardwareKey = HardwareKey(
            id = json.optString("id", ""),
            label = json.optString("label", ""),
            privateKey = json.optString("privateKey", ""),
            passphrase = json.optString("passphrase", ""),
        )
    }
}

/**
 * A saved SSH host. Mirrors Conduit's SavedHost but trimmed to what this
 * app needs (no tmux / local-shell / predictive echo).
 * Mosh fields are kept for backup compatibility; the bundled mosh client
 * requires mosh-server on the remote and falls back to SSH on error,
 * so Mosh hosts connect over SSH with a notice.
 */
data class Host(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    val authMethod: AuthMethod = AuthMethod.password,
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = "",
    val hardwareKeys: List<HardwareKey> = emptyList(),
    val tags: List<String> = emptyList(),
    val connectionTimeoutSeconds: Int = 12,
    val lastConnectedAt: Long? = null,
    val snippets: List<Snippet> = emptyList(),
    val useMosh: Boolean = false,
    val moshLocale: String = "C.UTF-8",
    val moshPorts: String = "",
) {
    val isValid: Boolean
        get() = id.isNotEmpty() &&
            name.isNotBlank() &&
            host.isNotBlank() &&
            port in 1..65535 &&
            when (authMethod) {
                AuthMethod.password -> password.isNotEmpty()
                AuthMethod.privateKey -> privateKey.isNotBlank()
                AuthMethod.hardwareKey -> hardwareKeys.any { it.isValid }
            }

    /** The hardware keys that will be tried, in order, during auth. */
    val effectiveHardwareKeys: List<HardwareKey>
        get() = hardwareKeys.filter { it.isValid }

    val endpoint: String
        get() = if (username.isBlank()) "$host:$port" else "$username@$host:$port"

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("host", host)
        put("port", port)
        put("username", username)
        put("authMethod", authMethod.name)
        put("password", password)
        put("privateKey", privateKey)
        put("passphrase", passphrase)
        put("hardwareKeys", JSONArray().apply { hardwareKeys.forEach { put(it.toJson()) } })
        put("tags", JSONArray(tags))
        put("connectionTimeoutSeconds", connectionTimeoutSeconds)
        put("lastConnectedAt", lastConnectedAt ?: JSONObject.NULL)
        put("snippets", JSONArray().apply { snippets.forEach { put(it.toJson()) } })
        put("useMosh", useMosh)
        put("moshLocale", moshLocale)
        put("moshPorts", moshPorts)
    }

    companion object {
        fun fromJson(json: JSONObject): Host {
            val tags = runCatching {
                val arr = json.optJSONArray("tags") ?: JSONArray()
                (0 until arr.length()).map { arr.getString(it).trim() }
                    .filter { it.isNotEmpty() }
            }.getOrDefault(emptyList())
            val hardwareKeys = runCatching {
                val arr = json.optJSONArray("hardwareKeys") ?: JSONArray()
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                    .map { HardwareKey.fromJson(it) }
            }.getOrDefault(emptyList())
            return Host(
                id = json.optString("id", ""),
                name = json.optString("name", ""),
                host = json.optString("host", ""),
                port = json.optInt("port", 22),
                username = json.optString("username", ""),
                authMethod = runCatching {
                    AuthMethod.valueOf(json.optString("authMethod", "password"))
                }.getOrDefault(AuthMethod.password),
                password = json.optString("password", ""),
                privateKey = json.optString("privateKey", ""),
                passphrase = json.optString("passphrase", ""),
                hardwareKeys = hardwareKeys,
                tags = tags,
                connectionTimeoutSeconds = json.optInt("connectionTimeoutSeconds", 12),
                lastConnectedAt = if (json.isNull("lastConnectedAt")) null
                else json.optLong("lastConnectedAt", 0).takeIf { it != 0L },
                snippets = Snippet.listFromJson(json.optJSONArray("snippets")),
                useMosh = json.optBoolean("useMosh", false),
                moshLocale = json.optString("moshLocale", "C.UTF-8"),
                moshPorts = json.optString("moshPorts", ""),
            )
        }
    }
}
