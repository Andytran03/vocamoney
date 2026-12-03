package com.vocamoney.data.bank

import android.content.Context

/** Which bank sources the user turned on. Everything is off until the user turns it on (BNK-01). */
class BankPrefs(context: Context) : BankSourcePrefs {
    private val prefs = context.getSharedPreferences("bank_sources", Context.MODE_PRIVATE)

    override val enabledSources: Set<String>
        get() = prefs.getStringSet(KEY_ENABLED, emptySet()).orEmpty().toSet()

    fun setEnabled(sourceId: String, enabled: Boolean) {
        val next = if (enabled) enabledSources + sourceId else enabledSources - sourceId
        prefs.edit().putStringSet(KEY_ENABLED, next).apply()
    }

    private companion object {
        const val KEY_ENABLED = "enabled_v1"
    }
}
