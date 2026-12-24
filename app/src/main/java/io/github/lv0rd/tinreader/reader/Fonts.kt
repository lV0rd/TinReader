package io.github.lv0rd.tinreader.reader

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.file.FileResource
import org.readium.r2.shared.util.resource.Resource
import java.io.File
import java.io.InputStream

/** Fonts you added yourself (TTF or OTF files), kept in the app's private storage. */
class FontStore(private val context: Context) {

    private val dir get() = File(context.filesDir, "fonts").apply { mkdirs() }
    private val _names = MutableStateFlow(list())
    val names: StateFlow<List<String>> = _names

    private fun list() = files().map { it.name }.sortedBy { it.lowercase() }

    fun files(): List<File> = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }.orEmpty()
    fun has(name: String) = file(name)?.exists() == true
    fun file(name: String): File? = if ('/' in name || name.startsWith(".")) null else File(dir, name)

    /** Copies a picked font file in. Returns its name, or fails with a message to show. */
    fun import(uri: Uri): Result<String> = runCatching {
        val shown = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: uri.lastPathSegment ?: "font.ttf"
        val name = clean(shown)
        val ok = context.contentResolver.openInputStream(uri)?.use { store(name, it) } ?: false
        if (!ok) error(tr(R.string.font_not_supported, shown))
        name
    }

    /** From a backup. A font that's already here is left alone. */
    fun restore(name: String, input: InputStream) {
        val clean = clean(name)
        if (!has(clean)) store(clean, input)
    }

    fun delete(name: String) {
        file(name)?.delete()
        _names.value = list()
    }

    private fun store(name: String, input: InputStream): Boolean {
        val part = File(dir, "$name.part")
        part.outputStream().use { input.copyTo(it) }
        if (!isFont(part)) { part.delete(); return false }
        part.renameTo(File(dir, name))
        _names.value = list()
        return true
    }

    private fun clean(name: String) = name.substringAfterLast('/').replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").trimStart('.', ' ').ifBlank { "font.ttf" }

    private fun isFont(f: File): Boolean {
        val head = ByteArray(4)
        if (f.inputStream().use { it.read(head) } < 4) return false
        val tag = String(head, Charsets.ISO_8859_1)
        return tag == "OTTO" || tag == "true" || tag == "wOFF" || tag == "wOF2" || head.contentEquals(byteArrayOf(0, 1, 0, 0))
    }

    /**
     * The reader's pages can only load files that belong to the book, so your fonts are offered to
     * every opened book under a folder name no real book uses.
     */
    val container: Container<Resource> = object : Container<Resource> {
        override val entries: Set<Url> = emptySet()
        override fun get(url: Url): Resource? {
            val path = url.path?.trimStart('/') ?: return null
            if (!path.startsWith(FOLDER)) return null
            return file(path.removePrefix(FOLDER))?.takeIf { it.exists() }?.let { FileResource(it) }
        }
        override fun close() {}
    }

    companion object {
        private const val FOLDER = "tinreader-fonts/"
        fun url(name: String) = Url("https://readium/publication/" + FOLDER + Uri.encode(name))!!
        fun label(name: String) = name.substringBeforeLast('.').replace('_', ' ')
        fun family(name: String) = "TinReader " + name.substringBeforeLast('.')
    }
}
