package io.github.lv0rd.tinreader.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY COALESCE(lastOpenedAt, addedAt) DESC")
    fun observeAll(): Flow<List<Book>>

    @Query(
        "SELECT b.* FROM books b INNER JOIN book_shelf bs ON bs.bookId = b.id " +
            "WHERE bs.shelfId = :shelfId ORDER BY bs.position, b.id"
    )
    fun observeOnShelf(shelfId: Long): Flow<List<Book>>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun get(id: Long): Book?

    @Query("SELECT * FROM books")
    suspend fun all(): List<Book>

    /** The book you're reading now: opened most recently and not finished. */
    @Query("SELECT * FROM books WHERE lastOpenedAt IS NOT NULL AND finishedAt IS NULL ORDER BY lastOpenedAt DESC LIMIT 1")
    suspend fun current(): Book?

    @Update
    suspend fun update(book: Book)

    @Query("SELECT * FROM books WHERE id IN (:ids)")
    suspend fun getAll(ids: List<Long>): List<Book>

    @Query("SELECT sourceUri FROM books WHERE sourceUri IS NOT NULL")
    suspend fun sourceUris(): List<String>

    @Query("SELECT * FROM books WHERE sourceUri LIKE :prefix || '%'")
    suspend fun inFolder(prefix: String): List<Book>

    @Insert
    suspend fun insert(book: Book): Long

    @Query("UPDATE books SET progression = :progression, locatorJson = :locatorJson, lastOpenedAt = :time WHERE id = :id")
    suspend fun updateProgress(id: Long, progression: Double, locatorJson: String, time: Long = System.currentTimeMillis())

    @Query("UPDATE books SET sortOrder = :order WHERE id = :id")
    suspend fun setSortOrder(id: Long, order: Long)

    @Query("UPDATE books SET finishedAt = :time WHERE id IN (:ids)")
    suspend fun setFinished(ids: List<Long>, time: Long?)

    @Query("UPDATE books SET finishedAt = :time WHERE id = :id AND finishedAt IS NULL")
    suspend fun markFinishedIfUnset(id: Long, time: Long = System.currentTimeMillis())

    @Query("UPDATE books SET lastOpenedAt = :time WHERE id = :id")
    suspend fun touch(id: Long, time: Long = System.currentTimeMillis())

    @Delete
    suspend fun delete(book: Book)
}

data class ShelfWithCount(@Embedded val shelf: Shelf, val bookCount: Int)
data class ShelfMembership(val shelfId: Long, val n: Int)

@Dao
interface ShelfDao {
    @Query(
        "SELECT s.*, (SELECT COUNT(*) FROM book_shelf bs WHERE bs.shelfId = s.id) AS bookCount " +
            "FROM shelves s ORDER BY s.position, s.id"
    )
    fun observeAll(): Flow<List<ShelfWithCount>>

    /** For the given books: how many of them are on each shelf. */
    @Query("SELECT shelfId, COUNT(*) AS n FROM book_shelf WHERE bookId IN (:bookIds) GROUP BY shelfId")
    fun observeMembership(bookIds: List<Long>): Flow<List<ShelfMembership>>

    @Insert
    suspend fun insert(shelf: Shelf): Long

