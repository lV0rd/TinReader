package io.github.lv0rd.tinreader.data.convert

import java.io.File
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a small, valid EPUB 3 from chapters and images. Used to read formats the reading engine
 * doesn't open itself (TXT, FB2, MOBI): they're converted once, on import, and then read like any EPUB.
 */
class EpubBuilder(
    private val title: String,
    private val author: String?,
    private val language: String = "und",
) {
    /**
     * [body] is the inside of <body>. With [strict] it must be well-formed XHTML; otherwise the chapter is
     * stored as plain HTML, which the reader parses leniently (for markup converted from other formats).
     */
    class Chapter(val title: String, val body: String, val strict: Boolean = true)

    private val chapters = mutableListOf<Chapter>()
    private val images = linkedMapOf<String, Pair<ByteArray, String>>()
    private var cover: String? = null
    private var css = DEFAULT_CSS

    fun addChapter(chapter: Chapter) { chapters += chapter }
    val chapterCount get() = chapters.size

    /** Adds an image stored as images/[name]; returns its path relative to the chapters. */
    fun addImage(name: String, data: ByteArray, mime: String = imageMime(data)): String {
        images[name] = data to mime
        return "images/$name"
    }

    fun setCover(imageName: String) { if (imageName in images) cover = imageName }

    /** File name of chapter [index] (0-based), for links between chapters. */
    fun chapterFile(index: Int, strict: Boolean = true) = "ch${index + 1}.${if (strict) "xhtml" else "html"}"

    fun write(out: File) {
        if (chapters.isEmpty()) chapters += Chapter(title, "<p></p>")
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            // The first entry must be the uncompressed "mimetype" file.
            val mimetype = "application/epub+zip".toByteArray()
            zip.putNextEntry(ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mimetype.size.toLong()
                compressedSize = size
                crc = CRC32().apply { update(mimetype) }.value
            })
            zip.write(mimetype)
            zip.closeEntry()

            fun putBytes(path: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
            putBytes(
                "META-INF/container.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>""".toByteArray(),
            )
            putBytes("OEBPS/style.css", css.toByteArray())

            chapters.forEachIndexed { i, ch ->
                val file = chapterFile(i, ch.strict)
                val html = if (ch.strict) {
                    """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" xml:lang="${esc(language)}" lang="${esc(language)}">
<head><meta charset="UTF-8"/><title>${esc(ch.title)}</title><link rel="stylesheet" type="text/css" href="style.css"/></head>
<body>
${ch.body}
</body>
</html>"""
                } else {
                    """<!DOCTYPE html>
<html lang="${esc(language)}"><head><meta charset="UTF-8"><title>${esc(ch.title)}</title><link rel="stylesheet" type="text/css" href="style.css"></head>
<body>
${ch.body}
</body></html>"""
                }
                putBytes("OEBPS/$file", html.toByteArray())
            }
            images.forEach { (name, v) -> putBytes("OEBPS/images/$name", v.first) }

            val nav = buildString {
                append("""<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
<head><meta charset="UTF-8"/><title>${esc(title)}</title></head>
<body><nav epub:type="toc" id="toc"><ol>
""")
                chapters.forEachIndexed { i, ch ->
                    append("""<li><a href="${chapterFile(i, ch.strict)}">${esc(ch.title)}</a></li>""").append('\n')
                }
                append("</ol></nav></body></html>")
            }
            putBytes("OEBPS/nav.xhtml", nav.toByteArray())

            val opf = buildString {
                append("""<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="bookid">
<metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
<dc:identifier id="bookid">urn:uuid:${UUID.randomUUID()}</dc:identifier>
<dc:title>${esc(title)}</dc:title>
""")
                author?.takeIf { it.isNotBlank() }?.let { append("<dc:creator>${esc(it)}</dc:creator>\n") }
                append("<dc:language>${esc(language)}</dc:language>\n")
                append("<meta property=\"dcterms:modified\">2000-01-01T00:00:00Z</meta>\n")
                cover?.let { append("<meta name=\"cover\" content=\"cover-image\"/>\n") }
                append("</metadata>\n<manifest>\n")
                append("""<item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>""").append('\n')
                append("""<item id="css" href="style.css" media-type="text/css"/>""").append('\n')
                chapters.forEachIndexed { i, ch ->
                    val type = if (ch.strict) "application/xhtml+xml" else "text/html"
                    append("""<item id="ch${i + 1}" href="${chapterFile(i, ch.strict)}" media-type="$type"/>""").append('\n')
                }
                var n = 0
                images.forEach { (name, v) ->
                    n++
                    val id = if (name == cover) "cover-image" else "img$n"
                    val props = if (name == cover) """ properties="cover-image"""" else ""
                    append("""<item id="$id" href="images/${esc(name)}" media-type="${v.second}"$props/>""").append('\n')
                }
                append("</manifest>\n<spine>\n")
                chapters.indices.forEach { append("""<itemref idref="ch${it + 1}"/>""").append('\n') }
                append("</spine>\n</package>")
            }
            putBytes("OEBPS/content.opf", opf.toByteArray())
        }
    }

    companion object {
        private const val DEFAULT_CSS = """
body { margin: 0; padding: 0 0.2em; }
h1, h2, h3 { text-align: center; line-height: 1.3; }
p { margin: 0 0 0.6em 0; text-indent: 0; }
img { max-width: 100%; height: auto; }
.center { text-align: center; }
.epigraph { margin: 1em 0 1em 2em; font-style: italic; }
.poem { margin: 1em 2em; }
"""

        fun esc(s: String): String = buildString(s.length) {
            s.forEach { c ->
                when (c) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    // Control characters aren't allowed in XML.
                    else -> if (c < ' ' && c != '\n' && c != '\t' && c != '\r') Unit else append(c)
                }
            }
        }

        fun imageMime(data: ByteArray): String = when {
            data.size > 3 && data[0] == 0xFF.toByte() && data[1] == 0xD8.toByte() -> "image/jpeg"
            data.size > 4 && data[0] == 0x89.toByte() && data[1] == 'P'.code.toByte() -> "image/png"
            data.size > 3 && data[0] == 'G'.code.toByte() && data[1] == 'I'.code.toByte() -> "image/gif"
            data.size > 12 && String(data, 8, 4, Charsets.ISO_8859_1) == "WEBP" -> "image/webp"
            data.size > 2 && data[0] == 'B'.code.toByte() && data[1] == 'M'.code.toByte() -> "image/bmp"
            else -> "image/jpeg"
        }

        fun imageExt(mime: String) = when (mime) {
            "image/png" -> "png"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "image/bmp" -> "bmp"
            else -> "jpg"
        }
    }
}
