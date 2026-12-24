package io.github.lv0rd.tinreader.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "books", indices = [Index("sourceUri"), Index("seriesId")])
data class Book(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String?,
    /** Absolute path of the app's private copy of the file. Empty for books read in place from a folder. */
    val filePath: String,
    /** content:// URI of a book read in place from a scanned folder; null for copied files. */
    val sourceUri: String? = null,
    /** "epub" or "pdf". */
    val format: String,
    val coverPath: String?,
    /** 0.0 - 1.0 through the whole book. */
    val progression: Double = 0.0,
    /** Readium Locator serialized as JSON: the exact reading position. */
    val locatorJson: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long? = null,
    /** Your own order in "My order" sorting (All books). New books go to the end. */
    @ColumnInfo(defaultValue = "0") val sortOrder: Long = System.currentTimeMillis(),
    /** When you finished it: set by you, or automatically at 99%. Null = not finished. */
    val finishedAt: Long? = null,
    /** The series you put it in; null = none. Never set automatically. */
    val seriesId: Long? = null,
    /** Your order of volumes in the series. */
    @ColumnInfo(defaultValue = "0") val seriesPosition: Long = 0,
)

/** A series you made: its volumes show as one stack in the library. */
@Entity(tableName = "series")
data class Series(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Who's who: a note about a character. Shown in every volume of the series the book is in. */
@Entity(
    tableName = "characters",
    foreignKeys = [ForeignKey(
        entity = Book::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("bookId")],
)
data class CharacterNote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val name: String,
    val note: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "highlights",
    foreignKeys = [ForeignKey(
        entity = Book::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("bookId")],
)
data class Highlight(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val locatorJson: String,
    val text: String,
    /** ARGB color. */
    val color: Int,
    val note: String?,
    val chapter: String?,
    val progression: Double,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [ForeignKey(
        entity = Book::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("bookId")],
)
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val locatorJson: String,
    val chapter: String?,
    val progression: Double,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "shelves")
data class Shelf(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    /** Your own order of shelves. New shelves go to the end. */
    val position: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "book_shelf",
    primaryKeys = ["bookId", "shelfId"],
    foreignKeys = [
        ForeignKey(entity = Book::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Shelf::class, parentColumns = ["id"], childColumns = ["shelfId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("shelfId")],
)
data class BookShelf(
    val bookId: Long,
    val shelfId: Long,
    /** Your own order of books on this shelf. Newly added books go to the end. */
    val position: Long = System.currentTimeMillis(),
)

/** A folder the user picked; it's rescanned for new books. */
@Entity(tableName = "folders", indices = [Index(value = ["treeUri"], unique = true)])
data class LibraryFolder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val treeUri: String,
    val name: String,
    val addedAt: Long = System.currentTimeMillis(),
)

/** Time spent reading one book on one day (local calendar day), for reading stats. Kept if the book is removed. */
@Entity(tableName = "reading_days", primaryKeys = ["day", "bookId"], indices = [Index("bookId")])
data class ReadingDay(
    /** Days since 1970-01-01 in your time zone. */
    val day: Long,
    val bookId: Long,
    val seconds: Long,
    val pages: Int,
)
