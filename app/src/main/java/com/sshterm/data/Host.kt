package com.sshterm.data

import org.json.JSONArray
import org.json.JSONObject

enum class AuthMethod { password, privateKey }

/**
 * A saved SSH host. Mirrors Conduit's SavedHost but trimmed to what this
 * app needs (no Mosh / tmux / local-shell / hardware keys / predictive echo).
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
    val tags: List<String> = emptyList(),
    val connectionTimeoutSeconds: Int = 12,
    val lastConnectedAt: Long? = null,
) {
    val isValid: Boolean
        get() = id.isNotEmpty() &&
            name.isNotBlank() &&
            host.isNotBlank() &&
            port in 1..65535 &&
            when (authMethod) {
                AuthMethod.password -> password.isNotEmpty()
                AuthMethod.privateKey -> privateKey.isNotBlank()
            }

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
        put("tags", JSONArray(tags))
        put("connectionTimeoutSeconds", connectionTimeoutSeconds)
        put("lastConnectedAt", lastConnectedAt ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(json: JSONObject): Host {
            val tags = runCatching {
                val arr = json.optJSONArray("tags") ?: JSONArray()
                (0 until arr.length()).map { arr.getString(it).trim() }
                    .filter { it.isNotEmpty() }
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
                tags = tags,
                connectionTimeoutSeconds = json.optInt("connectionTimeoutSeconds", 12),
                lastConnectedAt = if (json.isNull("lastConnectedAt")) null
                else json.optLong("lastConnectedAt", 0).takeIf { it != 0L },
            )
        }
    }
}
