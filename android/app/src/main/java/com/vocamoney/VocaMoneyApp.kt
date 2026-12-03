package com.vocamoney

import android.app.Application
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.data.challenge.ChallengeRepository
import com.vocamoney.data.saving.SavingRepository
import com.vocamoney.domain.parser.ParseContext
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

    /** Tích lũy (S1). Local dates use the app's display zone. */
    val savingRepository: SavingRepository by lazy { SavingRepository(database, java.time.ZoneId.of(ParseContext.DEFAULT_ZONE)) }

    /** Thử thách (S3). Enrolments snapshot this zone (Asia/Ho_Chi_Minh, no DST). */
    val challengeRepository: ChallengeRepository by lazy { ChallengeRepository(database, java.time.ZoneId.of(ParseContext.DEFAULT_ZONE)) }

    /** The platform recognizer in Vietnamese (L3). */
    val speechInput: SpeechInput by lazy { AndroidSpeechInput(this) }

    /** Debug builds only: speaks sample sentences without a microphone. Null in release. */
    val speechSimulator: SpeechInput? by lazy { SpeechInputFactory.debugSimulator() }
}
