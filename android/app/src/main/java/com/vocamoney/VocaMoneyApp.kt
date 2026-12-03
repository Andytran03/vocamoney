package com.vocamoney

import android.app.Application
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.domain.parser.IntentParser
import com.vocamoney.domain.parser.RuleBasedIntentParser
import com.vocamoney.feature.voice.AndroidSpeechInput
import com.vocamoney.feature.voice.SpeechInput
import com.vocamoney.feature.voice.SpeechInputFactory

/** Manual dependency container. A DI framework can replace it once there are enough bindings. */
class VocaMoneyApp : Application() {
    val database: VocaMoneyDatabase by lazy { VocaMoneyDatabase.build(this) }
    val ledgerRepository: LedgerRepository by lazy { LedgerRepository(database) }
    val parser: IntentParser by lazy { RuleBasedIntentParser() }

    /** The platform recognizer in Vietnamese (L3). */
    val speechInput: SpeechInput by lazy { AndroidSpeechInput(this) }

    /** Debug builds only: speaks sample sentences without a microphone. Null in release. */
    val speechSimulator: SpeechInput? by lazy { SpeechInputFactory.debugSimulator() }
}
