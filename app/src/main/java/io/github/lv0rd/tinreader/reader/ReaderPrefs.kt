package io.github.lv0rd.tinreader.reader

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
    val presets = listOf(
        ReaderColors("LIGHT", "Paper", 0xFFFFFFFF, 0xFF1A1A1A),
        ReaderColors("IVORY", "Ivory", 0xFFFBF7EE, 0xFF2B2620),
        ReaderColors("SEPIA", "Sepia", 0xFFF4ECD8, 0xFF5B4636),
        ReaderColors("LINEN", "Linen", 0xFFE9D8BC, 0xFF3B2F25),
        ReaderColors("MINT", "Mint", 0xFFE3EDDD, 0xFF25342A),
        ReaderColors("DUSK", "Dusk", 0xFF383D49, 0xFFE2E4EA),
        ReaderColors("DARK", "Night", 0xFF1E1E1E, 0xFFDDDDDD),
        ReaderColors("BLACK", "Black", 0xFF000000, 0xFFC8C8C8),
    )

    val textured = listOf(
        ReaderColors("TX_PAPER", "Natural paper", 0xFFF2EDE2, 0xFF2A2520, PageTexture.PAPER),
        ReaderColors("TX_WOOD", "Maple", 0xFFE7D0A9, 0xFF35261A, PageTexture.WOOD),
        ReaderColors("TX_LINEN", "Linen", 0xFFECE5D5, 0xFF302C26, PageTexture.LINEN),
        ReaderColors("TX_PARCHMENT", "Parchment", 0xFFEFDDB5, 0xFF45331F, PageTexture.PARCHMENT),
        ReaderColors("TX_STONE", "Slate", 0xFF3B3E44, 0xFFE3E3E3, PageTexture.STONE),
        ReaderColors("TX_WEAVE", "Fabric", 0xFF2A2A2D, 0xFFD6D6D6, PageTexture.WEAVE),
    )

    val all get() = presets + textured
}

/** Font choices; null css = the book's own font. */
enum class ReaderFont(val label: String, val css: String?) {
    ORIGINAL("Original", null),
    SERIF("Serif", "serif"),
    SANS("Sans", "sans-serif"),
    MONO("Mono", "monospace"),
}

/** Buttons you can put on the reader's toolbar (the rest live in the ⋮ menu). */
enum class ReaderTool(val label: String) {
    CONTENTS("Contents"),
    SEARCH("Search in book"),
    TEXT("Text & layout"),
    THEMES("Reading themes"),
    BOOKMARK("Bookmark this page"),
    HIGHLIGHTS("Highlights & notes"),
    AUTO_SCROLL("Auto scroll"),
    READ_ALOUD("Read aloud"),
    SCROLL_MODE("Switch pages / scrolling"),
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
) {
    // A textured theme leaves the page color unset: the book's page is then transparent (see ReaderActivity)
    // and the texture drawn behind it shows through.
    fun toEpubPreferences(colors: ReaderColors) = EpubPreferences(
        theme = if (colors.isDark && colors.texture == null) Theme.DARK else Theme.LIGHT,
        backgroundColor = if (colors.texture == null) Color(colors.background.toInt()) else null,
        textColor = Color(colors.foreground.toInt()),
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
            .apply()
    }

    /** Find a theme by id among presets and your own. */
    fun resolve(id: String?): ReaderColors? =
        id?.let { i -> ReaderThemes.all.firstOrNull { it.id == i } ?: _customThemes.value.firstOrNull { it.id == i } }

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
        )
    }
}
