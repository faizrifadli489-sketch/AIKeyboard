package com.fallz.aikeyboard.core

/**
 * Prediksi kata di perangkat (tanpa internet): kamus bawaan + kata yang dipelajari
 * dari ketikan pengguna + singkatan buatan sendiri.
 */
class Suggester(
    baseWords: List<String> = Words.all,
    private val builtinNext: Map<String, List<String>> = Words.nextWords
) {
    private val base = LinkedHashMap<String, Int>()
    private val learned = HashMap<String, Int>()
    private val pairs = HashMap<String, HashMap<String, Int>>()

    var shortcuts: Map<String, String> = emptyMap()

    /** true kalau ada data belajar yang belum disimpan. */
    var dirty = false
        private set

    init {
        val n = baseWords.size
        baseWords.forEachIndexed { i, w ->
            val key = w.lowercase()
            if (key !in base) base[key] = 1 + (n - i) * 999 / maxOf(n, 1)
        }
    }

    fun isKnown(word: String): Boolean {
        val w = word.lowercase()
        return w in base || (learned[w] ?: 0) >= MIN_LEARNED
    }

    private fun score(word: String, previous: String?): Int {
        var s = base[word] ?: 0
        s += (learned[word] ?: 0) * 200
        if (previous != null) s += (pairs[previous.lowercase()]?.get(word) ?: 0) * 600
        return s
    }

    private fun vocabulary(): Sequence<String> =
        base.keys.asSequence() + learned.entries.asSequence()
            .filter { it.value >= MIN_LEARNED && it.key !in base }
            .map { it.key }

    /**
     * Saran untuk kata yang sedang diketik, atau kata berikutnya kalau [current] kosong.
     * Tidak pernah berisi [current] itu sendiri.
     */
    fun suggest(current: String, previous: String?, limit: Int = 2): List<String> {
        if (current.isEmpty()) return nextWords(previous, limit)
        val typed = current.lowercase()
        val out = LinkedHashSet<String>()

        shortcuts[typed]?.let { out.add(it) }

        vocabulary()
            .filter { it.length > typed.length && it.startsWith(typed) }
            .sortedByDescending { score(it, previous) }
            .take(limit)
            .forEach { out.add(TextOps.matchCase(it, current)) }

        // Koreksi salah ketik: hanya untuk kata yang tidak dikenal.
        if (typed.length >= 3 && !isKnown(typed)) {
            val fixes = vocabulary()
                .filter { isOneEdit(typed, it) }
                .sortedByDescending { score(it, previous) }
                .take(limit)
                .map { TextOps.matchCase(it, current) }
                .toList()
            if (out.size < limit) out.addAll(fixes)
            else if (fixes.isNotEmpty()) {
                val keep = out.take(limit - 1)
                out.clear()
                out.addAll(keep)
                out.add(fixes.first())
            }
        }
        return out.take(limit)
    }

    private fun nextWords(previous: String?, limit: Int): List<String> {
        val prev = previous?.lowercase() ?: return emptyList()
        val out = LinkedHashSet<String>()
        pairs[prev]?.entries
            ?.sortedByDescending { it.value }
            ?.take(limit)
            ?.forEach { out.add(it.key) }
        builtinNext[prev]?.forEach { out.add(it) }
        return out.take(limit)
    }

    fun learn(word: String, previous: String?) {
        val w = word.lowercase()
        if (!isLearnable(w)) return
        learned[w] = (learned[w] ?: 0) + 1
        val p = previous?.lowercase()
        if (p != null && isLearnable(p)) {
            val next = pairs.getOrPut(p) { HashMap() }
            next[w] = (next[w] ?: 0) + 1
        }
        dirty = true
        prune()
    }

    private fun isLearnable(word: String) =
        word.length in 2..24 && word.any { it.isLetter() } && word.all { TextOps.isWordChar(it) }

    private fun prune() {
        if (learned.size > MAX_LEARNED) {
            learned.entries.sortedBy { it.value }.take(MAX_LEARNED / 4).map { it.key }
                .forEach { learned.remove(it) }
        }
        if (pairs.size > MAX_LEARNED) {
            pairs.entries.sortedBy { e -> e.value.values.sum() }.take(MAX_LEARNED / 4).map { it.key }
                .forEach { pairs.remove(it) }
        }
    }

    fun export(): String = buildString {
        learned.forEach { (w, c) -> append("U\t").append(w).append('\t').append(c).append('\n') }
        pairs.forEach { (p, next) ->
            next.forEach { (w, c) -> append("B\t").append(p).append('\t').append(w).append('\t').append(c).append('\n') }
        }
    }

    fun load(data: String) {
        learned.clear()
        pairs.clear()
        data.lineSequence().forEach { line ->
            val f = line.split('\t')
            when {
                f.size == 3 && f[0] == "U" -> f[2].toIntOrNull()?.let { learned[f[1]] = it }
                f.size == 4 && f[0] == "B" -> f[3].toIntOrNull()?.let { pairs.getOrPut(f[1]) { HashMap() }[f[2]] = it }
            }
        }
        dirty = false
    }

    fun markSaved() {
        dirty = false
    }

    companion object {
        private const val MIN_LEARNED = 2
        private const val MAX_LEARNED = 4000

        /** Format: satu "singkatan=kepanjangan" per baris. */
        fun parseShortcuts(text: String): Map<String, String> = text.lineSequence()
            .mapNotNull { line ->
                val i = line.indexOf('=')
                if (i <= 0) return@mapNotNull null
                val key = line.substring(0, i).trim().lowercase()
                val value = line.substring(i + 1).trim()
                if (key.isEmpty() || value.isEmpty() || key.any { !TextOps.isWordChar(it) }) null
                else key to value
            }
            .toMap()

        /** true kalau jarak edit (termasuk tukar huruf bersebelahan) tepat 1. */
        fun isOneEdit(a: String, b: String): Boolean {
            if (a == b) return false
            val diff = a.length - b.length
            if (diff > 1 || diff < -1) return false
            var i = 0
            while (i < a.length && i < b.length && a[i] == b[i]) i++
            return when (diff) {
                0 -> a.regionMatches(i + 1, b, i + 1, a.length - i - 1) ||
                    (i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] &&
                        a.regionMatches(i + 2, b, i + 2, a.length - i - 2))
                1 -> a.regionMatches(i + 1, b, i, b.length - i)
                else -> a.regionMatches(i, b, i + 1, a.length - i)
            }
        }
    }
}
