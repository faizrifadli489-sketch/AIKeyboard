package com.fallz.aikeyboard.ui

import android.content.res.Configuration
import android.content.res.Resources

data class Theme(
    val id: String,
    val name: String,
    val background: Int,
    val surface: Int,
    val key: Int,
    val keySpecial: Int,
    val keyPressed: Int,
    val accent: Int,
    val onAccent: Int,
    val text: Int,
    val textDim: Int
)

object Themes {
    private fun c(rgb: Long) = (0xFF000000L or rgb).toInt()

    private val dark = Theme(
        "gelap", "Gelap", c(0x101012), c(0x1C1C1E), c(0x2C2C2E), c(0x1F1F22), c(0x4A4A4D),
        c(0x3B5BFE), c(0xFFFFFF), c(0xFFFFFF), c(0x9A9A9F)
    )
    private val light = Theme(
        "terang", "Terang", c(0xE8EAED), c(0xF6F7F9), c(0xFFFFFF), c(0xCFD3DA), c(0xB6BCC6),
        c(0x2F55E8), c(0xFFFFFF), c(0x1B1C1F), c(0x5F6368)
    )
    private val amoled = Theme(
        "amoled", "Hitam AMOLED", c(0x000000), c(0x0B0B0C), c(0x18181A), c(0x101012), c(0x3A3A3D),
        c(0x3B5BFE), c(0xFFFFFF), c(0xF2F2F2), c(0x8A8A8F)
    )
    private val ocean = Theme(
        "laut", "Biru Laut", c(0x0B1622), c(0x12202F), c(0x1C3045), c(0x152537), c(0x2E4A68),
        c(0x14A8A0), c(0x00201E), c(0xEAF4FF), c(0x8CA6C0)
    )

    /** id -> nama, termasuk pilihan "ikuti sistem". */
    val choices: List<Pair<String, String>> =
        listOf(dark, light, amoled, ocean).map { it.id to it.name } + ("sistem" to "Ikuti sistem")

    fun resolve(id: String, resources: Resources): Theme = when (id) {
        "terang" -> light
        "amoled" -> amoled
        "laut" -> ocean
        "sistem" -> {
            val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            if (night == Configuration.UI_MODE_NIGHT_YES) dark else light
        }
        else -> dark
    }
}
