package com.vocamoney.feature.voice

import android.speech.SpeechRecognizer
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechErrorCodeTest {
    @Test fun platformErrorsMapToRecoverableCodes() {
        assertEquals(SpeechErrorCode.PERMISSION, SpeechErrorCode.fromPlatform(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertEquals(SpeechErrorCode.NO_SPEECH, SpeechErrorCode.fromPlatform(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals(SpeechErrorCode.NO_SPEECH, SpeechErrorCode.fromPlatform(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertEquals(SpeechErrorCode.UNAVAILABLE, SpeechErrorCode.fromPlatform(SpeechRecognizer.ERROR_NETWORK))
        assertEquals(SpeechErrorCode.UNAVAILABLE, SpeechErrorCode.fromPlatform(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE))
        assertEquals(SpeechErrorCode.BUSY, SpeechErrorCode.fromPlatform(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertEquals(SpeechErrorCode.ERROR, SpeechErrorCode.fromPlatform(SpeechRecognizer.ERROR_CLIENT))
    }
}
