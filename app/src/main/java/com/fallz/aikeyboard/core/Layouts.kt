package com.fallz.aikeyboard.core

enum class KeyType { CHAR, SPACE, SHIFT, BACKSPACE, ENTER, SYMBOLS, LETTERS, SYMBOL_PAGE, EMOJI }

/** [alternates] muncul saat tombol ditekan lama; yang pertama jadi petunjuk kecil di tombol. */
data class Key(
    val label: String,
    val type: KeyType = KeyType.CHAR,
    val output: String = label,
    val weight: Float = 1f,
    val alternates: List<String> = emptyList(),
    val showHint: Boolean = false
)

enum class FieldKind { TEXT, EMAIL, URL }

object Layouts {

    const val SYMBOL_PAGES = 3

    private val letterAlternates: Map<Char, List<String>> = mapOf(
        'q' to listOf("1"), 'w' to listOf("2"), 'e' to listOf("3", "é", "è", "ê"),
        'r' to listOf("4"), 't' to listOf("5"), 'y' to listOf("6"),
        'u' to listOf("7", "ú", "ü"), 'i' to listOf("8", "í", "ï"),
        'o' to listOf("9", "ó", "ö", "ô"), 'p' to listOf("0"),
        'a' to listOf("@", "á", "à", "â", "ä"), 's' to listOf("#", "ß"), 'd' to listOf("Rp", "$"),
        'f' to listOf("_"), 'g' to listOf("&"), 'h' to listOf("-"), 'j' to listOf("+"),
        'k' to listOf("("), 'l' to listOf(")"),
        'z' to listOf("*"), 'x' to listOf("\""), 'c' to listOf("'", "ç"), 'v' to listOf(":"),
        'b' to listOf(";"), 'n' to listOf("!", "ñ"), 'm' to listOf("?")
    )

    private fun letter(c: Char) = Key(
        label = c.toString(),
        alternates = letterAlternates[c].orEmpty(),
        showHint = true
    )

    private fun chars(vararg labels: String) = labels.map { Key(it) }

    private val shift = Key("⇧", KeyType.SHIFT, weight = 1.5f)
    private val backspace = Key("⌫", KeyType.BACKSPACE, weight = 1.5f)

    private fun bottomRow(first: Key, field: FieldKind): List<Key> {
        val left = when (field) {
            FieldKind.EMAIL -> Key("@", alternates = listOf(",", "_", "-"))
            FieldKind.URL -> Key("/", alternates = listOf(",", ":", "-", "_"))
            FieldKind.TEXT -> Key(",", alternates = listOf(";", "'", "\"", "-", "@"))
        }
        val dot = if (field == FieldKind.TEXT) listOf("?", "!", ",", "…", ":", "/")
        else listOf(".com", ".id", ".co.id", "?", "!")
        return listOf(
            first,
            left,
            Key("😊", KeyType.EMOJI),
            Key("ID • EN", KeyType.SPACE, output = " ", weight = 4f),
            Key(".", alternates = dot),
            Key("↵", KeyType.ENTER, weight = 1.5f)
        )
    }

    fun letters(numberRow: Boolean, field: FieldKind = FieldKind.TEXT): List<List<Key>> {
        val rows = mutableListOf<List<Key>>()
        if (numberRow) rows.add(chars("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"))
        rows.add("qwertyuiop".map { letter(it) })
        rows.add("asdfghjkl".map { letter(it) })
        rows.add(listOf(shift) + "zxcvbnm".map { letter(it) } + backspace)
        rows.add(bottomRow(Key("?123", KeyType.SYMBOLS, weight = 1.5f), field))
        return rows
    }

    fun symbols(page: Int, field: FieldKind = FieldKind.TEXT): List<List<Key>> {
        val (first, second, third) = when (page) {
            0 -> Triple(
                chars("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                chars("@", "#", "Rp", "_", "&", "-", "+", "(", ")", "/"),
                chars("*", "\"", "'", ":", ";", "!", "?")
            )
            1 -> Triple(
                chars("~", "`", "|", "•", "√", "π", "÷", "×", "=", "%"),
                chars("£", "¢", "€", "¥", "$", "^", "°", "{", "}", "\\"),
                chars("<", ">", "[", "]", "§", "¶", "∆")
            )
            else -> Triple(
                chars("←", "↑", "↓", "→", "½", "¼", "¾", "²", "³", "±"),
                chars("©", "®", "™", "✓", "✗", "★", "☆", "♡", "♥", "∞"),
                chars("«", "»", "“", "”", "…", "≈", "≠")
            )
        }
        val pageKey = Key("${page + 1}/$SYMBOL_PAGES ▸", KeyType.SYMBOL_PAGE, weight = 1.5f)
        return listOf(
            first,
            second,
            listOf(pageKey) + third + backspace,
            bottomRow(Key("ABC", KeyType.LETTERS, weight = 1.5f), field)
        )
    }

    fun numeric(phone: Boolean): List<List<Key>> {
        val abc = Key("ABC", KeyType.LETTERS)
        val enter = Key("↵", KeyType.ENTER)
        return listOf(
            chars("1", "2", "3") + Key("-", alternates = listOf("+", "/", ":")),
            chars("4", "5", "6") + Key("␣", KeyType.SPACE, output = " "),
            chars("7", "8", "9") + Key("⌫", KeyType.BACKSPACE),
            if (phone) listOf(abc, Key("*", alternates = listOf("+")), Key("0", alternates = listOf("+")), Key("#"), enter)
            else listOf(abc, Key(","), Key("0"), Key("."), enter)
        )
    }
}
