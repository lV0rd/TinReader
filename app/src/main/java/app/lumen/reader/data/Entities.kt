package app.lumen.reader.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class Book(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String?,
    /** Absolute path of the app's private copy of the file. */
    val filePath: String,
    /** "epub" or "pdf". */
    val format: String,
    val coverPath: String?,
    /** 0.0 - 1.0 through the whole book. */
    val progression: Double = 0.0,
    /** Readium Locator serialized as JSON: the exact reading position. */
    val locatorJson: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long? = null,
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
