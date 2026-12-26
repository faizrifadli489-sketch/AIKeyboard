package com.fallz.aikeyboard.data

import android.content.Context
import com.fallz.aikeyboard.core.Clip
import com.fallz.aikeyboard.core.ClipHistory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ClipStore(private val prefs: Prefs) {

    fun load(): List<Clip> = try {
        val arr = JSONArray(prefs.clipHistoryJson)
        (0 until arr.length()).mapNotNull { i ->
            when (val item = arr.get(i)) {
                is JSONObject -> Clip(item.getString("t"), item.optBoolean("p"))
                is String -> Clip(item) // format versi 1
                else -> null
            }
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(list: List<Clip>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("t", it.text).put("p", it.pinned)) }
        prefs.clipHistoryJson = arr.toString()
    }

    fun update(change: (List<Clip>) -> List<Clip>) = save(ClipHistory.normalize(change(load())))
}

/** Kata yang dipelajari disimpan sebagai berkas di ruang privat aplikasi. */
class LearnedWordsStore(context: Context) {
    private val file = File(context.filesDir, "learned.tsv")

    fun read(): String = try {
        if (file.exists()) file.readText() else ""
    } catch (e: Exception) {
        ""
    }

    fun write(data: String) {
        try {
            file.writeText(data)
        } catch (e: Exception) {
            // Gagal menyimpan kamus belajar tidak boleh bikin keyboard crash.
        }
    }

    fun clear() {
        file.delete()
    }
}
