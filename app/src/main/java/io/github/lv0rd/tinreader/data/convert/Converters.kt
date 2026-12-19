package io.github.lv0rd.tinreader.data.convert

import com.github.junrar.Archive
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Formats read through a one-time conversion on import, into EPUB (text) or CBZ (comics). */
object Converters {

    /** File types the library accepts, by extension. */
    val readable = setOf("epub", "pdf", "cbz", "cbr", "txt", "fb2", "mobi", "azw", "azw3", "prc", "kf8")
    val mimeTypes = setOf(
        "application/epub+zip", "application/pdf",
        "application/vnd.comicbook+zip", "application/x-cbz", "application/vnd.comicbook-rar", "application/x-cbr",
        "application/x-fictionbook+xml", "application/x-mobipocket-ebook", "application/vnd.amazon.ebook",
    )

    fun extension(name: String): String {
        val lower = name.lowercase()
        return if (lower.endsWith(".fb2.zip")) "fb2" else lower.substringAfterLast('.', "")
    }

    fun isReadable(name: String) = extension(name) in readable

    fun needsConversion(name: String) = extension(name) in setOf("cbr", "txt", "fb2", "mobi", "azw", "azw3", "prc", "kf8")

    /** Converts [input] to a book the reader opens; returns the new file, named [outBase] + .epub or .cbz. */
    fun convert(input: File, name: String, outDir: File, outBase: String): File {
        val ext = extension(name)
        return when (ext) {
            "cbr" -> File(outDir, "$outBase.cbz").also { rarToCbz(input, it) }
            else -> {
                val out = File(outDir, "$outBase.epub")
                val bytes = input.readBytes()
                when (ext) {
                    "txt" -> TxtConverter.convert(bytes, name, out)
                    "fb2" -> Fb2Converter.convert(bytes, name, out)
                    else -> MobiConverter.convert(bytes, name, out)
                }
                out
            }
        }
    }

    private val imageExt = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")

    /** Comic in a RAR archive -> the same pages in a ZIP (CBZ). Some ".cbr" files are already ZIPs. */
    private fun rarToCbz(input: File, out: File) {
        val head = input.inputStream().use { s -> ByteArray(2).also { s.read(it) } }
        if (head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()) {
            input.copyTo(out, overwrite = true)
            return
        }
        Archive(input).use { rar ->
            val pages = rar.fileHeaders
                .filter { !it.isDirectory && it.fileName.substringAfterLast('.').lowercase() in imageExt }
                .sortedWith(compareBy(NaturalOrder) { it.fileName.replace('\\', '/') })
            require(pages.isNotEmpty()) { "No pages found in this comic" }
            ZipOutputStream(out.outputStream().buffered()).use { zip ->
                pages.forEachIndexed { i, fh ->
                    val ext = fh.fileName.substringAfterLast('.').lowercase()
                    // Pages are already compressed images: store them as they are.
                    zip.setLevel(0)
                    zip.putNextEntry(ZipEntry("%04d.%s".format(i + 1, ext)))
                    rar.extractFile(fh, zip)
                    zip.closeEntry()
                }
            }
        }
    }

    /** "page2" before "page10". */
    object NaturalOrder : Comparator<String> {
        private val chunk = Regex("\\d+|\\D+")
        override fun compare(a: String, b: String): Int {
            val x = chunk.findAll(a.lowercase()).map { it.value }.toList()
            val y = chunk.findAll(b.lowercase()).map { it.value }.toList()
            for (i in 0 until minOf(x.size, y.size)) {
                val p = x[i]; val q = y[i]
                val c = if (p[0].isDigit() && q[0].isDigit()) {
                    p.trimStart('0').length.compareTo(q.trimStart('0').length).takeIf { it != 0 } ?: p.trimStart('0').compareTo(q.trimStart('0'))
                } else p.compareTo(q)
                if (c != 0) return c
            }
            return x.size.compareTo(y.size)
        }
    }
}
