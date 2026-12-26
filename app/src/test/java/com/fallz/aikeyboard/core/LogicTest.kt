package com.fallz.aikeyboard.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {

    @Test
    fun `hasil AI dibersihkan tanpa merusak kutipan asli`() {
        assertEquals("Halo.", AiPrompts.cleanOutput("\"Halo.\"", "halo"))
        assertEquals("\"Halo.\"", AiPrompts.cleanOutput("\"Halo.\"", "\"halo\""))
        assertEquals("Halo.", AiPrompts.cleanOutput("```\nHalo.\n```", "halo"))
        assertEquals("Halo.", AiPrompts.cleanOutput("<teks>\nHalo.\n</teks>", "halo"))
        assertEquals("Dia bilang \"ya\".", AiPrompts.cleanOutput("Dia bilang \"ya\".", "dia bilang ya"))
        assertEquals("\"Ya\" atau \"tidak\"", AiPrompts.cleanOutput("\"Ya\" atau \"tidak\"", "ya atau tidak"))
    }

    @Test
    fun `saran balasan diurai per baris`() {
        assertEquals(
            listOf("Siap, bisa.", "Jam berapa?", "Maaf belum bisa."),
            AiPrompts.parseReplies("1. Siap, bisa.\n\n- \"Jam berapa?\"\n3) Maaf belum bisa.\nekstra")
        )
    }

    @Test
    fun `riwayat chat dimulai dari giliran pengguna`() {
        val history = (1..6).flatMap {
            listOf(ChatMessage("user", "q$it"), ChatMessage("assistant", "a$it"))
        } + ChatMessage("user", "q7")
        val sent = AiPrompts.chat(history, maxTurns = 4)
        assertEquals("system", sent[0].role)
        assertEquals("user", sent[1].role)
        assertEquals("q7", sent.last().content)
    }

    @Test
    fun `klip yang dipin tidak terbuang`() {
        var list = ClipHistory.add(emptyList(), "penting")
        list = ClipHistory.togglePin(list, "penting")
        for (i in 1..50) list = ClipHistory.add(list, "item $i")
        assertEquals(ClipHistory.MAX_UNPINNED + 1, list.size)
        assertEquals("penting", list.first().text)
        assertEquals("item 50", list[1].text)
        assertEquals(list, ClipHistory.add(list, "penting"))
        assertEquals(listOf("penting"), ClipHistory.clearUnpinned(list).map { it.text })
    }

    @Test
    fun `semua huruf dan angka ada di layout`() {
        val letters = Layouts.letters(numberRow = true).flatten()
            .filter { it.type == KeyType.CHAR }.map { it.label }
        (('a'..'z') + ('0'..'9')).forEach { assertTrue("hilang: $it", it.toString() in letters) }
        assertFalse(Layouts.letters(numberRow = false).flatten().any { it.label == "1" })
    }

    @Test
    fun `setiap layout punya jalan keluar`() {
        val layouts = (0 until Layouts.SYMBOL_PAGES).map { Layouts.symbols(it) } +
            listOf(Layouts.numeric(false), Layouts.numeric(true))
        layouts.forEach { rows ->
            val types = rows.flatten().map { it.type }
            assertTrue(KeyType.LETTERS in types)
            assertTrue(KeyType.ENTER in types)
            assertTrue(KeyType.BACKSPACE in types)
        }
    }

    @Test
    fun `tiap kategori emoji terisi`() {
        EmojiData.categories.forEach { assertTrue(it.name, it.emojis.size >= 20) }
    }
}
