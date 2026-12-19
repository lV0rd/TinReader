package io.github.lv0rd.tinreader.reader

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Color
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme

enum class ReaderTheme(val label: String, val background: Long, val foreground: Long) {
    LIGHT("Light", 0xFFFFFFFF, 0xFF121212),
    SEPIA("Sepia", 0xFFFAF4E8, 0xFF5B4636),
    DARK("Dark", 0xFF1E1E1E, 0xFFDDDDDD),
    BLACK("Black", 0xFF000000, 0xFFC8C8C8),
}

/** Font choices; null css = the book's own font. */
enum class ReaderFont(val label: String, val css: String?) {
    ORIGINAL("Original", null),
    SERIF("Serif", "serif"),
    SANS("Sans", "sans-serif"),
    MONO("Mono", "monospace"),
}

data class ReaderSettings(
    val theme: ReaderTheme = ReaderTheme.LIGHT,
    val font: ReaderFont = ReaderFont.ORIGINAL,
    val fontSize: Double = 1.0,
    val lineHeight: Double = 1.5,
    val pageMargins: Double = 1.0,
    val justify: Boolean = true,
    /** Keep the book's own styles (layout, spacing). Turn off for full control. */
    val publisherStyles: Boolean = true,
    val scroll: Boolean = false,
    val volumeKeys: Boolean = true,
    val keepScreenOn: Boolean = true,
    /** Slim line at the bottom while reading: chapter, pages left, percent. */
    val footer: Boolean = true,
) {
    fun toEpubPreferences() = EpubPreferences(
        theme = when (theme) {
            ReaderTheme.LIGHT -> Theme.LIGHT
            ReaderTheme.SEPIA -> Theme.SEPIA
            ReaderTheme.DARK, ReaderTheme.BLACK -> Theme.DARK
        },
        backgroundColor = Color(theme.background.toInt()),
        textColor = Color(theme.foreground.toInt()),
        fontFamily = font.css?.let { FontFamily(it) },
        fontSize = fontSize,
        lineHeight = lineHeight,
        pageMargins = pageMargins,
        textAlign = if (justify) TextAlign.JUSTIFY else TextAlign.START,
        publisherStyles = publisherStyles,
        scroll = scroll,
    )
}

class ReaderPrefsStore(context: Context) {
    private val sp = context.getSharedPreferences("reader_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

    fun update(s: ReaderSettings) {
        _settings.value = s
        sp.edit()
            .putString("theme", s.theme.name)
            .putString("font", s.font.name)
            .putFloat("fontSize", s.fontSize.toFloat())
            .putFloat("lineHeight", s.lineHeight.toFloat())
            .putFloat("pageMargins", s.pageMargins.toFloat())
            .putBoolean("justify", s.justify)
            .putBoolean("publisherStyles", s.publisherStyles)
            .putBoolean("scroll", s.scroll)
            .putBoolean("volumeKeys", s.volumeKeys)
            .putBoolean("keepScreenOn", s.keepScreenOn)
            .putBoolean("footer", s.footer)
            .apply()
    }

    /** Your reading speed in seconds per page, learned while you read (starts at about a minute). */
    var secondsPerPage: Double
        get() = sp.getFloat("secondsPerPage", 55f).toDouble()
        set(value) { sp.edit().putFloat("secondsPerPage", value.toFloat()).apply() }

    private fun load(): ReaderSettings {
        val d = ReaderSettings()
        return ReaderSettings(
            theme = runCatching { ReaderTheme.valueOf(sp.getString("theme", null)!!) }.getOrDefault(d.theme),
            font = runCatching { ReaderFont.valueOf(sp.getString("font", null)!!) }.getOrDefault(d.font),
            fontSize = sp.getFloat("fontSize", d.fontSize.toFloat()).toDouble(),
            lineHeight = sp.getFloat("lineHeight", d.lineHeight.toFloat()).toDouble(),
            pageMargins = sp.getFloat("pageMargins", d.pageMargins.toFloat()).toDouble(),
            justify = sp.getBoolean("justify", d.justify),
            publisherStyles = sp.getBoolean("publisherStyles", d.publisherStyles),
            scroll = sp.getBoolean("scroll", d.scroll),
            volumeKeys = sp.getBoolean("volumeKeys", d.volumeKeys),
            keepScreenOn = sp.getBoolean("keepScreenOn", d.keepScreenOn),
            footer = sp.getBoolean("footer", d.footer),
        )
    }
}
