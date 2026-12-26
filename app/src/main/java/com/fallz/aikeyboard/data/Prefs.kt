package com.fallz.aikeyboard.data

import android.content.Context
import android.content.SharedPreferences

class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("ai_keyboard_prefs", Context.MODE_PRIVATE)

    var apiKey: String
        get() = sp.getString("api_key", "").orEmpty().trim()
        set(v) = put("api_key", v)

    var baseUrl: String
        get() = sp.getString("base_url", null)?.trim().takeUnless { it.isNullOrEmpty() } ?: DEFAULT_BASE_URL
        set(v) = put("base_url", v)

    var model: String
        get() = sp.getString("model", null)?.trim().takeUnless { it.isNullOrEmpty() } ?: DEFAULT_MODEL
        set(v) = put("model", v)

    var customInstruction: String
        get() = sp.getString("custom_instruction", "").orEmpty()
        set(v) = put("custom_instruction", v)

    var shortcuts: String
        get() = sp.getString("shortcuts", "").orEmpty()
        set(v) = put("shortcuts", v)

    var theme: String
        get() = sp.getString("theme", "gelap") ?: "gelap"
        set(v) = put("theme", v)

    var voiceLanguage: String
        get() = sp.getString("voice_lang", "id-ID") ?: "id-ID"
        set(v) = put("voice_lang", v)

    var keyHeight: Int
        get() = sp.getInt("key_height", DEFAULT_KEY_HEIGHT).coerceIn(MIN_KEY_HEIGHT, MAX_KEY_HEIGHT)
        set(v) { sp.edit().putInt("key_height", v).apply() }

    var numberRow: Boolean
        get() = sp.getBoolean("number_row", false)
        set(v) = put("number_row", v)

    var keyPreview: Boolean
        get() = sp.getBoolean("key_preview", true)
        set(v) = put("key_preview", v)

    var haptic: Boolean
        get() = sp.getBoolean("haptic", true)
        set(v) = put("haptic", v)

    var sound: Boolean
        get() = sp.getBoolean("sound", false)
        set(v) = put("sound", v)

    var autoCap: Boolean
        get() = sp.getBoolean("auto_cap", true)
        set(v) = put("auto_cap", v)

    var doubleSpacePeriod: Boolean
        get() = sp.getBoolean("double_space_period", true)
        set(v) = put("double_space_period", v)

    var suggestions: Boolean
        get() = sp.getBoolean("suggestions", true)
        set(v) = put("suggestions", v)

    var learnWords: Boolean
        get() = sp.getBoolean("learn_words", true)
        set(v) = put("learn_words", v)

    var clipboardHistory: Boolean
        get() = sp.getBoolean("clipboard_enabled", true)
        set(v) = put("clipboard_enabled", v)

    var recentEmojis: List<String>
        get() = sp.getString("recent_emojis", "").orEmpty().split(' ').filter { it.isNotEmpty() }
        set(v) = put("recent_emojis", v.joinToString(" "))

    /** Penanda supaya keyboard tahu kamus hasil belajar dihapus dari halaman pengaturan. */
    var learnedClearedAt: Long
        get() = sp.getLong("learned_cleared_at", 0L)
        set(v) { sp.edit().putLong("learned_cleared_at", v).apply() }

    var clipHistoryJson: String
        get() = sp.getString("clip_history", "[]") ?: "[]"
        set(v) = put("clip_history", v)

    private fun put(key: String, value: String) { sp.edit().putString(key, value).apply() }
    private fun put(key: String, value: Boolean) { sp.edit().putBoolean(key, value).apply() }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.kiosapi.id/v1"
        const val DEFAULT_MODEL = "google/gemini-2.5-flash"
        const val DEFAULT_KEY_HEIGHT = 66
        const val MIN_KEY_HEIGHT = 44
        const val MAX_KEY_HEIGHT = 72
    }
}
