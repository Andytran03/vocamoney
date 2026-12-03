package com.vocamoney.feature.voice

/**
 * Release builds have no speech input until the real recognizer ships (L3). The mic stays
 * disabled and the typed sentence works (VOI-07).
 */
object SpeechInputFactory {
    fun create(): SpeechInput? = null
}
