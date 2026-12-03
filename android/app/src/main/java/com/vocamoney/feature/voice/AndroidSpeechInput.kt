package com.vocamoney.feature.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Real recognition with the platform SpeechRecognizer in Vietnamese (slice L3). Only the text
 * comes back; the app never records or stores audio itself (VOI-10). Whether recognition works
 * offline depends on the device, so the app never promises it (PRD UF-07).
 */
class AndroidSpeechInput(private val context: Context) : SpeechInput {

    override val providerName: String = PROVIDER
    override val isSimulated: Boolean = false

    override suspend fun listen(): SpeechResult = withContext<SpeechResult>(Dispatchers.Main) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            return@withContext SpeechResult.Failed(SpeechErrorCode.UNAVAILABLE)
        }
        suspendCancellableCoroutine<SpeechResult> { continuation ->
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            var finished = false

            fun finish(result: SpeechResult) {
                if (finished) return
                finished = true
                recognizer.destroy()
                if (continuation.isActive) continuation.resume(result)
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    finish(if (text.isNullOrBlank()) SpeechResult.Failed(SpeechErrorCode.NO_SPEECH) else SpeechResult.Transcript(text))
                }

                override fun onError(error: Int) = finish(SpeechResult.Failed(SpeechErrorCode.fromPlatform(error)))

                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            continuation.invokeOnCancellation {
                Handler(Looper.getMainLooper()).post {
                    if (!finished) {
                        finished = true
                        recognizer.cancel()
                        recognizer.destroy()
                    }
                }
            }

            recognizer.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                },
            )
        }
    }

    companion object {
        const val PROVIDER = "android-speech"
        const val LANGUAGE = "vi-VN"
    }
}

/** Recognition failures the voice screen can explain and recover from (PRD §5 error states). */
object SpeechErrorCode {
    const val PERMISSION = "PERMISSION"
    const val NO_SPEECH = "NO_SPEECH"
    const val UNAVAILABLE = "UNAVAILABLE"
    const val BUSY = "BUSY"
    const val ERROR = "ERROR"

    fun fromPlatform(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> PERMISSION
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH -> NO_SPEECH
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER,
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
        -> UNAVAILABLE
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> BUSY
        else -> ERROR
    }
}
