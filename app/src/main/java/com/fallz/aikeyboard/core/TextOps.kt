package com.fallz.aikeyboard.core

/** Logika teks murni (tanpa Android) supaya bisa di-unit-test. */
object TextOps {

    private const val ZWJ = 0x200D

    /** Panjang (dalam Char UTF-16) satu karakter terakhir yang terlihat, termasuk emoji gabungan. */
    fun lastGraphemeLength(text: CharSequence): Int {
        if (text.isEmpty()) return 0
        if (text.length >= 2 && text[text.length - 1] == '\n' && text[text.length - 2] == '\r') return 2

        var i = clusterStart(text, text.length)
        // Emoji yang disambung ZWJ (mis. keluarga, profesi) dihapus sekaligus.
        while (i > 0 && Character.codePointBefore(text, i) == ZWJ) {
            i -= 1
            if (i > 0) i = clusterStart(text, i)
        }
        return text.length - i
    }

    private fun clusterStart(text: CharSequence, end: Int): Int {
        var i = end
        var cp = Character.codePointBefore(text, i)
        i -= Character.charCount(cp)
        while (i > 0 && isExtender(cp)) {
            cp = Character.codePointBefore(text, i)
            i -= Character.charCount(cp)
        }
        // Bendera = sepasang regional indicator.
        if (isRegionalIndicator(cp)) {
            var j = i
            var before = 0
            while (j > 0 && isRegionalIndicator(Character.codePointBefore(text, j))) {
                j -= 2
                before++
            }
            if (before % 2 == 1) i -= 2
        }
        return i
    }

    private fun isExtender(cp: Int): Boolean {
        if (cp in 0xFE00..0xFE0F || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F) return true
        val type = Character.getType(cp)
        return type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt()
    }

    private fun isRegionalIndicator(cp: Int) = cp in 0x1F1E6..0x1F1FF

    fun isWordChar(c: Char): Boolean = c.isLetter() || c == '\'' || c == '’' || c == '-'

    /** Kata yang sedang diketik (tepat sebelum kursor), atau "" kalau tidak ada. */
    fun currentWord(before: CharSequence): String {
        var i = before.length
        while (i > 0 && isWordChar(before[i - 1])) i--
        // Angka yang menempel ("2an", "ke3x") bukan kata untuk disarankan.
        if (i > 0 && before[i - 1].isDigit()) return ""
        return before.substring(i).trimStart('-', '\'', '’')
    }

    /** Kata sebelum [currentWord], hanya kalau dipisah spasi (bukan tanda baca akhir kalimat). */
    fun previousWord(before: CharSequence): String? {
        var i = before.length
        while (i > 0 && isWordChar(before[i - 1])) i--
        var spaces = 0
        while (i > 0 && before[i - 1] == ' ') { i--; spaces++ }
        if (spaces == 0) return null
        val end = i
        while (i > 0 && isWordChar(before[i - 1])) i--
        val word = before.substring(i, end).trim('-', '\'', '’')
        return word.ifEmpty { null }
    }

    /** Berapa Char yang dihapus untuk "hapus satu kata". */
    fun lastWordDeleteLength(before: CharSequence): Int {
        var i = before.length
        while (i > 0 && before[i - 1].isWhitespace()) i--
        if (i > 0 && isWordOrDigit(before[i - 1])) {
            while (i > 0 && isWordOrDigit(before[i - 1])) i--
        } else if (i > 0) {
            i -= lastGraphemeLength(before.subSequence(0, i))
        }
        return before.length - i
    }

    private fun isWordOrDigit(c: Char) = isWordChar(c) || c.isDigit()

    fun shouldDoubleSpacePeriod(before: CharSequence): Boolean {
        if (before.length < 2 || before[before.length - 1] != ' ') return false
        val c = before[before.length - 2]
        return c.isLetterOrDigit() || c == ')' || c == '"' || Character.isSurrogate(c)
    }

    /** Samakan huruf besar/kecil saran dengan yang diketik pengguna. */
    fun matchCase(suggestion: String, typed: String): String = when {
        typed.length > 1 && typed.any { it.isLetter() } && typed.none { it.isLowerCase() } -> suggestion.uppercase()
        typed.firstOrNull()?.isUpperCase() == true -> suggestion.replaceFirstChar { it.uppercase() }
        else -> suggestion
    }

    /** Hasil AI biasanya sudah di-trim; kembalikan spasi/baris baru di ujung teks asli. */
    fun preserveWhitespace(original: String, replacement: String): String {
        val lead = original.takeWhile { it.isWhitespace() }
        if (lead.length == original.length) return replacement
        val trail = original.takeLastWhile { it.isWhitespace() }
        return lead + replacement.trim() + trail
    }

    /** Ambil ekor teks maksimal [max] Char, dipotong di batas baris/kalimat/kata. */
    fun takeTail(text: String, max: Int): String {
        if (text.length <= max) return text
        val tail = text.substring(text.length - max)
        val line = tail.indexOf('\n')
        if (line >= 0 && line < max / 2) return tail.substring(line + 1)
        val sentence = Regex("[.!?]\\s+").find(tail)
        if (sentence != null && sentence.range.last < max / 2) return tail.substring(sentence.range.last + 1)
        val space = tail.indexOf(' ')
        if (space >= 0 && space < max / 2) return tail.substring(space + 1)
        return if (Character.isLowSurrogate(tail[0])) tail.substring(1) else tail
    }
}
