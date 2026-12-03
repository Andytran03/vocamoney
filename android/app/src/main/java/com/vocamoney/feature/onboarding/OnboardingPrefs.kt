package com.vocamoney.feature.onboarding

import android.content.Context

/** Remembers that the intro was seen. Backups are off, so this stays on the device too. */
class OnboardingPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("onboarding", Context.MODE_PRIVATE)

    var done: Boolean
        get() = prefs.getBoolean(KEY_DONE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_DONE, value).apply()
        }

    private companion object {
        const val KEY_DONE = "done_v1"
    }
}
