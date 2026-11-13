package com.sshterm.data

import org.json.JSONArray
import org.json.JSONObject

/** A command snippet insertable from the terminal's Snip menu. Mirrors Conduit's TerminalSnippet. */
data class Snippet(
    val id: String,
    val label: String,
    val text: String,
    val hidden: Boolean = false,
    val submit: Boolean = true,
) {
    val isValid: Boolean get() = id.isNotEmpty() && label.isNotBlank()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("label", label); put("text", text)
        put("hidden", hidden); put("submit", submit)
    }

    companion object {
        fun fromJson(json: JSONObject): Snippet? {
            val id = json.optString("id", "")
            val label = json.optString("label", "")
            val text = json.optString("text", "")
            val s = Snippet(
                id = id, label = label, text = text,
                hidden = json.optBoolean("hidden", false),
                submit = json.optBoolean("submit", true),
            )
            return if (s.isValid) s else null
        }
        fun listFromJson(arr: JSONArray?): List<Snippet> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).mapNotNull { Snippet.fromJson(arr.getJSONObject(it)) }
        }
    }
}
