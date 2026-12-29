package io.github.rohandroid14.gloss.widget

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class WidgetTextColor { BLACK, WHITE }

data class WidgetColorOption(val name: String, val argb: Int, val isDark: Boolean)

/** The app's dark and light mode palette colours offered for the home-screen widget. */
object WidgetPalette {
    val darkColors: List<WidgetColorOption> = listOf(
        WidgetColorOption("Dark Lilac", 0xFF46386B.toInt(), isDark = true),
        WidgetColorOption("Dark Pink", 0xFF52364F.toInt(), isDark = true),
        WidgetColorOption("Dark Green", 0xFF2E4A28.toInt(), isDark = true),
        WidgetColorOption("Dark Sky", 0xFF2F4A63.toInt(), isDark = true),
        WidgetColorOption("Dark Slate", 0xFF3E4550.toInt(), isDark = true),
        WidgetColorOption("Dark Beige", 0xFF4D453B.toInt(), isDark = true),
        WidgetColorOption("Dark Apricot", 0xFF664A2D.toInt(), isDark = true),
        WidgetColorOption("Dark Peach", 0xFF6B4339.toInt(), isDark = true),
        WidgetColorOption("Dark Charcoal", 0xFF171517.toInt(), isDark = true),
    )

    val lightColors: List<WidgetColorOption> = listOf(
        WidgetColorOption("Lilac", 0xFFDAC9FB.toInt(), isDark = false),
        WidgetColorOption("Pink", 0xFFF9E4F7.toInt(), isDark = false),
        WidgetColorOption("Green", 0xFFCBEAB6.toInt(), isDark = false),
        WidgetColorOption("Sky", 0xFFABCDEC.toInt(), isDark = false),
        WidgetColorOption("Slate", 0xFF89919C.toInt(), isDark = false),
        WidgetColorOption("Beige", 0xFFF5EEE4.toInt(), isDark = false),
        WidgetColorOption("Apricot", 0xFFE8B580.toInt(), isDark = false),
        WidgetColorOption("Peach", 0xFFF3B5A0.toInt(), isDark = false),
        WidgetColorOption("Cream", 0xFFFFFCF7.toInt(), isDark = false),
    )

    val allColors: List<WidgetColorOption> = darkColors + lightColors

    val validArgb: Set<Int> = allColors.mapTo(mutableSetOf()) { it.argb }

    fun isDarkBackground(argb: Int): Boolean = allColors.find { it.argb == argb }?.isDark ?: false
}

data class WidgetStyle(val backgroundArgb: Int? = null, val textColor: WidgetTextColor? = null)

/** Remembers the user's chosen widget background colour and text colour. */
class WidgetPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _style = MutableStateFlow(readStyle())
    val style: StateFlow<WidgetStyle> = _style.asStateFlow()

    fun setBackgroundColor(argb: Int) {
        require(argb in WidgetPalette.validArgb) { "Unsupported widget background color: 0x${argb.toUInt().toString(16)}" }
        prefs.edit { putInt(KEY_BG, argb) }
        _style.update { it.copy(backgroundArgb = argb) }
    }

    fun setTextColor(color: WidgetTextColor) {
        prefs.edit { putString(KEY_TEXT, color.name) }
        _style.update { it.copy(textColor = color) }
    }

    private fun readStyle(): WidgetStyle {
        val bg = if (prefs.contains(KEY_BG)) prefs.getInt(KEY_BG, 0).takeIf { it in WidgetPalette.validArgb } else null
        val text = prefs.getString(KEY_TEXT, null)?.let { raw -> WidgetTextColor.entries.find { it.name == raw } }
        return WidgetStyle(backgroundArgb = bg, textColor = text)
    }

    private companion object {
        const val PREFS_NAME = "widget_style"
        const val KEY_BG = "bg_argb"
        const val KEY_TEXT = "text_color"
    }
}
