package io.github.lv0rd.tinreader.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Accent colors. DYNAMIC uses Material You colors from the wallpaper. */
enum class Accent(val label: String, val argb: Long) {
    DYNAMIC("Wallpaper", 0),
    OCEAN("Ocean", 0xFF2F6FED),
    FOREST("Forest", 0xFF2E7D4F),
    SUNSET("Sunset", 0xFFE0662B),
    ROSE("Rose", 0xFFC2185B),
    VIOLET("Violet", 0xFF7B4FD6),
    SLATE("Slate", 0xFF4A6178),
}

data class AppThemeSettings(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    /** Pure black backgrounds in dark mode: saves battery and looks great on OLED screens. */
    val amoled: Boolean = false,
    val accent: Accent = Accent.DYNAMIC,
)

class AppThemeStore(context: Context) {
    private val sp = context.getSharedPreferences("app_theme", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppThemeSettings> = _settings.asStateFlow()

    fun update(s: AppThemeSettings) {
        _settings.value = s
        sp.edit()
            .putString("mode", s.mode.name)
            .putBoolean("amoled", s.amoled)
            .putString("accent", s.accent.name)
            .apply()
    }

    private fun load() = AppThemeSettings(
        mode = runCatching { ThemeMode.valueOf(sp.getString("mode", null)!!) }.getOrDefault(ThemeMode.SYSTEM),
        amoled = sp.getBoolean("amoled", false),
        accent = runCatching { Accent.valueOf(sp.getString("accent", null)!!) }.getOrDefault(Accent.DYNAMIC),
    )
}
