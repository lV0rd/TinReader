package io.github.lv0rd.tinreader.data.convert

import android.util.Base64
import android.util.Xml
import io.github.lv0rd.tinreader.data.convert.EpubBuilder.Companion.esc
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

/** Plain text: split into chapters at "Chapter …" style headings, or into parts of a comfortable size. */
object TxtConverter {

    private val heading = Regex(
        """^\s{0,8}(chapter|chapitre|capítulo|capitolo|kapitel|part|partie|book|livre|prologue|prolog|epilogue|épilogue|الفصل|فصل|الجزء)\b.{0,80}$""",
        RegexOption.IGNORE_CASE,
    )

    fun convert(bytes: ByteArray, fileName: String, out: File) {
        val text = decode(bytes).replace("\r\n", "\n").replace('\r', '\n')
        val title = fileName.substringBeforeLast('.')
        val book = EpubBuilder(title, null, guessLanguage(text))
        val lines = text.split('\n')

        // Chapters at headings, if the text has a few of them.
        val starts = lines.indices.filter { lines[it].length < 90 && heading.matches(lines[it]) }
        val sections: List<Pair<String, List<String>>> = if (starts.size >= 2) {
            buildList {
                if (starts.first() > 0) add(title to lines.subList(0, starts.first()))
                starts.forEachIndexed { i, s ->
                    val end = starts.getOrNull(i + 1) ?: lines.size
                    add(lines[s].trim() to lines.subList(s + 1, end))
                }
            }
        } else {
            // About 25,000 characters per part, cut at a paragraph.
            buildList {
                var from = 0
                var size = 0
                var n = 1
                lines.forEachIndexed { i, line ->
                    size += line.length + 1
                    if (size > 25_000 && line.isBlank()) {
                        add("Part ${n++}" to lines.subList(from, i))
                        from = i + 1
                        size = 0
                    }
                }
                if (from < lines.size) add((if (n == 1) title else "Part $n") to lines.subList(from, lines.size))
            }
        }

        sections.forEach { (name, body) ->
            if (body.all { it.isBlank() } && sections.size > 1 && name == title) return@forEach
            book.addChapter(EpubBuilder.Chapter(name, "<h2>${esc(name)}</h2>\n" + paragraphs(body)))
        }
        book.write(out)
    }

    /** Blank lines separate paragraphs; if the text has none, each line is a paragraph. */
    private fun paragraphs(lines: List<String>): String {
        val hasBlank = lines.count { it.isBlank() } > lines.size / 20
        val sb = StringBuilder()
        if (hasBlank) {
            val para = StringBuilder()
            fun flush() {
                if (para.isNotBlank()) sb.append("<p>").append(esc(para.toString().trim())).append("</p>\n")
                para.clear()
            }
            lines.forEach { if (it.isBlank()) flush() else { if (para.isNotEmpty()) para.append(' '); para.append(it.trim()) } }
            flush()
        } else {
            lines.filter { it.isNotBlank() }.forEach { sb.append("<p>").append(esc(it.trim())).append("</p>\n") }
        }
        return sb.toString()
    }

    /** UTF-8 / UTF-16 (with or without BOM); otherwise a legacy code page. */
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        runCatching {
            return Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        }
        // Not UTF-8: pick the code page by the letters it produces.
        val candidates = listOf("windows-1256", "windows-1251", "windows-1252")
        return candidates.map { cs -> String(bytes, Charset.forName(cs)) }
            .maxByOrNull { s -> score(s) } ?: String(bytes, Charsets.ISO_8859_1)
    }

    private fun score(s: String): Int {
        var ok = 0
        val sample = s.take(20_000)
        for (c in sample) {
            when {
                c in 'a'..'z' || c in 'A'..'Z' || c == ' ' -> ok += 1
                c in '\u0621'..'\u064A' -> ok += 2 // Arabic letters
                c in '\u0410'..'\u044F' -> ok += 2 // Cyrillic letters
                c in "éèêàâçùûôîïëœ" -> ok += 2
                c == '\uFFFD' || c in '\u0080'..'\u00BF' -> ok -= 3
            }
        }
        return ok
    }

    private fun guessLanguage(text: String): String {
        val sample = text.take(5000)
        val arabic = sample.count { it in '\u0600'..'\u06FF' }
        val cyr = sample.count { it in '\u0400'..'\u04FF' }
        return when {
            arabic > sample.length / 5 -> "ar"
            cyr > sample.length / 5 -> "ru"
            else -> "und"
        }
    }
}

