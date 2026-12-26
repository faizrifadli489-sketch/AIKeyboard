package com.fallz.aikeyboard.ai

import com.fallz.aikeyboard.core.ChatMessage
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

sealed class AiResult {
    data class Ok(val text: String) : AiResult()
    data class Error(val message: String) : AiResult()
}

/** Klien untuk endpoint bergaya OpenAI (/chat/completions), default-nya Kiosapi. Panggil di luar main thread. */
class AiClient(private val baseUrl: String, private val apiKey: String, private val model: String) {

    fun chat(messages: List<ChatMessage>): AiResult {
        if (apiKey.isBlank()) return AiResult.Error("API key belum diisi")
        if (!baseUrl.startsWith("https://")) return AiResult.Error("Base URL harus diawali https://")

        var conn: HttpURLConnection? = null
        return try {
            val url = URL(baseUrl.trimEnd('/') + "/chat/completions")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                // Jangan ikut redirect supaya API key tidak terkirim ke alamat lain.
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $apiKey")
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 45_000
            }

            val array = JSONArray()
            messages.forEach { array.put(JSONObject().put("role", it.role).put("content", it.content)) }
            val body = JSONObject().put("model", model).put("messages", array)
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            if (code != 200) return AiResult.Error(describe(code))

            val response = conn.inputStream.bufferedReader().use { it.readText() }
            val message = JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            val text = if (message.isNull("content")) "" else message.getString("content").trim()
            if (text.isEmpty()) AiResult.Error("AI membalas kosong") else AiResult.Ok(text)
        } catch (e: SocketTimeoutException) {
            AiResult.Error("AI kelamaan jawab, coba lagi")
        } catch (e: IOException) {
            AiResult.Error("Nggak bisa konek, cek internet")
        } catch (e: Exception) {
            AiResult.Error("Jawaban AI tidak dikenali")
        } finally {
            conn?.disconnect()
        }
    }

    private fun describe(code: Int): String = when (code) {
        400 -> "Permintaan ditolak (400), cek nama model"
        401, 403 -> "API key ditolak ($code)"
        402 -> "Saldo/kuota API habis (402)"
        404 -> "URL atau model tidak ketemu (404)"
        413 -> "Teksnya kepanjangan (413)"
        429 -> "Kena limit, tunggu sebentar (429)"
        in 500..599 -> "Server AI lagi bermasalah ($code)"
        else -> "Gagal konek AI ($code)"
    }
}
