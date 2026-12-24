package io.github.lv0rd.tinreader.reader

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Color
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme

/** A reading theme: page and text colors. Presets ship with the app; you can make your own. */
data class ReaderColors(
    val id: String,
    val name: String,
    val background: Long,
    val foreground: Long,
    /** Drawn over the page color; null = plain color. */
    val texture: PageTexture? = null,
) {
    val isDark: Boolean
        get() {
            val r = (background shr 16 and 0xFF) / 255.0
            val g = (background shr 8 and 0xFF) / 255.0
            val b = (background and 0xFF) / 255.0
            return 0.2126 * r + 0.7152 * g + 0.0722 * b < 0.45
        }
}

object ReaderThemes {
    // The ids LIGHT, SEPIA, DARK and BLACK match the themes of earlier versions, so your choice carries over.
    // Names are looked up each time so they follow the app language.
    val presets get() = listOf(
        ReaderColors("LIGHT", tr(R.string.theme_paper), 0xFFFFFFFF, 0xFF1A1A1A),
        ReaderColors("IVORY", tr(R.string.theme_ivory), 0xFFFBF7EE, 0xFF2B2620),
        ReaderColors("SEPIA", tr(R.string.theme_sepia), 0xFFF4ECD8, 0xFF5B4636),
        ReaderColors("LINEN", tr(R.string.theme_linen), 0xFFE9D8BC, 0xFF3B2F25),
        ReaderColors("MINT", tr(R.string.theme_mint), 0xFFE3EDDD, 0xFF25342A),
        ReaderColors("DUSK", tr(R.string.theme_dusk), 0xFF383D49, 0xFFE2E4EA),
        ReaderColors("DARK", tr(R.string.theme_night), 0xFF1E1E1E, 0xFFDDDDDD),
        ReaderColors("BLACK", tr(R.string.theme_black), 0xFF000000, 0xFFC8C8C8),
    )

    val textured get() = listOf(
        ReaderColors("TX_PAPER", tr(R.string.theme_natural_paper), 0xFFF2EDE2, 0xFF2A2520, PageTexture.PAPER),
        ReaderColors("TX_WOOD", tr(R.string.theme_maple), 0xFFE7D0A9, 0xFF35261A, PageTexture.WOOD),
        ReaderColors("TX_LINEN", tr(R.string.theme_linen), 0xFFECE5D5, 0xFF302C26, PageTexture.LINEN),
        ReaderColors("TX_PARCHMENT", tr(R.string.theme_parchment), 0xFFEFDDB5, 0xFF45331F, PageTexture.PARCHMENT),
        ReaderColors("TX_STONE", tr(R.string.accent_slate), 0xFF3B3E44, 0xFFE3E3E3, PageTexture.STONE),
        ReaderColors("TX_WEAVE", tr(R.string.theme_fabric), 0xFF2A2A2D, 0xFFD6D6D6, PageTexture.WEAVE),
    )

    val all get() = presets + textured
}

/** Font choices; null css = the book's own font. */
enum class ReaderFont(private val res: Int, val css: String?) {
    ORIGINAL(R.string.font_original, null),
    SERIF(R.string.font_serif, "serif"),
    SANS(R.string.font_sans, "sans-serif"),
    MONO(R.string.font_mono, "monospace");

    val label: String get() = tr(res)
}

/** Buttons you can put on the reader's toolbar (the rest live in the ⋮ menu). */
enum class ReaderTool(private val res: Int) {
    CONTENTS(R.string.tool_contents),
    SEARCH(R.string.tool_search),
    TEXT(R.string.tool_text),
    THEMES(R.string.tool_themes),
    BOOKMARK(R.string.tool_bookmark),
    HIGHLIGHTS(R.string.tool_highlights),
    AUTO_SCROLL(R.string.tool_auto_scroll),
    READ_ALOUD(R.string.tool_read_aloud),
    SCROLL_MODE(R.string.tool_scroll_mode),
    IMAGES(R.string.tool_images),
    CHARACTERS(R.string.tool_characters),
    MARKER(R.string.tool_marker);

    val label: String get() = tr(res)
}

/** When the night theme takes over from the day theme. */
enum class NightMode(private val res: Int) {
    OFF(R.string.night_off), PHONE(R.string.night_phone), SCHEDULE(R.string.night_schedule);
    val label: String get() = tr(res)
}

