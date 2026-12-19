package io.github.lv0rd.tinreader.catalog

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class OpdsLink(val href: String, val rel: String?, val type: String?, val title: String?)

data class OpdsEntry(
    val title: String,
    val author: String?,
    val summary: String?,
    val thumbnail: String?,
    /** Downloads, best format first. */
    val downloads: List<OpdsLink>,
    /** For folders of the catalog (categories, lists). */
    val navigation: OpdsLink?,
)

data class OpdsFeed(val url: String, val title: String, val entries: List<OpdsEntry>, val next: String?, val searchTemplate: String?)

data class Catalog(val title: String, val url: String)

/**
 * Reads OPDS catalogs: the open standard online libraries use to list books (Project Gutenberg,
 * your own Calibre, Kavita or Komga server, …).
 */
class OpdsClient(context: Context) {
    private val sp = context.getSharedPreferences("catalogs", Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun catalogs(): List<Catalog> = runCatching {
        val arr = JSONArray(sp.getString("list", null) ?: return DEFAULTS)
        (0 until arr.length()).map { arr.getJSONObject(it).let { o -> Catalog(o.getString("title"), o.getString("url")) } }
    }.getOrDefault(DEFAULTS)

    fun saveCatalogs(list: List<Catalog>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("title", it.title).put("url", it.url)) }
        sp.edit().putString("list", arr.toString()).apply()
    }

    private fun get(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT)
            .header("Accept", "application/atom+xml, application/xml;q=0.9, */*;q=0.5").build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            return r.body!!.string()
        }
    }

    suspend fun load(url: String): OpdsFeed = withContext(Dispatchers.IO) {
        val feed = parse(url, get(url))
        if (feed.searchTemplate == null || feed.searchTemplate.contains("{searchTerms}")) feed
        else feed.copy(searchTemplate = runCatching { openSearch(feed.searchTemplate) }.getOrNull() ?: fallbackSearch(url))
    }

    fun searchUrl(template: String, query: String) = template.replace("{searchTerms}", URLEncoder.encode(query, "UTF-8"))
        .replace(Regex("\\{[^}]*\\?\\}"), "")

    /** Downloads a book into [dir]; returns the file, named so its format can be recognized. */
    suspend fun download(link: OpdsLink, dir: File, title: String): File = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(link.href).header("User-Agent", USER_AGENT).build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            val ext = extensionFor(link.type ?: r.header("Content-Type"))
                ?: r.request.url.pathSegments.lastOrNull()?.substringAfterLast('.', "")?.takeIf { it.length in 2..5 }
                ?: "epub"
            val safe = title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().take(80).ifBlank { "book" }
            val file = File(dir, "$safe.$ext")
            r.body!!.byteStream().use { inp -> file.outputStream().use { inp.copyTo(it) } }
            file
        }
    }

    private fun openSearch(descriptionUrl: String): String? {
        val xml = get(descriptionUrl)
        val p = Xml.newPullParser()
        p.setInput(xml.reader())
        var best: String? = null
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && p.name == "Url") {
                val type = p.getAttributeValue(null, "type") ?: ""
                val template = p.getAttributeValue(null, "template") ?: continue
                if ("atom" in type || "opds" in type) return resolve(descriptionUrl, template)
                if (best == null) best = resolve(descriptionUrl, template)
            }
        }
        return best
    }

    private fun fallbackSearch(url: String): String? =
        if ("gutenberg.org" in url) "https://m.gutenberg.org/ebooks/search.opds/?query={searchTerms}" else null

    private fun resolve(base: String, href: String): String = runCatching { URI(base).resolve(href.trim()).toString() }.getOrDefault(href)

    private fun parse(url: String, xml: String): OpdsFeed {
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        p.setInput(xml.reader())

        var feedTitle = ""
        var next: String? = null
        var search: String? = null
        val entries = mutableListOf<OpdsEntry>()

        var inEntry = false
        var inAuthor = false
        var title = ""; var author: String? = null; var summary: String? = null
        val links = mutableListOf<OpdsLink>()
        var text = StringBuilder()

        while (true) {
            val ev = p.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            when (ev) {
                XmlPullParser.START_TAG -> {
                    text = StringBuilder()
                    when (p.name) {
                        "entry" -> { inEntry = true; title = ""; author = null; summary = null; links.clear() }
                        "author" -> inAuthor = true
                        "link" -> {
                            val href = p.getAttributeValue(null, "href") ?: continue
                            val link = OpdsLink(resolve(url, href), p.getAttributeValue(null, "rel"), p.getAttributeValue(null, "type"), p.getAttributeValue(null, "title"))
                            if (inEntry) links += link
                            else when (link.rel) {
                                "next" -> next = link.href
                                "search" -> if (search == null || link.type?.contains("atom") == true) search = link.href
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> text.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "title" -> if (inEntry) title = text.toString().trim() else if (feedTitle.isEmpty()) feedTitle = text.toString().trim()
                    "name" -> if (inEntry && inAuthor) author = listOfNotNull(author, text.toString().trim().ifBlank { null }).joinToString(", ")
                    "author" -> inAuthor = false
                    "summary", "content" -> if (inEntry && summary.isNullOrBlank()) summary = text.toString().trim()
                        .replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").ifBlank { null }
                    "entry" -> {
                        inEntry = false
                        val downloads = links.filter { it.rel?.startsWith("http://opds-spec.org/acquisition") == true && it.type?.let(::extensionFor) != null }
                            .sortedBy { FORMAT_ORDER.indexOf(extensionFor(it.type)).let { i -> if (i < 0) 99 else i } }
                            .distinctBy { it.href }
                        val thumb = links.firstOrNull { it.rel == "http://opds-spec.org/image/thumbnail" || it.rel == "x-stanza-cover-image-thumbnail" }
                            ?: links.firstOrNull { it.rel == "http://opds-spec.org/image" || it.rel == "x-stanza-cover-image" }
                        val nav = if (downloads.isEmpty()) links.firstOrNull {
                            (it.type?.contains("atom") == true || it.type?.contains("opds") == true) &&
                                it.rel?.startsWith("http://opds-spec.org/image") != true && it.rel != "alternate"
                        } ?: links.firstOrNull { it.type?.contains("atom") == true } else null
                        if (downloads.isNotEmpty() || nav != null) entries += OpdsEntry(title, author, summary, thumb?.href, downloads, nav)
                    }
                }
            }
        }
        return OpdsFeed(url, feedTitle, entries, next, search)
    }

    companion object {
        private const val USER_AGENT = "TinReader (Android e-book reader)"

        val DEFAULTS = listOf(
            Catalog("Project Gutenberg", "https://m.gutenberg.org/ebooks.opds/"),
            Catalog("ManyBooks", "https://manybooks.net/opds/index.php"),
            Catalog("Wikisource", "https://ws-export.wmcloud.org/opds/en/Ready_for_export.xml"),
        )

        private val FORMAT_ORDER = listOf("epub", "pdf", "cbz", "fb2", "mobi", "azw3", "cbr", "txt")

        fun extensionFor(type: String?): String? {
            val t = type?.lowercase()?.substringBefore(';')?.trim() ?: return null
            return when (t) {
                "application/epub+zip" -> "epub"
                "application/pdf" -> "pdf"
                "application/x-mobipocket-ebook" -> "mobi"
                "application/vnd.amazon.ebook", "application/x-mobi8-ebook" -> "azw3"
                "application/x-fictionbook+xml", "application/fb2+zip", "application/x-zip-compressed-fb2" -> if ("zip" in t) "fb2.zip" else "fb2"
                "application/vnd.comicbook+zip", "application/x-cbz" -> "cbz"
                "application/vnd.comicbook-rar", "application/x-cbr" -> "cbr"
                "text/plain" -> "txt"
                else -> null
            }
        }

        fun formatLabel(type: String?): String = extensionFor(type)?.substringBefore('.')?.uppercase() ?: "?"
    }
}
