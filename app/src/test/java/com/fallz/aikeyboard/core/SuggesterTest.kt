package com.fallz.aikeyboard.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggesterTest {

    private fun suggester() = Suggester(listOf("selamat", "selalu", "tahu", "tidak"), emptyMap())

    @Test
    fun `melengkapi awalan dan mengikuti huruf besar`() {
        assertEquals(listOf("selamat", "selalu"), suggester().suggest("sel", null))
        assertEquals(listOf("Selamat", "Selalu"), suggester().suggest("Sel", null))
    }

    @Test
    fun `mengoreksi salah ketik`() {
        assertEquals(listOf("tahu"), suggester().suggest("tahi", null))
        assertEquals(listOf("tahu"), suggester().suggest("tauh", null))
        assertTrue(suggester().suggest("tahu", null).isEmpty())
    }

    @Test
    fun `belajar kata baru dan kata berikutnya`() {
        val s = suggester()
        s.learn("mabar", "ayo")
        assertFalse(s.isKnown("mabar"))
        s.learn("mabar", "ayo")
        assertTrue(s.isKnown("mabar"))
        assertEquals(listOf("mabar"), s.suggest("mab", null))
        assertEquals(listOf("mabar"), s.suggest("", "ayo"))
    }

    @Test
    fun `data belajar bisa disimpan lalu dimuat lagi`() {
        val s = suggester()
        repeat(2) { s.learn("mabar", "ayo") }
        assertTrue(s.dirty)
        val copy = suggester()
        copy.load(s.export() + "baris rusak\nU\tx\tbukanangka\n")
        assertTrue(copy.isKnown("mabar"))
        assertEquals(listOf("mabar"), copy.suggest("", "ayo"))
        assertFalse(copy.dirty)
    }

    @Test
    fun `angka tidak dipelajari`() {
        val s = suggester()
        repeat(3) { s.learn("12345", null) }
        assertFalse(s.dirty)
    }

    @Test
    fun `singkatan muncul paling depan`() {
        val s = suggester()
        s.shortcuts = Suggester.parseShortcuts("rek = BCA 123\nsalah\n=kosong\ndua kata=x")
        assertEquals(mapOf("rek" to "BCA 123"), s.shortcuts)
        assertEquals("BCA 123", s.suggest("rek", null).first())
    }

    @Test
    fun `jarak edit satu`() {
        assertTrue(Suggester.isOneEdit("abc", "abd"))
        assertTrue(Suggester.isOneEdit("abc", "acb"))
        assertTrue(Suggester.isOneEdit("abc", "ab"))
        assertTrue(Suggester.isOneEdit("ac", "abc"))
        assertFalse(Suggester.isOneEdit("abc", "abc"))
        assertFalse(Suggester.isOneEdit("abc", "cba"))
    }
}