data class ReaderSettings(
    val themeId: String = "LIGHT",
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
    /** Slim line at the bottom while reading: clock, chapter, progress. */
    val footer: Boolean = true,
    val clock: Boolean = true,
    /** Tap the left/right edges to turn pages. Off: any tap shows the menus. */
    val tapToTurn: Boolean = true,
    /** 1 (slow) to 10 (fast). */
    val autoScrollSpeed: Int = 3,
    /** Tools on the toolbar, in your order. */
    val toolbar: List<ReaderTool> = listOf(ReaderTool.CONTENTS, ReaderTool.SEARCH, ReaderTool.TEXT, ReaderTool.THEMES, ReaderTool.READ_ALOUD, ReaderTool.BOOKMARK),
    /** How strongly page textures show, 0..1. */
    val textureStrength: Float = 0.45f,
    /** Read aloud: speed and pitch (1.0 = normal), and the chosen voice (null = the system's default). */
    val ttsSpeed: Double = 1.0,
    val ttsPitch: Double = 1.0,
    val ttsVoice: String? = null,
    /** Pages slide when you tap or press a key to turn them. Off: they change instantly. */
    val pageAnimation: Boolean = true,
    /** File name of a font you added; null = use [font]. */
    val customFont: String? = null,
    /** Scroll mode runs straight into the next chapter. Off: pull past the end to change chapter. */
    val seamless: Boolean = true,
    val nightMode: NightMode = NightMode.OFF,
    val nightThemeId: String = "DARK",
    /** Minutes after midnight. */
    val nightStart: Int = 20 * 60,
    val nightEnd: Int = 7 * 60,
    /** Slide a finger along the left edge to change the brightness while reading. */
    val brightnessSwipe: Boolean = true,
    /** 0..1, or -1 to follow the phone. */
    val brightness: Float = -1f,
) {
    fun isNight(phoneDark: Boolean, minuteOfDay: Int = java.time.LocalTime.now().let { it.hour * 60 + it.minute }): Boolean = when (nightMode) {
        NightMode.OFF -> false
        NightMode.PHONE -> phoneDark
        NightMode.SCHEDULE -> if (nightStart <= nightEnd) minuteOfDay in nightStart until nightEnd else minuteOfDay >= nightStart || minuteOfDay < nightEnd
    }

    // A textured theme leaves the page color unset: the book's page is then transparent (see ReaderActivity)
    // and the texture drawn behind it shows through.
    fun toEpubPreferences(colors: ReaderColors) = EpubPreferences(
        theme = if (colors.isDark && colors.texture == null) Theme.DARK else Theme.LIGHT,
        backgroundColor = if (colors.texture == null) Color(colors.background.toInt()) else null,
        textColor = Color(colors.foreground.toInt()),
        fontFamily = customFont?.let { FontFamily(FontStore.family(it)) } ?: font.css?.let { FontFamily(it) },
        fontSize = fontSize,
        lineHeight = lineHeight,
        pageMargins = pageMargins,
        textAlign = if (justify) TextAlign.JUSTIFY else TextAlign.START,
        publisherStyles = publisherStyles,
        scroll = scroll,
    )
}

