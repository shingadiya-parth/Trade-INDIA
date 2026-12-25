package com.example.scanner

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.data.VoiceGender
import com.example.data.VoiceLanguage
import java.util.Locale

sealed interface VoiceCommandAction {
    data object StartScanner : VoiceCommandAction
    data object StopScanner : VoiceCommandAction
    data object ScanChart : VoiceCommandAction
    data class SetTimeframeSeconds(val seconds: Int) : VoiceCommandAction
    data class SetExpirySeconds(val seconds: Int) : VoiceCommandAction
    data object ActivateEmaStrategy : VoiceCommandAction
    data object OpenStrategyBuilder : VoiceCommandAction
    data object ShowNextSignal : VoiceCommandAction
    data object ExplainSignal : VoiceCommandAction
    data object EnableVoiceAlerts : VoiceCommandAction
    data object ShowAnalysis : VoiceCommandAction
    data class CustomStrategyTranscript(val text: String) : VoiceCommandAction
}

class VoiceManager(private val context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var currentLanguage: VoiceLanguage = VoiceLanguage.ENGLISH
    private var currentGender: VoiceGender = VoiceGender.AUTO
    private var currentVolume: Float = 0.85f
    var alertsEnabled: Boolean = true

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (e: Exception) {
            Log.w("VoiceManager", "TTS initialization unavailable: ${e.message}")
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            applyLocaleAndVoice()
        }
    }

    fun configure(language: VoiceLanguage, gender: VoiceGender, volume: Float, enabled: Boolean) {
        currentLanguage = language
        currentGender = gender
        currentVolume = volume.coerceIn(0f, 1f)
        alertsEnabled = enabled
        if (ttsReady) applyLocaleAndVoice()
    }

    private fun applyLocaleAndVoice() {
        val engine = tts ?: return
        val locale = Locale.forLanguageTag(currentLanguage.code)
        engine.language = locale
        if (currentGender != VoiceGender.AUTO) {
            val wantFemale = currentGender == VoiceGender.FEMALE
            val matched = engine.voices?.firstOrNull { v ->
                v.locale.language == locale.language && (
                    if (wantFemale) v.name.contains("female", true) || v.name.contains("-f-", true) || v.name.contains("sfg", true)
                    else v.name.contains("male", true) && !v.name.contains("female", true)
                    )
            }
            if (matched != null) {
                engine.voice = matched
            }
        }
    }

    fun speakAlert(message: String, force: Boolean = false) {
        if (!force && !alertsEnabled) return
        if (!ttsReady) return
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, currentVolume)
        }
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, params, "ti_alert_${System.currentTimeMillis()}")
    }

    fun startListening(
        language: VoiceLanguage,
        onPartial: (String) -> Unit,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Speech recognition service is unavailable on this device. You can type your command below.")
            return
        }
        stopListening()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                        SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized. Please try again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                        else -> "Voice input stopped (code $error)."
                    }
                    onError(msg)
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull().orEmpty()
                    if (best.isNotBlank()) onResult(best) else onError("No transcript captured.")
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull().orEmpty()
                    if (best.isNotBlank()) onPartial(best)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.code)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        speechRecognizer?.startListening(intent)
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    fun release() {
        stopListening()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }

    companion object {
        fun parseCommand(raw: String): VoiceCommandAction {
            val text = raw.trim().lowercase(Locale.getDefault())
            return when {
                "start scanner" in text || "स्कैनर शुरू" in text || "સ્કેનર શરૂ" in text ->
                    VoiceCommandAction.StartScanner
                "stop scanner" in text || "स्कैनर बंद" in text || "સ્કેનર બંધ" in text ->
                    VoiceCommandAction.StopScanner
                "scan current" in text || "scan chart" in text || "चार्ट स्कैन" in text || "ચાર્ટ સ્કેન" in text ->
                    VoiceCommandAction.ScanChart
                "change expiry to one minute" in text || "expiry 1" in text || "expiry one" in text ->
                    VoiceCommandAction.SetExpirySeconds(60)
                "change expiry to five minute" in text || "expiry 5" in text ->
                    VoiceCommandAction.SetExpirySeconds(300)
                "one-minute strategy" in text || "1 minute strategy" in text || "1m strategy" in text ->
                    VoiceCommandAction.SetTimeframeSeconds(60)
                "five-minute strategy" in text || "5 minute" in text ->
                    VoiceCommandAction.SetTimeframeSeconds(300)
                "activate ema" in text || "use ema" in text ->
                    VoiceCommandAction.ActivateEmaStrategy
                "create my strategy" in text || "new strategy" in text ->
                    VoiceCommandAction.OpenStrategyBuilder
                "next signal" in text ->
                    VoiceCommandAction.ShowNextSignal
                "explain" in text ->
                    VoiceCommandAction.ExplainSignal
                "enable voice" in text || "voice alerts" in text ->
                    VoiceCommandAction.EnableVoiceAlerts
                "show analysis" in text || "live analysis" in text ->
                    VoiceCommandAction.ShowAnalysis
                else -> VoiceCommandAction.CustomStrategyTranscript(raw.trim())
            }
        }
    }
}
