package com.vocamoney.feature.voice

import kotlinx.coroutines.delay

/**
 * DEBUG ONLY. Pretends to hear the next sample sentence (from fixtures/utterances_vi.json) on
 * each tap. It lives in the debug source set, so a release build cannot contain it.
 */
class SimulatedSpeechInput(
    private val samples: List<String> = SAMPLES,
    private val listeningMillis: Long = 700L,
) : SpeechInput {
    private var next = 0

    override val providerName: String = PROVIDER
    override val isSimulated: Boolean = true

    override suspend fun listen(): SpeechResult {
        delay(listeningMillis)
        val text = samples[next % samples.size]
        next++
        return SpeechResult.Transcript(text)
    }

    companion object {
        const val PROVIDER = "simulated-debug"

        val SAMPLES = listOf(
            "Mua cà phê 35k",
            "Mua rau 30k và thịt 90k",
            "Đổ xăng năm mươi nghìn tiền mặt",
            "Nhận lương 15 triệu",
            "Mua cà phê",
            "Hôm nay tiêu kha khá",
        )
    }
}
