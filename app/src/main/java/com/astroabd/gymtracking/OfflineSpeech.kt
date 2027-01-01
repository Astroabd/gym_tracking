package com.astroabd.gymtracking

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.*
import androidx.annotation.RequiresApi

const val NO_SPEECH = "No set recognized. Try again or enter your set by touch."
const val UNAVAILABLE = "Offline speech is unavailable here. Enter your set by touch."
const val MIC_DENIED = "Microphone access is off. Allow it in Settings or enter a set by touch."

@RequiresApi(33)
class OfflineSpeech(
    private val context: Context,
    private val status: (String) -> Unit,
    private val failed: (String) -> Unit,
    private val onSilence: (() -> Unit)? = null,
    private val finalResult: (List<String>, Float?) -> Unit,
) : RecognitionListener {
    private var recognizer: SpeechRecognizer? = null

    private val handler = Handler(Looper.getMainLooper())
    private fun permitted(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun checkPermission() {
        if (recognizer == null) return
        if (!permitted()) onError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        else handler.postDelayed(::checkPermission, 250L)
    }

    fun start(limitSeconds: Int) {
        if (!permitted()) return failed(MIC_DENIED)
        try {
            checkSupport()
            if (recognizer != null) handler.postDelayed({
                if (recognizer != null) {
                    close()
                    failed("Listening timed out. Try again or enter your set by touch.")
                }
            }, limitSeconds * 1_000L)
        } catch (_: RuntimeException) {
            close()
            failed(if (permitted()) UNAVAILABLE else MIC_DENIED)
        }
    }

    private fun checkSupport() {
        val engine = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        recognizer = engine
        checkPermission()
        engine.setRecognitionListener(this)
        val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        status("Checking offline English…")
        engine.checkRecognitionSupport(request, context.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                if (recognizer !== engine) return
                val english = support.installedOnDeviceLanguages.firstOrNull {
                    it.substringBefore('-').equals("en", ignoreCase = true)
                }
                if (english == null) {
                    onError(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
                    return
                }
                request.putExtra(RecognizerIntent.EXTRA_LANGUAGE, english)
                status("Starting microphone…")
                try {
                    if (permitted()) engine.startListening(request)
                    else onError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
                } catch (_: RuntimeException) {
                    onError(SpeechRecognizer.ERROR_CLIENT)
                }
            }
            override fun onError(error: Int) = this@OfflineSpeech.onError(error)
        })
    }

    fun close() {
        val engine = recognizer ?: return
        recognizer = null
        handler.removeCallbacksAndMessages(null)
        runCatching { engine.cancel() }
        runCatching { engine.destroy() }
    }

    override fun onReadyForSpeech(params: Bundle?) {
        if (recognizer != null) status("Listening…")
    }

    override fun onResults(results: Bundle?) {
        if (recognizer == null) return
        close()
        if (!permitted()) return failed(MIC_DENIED)
        val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val score = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)?.firstOrNull()
        finalResult(words, score)
    }

    override fun onError(error: Int) {
        if (recognizer == null) return
        close()
        if (onSilence != null && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
            onSilence.invoke()
            return
        }
        val hint = when (error) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> MIC_DENIED
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                "Install an offline English speech model in Settings or enter a set by touch."
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                NO_SPEECH
            else -> UNAVAILABLE
        }
        failed(hint)
    }

    override fun onPartialResults(partialResults: Bundle?) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onEndOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit
}
