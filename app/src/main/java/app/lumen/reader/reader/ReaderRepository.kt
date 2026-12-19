package app.lumen.reader.reader

import app.lumen.reader.AppContainer
import app.lumen.reader.data.Book
import org.readium.r2.shared.publication.Publication
import java.io.File

/**
 * Keeps opened publications in memory. A book is opened here *before* ReaderActivity starts,
 * because Readium's navigator fragment needs the publication when the activity is created.
 */
class ReaderRepository(private val container: AppContainer) {

    class OpenedBook(val book: Book, val publication: Publication)

    private val opened = mutableMapOf<Long, OpenedBook>()

    fun get(bookId: Long): OpenedBook? = opened[bookId]

    suspend fun open(bookId: Long): Result<Unit> {
        if (opened.containsKey(bookId)) return Result.success(Unit)
        val book = container.db.bookDao().get(bookId)
            ?: return Result.failure(IllegalStateException("Book not found"))
        val file = File(book.filePath)
        if (!file.exists()) return Result.failure(IllegalStateException("The book file is missing"))
        val publication = container.openPublication(file)
            ?: return Result.failure(IllegalStateException("Couldn't open \"${book.title}\""))
        opened[bookId] = OpenedBook(book, publication)
        container.db.bookDao().touch(bookId)
        return Result.success(Unit)
    }

    fun close(bookId: Long) {
        opened.remove(bookId)?.publication?.close()
    }
}