    @Query("UPDATE shelves SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE shelves SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Long)

    @Query("UPDATE book_shelf SET position = :position WHERE shelfId = :shelfId AND bookId = :bookId")
    suspend fun setBookPosition(shelfId: Long, bookId: Long, position: Long)

    @Query("DELETE FROM shelves WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addBooks(links: List<BookShelf>)

    @Query("SELECT * FROM shelves")
    suspend fun allShelves(): List<Shelf>

    @Query("SELECT * FROM book_shelf")
    suspend fun allLinks(): List<BookShelf>

    @Query("DELETE FROM book_shelf WHERE shelfId = :shelfId AND bookId IN (:bookIds)")
    suspend fun removeBooks(shelfId: Long, bookIds: List<Long>)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<LibraryFolder>>

    @Query("SELECT * FROM folders")
    suspend fun getAll(): List<LibraryFolder>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(folder: LibraryFolder): Long

    @Delete
    suspend fun delete(folder: LibraryFolder)
}

data class DayTotal(val day: Long, val seconds: Long, val pages: Int)
data class BookTotal(val bookId: Long, val seconds: Long, val pages: Int, val lastDay: Long)

@Dao
interface StatsDao {
    // (Two statements instead of an "upsert": Android 8-10 ship an SQLite without it.)
    @Query("INSERT OR IGNORE INTO reading_days (day, bookId, seconds, pages) VALUES (:day, :bookId, 0, 0)")
    suspend fun ensure(day: Long, bookId: Long)

    @Query("UPDATE reading_days SET seconds = seconds + :seconds, pages = pages + :pages WHERE day = :day AND bookId = :bookId")
    suspend fun increment(day: Long, bookId: Long, seconds: Long, pages: Int)

    @Query("UPDATE reading_days SET seconds = MAX(seconds, :seconds), pages = MAX(pages, :pages) WHERE day = :day AND bookId = :bookId")
    suspend fun keepLarger(day: Long, bookId: Long, seconds: Long, pages: Int)

    /** Adds reading time to a day, creating the row if needed. */
    @Transaction
    suspend fun add(day: Long, bookId: Long, seconds: Long, pages: Int) {
        ensure(day, bookId)
        increment(day, bookId, seconds, pages)
    }

    /** Keeps the larger value per day and book (used when restoring a backup). */
    @Transaction
    suspend fun merge(day: Long, bookId: Long, seconds: Long, pages: Int) {
        ensure(day, bookId)
        keepLarger(day, bookId, seconds, pages)
    }

    @Query("SELECT day, SUM(seconds) AS seconds, SUM(pages) AS pages FROM reading_days GROUP BY day ORDER BY day")
    fun observeDays(): Flow<List<DayTotal>>

    @Query("SELECT bookId, SUM(seconds) AS seconds, SUM(pages) AS pages, MAX(day) AS lastDay FROM reading_days GROUP BY bookId ORDER BY seconds DESC")
    fun observeBooks(): Flow<List<BookTotal>>

    @Query("SELECT * FROM reading_days")
    suspend fun all(): List<ReadingDay>
}

@Dao
interface HighlightDao {
    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY progression")
    fun observe(bookId: Long): Flow<List<Highlight>>

    @Query("SELECT * FROM highlights")
    suspend fun all(): List<Highlight>

    @Insert
    suspend fun insert(highlight: Highlight): Long

    @Update
    suspend fun update(highlight: Highlight)

    @Delete
    suspend fun delete(highlight: Highlight)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY progression")
    fun observe(bookId: Long): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks")
    suspend fun all(): List<Bookmark>

    @Insert
    suspend fun insert(bookmark: Bookmark): Long

    @Delete
    suspend fun delete(bookmark: Bookmark)
}

@Database(
    entities = [Book::class, Highlight::class, Bookmark::class, Shelf::class, BookShelf::class, LibraryFolder::class, ReadingDay::class],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun highlightDao(): HighlightDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun shelfDao(): ShelfDao
    abstract fun folderDao(): FolderDao
    abstract fun statsDao(): StatsDao

    companion object {
        /** v3 -> v4: reading stats. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reading_days` (`day` INTEGER NOT NULL, `bookId` INTEGER NOT NULL, " +
                        "`seconds` INTEGER NOT NULL, `pages` INTEGER NOT NULL, PRIMARY KEY(`day`, `bookId`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reading_days_bookId` ON `reading_days` (`bookId`)")
            }
        }

        /** v2 -> v3: finished books. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `finishedAt` INTEGER")
            }
        }

        /** v1 -> v2: shelves, scanned folders, books read in place. Keeps existing books and highlights. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `sourceUri` TEXT")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_books_sourceUri` ON `books` (`sourceUri`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `shelves` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `position` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `book_shelf` (`bookId` INTEGER NOT NULL, `shelfId` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`bookId`, `shelfId`), " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`shelfId`) REFERENCES `shelves`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_book_shelf_shelfId` ON `book_shelf` (`shelfId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `folders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`treeUri` TEXT NOT NULL, `name` TEXT NOT NULL, `addedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_folders_treeUri` ON `folders` (`treeUri`)")
            }
        }
    }
}
