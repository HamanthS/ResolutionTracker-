package com.stride.resolutiontracker.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

class PrefsManager(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var monthlyGoal: Int
        get() = prefs.getInt(KEY_MONTHLY_GOAL, 1500).coerceAtLeast(50)
        set(value) = prefs.edit().putInt(KEY_MONTHLY_GOAL, value.coerceAtLeast(50)).apply()

    var themeMode: Int
        get() = prefs.getInt(KEY_THEME_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        set(value) = prefs.edit().putInt(KEY_THEME_MODE, value).apply()

    var isSeeded: Boolean
        get() = prefs.getBoolean(KEY_SEEDED, false)
        set(value) = prefs.edit().putBoolean(KEY_SEEDED, value).apply()

    var userName: String
        get() = prefs.getString(KEY_USER_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_USER_NAME, value.trim()).apply()

    companion object {
        private const val PREFS_NAME = "stride_prefs"
        private const val KEY_MONTHLY_GOAL = "monthly_goal"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_SEEDED = "seeded_v1"
        private const val KEY_USER_NAME = "user_name"
    }
}
