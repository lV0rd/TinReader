package app.lumen.reader.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import app.lumen.reader.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.cover
import java.io.File
import java.util.UUID

/** Copies a picked file into private storage, reads its metadata and cover, and adds it to the library. */
class BookImporter(private val context: Context, private val container: AppContainer) {

    private val booksDir get() = File(context.filesDir, "books").apply { mkdirs() }
    private val coversDir get() = File(context.filesDir, "covers").apply { mkdirs() }

    suspend fun import(uri: Uri): Result<Book> = withContext(Dispatchers.IO) {
        runCatching {
            val name = displayName(uri) ?: "book"
            val ext = name.substringAfterLast('.', "").lowercase().ifBlank { "bin" }
            val file = File(booksDir, "${UUID.randomUUID()}.$ext")

            val input = context.contentResolver.openInputStream(uri)
                ?: error("Couldn't read $name")
            input.use { inp -> file.outputStream().use { out -> inp.copyTo(out) } }

            val publication = container.openPublication(file)
            if (publication == null) {
                file.delete()
                error("Unsupported or damaged file: $name")
            }

            try {
                val format = when {
                    publication.conformsTo(Publication.Profile.EPUB) -> "epub"
                    publication.conformsTo(Publication.Profile.PDF) -> "pdf"
                    else -> {
                        file.delete()
                        error("This format isn't supported yet: $name")
                    }
                }

                val coverFile = publication.cover()?.let { bitmap ->
                    File(coversDir, "${file.nameWithoutExtension}.jpg").also { f ->
                        f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                    }
                }

                val book = Book(
                    title = publication.metadata.title?.takeIf { it.isNotBlank() }
                        ?: name.substringBeforeLast('.'),
                    author = publication.metadata.authors.joinToString { it.name }.ifBlank { null },
                    filePath = file.absolutePath,
                    format = format,
                    coverPath = coverFile?.absolutePath,
                )
                book.copy(id = container.db.bookDao().insert(book))
            } finally {
                publication.close()
            }
        }
    }

    suspend fun delete(book: Book) = withContext(Dispatchers.IO) {
        container.db.bookDao().delete(book)
        File(book.filePath).delete()
        book.coverPath?.let { File(it).delete() }
    }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?: uri.lastPathSegment
}
