package com.sshterm.ui.terminal

/** Keep the same tab selected, or select the closed tab's right/left neighbour. */
internal fun activeSessionIdAfterClose(
    sessionIds: List<String>,
    activeId: String,
    closedId: String,
): String? {
    val remaining = sessionIds.filterNot { it == closedId }
    if (remaining.isEmpty()) return null
    if (activeId in remaining) return activeId

    val closedIndex = sessionIds.indexOf(closedId).coerceAtLeast(0)
    return remaining[closedIndex.coerceAtMost(remaining.lastIndex)]
}
