package com.fallz.aikeyboard.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextOpsTest {

    @Test
    fun `hapus satu karakter termasuk emoji gabungan`() {
        assertEquals(0, TextOps.lastGraphemeLength(""))
        assertEquals(1, TextOps.lastGraphemeLength("ab"))
        assertEquals(2, TextOps.lastGraphemeLength("a😀"))
        assertEquals("👍🏽".length, TextOps.lastGraphemeLength("ok👍🏽"))
        assertEquals("❤️".length, TextOps.lastGraphemeLength("x❤️"))
        assertEquals("👨‍👩‍👧".length, TextOps.lastGraphemeLength("hai 👨‍👩‍👧"))
        assertEquals("🇮🇩".length, TextOps.lastGraphemeLength("🇲🇾🇮🇩"))
        assertEquals("1️⃣".length, TextOps.lastGraphemeLength("no 1️⃣"))
        assertEquals(2, TextOps.lastGraphemeLength("a\r\n"))
    }

    @Test
    fun `kata sekarang dan sebelumnya`() {
        assertEquals("sel", TextOps.currentWord("halo sel"))
        assertEquals("", TextOps.currentWord("halo "))
        assertEquals("hati-hati", TextOps.currentWord("ya hati-hati"))
        assertEquals("", TextOps.currentWord("harga 2rb"))
        assertEquals("terima", TextOps.previousWord("terima kas"))
        assertEquals("terima", TextOps.previousWord("terima "))
        assertNull(TextOps.previousWord("sudah. Lalu"))
        assertNull(TextOps.previousWord("halo"))
    }

    @Test
    fun `hapus per kata`() {
        assertEquals(4, TextOps.lastWordDeleteLength("apa kaba"))
        assertEquals(6, TextOps.lastWordDeleteLength("apa kabar "))
        assertEquals(1, TextOps.lastWordDeleteLength("apa?"))
        assertEquals(2, TextOps.lastWordDeleteLength("hai 😀"))
    }

    @Test
    fun `dua spasi jadi titik hanya setelah kata`() {
        assertTrue(TextOps.shouldDoubleSpacePeriod("halo "))
        assertFalse(TextOps.shouldDoubleSpacePeriod("halo. "))
        assertFalse(TextOps.shouldDoubleSpacePeriod("halo  "))
        assertFalse(TextOps.shouldDoubleSpacePeriod("halo"))
    }

    @Test
    fun `huruf besar kecil dan spasi dipertahankan`() {
        assertEquals("Selamat", TextOps.matchCase("selamat", "Sel"))
        assertEquals("SELAMAT", TextOps.matchCase("selamat", "SEL"))
        assertEquals("selamat", TextOps.matchCase("selamat", "sel"))
        assertEquals("  Halo.\n", TextOps.preserveWhitespace("  halo\n", "Halo."))
    }

    @Test
    fun `ekor teks dipotong di batas kata`() {
        assertEquals("abc", TextOps.takeTail("abc", 10))
        assertEquals("tiga empat", TextOps.takeTail("satu dua tiga empat", 12))
        assertEquals("Dua tiga empat.", TextOps.takeTail("Kalimat yang pertama. Dua tiga empat.", 20))
    }
}