/** FictionBook 2 (.fb2, .fb2.zip): its sections become chapters, its embedded pictures images. */
object Fb2Converter {

    fun convert(bytes: ByteArray, fileName: String, out: File) {
        val xml = if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) unzipFirstFb2(bytes) else bytes
        val doc = parse(xml)
        val book = EpubBuilder(
            doc.title.ifBlank { fileName.substringBefore('.') },
            doc.authors.joinToString().ifBlank { null },
            doc.lang.ifBlank { "und" },
        )
        doc.binaries.forEach { (id, data) ->
            val mime = EpubBuilder.imageMime(data)
            book.addImage(safeName(id, mime), data, mime)
        }
        doc.coverId?.let { id -> doc.binaries[id]?.let { book.setCover(safeName(id, EpubBuilder.imageMime(it))) } }
        if (doc.coverId != null && doc.binaries[doc.coverId] != null) {
            val name = safeName(doc.coverId!!, EpubBuilder.imageMime(doc.binaries[doc.coverId]!!))
            book.addChapter(EpubBuilder.Chapter(doc.title, """<div class="center"><img src="images/${esc(name)}" alt=""/></div>"""))
        }
        doc.chapters.forEach { book.addChapter(it) }
        book.write(out)
    }

    private fun safeName(id: String, mime: String): String {
        val base = id.replace(Regex("[^A-Za-z0-9_.-]"), "_").ifBlank { "img" }
        return if (base.contains('.')) base else "$base.${EpubBuilder.imageExt(mime)}"
    }

    private fun unzipFirstFb2(bytes: ByteArray): ByteArray {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (!e.isDirectory && e.name.lowercase().endsWith(".fb2")) return zip.readBytes()
            }
        }
        error("No .fb2 file inside the archive")
    }

    private class Doc {
        var title = ""
        val authors = mutableListOf<String>()
        var lang = ""
        var coverId: String? = null
        val binaries = linkedMapOf<String, ByteArray>()
        val chapters = mutableListOf<EpubBuilder.Chapter>()
    }

    private fun parse(xml: ByteArray): Doc {
        val doc = Doc()
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        p.setInput(ByteArrayInputStream(xml), null)

        val path = ArrayDeque<String>()
        var first = ""; var middle = ""; var last = ""
        var bodyIndex = 0
        var bodyName: String? = null
        // Chapter being written: top-level sections of the body.
        var sectionDepth = 0
        val html = StringBuilder()
        var chapterTitle = StringBuilder()
        var inTitle = false
        var binaryId: String? = null
        val binaryText = StringBuilder()
        var text = StringBuilder()

        fun startChapter() { html.clear(); chapterTitle = StringBuilder() }
        fun endChapter(fallback: String) {
            val t = chapterTitle.toString().trim().ifBlank { fallback }
            if (html.isNotBlank()) doc.chapters += EpubBuilder.Chapter(t, html.toString())
            html.clear()
        }

        while (true) {
            val ev = p.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            when (ev) {
                XmlPullParser.START_TAG -> {
                    val name = p.name
                    path.addLast(name)
                    val inDescription = "description" in path
                    when {
                        inDescription -> when (name) {
                            "author" -> if ("title-info" in path) { first = ""; middle = ""; last = "" }
                            "image" -> if ("coverpage" in path && doc.coverId == null) {
                                doc.coverId = href(p)?.removePrefix("#")
                            }
                        }
                        name == "binary" -> { binaryId = p.getAttributeValue(null, "id"); binaryText.clear() }
                        name == "body" -> {
                            bodyIndex++
                            bodyName = p.getAttributeValue(null, "name")
                            startChapter()
                        }
                        "body" in path -> {
                            when (name) {
                                "section" -> {
                                    sectionDepth++
                                    if (sectionDepth == 1) {
                                        endChapter(if (bodyName == "notes") "Notes" else doc.title)
                                        startChapter()
                                    }
                                    val id = p.getAttributeValue(null, "id")
                                    if (id != null) html.append("<div id=\"").append(esc(id)).append("\">") else html.append("<div>")
                                }
                                "title" -> {
                                    inTitle = true
                                    val level = (sectionDepth + 1).coerceIn(1, 4)
                                    html.append("<h$level>")
                                }
                                "p" -> html.append(if (inTitle) "" else "<p>")
                                "subtitle" -> html.append("<h4>")
                                "empty-line" -> html.append(if (inTitle) "<br/>" else "<p>&#160;</p>")
                                "emphasis" -> html.append("<em>")
                                "strong" -> html.append("<strong>")
                                "strikethrough" -> html.append("<del>")
                                "sub" -> html.append("<sub>")
                                "sup" -> html.append("<sup>")
                                "code" -> html.append("<code>")
                                "epigraph" -> html.append("<div class=\"epigraph\">")
                                "cite" -> html.append("<blockquote>")
                                "poem" -> html.append("<div class=\"poem\">")
                                "stanza" -> html.append("<p>")
                                "v" -> Unit
                                "text-author" -> html.append("<p class=\"center\"><em>")
                                "a" -> html.append("<a>")
                                "image" -> href(p)?.removePrefix("#")?.let { id ->
                                    val data = doc.binaries[id]
                                    // Pictures usually come after the text; store a placeholder resolved below.
                                    html.append("<div class=\"center\"><img src=\"images/@@").append(esc(id)).append("@@\" alt=\"\"/></div>")
                                    if (data != null) Unit
                                }
                            }
                        }
                    }
                    text = StringBuilder()
                }
                XmlPullParser.TEXT -> {
                    val t = p.text ?: ""
                    val inDescription = "description" in path
                    when {
                        inDescription && "title-info" in path -> when (path.lastOrNull()) {
                            "book-title" -> doc.title += t.trim()
                            "first-name" -> first += t.trim()
                            "middle-name" -> middle += t.trim()
                            "last-name" -> last += t.trim()
                            "nickname" -> if (first.isBlank() && last.isBlank()) first = t.trim()
                            "lang" -> doc.lang += t.trim()
                        }
                        binaryId != null -> binaryText.append(t)
                        "body" in path && t.isNotEmpty() -> {
                            if (path.lastOrNull() == "body" || (path.lastOrNull() == "section" && t.isBlank())) Unit
                            else {
                                html.append(esc(t))
                                if (inTitle) chapterTitle.append(t).append(' ')
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = p.name
                    val inDescription = "description" in path
                    if (inDescription) {
                        if (name == "author" && "title-info" in path) {
                            val n = listOf(first, middle, last).filter { it.isNotBlank() }.joinToString(" ")
                            if (n.isNotBlank()) doc.authors += n
                        }
                    } else if (name == "binary") {
                        binaryId?.let { id ->
                            runCatching { Base64.decode(binaryText.toString(), Base64.DEFAULT) }.getOrNull()?.let { doc.binaries[id] = it }
                        }
                        binaryId = null
                    } else if (name == "body") {
                        endChapter(if (bodyName == "notes") "Notes" else doc.title)
                        sectionDepth = 0
                    } else if ("body" in path) {
                        when (name) {
                            "section" -> { html.append("</div>"); sectionDepth-- }
                            "title" -> {
                                inTitle = false
                                val level = (sectionDepth + 1).coerceIn(1, 4)
                                html.append("</h$level>")
                            }
                            "p" -> html.append(if (inTitle) " " else "</p>\n")
                            "subtitle" -> html.append("</h4>")
                            "emphasis" -> html.append("</em>")
                            "strong" -> html.append("</strong>")
                            "strikethrough" -> html.append("</del>")
                            "sub" -> html.append("</sub>")
                            "sup" -> html.append("</sup>")
                            "code" -> html.append("</code>")
                            "epigraph" -> html.append("</div>")
                            "cite" -> html.append("</blockquote>")
                            "poem" -> html.append("</div>")
                            "stanza" -> html.append("</p>")
                            "v" -> html.append("<br/>")
                            "text-author" -> html.append("</em></p>")
                            "a" -> html.append("</a>")
                        }
                    }
                    path.removeLastOrNull()
                }
            }
        }
        // Point picture placeholders at the stored image files.
        val resolved = doc.chapters.map { ch ->
            val body = Regex("@@([^@]*)@@").replace(ch.body) { m ->
                val id = m.groupValues[1].replace("&amp;", "&")
                val data = doc.binaries[id]
                if (data != null) safeName(id, EpubBuilder.imageMime(data)) else "missing"
            }
            EpubBuilder.Chapter(ch.title, body)
        }
        doc.chapters.clear()
        doc.chapters += resolved
        if (doc.title.isBlank()) doc.title = ""
        return doc
    }

    private fun href(p: XmlPullParser): String? {
        for (i in 0 until p.attributeCount) if (p.getAttributeName(i) == "href") return p.getAttributeValue(i)
        return null
    }
}
