package io.github.rohandroid14.gloss.ui.theme

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Remembers whether the user chose dark mode or light mode. Dark mode is the default. */
class ThemePreference(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _darkMode = MutableStateFlow(prefs.getBoolean(KEY_DARK_MODE, true))
    val darkMode: StateFlow<Boolean> = _darkMode.asStateFlow()

    fun setDarkMode(dark: Boolean) {
        prefs.edit { putBoolean(KEY_DARK_MODE, dark) }
        _darkMode.value = dark
    }

    private companion object {
        const val PREFS_NAME = "appearance"
        const val KEY_DARK_MODE = "dark_mode"
    }
}
