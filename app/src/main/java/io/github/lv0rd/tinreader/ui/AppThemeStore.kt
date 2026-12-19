package io.github.lv0rd.tinreader.ui

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(private val res: Int) {
    SYSTEM(R.string.theme_system), LIGHT(R.string.theme_light), DARK(R.string.theme_dark);
    val label: String get() = tr(res)
}

/** Accent colors. DYNAMIC uses Material You colors from the wallpaper. */
enum class Accent(private val res: Int, val argb: Long) {
    DYNAMIC(R.string.accent_wallpaper, 0),
    OCEAN(R.string.accent_ocean, 0xFF2F6FED),
    FOREST(R.string.accent_forest, 0xFF2E7D4F),
    SUNSET(R.string.accent_sunset, 0xFFE0662B),
    ROSE(R.string.accent_rose, 0xFFC2185B),
    VIOLET(R.string.accent_violet, 0xFF7B4FD6),
    SLATE(R.string.accent_slate, 0xFF4A6178);

    val label: String get() = tr(res)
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

    /** Re-reads the settings from storage (after restoring a backup). */
    fun reload() { _settings.value = load() }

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
