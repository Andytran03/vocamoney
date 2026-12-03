package com.vocamoney.feature.voice

/** Release builds have no speech simulator: only the real recognizer and the typed sentence. */
object SpeechInputFactory {
    fun debugSimulator(): SpeechInput? = null
}
