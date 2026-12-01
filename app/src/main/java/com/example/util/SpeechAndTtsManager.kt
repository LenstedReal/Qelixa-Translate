package com.example.util

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.domain.model.SupportedLanguages
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * TextToSpeech (Sesli Okuma - Satır Satır Senkronize Okuma destekli)
 * ve SpeechRecognizer (Mikrofonla Sesli Giriş) yöneticisi.
 */
class SpeechAndTtsManager(private val context: Context) {

    private var tts: TextToSpeech? = null
    @Volatile
    private var isTtsReady = false
    private var speechRecognizer: SpeechRecognizer? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _currentUtteranceId = MutableStateFlow<String?>(null)
    val currentUtteranceId: StateFlow<String?> = _currentUtteranceId.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialSpeechText = MutableStateFlow("")
    val partialSpeechText: StateFlow<String> = _partialSpeechText.asStateFlow()

    private val _speechError = MutableStateFlow<String?>(null)
    val speechError: StateFlow<String?> = _speechError.asStateFlow()

    private val utteranceDoneCallbacks = ConcurrentHashMap<String, (String) -> Unit>()

    init {
        initTts()
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                isTtsReady = (status == TextToSpeech.SUCCESS)
                if (isTtsReady) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                            _currentUtteranceId.value = utteranceId
                        }

                        override fun onDone(utteranceId: String?) {
                            completeUtterance(utteranceId)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            completeUtterance(utteranceId)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            completeUtterance(utteranceId)
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            completeUtterance(utteranceId)
                        }
                    })
                }
            }
        }
    }

    private fun completeUtterance(utteranceId: String?) {
        _isSpeaking.value = false
        _currentUtteranceId.value = null
        if (utteranceId != null) {
            utteranceDoneCallbacks.remove(utteranceId)?.invoke(utteranceId)
        }
    }

    fun speak(
        text: String,
        languageCode: String,
        speechRate: Float = 1.0f,
        utteranceId: String = "tts_single",
        onDone: ((String) -> Unit)? = null
    ) {
        if (text.isBlank()) {
            onDone?.invoke(utteranceId)
            return
        }
        if (onDone != null) {
            utteranceDoneCallbacks[utteranceId] = onDone
        }
        if (!isTtsReady || tts == null) {
            initTts()
        }
        val queued = runCatching {
            val localeTag = SupportedLanguages.findByCode(languageCode).localeTag
            val locale = Locale.forLanguageTag(localeTag)
            tts?.language = locale
            tts?.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))
            _isSpeaking.value = true
            _currentUtteranceId.value = utteranceId
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId) ?: TextToSpeech.ERROR
        }.getOrDefault(TextToSpeech.ERROR)

        if (queued != TextToSpeech.SUCCESS) {
            completeUtterance(utteranceId)
        }
    }

    fun stopSpeaking() {
        val pendingIds = utteranceDoneCallbacks.keys.toList()
        pendingIds.forEach { id ->
            utteranceDoneCallbacks.remove(id)?.invoke(id)
        }
        runCatching { tts?.stop() }
        _isSpeaking.value = false
        _currentUtteranceId.value = null
    }

    fun startListening(
        languageCode: String,
        onFinalResult: (String) -> Unit
    ) {
        _speechError.value = null
        _partialSpeechText.value = ""

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _speechError.value = "Bu cihazda doğrudan ses tanıma servisi bulunamadı. Lütfen sistem mikrofon penceresini kullanın."
            return
        }

        runCatching {
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                }

                override fun onBeginningOfSpeech() {
                    _isListening.value = true
                }

                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _isListening.value = false
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _speechError.value = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Konuşma algılanamadı. Lütfen tekrar deneyin."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofon izni gerekli."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Ses tanıma için ağ bağlantısı kurulamadı."
                        else -> "Ses tanıma tamamlanamadı (Kod: $error)."
                    }
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    if (best.isNotEmpty()) {
                        _partialSpeechText.value = best
                        onFinalResult(best)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        _partialSpeechText.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val localeTag = if (languageCode == "auto") {
                Locale.getDefault().toLanguageTag()
            } else {
                SupportedLanguages.findByCode(languageCode).localeTag
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            recognizer.startListening(intent)
        }.onFailure { e ->
            _isListening.value = false
            _speechError.value = "Ses tanıma başlatılamadı: ${e.localizedMessage}"
        }
    }

    fun stopListening() {
        runCatching { speechRecognizer?.stopListening() }
        _isListening.value = false
    }

    fun shutdown() {
        stopSpeaking()
        runCatching {
            tts?.shutdown()
            speechRecognizer?.destroy()
        }
    }
}
