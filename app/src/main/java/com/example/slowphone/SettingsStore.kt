package com.example.slowphone

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs =
        context.getSharedPreferences("slowphone_settings", Context.MODE_PRIVATE)

    var targetPackages: Set<String>
        get() = prefs.getStringSet("target_packages", setOf("com.android.chrome"))
            ?: emptySet()
        set(value) = prefs.edit().putStringSet("target_packages", value.toSet()).apply()

    var limitSeconds: Int
        get() = prefs.getInt("limit_seconds", 30)
        set(value) = prefs.edit().putInt("limit_seconds", value).apply()

    var usageData: String
        get() = prefs.getString("usage_data", "") ?: ""
        set(value) = prefs.edit().putString("usage_data", value).apply()

    var usedSeconds: Int
        get() = prefs.getInt("used_seconds", 0)
        set(value) = prefs.edit().putInt("used_seconds", value).apply()

    var slowLevel: Int
        get() = prefs.getInt("slow_level_v2", 0)
        set(value) = prefs.edit().putInt("slow_level_v2", value).apply()

    var mode: Int
        get() = prefs.getInt("mode", 0)
        set(value) = prefs.edit().putInt("mode", value).apply()

    var timerMinutes: Int
        get() = prefs.getInt("timer_minutes", 60)
        set(value) = prefs.edit().putInt("timer_minutes", value).apply()

    var timerEndAt: Long
        get() = prefs.getLong("timer_end_at", 0L)
        set(value) = prefs.edit().putLong("timer_end_at", value).apply()

    var onboardingDone: Boolean
        get() = prefs.getBoolean("onboarding_done", false)
        set(value) = prefs.edit().putBoolean("onboarding_done", value).apply()
}