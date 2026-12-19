package io.github.lv0rd.tinreader.data.convert

import io.github.lv0rd.tinreader.data.convert.EpubBuilder.Companion.esc
import java.io.ByteArrayOutputStream
import java.io.File

/** Thrown for books locked with DRM, which no free app can legally open. */
class DrmException : Exception("This book is locked with DRM and can't be opened.")

/**
 * Kindle books without DRM (.mobi, .azw, .azw3, .prc): the text is unpacked (PalmDOC or Huffman
 * compression), split into chapters at page breaks, and its pictures kept.
 *
 * Old-style MOBI keeps its layout and internal links. Newer KF8 (AZW3) books are read in a simplified
 * way: all text and pictures come through, but some of the book's own styling may be lost.
 */
object MobiConverter {

    private class Records(val data: ByteArray) {
        val count = u16(data, 76)
        private val offsets = IntArray(count) { u32(data, 78 + it * 8).toInt() }
        operator fun get(i: Int): ByteArray {
            val start = offsets[i]
            val end = if (i + 1 < count) offsets[i + 1] else data.size
            return data.copyOfRange(start, end.coerceAtLeast(start))
        }
    }

    private class Header(rec0: ByteArray, recordBase: Int) {
        val compression = u16(rec0, 0)
        val textRecords = u16(rec0, 8)
        val encryption = u16(rec0, 12)
        val isMobi = rec0.size > 20 && String(rec0, 16, 4, Charsets.ISO_8859_1) == "MOBI"
        val headerLength = if (isMobi) u32(rec0, 20).toInt() else 0
        val encoding = if (isMobi) u32(rec0, 28).toInt() else 1252
        val version = if (isMobi) u32(rec0, 36).toInt() else 0
        val firstImage = if (isMobi && headerLength >= 0x60) u32(rec0, 108).toInt() + recordBase else Int.MAX_VALUE
        val huffOffset = if (isMobi) u32(rec0, 112).toInt() + recordBase else 0
        val huffCount = if (isMobi) u32(rec0, 116).toInt() else 0
        val hasExth = isMobi && (u32(rec0, 128) and 0x40L) != 0L
        val extraFlags = if (isMobi && headerLength >= 0xE4 && rec0.size > 0xF4) u16(rec0, 0xF2) else 0
        val fullName: String? = if (isMobi) runCatching {
            val off = u32(rec0, 84).toInt(); val len = u32(rec0, 88).toInt()
            String(rec0, off, len, charset(encoding))
        }.getOrNull() else null
        val exth: Map<Int, List<ByteArray>> = if (hasExth) parseExth(rec0, 16 + headerLength) else emptyMap()
    }

    fun convert(bytes: ByteArray, fileName: String, out: File) {
        val db = Records(bytes)
        require(db.count > 1) { "Not a Kindle book" }
        // Combined MOBI + KF8 files start with the old-style part, which converts more faithfully: use it.
        val base = 0
        val h = Header(db[0], 0)
        if (h.encryption != 0) throw DrmException()

        val raw = readText(db, h, base)
        val charset = charset(h.encoding)
        val title = h.exth[503]?.firstOrNull()?.let { String(it, charset) } ?: h.fullName ?: fileName.substringBeforeLast('.')
        val author = h.exth[100]?.joinToString { String(it, charset) }
        val language = h.exth[524]?.firstOrNull()?.let { String(it, charset) } ?: "und"

        val book = EpubBuilder(title.trim(), author?.trim(), language.trim().ifBlank { "und" })

        // Pictures
        val imageNames = mutableMapOf<Int, String>() // 1-based image index -> file name
        if (h.firstImage in 1 until db.count) {
            var i = h.firstImage
            var n = 1
            while (i < db.count) {
                val r = db[i]
                if (r.size >= 4) {
                    val magic = String(r, 0, 4, Charsets.ISO_8859_1)
                    if (magic in setOf("FLIS", "FCIS", "SRCS", "RESC", "BOUN", "FDST", "DATP", "AUDI", "VIDE", "CRES", "CONT", "kind") ||
                        magic == "\u00e9\u008e\r\n"
                    ) {
                        if (magic == "FLIS" || magic == "BOUN" || magic == "CONT") break
                    } else if (looksLikeImage(r)) {
                        val mime = EpubBuilder.imageMime(r)
                        val name = "img$n.${EpubBuilder.imageExt(mime)}"
                        book.addImage(name, r, mime)
                        imageNames[n] = name
                    }
                }
                i++; n++
            }
        }
        h.exth[201]?.firstOrNull()?.let { u32(it, 0).toInt() + 1 }?.let { imageNames[it] }?.let(book::setCover)

        if (h.version >= 8) kf8(raw, charset, imageNames, book) else mobi6(raw, charset, imageNames, book)
        book.write(out)
    }

