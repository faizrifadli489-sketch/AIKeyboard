package com.fallz.aikeyboard.core

data class Clip(val text: String, val pinned: Boolean = false)

/** Aturan riwayat klip: yang dipin selalu di atas dan tidak pernah terbuang otomatis. */
object ClipHistory {
    const val MAX_UNPINNED = 30
    const val MAX_LENGTH = 10_000

    fun add(list: List<Clip>, text: String): List<Clip> {
        if (text.isBlank() || text.length > MAX_LENGTH) return list
        val pinned = list.any { it.text == text && it.pinned }
        if (pinned) return list
        return normalize(listOf(Clip(text)) + list.filter { it.text != text })
    }

    fun togglePin(list: List<Clip>, text: String): List<Clip> =
        normalize(list.map { if (it.text == text) it.copy(pinned = !it.pinned) else it })

    fun remove(list: List<Clip>, text: String): List<Clip> = list.filter { it.text != text }

    fun clearUnpinned(list: List<Clip>): List<Clip> = list.filter { it.pinned }

    fun normalize(list: List<Clip>): List<Clip> =
        list.filter { it.pinned } + list.filter { !it.pinned }.take(MAX_UNPINNED)
}
