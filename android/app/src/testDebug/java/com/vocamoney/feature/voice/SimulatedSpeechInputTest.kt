package com.vocamoney.feature.voice

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatedSpeechInputTest {
    @Test fun cyclesThroughSamplesAndSaysItIsSimulated() = runTest {
        val input = SimulatedSpeechInput(samples = listOf("A", "B"))
        assertTrue(input.isSimulated)
        assertEquals(SimulatedSpeechInput.PROVIDER, input.providerName)
        val heard = List(3) { (input.listen() as SpeechResult.Transcript).text }
        assertEquals(listOf("A", "B", "A"), heard)
    }

    @Test fun debugFactoryGivesTheSimulation() {
        assertTrue(SpeechInputFactory.debugSimulator() is SimulatedSpeechInput)
    }
}
