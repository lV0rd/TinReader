package io.github.lv0rd.tinreader.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.use

/** The pictures in an EPUB: covers, colour pages and illustrations. */
class BookImages(private val publication: Publication) {

    val links: List<Link> = (publication.readingOrder + publication.resources)
        .filter { it.mediaType?.isBitmap == true }
        .distinctBy { it.url().toString() }

    private val gate = Semaphore(3)

    /** Finds a picture from the address the page shows it with. */
    fun indexOf(src: String): Int {
        val path = android.net.Uri.decode(src.substringBefore('#').substringBefore('?')).substringAfter("readium/publication/", "")
        if (path.isEmpty()) return -1
        return links.indexOfFirst { android.net.Uri.decode(it.url().toString()).trimStart('/') == path.trimStart('/') }
    }

    suspend fun bytes(link: Link): ByteArray? = withContext(Dispatchers.IO) {
        publication.get(link)?.use { it.read().getOrNull() }
    }

    /** Decodes a picture no larger than about [max] pixels a side. */
    suspend fun bitmap(link: Link, max: Int): Bitmap? = gate.withPermit {
        val data = bytes(link) ?: return null
        withContext(Dispatchers.Default) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= max) sample *= 2
                BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
}
