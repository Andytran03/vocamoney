package com.vocamoney.feature.voice

/**
 * Debug builds add a simulator next to the real microphone, so the flow can be tried on an
 * emulator without a Vietnamese recognizer. Release builds return null here.
 */
object SpeechInputFactory {
    fun debugSimulator(): SpeechInput? = SimulatedSpeechInput()
}
