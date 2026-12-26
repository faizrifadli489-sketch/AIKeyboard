package com.fallz.aikeyboard.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Dikte suara memakai pengenal suara bawaan HP. Panggil hanya dari main thread. */
class VoiceInput(private val context: Context) {

    interface Callback {
        fun onPartial(text: String)
        fun onResult(text: String)
        fun onError(message: String)
    }

    private var recognizer: SpeechRecognizer? = null

    val isListening: Boolean get() = recognizer != null

    fun start(language: String, callback: Callback) {
        cancel()
        val engine = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = engine
        engine.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onPartialResults(partialResults: Bundle?) {
                if (recognizer !== engine) return
                first(partialResults)?.let { callback.onPartial(it) }
            }

            override fun onResults(results: Bundle?) {
                if (recognizer !== engine) return
                val text = first(results)
                cancel()
                if (text != null) callback.onResult(text) else callback.onError("Suaranya tidak tertangkap")
            }

            override fun onError(error: Int) {
                if (recognizer !== engine) return
                cancel()
                callback.onError(describe(error))
            }
        })
        engine.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        )
    }

    /** Berhenti merekam; hasilnya tetap dikirim lewat callback. */
    fun finish() {
        recognizer?.stopListening()
    }

    fun cancel() {
        recognizer?.let {
            recognizer = null
            it.destroy()
        }
    }

    private fun first(bundle: Bundle?): String? =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

    private fun describe(error: Int) = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Suaranya tidak tertangkap"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice butuh internet"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Izin mikrofon belum diberikan"
        SpeechRecognizer.ERROR_AUDIO -> "Mikrofon tidak bisa dipakai"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Pengenal suara lagi sibuk"
        else -> "Voice gagal ($error)"
    }
}
