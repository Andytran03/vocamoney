package com.vocamoney.domain.bank

import java.security.MessageDigest

/** Routes a notification to the one adapter allowed to read it, and fingerprints the result. */
object BankIngest {
    fun route(notification: RawBankNotification, adapters: List<BankNotificationAdapter>, enabledSources: Set<String>): BankParse {
        val adapter = adapters.firstOrNull { notification.packageName in it.packages }
            ?: return BankParse.Ignored(IgnoreReason.NOT_ALLOWLISTED)
        if (adapter.sourceId !in enabledSources) return BankParse.Ignored(IgnoreReason.SOURCE_OFF)
        return adapter.parse(notification)
    }

    /**
     * The same transaction reported twice gives the same fingerprint (BNK-05). With a bank
     * reference that is enough; without one, amount, direction, time and counterparty must all
     * agree, so two real payments of the same amount at different times stay apart (TC-17).
     */
    fun fingerprint(tx: BankParse.Transaction, postedAtUtc: Long): String {
        val key = if (tx.reference != null) {
            "${tx.sourceId}|ref|${tx.reference}"
        } else {
            "${tx.sourceId}|${tx.direction}|${tx.amountDong}|${tx.occurredAtUtc ?: "posted:$postedAtUtc"}|${tx.counterparty.orEmpty().lowercase()}"
        }
        return sha256(key)
    }

    /** A short key for one delivered notification, so a repost is skipped before parsing. */
    fun notificationKey(notification: RawBankNotification): String =
        sha256("${notification.packageName}|${notification.postedAtUtc}|${notification.text}")

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
