package io.github.lv0rd.tinreader

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.Room
import io.github.lv0rd.tinreader.data.AppDatabase
import io.github.lv0rd.tinreader.data.Book
import io.github.lv0rd.tinreader.data.BookImporter
import io.github.lv0rd.tinreader.data.FolderScanner
import io.github.lv0rd.tinreader.reader.ReaderPrefsStore
import io.github.lv0rd.tinreader.reader.ReaderRepository
import io.github.lv0rd.tinreader.ui.AppThemeStore
import org.readium.adapter.pdfium.document.PdfiumDocumentFactory
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.shared.util.toUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File

class TinReaderApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        io.github.lv0rd.tinreader.ui.Strings.context = this
        container = AppContainer(this)
    }
}

/** Simple manual dependency container. */
class AppContainer(context: Context) {
    val db: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "tinreader.db")
        .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5)
        .build()

    private val httpClient = DefaultHttpClient()
    private val assetRetriever = AssetRetriever(context.contentResolver, httpClient)
    private val publicationOpener = PublicationOpener(
        publicationParser = DefaultPublicationParser(
            context,
            httpClient = httpClient,
            assetRetriever = assetRetriever,
            pdfFactory = PdfiumDocumentFactory(context),
        ),
    )

    val app: Application = context.applicationContext as Application
    /** For work that must finish even when a screen closes (saving stats, syncing). */
    val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    val appTheme = AppThemeStore(context)
    val fonts = io.github.lv0rd.tinreader.reader.FontStore(context)
    val readerPrefs = ReaderPrefsStore(context, fonts)
    val importer = BookImporter(context, this)
    val folderScanner = FolderScanner(context, this)
    val readerRepository = ReaderRepository(this)
    val updater = io.github.lv0rd.tinreader.update.Updater(context)
    val backup = io.github.lv0rd.tinreader.backup.BackupManager(context, this)
    val sync = io.github.lv0rd.tinreader.backup.WebDavSync(context, backup)

    suspend fun openPublication(file: File): Publication? = openPublication(file.toUrl())

    suspend fun openPublication(uri: Uri): Publication? {
        val url: AbsoluteUrl = uri.toAbsoluteUrl() ?: return null
        return openPublication(url)
    }

    /** Opens a book with Readium. Returns null if the file is unsupported, damaged or no longer reachable. */
    suspend fun openPublication(url: AbsoluteUrl): Publication? {
        val asset = when (val r = assetRetriever.retrieve(url)) {
            is Try.Success -> r.value
            is Try.Failure -> return null
        }
        return when (val r = publicationOpener.open(asset, allowUserInteraction = false, onCreatePublication = {
            container = org.readium.r2.shared.util.data.CompositeContainer(container, fonts.container)
        })) {
            is Try.Success -> r.value
            is Try.Failure -> {
                asset.close()
                null
            }
        }
    }

    suspend fun openPublication(book: Book): Publication? =
        // A converted book is read from its converted copy, even if it came from one of your folders.
        if (book.filePath.isNotEmpty()) openPublication(File(book.filePath))
        else book.sourceUri?.let { openPublication(Uri.parse(it)) }
}
