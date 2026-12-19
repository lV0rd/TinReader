package app.lumen.reader

import android.app.Application
import android.content.Context
import androidx.room.Room
import app.lumen.reader.data.AppDatabase
import app.lumen.reader.data.BookImporter
import app.lumen.reader.reader.ReaderPrefsStore
import app.lumen.reader.reader.ReaderRepository
import app.lumen.reader.ui.AppThemeStore
import org.readium.adapter.pdfium.document.PdfiumDocumentFactory
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File

class LumenApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Simple manual dependency container. */
class AppContainer(context: Context) {
    val db: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "lumen.db").build()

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

    val appTheme = AppThemeStore(context)
    val readerPrefs = ReaderPrefsStore(context)
    val importer = BookImporter(context, this)
    val readerRepository = ReaderRepository(this)

    /** Opens a book file with Readium. Returns null if the file is unsupported or damaged. */
    suspend fun openPublication(file: File): Publication? {
        val asset = when (val r = assetRetriever.retrieve(file.toUrl())) {
            is Try.Success -> r.value
            is Try.Failure -> return null
        }
        return when (val r = publicationOpener.open(asset, allowUserInteraction = false)) {
            is Try.Success -> r.value
            is Try.Failure -> {
                asset.close()
                null
            }
        }
    }
}
