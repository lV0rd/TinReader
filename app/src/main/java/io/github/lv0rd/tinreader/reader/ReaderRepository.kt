package io.github.lv0rd.tinreader.reader

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import io.github.lv0rd.tinreader.AppContainer
import io.github.lv0rd.tinreader.data.Book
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
            ?: return Result.failure(IllegalStateException(tr(R.string.book_not_found)))
        if (book.filePath.isNotEmpty() && !File(book.filePath).exists()) {
            return Result.failure(IllegalStateException(tr(R.string.book_file_missing)))
        }
        val publication = container.openPublication(book)
            ?: return Result.failure(
                IllegalStateException(
                    if (book.filePath.isEmpty()) tr(R.string.couldnt_open_moved, book.title)
                    else tr(R.string.couldnt_open_named, book.title)
                )
            )
        opened[bookId] = OpenedBook(book, publication)
        container.db.bookDao().touch(bookId)
        return Result.success(Unit)
    }

    fun close(bookId: Long) {
        opened.remove(bookId)?.publication?.close()
    }
}
