package com.vocamoney

import android.app.Application
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.domain.parser.IntentParser
import com.vocamoney.domain.parser.RuleBasedIntentParser
import com.vocamoney.feature.voice.SpeechInput
import com.vocamoney.feature.voice.SpeechInputFactory

/** Manual dependency container. A DI framework can replace it once there are enough bindings. */
class VocaMoneyApp : Application() {
    val database: VocaMoneyDatabase by lazy { VocaMoneyDatabase.build(this) }
    val ledgerRepository: LedgerRepository by lazy { LedgerRepository(database) }
    val parser: IntentParser by lazy { RuleBasedIntentParser() }

    /** Simulated in debug builds, null in release until the real recognizer (L3). */
    val speechInput: SpeechInput? by lazy { SpeechInputFactory.create() }
}
