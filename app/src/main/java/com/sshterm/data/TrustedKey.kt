package com.sshterm.data

import org.json.JSONObject

/** A host public-key fingerprint the user has explicitly trusted. */
data class TrustedKey(
    val host: String,
    val port: Int,
    val keyType: String,
    val fingerprint: String,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("host", host); put("port", port); put("keyType", keyType); put("fingerprint", fingerprint)
    }

    companion object {
        fun fromJson(json: JSONObject): TrustedKey = TrustedKey(
            host = json.optString("host", ""),
            port = json.optInt("port", 22),
            keyType = json.optString("keyType", ""),
            fingerprint = json.optString("fingerprint", ""),
        )
    }
}
