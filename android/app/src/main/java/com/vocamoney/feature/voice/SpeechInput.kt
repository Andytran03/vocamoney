package com.vocamoney.feature.voice

/**
 * Where a spoken sentence comes from. Slice L1 ships only a simulated input in debug builds;
 * the real Android SpeechRecognizer (vi-VN) with the microphone permission arrives in L3.
 * Raw audio is never stored (VOI-10).
 */
interface SpeechInput {
    /** Stored on the voice session as the recognizer provider. */
    val providerName: String

    /** True for the debug-only simulation, so the screen can label it honestly. */
    val isSimulated: Boolean

    suspend fun listen(): SpeechResult
}

sealed interface SpeechResult {
    data class Transcript(val text: String) : SpeechResult

    data class Failed(val code: String) : SpeechResult
}
