package com.vocamoney.feature.voice

/** Debug builds simulate speech so the whole flow can be tried before the real recognizer (L3). */
object SpeechInputFactory {
    fun create(): SpeechInput? = SimulatedSpeechInput()
}
