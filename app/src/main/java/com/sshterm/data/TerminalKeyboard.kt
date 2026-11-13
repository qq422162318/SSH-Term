package com.sshterm.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Mirror of Conduit's TerminalKeyboardAction: every key the terminal keyboard
 * bar can send. Each has a short label and an escape/sequence payload.
 */
enum class TerminalKeyAction(val label: String, val seq: String?) {
    ESCAPE("Esc", "\u001b"),
    CONTROL("Ctrl", null),
    ALT("Alt", null),
    TAB("Tab", "\u0009"),
    FULLSCREEN("Full", null),
    ARROW_UP("Up", "\u001b[A"),
    ARROW_DOWN("Down", "\u001b[B"),
    ARROW_LEFT("Left", "\u001b[D"),
    ARROW_RIGHT("Right", "\u001b[C"),
    HOME("Home", "\u001b[H"),
    END("End", "\u001b[F"),
    PAGE_UP("PgUp", "\u001b[5~"),
    PAGE_DOWN("PgDn", "\u001b[6~"),
    CONTROL_C("^C", "\u0003"),
    CONTROL_D("^D", "\u0004"),
    CONTROL_Z("^Z", "\u001a"),
    CONTROL_L("^L", "\u000c"),
    COLON(":", ":"),
    SLASH("/", "/"),
    PIPE("|", "|"),
    DASH("-", "-"),
    PASTE("Paste", null),
    FUNCTION_KEYS("Fn", null),
    TMUX_PREFIX("Tmux", null),
    TMUX_SCROLLBACK("Scroll", null),
    TMUX_MENU("Tmux+", null),
    SNIPPETS("Snip", null),
    COMPOSE("Compose", null),
}

enum class KeyItemKind { BUILT_IN, CUSTOM_TEXT, CUSTOM_CONTROL }

data class TerminalKeyItem(
    val id: String,
    val kind: KeyItemKind,
    val label: String,
    val action: TerminalKeyAction? = null,
    val text: String? = null,
    val controlKey: String? = null,
    val submit: Boolean = false,
) {
    val stableId: String
        get() = if (kind == KeyItemKind.BUILT_IN && action != null) "builtIn:${action.name}" else id

    val displayLabel: String
        get() = if (kind == KeyItemKind.BUILT_IN && action != null) action.label else label

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("kind", kind.name); put("label", label)
        put("action", action?.name ?: JSONObject.NULL)
        put("text", text ?: JSONObject.NULL)
        put("controlKey", controlKey ?: JSONObject.NULL)
        put("submit", submit)
    }

    companion object {
        fun fromJson(json: JSONObject): TerminalKeyItem? {
            val kindName = json.optString("kind", "")
            val id = json.optString("id", "")
            val kind = KeyItemKind.values().firstOrNull { it.name == kindName } ?: return null
            val actionName = json.optString("action", "")
            val action = TerminalKeyAction.values().firstOrNull { it.name == actionName }
            val label = json.optString("label", "")
            return TerminalKeyItem(
                id = id, kind = kind, label = label, action = action,
                text = if (json.isNull("text")) null else json.optString("text", null),
                controlKey = if (json.isNull("controlKey")) null else json.optString("controlKey", null),
                submit = json.optBoolean("submit", false),
            )
        }
    }
}

data class TerminalKeyRow(
    val items: List<TerminalKeyItem>,
    val height: Float = DEFAULT_KEY_ROW_HEIGHT,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("height", height.toDouble())
        put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(json: JSONObject): TerminalKeyRow? {
            val items = json.optJSONArray("items") ?: return null
            val parsed = (0 until items.length()).mapNotNull { TerminalKeyItem.fromJson(items.getJSONObject(it)) }
            if (parsed.isEmpty()) return null
            val height = if (json.has("height")) json.optDouble("height", DEFAULT_KEY_ROW_HEIGHT.toDouble()).toFloat()
            else DEFAULT_KEY_ROW_HEIGHT
            return TerminalKeyRow(parsed, clampKeyRowHeight(height))
        }
    }
}

const val DEFAULT_KEY_ROW_HEIGHT = 50.0f
const val KEY_ROW_HEIGHT_MIN = 40.0f
const val KEY_ROW_HEIGHT_MAX = 80.0f

fun clampKeyRowHeight(h: Float): Float = h.coerceIn(KEY_ROW_HEIGHT_MIN, KEY_ROW_HEIGHT_MAX)

val DEFAULT_KEY_ACTIONS: List<TerminalKeyAction> = listOf(
    TerminalKeyAction.ESCAPE, TerminalKeyAction.CONTROL, TerminalKeyAction.ALT, TerminalKeyAction.TAB,
    TerminalKeyAction.ARROW_UP, TerminalKeyAction.ARROW_DOWN, TerminalKeyAction.ARROW_LEFT, TerminalKeyAction.ARROW_RIGHT,
    TerminalKeyAction.SLASH, TerminalKeyAction.DASH, TerminalKeyAction.PIPE, TerminalKeyAction.PASTE,
    TerminalKeyAction.CONTROL_C, TerminalKeyAction.CONTROL_D, TerminalKeyAction.CONTROL_Z, TerminalKeyAction.CONTROL_L,
    TerminalKeyAction.COLON, TerminalKeyAction.HOME, TerminalKeyAction.END, TerminalKeyAction.PAGE_UP,
    TerminalKeyAction.PAGE_DOWN, TerminalKeyAction.FUNCTION_KEYS, TerminalKeyAction.TMUX_PREFIX,
    TerminalKeyAction.TMUX_SCROLLBACK, TerminalKeyAction.TMUX_MENU, TerminalKeyAction.SNIPPETS,
    TerminalKeyAction.FULLSCREEN,
)

val DEFAULT_KEY_ROW: TerminalKeyRow = TerminalKeyRow(
    items = DEFAULT_KEY_ACTIONS.map { TerminalKeyItem(id = "", kind = KeyItemKind.BUILT_IN, label = "", action = it) },
)

fun keyRowListToJson(rows: List<TerminalKeyRow>): String =
    JSONArray().apply { rows.forEach { put(it.toJson()) } }.toString()

fun keyRowListFromJson(raw: String?): List<TerminalKeyRow> {
    if (raw.isNullOrBlank()) return listOf(DEFAULT_KEY_ROW)
    return runCatching {
        val arr = JSONArray(raw)
        val rows = (0 until arr.length()).mapNotNull { TerminalKeyRow.fromJson(arr.getJSONObject(it)) }
        if (rows.isEmpty()) listOf(DEFAULT_KEY_ROW) else rows
    }.getOrElse { listOf(DEFAULT_KEY_ROW) }
}
