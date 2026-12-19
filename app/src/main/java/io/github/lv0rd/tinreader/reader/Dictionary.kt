package io.github.lv0rd.tinreader.reader

import androidx.core.text.HtmlCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One meaning group of a word: "noun" in English, with its definitions. */
data class WordSense(val language: String, val partOfSpeech: String, val definitions: List<String>)

sealed interface Lookup {
    val word: String
    data class Loading(override val word: String) : Lookup
    data class Found(override val word: String, val senses: List<WordSense>) : Lookup
    data class NotFound(override val word: String) : Lookup
    data class Offline(override val word: String) : Lookup
}

/**
 * Word definitions from Wiktionary, the free dictionary. Only the word you look up is sent, and only when
 * you tap "Define". Definitions are written in English and cover words of many languages.
 */
object Dictionary {

    /** Trims punctuation and spaces around a selection. */
    fun clean(selection: String): String =
        selection.trim().trim { !it.isLetterOrDigit() && it != '\'' && it != '-' }.replace(Regex("\\s+"), " ").take(60)

    suspend fun lookup(word: String, bookLanguage: String?): Lookup = withContext(Dispatchers.IO) {
        val tries = listOf(word, word.lowercase()).distinct()
        for (w in tries) {
            val result = runCatching { fetch(w) }
            val json = result.getOrElse { return@withContext Lookup.Offline(word) } ?: continue
            val senses = parse(json, bookLanguage)
            if (senses.isNotEmpty()) return@withContext Lookup.Found(word, senses)
        }
        Lookup.NotFound(word)
    }

    /** null = no entry for that word. */
    private fun fetch(word: String): JSONObject? {
        val url = URL("https://en.wiktionary.org/api/rest_v1/page/definition/" + URLEncoder.encode(word.replace(' ', '_'), "UTF-8").replace("+", "%20"))
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "TinReader (Android e-book reader; https://github.com/lV0rd/TinReader)")
        c.setRequestProperty("Accept", "application/json")
        try {
            return when (c.responseCode) {
                200 -> JSONObject(c.inputStream.bufferedReader().readText())
                404 -> null
                else -> error("HTTP ${c.responseCode}")
            }
        } finally {
            c.disconnect()
        }
    }

    private fun parse(json: JSONObject, bookLanguage: String?): List<WordSense> {
        val lang = bookLanguage?.substringBefore('-')?.lowercase()
        val keys = json.keys().asSequence().toList()
            .sortedBy { k -> when (k) { lang -> 0; "en" -> 1; else -> 2 } }
        val out = mutableListOf<WordSense>()
        for (k in keys) {
            val arr = json.optJSONArray(k) ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val defs = o.optJSONArray("definitions") ?: continue
                val list = (0 until defs.length()).mapNotNull { j ->
                    // Drop the page's own <style> blocks so their CSS doesn't show up as text.
                    val html = defs.getJSONObject(j).optString("definition")
                        .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
                    HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim().takeIf { it.isNotBlank() }
                }
                if (list.isNotEmpty()) out += WordSense(o.optString("language", k), o.optString("partOfSpeech"), list.take(6))
            }
            if (out.size >= 8) break
        }
        return out
    }
}
