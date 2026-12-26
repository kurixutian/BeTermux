package com.betermux.workspace

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

enum class SharedClipboardOperation(val readyVerb: String, val pasteLabel: String) {
    COPY("copy", "Copy Here"),
    MOVE("move", "Move Here"),
}

data class SharedFileClipboardState(
    val operation: SharedClipboardOperation? = null,
    val items: List<File> = emptyList(),
) {
    val hasItems: Boolean
        get() = operation != null && items.isNotEmpty()

    fun readyTitle(): String {
        val op = operation ?: return ""
        val count = items.size
        return "$count ${if (count == 1) "item" else "items"} ready to ${op.readyVerb}"
    }
}

/**
 * Shared in-process clipboard bridging [RightFileDrawer] and [FileManagerActivity]
 * so Copy/Move selections persist across drawer closes and activity switches.
 */
object FileClipboardStore {
    private val _state = MutableStateFlow(SharedFileClipboardState())
    val state: StateFlow<SharedFileClipboardState> = _state.asStateFlow()

    val current: SharedFileClipboardState
        get() = _state.value

    val hasItems: Boolean
        get() = _state.value.hasItems

    fun setCopy(files: List<File>) {
        val filtered = files.distinctBy { it.absolutePath }
        _state.value = if (filtered.isEmpty()) {
            SharedFileClipboardState()
        } else {
            SharedFileClipboardState(SharedClipboardOperation.COPY, filtered)
        }
    }

    fun setMove(files: List<File>) {
        val filtered = files.distinctBy { it.absolutePath }
        _state.value = if (filtered.isEmpty()) {
            SharedFileClipboardState()
        } else {
            SharedFileClipboardState(SharedClipboardOperation.MOVE, filtered)
        }
    }

    fun clear() {
        _state.value = SharedFileClipboardState()
    }
}