    // ---- Old-style MOBI ----

    private fun mobi6(raw: ByteArray, charset: java.nio.charset.Charset, images: Map<Int, String>, book: EpubBuilder) {
        // Work on a 1:1 byte/char view so "filepos" byte offsets can be used directly.
        var s = String(raw, Charsets.ISO_8859_1)
        val targets = Regex("""filepos\s*=\s*["']?0*(\d+)""", RegexOption.IGNORE_CASE).findAll(s)
            .mapNotNull { it.groupValues[1].toIntOrNull() }.filter { it in s.indices }.toSortedSet()
        if (targets.isNotEmpty()) {
            val sb = StringBuilder(s.length + targets.size * 24)
            var last = 0
            for (pos in targets) {
                // Don't insert inside a tag.
                var p = pos
                val lt = s.lastIndexOf('<', p - 1)
                val gt = s.lastIndexOf('>', p - 1)
                if (lt > gt) p = (s.indexOf('>', p).takeIf { it >= 0 } ?: s.length - 1) + 1
                if (p < last) continue
                sb.append(s, last, p).append("<a id=\"filepos$pos\"></a>")
                last = p
            }
            sb.append(s, last, s.length)
            s = sb.toString()
        }
        val text = String(s.toByteArray(Charsets.ISO_8859_1), charset)

        val bodyStart = Regex("<body[^>]*>", RegexOption.IGNORE_CASE).find(text)?.range?.last?.plus(1) ?: 0
        val bodyEnd = Regex("</body>", RegexOption.IGNORE_CASE).find(text, bodyStart)?.range?.first ?: text.length
        val body = text.substring(bodyStart, bodyEnd)
        val parts = body.split(Regex("<mbp:pagebreak\\s*/?>", RegexOption.IGNORE_CASE)).filter { it.isNotBlank() }

        val anchorChapter = mutableMapOf<String, Int>()
        parts.forEachIndexed { i, part ->
            Regex("""id="(filepos\d+)"""").findAll(part).forEach { anchorChapter[it.groupValues[1]] = i }
        }
        parts.forEachIndexed { i, part ->
            var html = part
                .replace(Regex("""<a([^>]*?)filepos\s*=\s*["']?0*(\d+)["']?""", RegexOption.IGNORE_CASE)) { m ->
                    val id = "filepos${m.groupValues[2]}"
                    val ch = anchorChapter[id]
                    val href = if (ch == null || ch == i) "#$id" else "${book.chapterFile(ch, strict = false)}#$id"
                    "<a${m.groupValues[1]}href=\"$href\""
                }
                .replace(Regex("""recindex\s*=\s*["']?0*(\d+)["']?""", RegexOption.IGNORE_CASE)) { m ->
                    val name = m.groupValues[1].toIntOrNull()?.let { images[it] }
                    if (name != null) "src=\"images/$name\"" else ""
                }
                .replace(Regex("</?mbp:[^>]*>", RegexOption.IGNORE_CASE), "")
            if (!html.contains('<')) html = "<p>${esc(html)}</p>"
            book.addChapter(EpubBuilder.Chapter(chapterTitle(html, i), html, strict = false))
        }
    }

    // ---- KF8 (AZW3) ----

    private fun kf8(raw: ByteArray, charset: java.nio.charset.Charset, images: Map<Int, String>, book: EpubBuilder) {
        val text = String(raw, charset)
        // Each file of the book starts with its own <html> skeleton; the text pieces follow it.
        val starts = Regex("<\\?xml|<html", RegexOption.IGNORE_CASE).findAll(text).map { it.range.first }.toMutableList()
        val cleaned = starts.filterIndexed { i, s -> i == 0 || s - starts[i - 1] > 40 || !text.regionMatches(starts[i - 1], "<?xml", 0, 5, true) }
        val bounds = (if (cleaned.isEmpty() || cleaned.first() > 0) listOf(0) + cleaned else cleaned) + text.length
        var index = 0
        for (k in 0 until bounds.size - 1) {
            var part = text.substring(bounds[k], bounds[k + 1])
            part = part
                .replace(Regex("<\\?xml[^>]*>", RegexOption.IGNORE_CASE), "")
                .replace(Regex("<!DOCTYPE[^>]*>", RegexOption.IGNORE_CASE), "")
                .replace(Regex("</?(html|body)[^>]*>", RegexOption.IGNORE_CASE), "")
                .replace(Regex("<head>.*?</head>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
                .replace(Regex("""kindle:embed:([0-9A-Va-v]{4})(\?[^"')\s]*)?""")) { m ->
                    val n = m.groupValues[1].uppercase().toInt(32)
                    images[n]?.let { "images/$it" } ?: ""
                }
                .replace(Regex("""href\s*=\s*"kindle:pos:[^"]*""""), "href=\"#\"")
                .replace(Regex("<link[^>]*kindle:flow[^>]*>", RegexOption.IGNORE_CASE), "")
            if (part.replace(Regex("<[^>]*>"), "").isBlank() && !part.contains("<img", ignoreCase = true)) continue
            book.addChapter(EpubBuilder.Chapter(chapterTitle(part, index), part, strict = false))
            index++
        }
    }

    private fun chapterTitle(html: String, index: Int): String {
        val m = Regex("<h[1-3][^>]*>(.*?)</h[1-3]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)
        val t = m?.groupValues?.get(1)?.replace(Regex("<[^>]*>"), "")?.let(::unescape)?.trim()?.replace(Regex("\\s+"), " ")
        return t?.takeIf { it.isNotBlank() && it.length < 120 } ?: "Chapter ${index + 1}"
    }

    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ")

    // ---- Text records ----

    private fun readText(db: Records, h: Header, base: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val huff = if (h.compression == 17480) HuffReader(List(h.huffCount) { db[h.huffOffset + it] }) else null
        for (i in 1..h.textRecords) {
            if (base + i >= db.count) break
            var rec = db[base + i]
            rec = rec.copyOf(rec.size - trailingSize(rec, h.extraFlags))
            val chunk = when (h.compression) {
                1 -> rec
                2 -> palmDoc(rec)
                17480 -> huff!!.unpack(rec)
                else -> error("Unsupported compression ${h.compression}")
            }
            out.write(chunk)
        }
        return out.toByteArray()
    }

    private fun trailingSize(rec: ByteArray, flags: Int): Int {
        var size = 0
        var f = flags shr 1
        while (f != 0) {
            if (f and 1 != 0) size += backwardInt(rec, rec.size - size)
            f = f shr 1
        }
        if (flags and 1 != 0 && rec.size - size - 1 >= 0) size += (rec[rec.size - size - 1].toInt() and 3) + 1
        return size.coerceAtMost(rec.size)
    }

    private fun backwardInt(rec: ByteArray, end: Int): Int {
        val bytes = mutableListOf<Int>()
        var i = end - 1
        while (i >= 0 && i >= end - 4) {
            val b = rec[i].toInt() and 0xFF
            bytes += b and 0x7F
            if (b and 0x80 != 0) break
            i--
        }
        var v = 0
        bytes.asReversed().forEach { v = (v shl 7) or it }
        return v
    }

    private fun palmDoc(src: ByteArray): ByteArray {
        var i = 0
        var o = ByteArray(src.size * 8 + 16)
        var n = 0
        fun put(b: Int) {
            if (n >= o.size) o = o.copyOf(o.size * 2)
            o[n++] = b.toByte()
        }
        while (i < src.size) {
            val c = src[i++].toInt() and 0xFF
            when (c) {
                0 -> put(0)
                in 1..8 -> repeat(c) { if (i < src.size) put(src[i++].toInt()) }
                in 9..0x7F -> put(c)
                in 0x80..0xBF -> {
                    if (i >= src.size) break
                    val v = ((c shl 8) or (src[i++].toInt() and 0xFF)) and 0x3FFF
                    val dist = v shr 3
                    val len = (v and 7) + 3
                    if (dist in 1..n) repeat(len) { put(o[n - dist].toInt()) }
                }
                else -> { put(' '.code); put(c xor 0x80) }
            }
        }
        return o.copyOf(n)
    }

    /** Kindle's Huffman/dictionary compression (HUFF + CDIC records). */
    private class HuffReader(records: List<ByteArray>) {
        private val dict1 = LongArray(256 * 3) // codelen, term, maxcode
        private val minCode = LongArray(33)
        private val maxCode = LongArray(33)
        private val dictionary = mutableListOf<ByteArray?>()
        private val dictFlag = mutableListOf<Boolean>()

        init {
            val huff = records.first()
            require(String(huff, 0, 4, Charsets.ISO_8859_1) == "HUFF") { "Bad Huffman table" }
            val off1 = u32(huff, 8).toInt()
            val off2 = u32(huff, 12).toInt()
            for (j in 0 until 256) {
                val v = u32(huff, off1 + j * 4)
                val codeLen = v and 0x1F
                val term = v and 0x80
                val max = v ushr 8
                dict1[j * 3] = codeLen
                dict1[j * 3 + 1] = term
                dict1[j * 3 + 2] = ((max + 1) shl (32 - codeLen.toInt())) - 1
            }
            minCode[0] = 0; maxCode[0] = 0
            for (codeLen in 1..32) {
                val mn = u32(huff, off2 + (codeLen - 1) * 8)
                val mx = u32(huff, off2 + (codeLen - 1) * 8 + 4)
                minCode[codeLen] = mn shl (32 - codeLen)
                maxCode[codeLen] = ((mx + 1) shl (32 - codeLen)) - 1
            }
            records.drop(1).forEach { cdic ->
                require(String(cdic, 0, 4, Charsets.ISO_8859_1) == "CDIC") { "Bad Huffman dictionary" }
                val phrases = u32(cdic, 8).toInt()
                val bits = u32(cdic, 12).toInt()
                val n = minOf(1 shl bits, phrases - dictionary.size)
                for (k in 0 until n) {
                    val off = u16(cdic, 16 + k * 2)
                    val blen = u16(cdic, 16 + off)
                    val start = 18 + off
                    val len = blen and 0x7FFF
                    dictionary += cdic.copyOfRange(start, (start + len).coerceAtMost(cdic.size))
                    dictFlag += (blen and 0x8000) != 0
                }
            }
        }

        fun unpack(input: ByteArray): ByteArray {
            val data = input.copyOf(input.size + 8)
            var bitsLeft = input.size * 8L
            var pos = 0
            var x = u64(data, pos)
            var n = 32
            val out = ByteArrayOutputStream(input.size * 3)
            while (true) {
                if (n <= 0) {
                    pos += 4
                    x = u64(data, pos)
                    n += 32
                }
                val code = (x ushr n) and 0xFFFFFFFFL
                val top = (code ushr 24).toInt()
                var codeLen = dict1[top * 3].toInt()
                val term = dict1[top * 3 + 1]
                var max = dict1[top * 3 + 2]
                if (term == 0L) {
                    while (codeLen < 32 && code < minCode[codeLen]) codeLen++
                    max = maxCode[codeLen]
                }
                n -= codeLen
                bitsLeft -= codeLen
                if (bitsLeft < 0 || codeLen == 0) break
                val r = ((max - code) ushr (32 - codeLen)).toInt()
                if (r !in dictionary.indices) break
                var slice = dictionary[r] ?: break
                if (!dictFlag[r]) {
                    dictionary[r] = null
                    slice = unpack(slice)
                    dictionary[r] = slice
                    dictFlag[r] = true
                }
                out.write(slice)
            }
            return out.toByteArray()
        }
    }

    // ---- Helpers ----

    private fun parseExth(rec0: ByteArray, start: Int): Map<Int, List<ByteArray>> {
        if (start + 12 > rec0.size || String(rec0, start, 4, Charsets.ISO_8859_1) != "EXTH") return emptyMap()
        val count = u32(rec0, start + 8).toInt()
        val map = mutableMapOf<Int, MutableList<ByteArray>>()
        var p = start + 12
        repeat(count) {
            if (p + 8 > rec0.size) return map
            val type = u32(rec0, p).toInt()
            val len = u32(rec0, p + 4).toInt()
            if (len < 8 || p + len > rec0.size) return map
            map.getOrPut(type) { mutableListOf() } += rec0.copyOfRange(p + 8, p + len)
            p += len
        }
        return map
    }

    private fun looksLikeImage(r: ByteArray): Boolean = r.size > 8 && (
        (r[0] == 0xFF.toByte() && r[1] == 0xD8.toByte()) ||
            (r[0] == 0x89.toByte() && r[1] == 'P'.code.toByte()) ||
            (r[0] == 'G'.code.toByte() && r[1] == 'I'.code.toByte() && r[2] == 'F'.code.toByte()) ||
            (r[0] == 'B'.code.toByte() && r[1] == 'M'.code.toByte())
        )

    private fun charset(code: Int) = if (code == 65001) Charsets.UTF_8 else java.nio.charset.Charset.forName("windows-1252")

    private fun u16(b: ByteArray, o: Int): Int = if (o + 2 > b.size) 0 else ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    private fun u32(b: ByteArray, o: Int): Long = if (o + 4 > b.size) 0 else
        ((b[o].toLong() and 0xFF) shl 24) or ((b[o + 1].toLong() and 0xFF) shl 16) or ((b[o + 2].toLong() and 0xFF) shl 8) or (b[o + 3].toLong() and 0xFF)
    private fun u64(b: ByteArray, o: Int): Long = (u32(b, o) shl 32) or u32(b, o + 4)
}