class ReaderPrefsStore(context: Context, private val fonts: FontStore) {
    private val sp = context.getSharedPreferences("reader_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())

    /** Re-reads everything from storage (after restoring a backup). */
    fun reload() {
        _settings.value = load()
        _customThemes.value = loadCustomThemes()
    }
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()
    private val _customThemes = MutableStateFlow(loadCustomThemes())
    val customThemes: StateFlow<List<ReaderColors>> = _customThemes.asStateFlow()

    fun update(s: ReaderSettings) {
        _settings.value = s
        sp.edit()
            .putString("theme", s.themeId)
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
            .putBoolean("clock", s.clock)
            .putBoolean("tapToTurn", s.tapToTurn)
            .putInt("autoScrollSpeed", s.autoScrollSpeed)
            .putString("toolbar", s.toolbar.joinToString(",") { it.name })
            .putFloat("textureStrength", s.textureStrength)
            .putFloat("ttsSpeed", s.ttsSpeed.toFloat())
            .putFloat("ttsPitch", s.ttsPitch.toFloat())
            .putString("ttsVoice", s.ttsVoice)
            .putBoolean("pageAnimation", s.pageAnimation)
            .putString("customFont", s.customFont)
            .putBoolean("seamless", s.seamless)
            .putString("nightMode", s.nightMode.name)
            .putString("nightTheme", s.nightThemeId)
            .putInt("nightStart", s.nightStart)
            .putInt("nightEnd", s.nightEnd)
            .putBoolean("brightnessSwipe", s.brightnessSwipe)
            .putFloat("brightness", s.brightness)
            .apply()
    }

    /** Find a theme by id among presets and your own. */
    fun resolve(id: String?): ReaderColors? =
        id?.let { i -> ReaderThemes.all.firstOrNull { it.id == i } ?: _customThemes.value.firstOrNull { it.id == i } }

    /** The theme to show: the book's own if it has one, otherwise your day or night theme. */
    fun active(bookTheme: String?, night: Boolean, s: ReaderSettings = _settings.value): ReaderColors =
        resolve(bookTheme) ?: resolve(if (night) s.nightThemeId else s.themeId) ?: ReaderThemes.presets.first()

    fun saveCustomTheme(theme: ReaderColors) {
        val list = _customThemes.value.toMutableList()
        val i = list.indexOfFirst { it.id == theme.id }
        if (i >= 0) list[i] = theme else list.add(theme)
        _customThemes.value = list
        storeCustomThemes(list)
    }

    fun deleteCustomTheme(id: String) {
        val list = _customThemes.value.filterNot { it.id == id }
        _customThemes.value = list
        storeCustomThemes(list)
    }

    /** A theme just for one book; null = use the theme for all books. */
    fun bookTheme(bookId: Long): String? = sp.getString("book_theme_$bookId", null)

    fun setBookTheme(bookId: Long, id: String?) {
        sp.edit().apply { if (id == null) remove("book_theme_$bookId") else putString("book_theme_$bookId", id) }.apply()
    }

    /** Your reading speed in seconds per page, learned while you read (starts at about a minute). */
    var secondsPerPage: Double
        get() = sp.getFloat("secondsPerPage", 55f).toDouble()
        set(value) { sp.edit().putFloat("secondsPerPage", value.toFloat()).apply() }

    private fun storeCustomThemes(list: List<ReaderColors>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("bg", it.background).put("fg", it.foreground).put("tx", it.texture?.name))
        }
        sp.edit().putString("custom_themes", arr.toString()).apply()
    }

    private fun loadCustomThemes(): List<ReaderColors> = runCatching {
        val arr = JSONArray(sp.getString("custom_themes", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ReaderColors(
                o.getString("id"), o.getString("name"), o.getLong("bg"), o.getLong("fg"),
                o.optString("tx").takeIf { it.isNotEmpty() }?.let { n -> runCatching { PageTexture.valueOf(n) }.getOrNull() },
            )
        }
    }.getOrDefault(emptyList())

    private fun load(): ReaderSettings {
        val d = ReaderSettings()
        return ReaderSettings(
            themeId = sp.getString("theme", null) ?: d.themeId,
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
            clock = sp.getBoolean("clock", d.clock),
            tapToTurn = sp.getBoolean("tapToTurn", d.tapToTurn),
            autoScrollSpeed = sp.getInt("autoScrollSpeed", d.autoScrollSpeed),
            toolbar = sp.getString("toolbar", null)
                ?.split(',')?.mapNotNull { n -> runCatching { ReaderTool.valueOf(n) }.getOrNull() }
                ?: d.toolbar,
            textureStrength = sp.getFloat("textureStrength", d.textureStrength),
            ttsSpeed = sp.getFloat("ttsSpeed", d.ttsSpeed.toFloat()).toDouble(),
            ttsPitch = sp.getFloat("ttsPitch", d.ttsPitch.toFloat()).toDouble(),
            ttsVoice = sp.getString("ttsVoice", null),
            pageAnimation = sp.getBoolean("pageAnimation", d.pageAnimation),
            customFont = sp.getString("customFont", null)?.takeIf { fonts.has(it) },
            seamless = sp.getBoolean("seamless", d.seamless),
            nightMode = runCatching { NightMode.valueOf(sp.getString("nightMode", null)!!) }.getOrDefault(d.nightMode),
            nightThemeId = sp.getString("nightTheme", null) ?: d.nightThemeId,
            nightStart = sp.getInt("nightStart", d.nightStart),
            nightEnd = sp.getInt("nightEnd", d.nightEnd),
            brightnessSwipe = sp.getBoolean("brightnessSwipe", d.brightnessSwipe),
            brightness = sp.getFloat("brightness", d.brightness),
        )
    }
}
