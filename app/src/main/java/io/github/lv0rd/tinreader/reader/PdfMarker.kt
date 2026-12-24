package io.github.lv0rd.tinreader.reader

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.models.selection.SelectionBoundary
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.view.MotionEvent
import com.github.barteksc.pdfviewer.PDFView
import com.github.barteksc.pdfviewer.PdfGeometry
import io.github.lv0rd.tinreader.data.Book
import io.github.lv0rd.tinreader.data.Highlight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Locator
import java.io.File
import java.util.Locale

/** A marked part of a PDF page: rectangles from 0 to 1 across the page, and the text in them (empty on scans). */
data class PdfMark(val page: Int, val rects: List<RectF>, val text: String)

private const val RECTS_KEY = "tinreaderRects"

/** Stores the marked rectangles in the locator, so a PDF highlight is saved and backed up like any other. */
fun Locator.withRects(rects: List<RectF>): Locator = copy(
    locations = locations.copy(
        otherLocations = locations.otherLocations + (RECTS_KEY to rects.joinToString(";") {
            String.format(Locale.ROOT, "%.5f,%.5f,%.5f,%.5f", it.left, it.top, it.right, it.bottom)
        }),
    ),
)

fun Locator.pdfRects(): List<RectF> = (locations.otherLocations[RECTS_KEY] as? String)?.split(';')?.mapNotNull { r ->
    r.split(',').mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 4 }?.let { RectF(it[0], it[1], it[2], it[3]) }
}.orEmpty()

/** 0-based page of a PDF locator. */
fun Locator.pdfPage(): Int = (locations.position ?: 1) - 1

/**
 * Highlights in PDFs. Drag a finger over text to mark it. On Android 15 and later the mark follows the
 * words; on older phones, and on scanned pages, it covers the area you drag over.
 */
class PdfMarker(private val context: Context, private val book: Book, private val scope: CoroutineScope, private val view: () -> PDFView?) {

    private class Drawn(val id: Long, val page: Int, val rects: List<RectF>, val color: Int)

    private var drawn: List<Drawn> = emptyList()
    private var preview: PdfMark? = null
    var color: Int = HighlightColors.first()

    private var start: PdfGeometry.Spot? = null
    private var job: Job? = null
    private var pending: PdfGeometry.Spot? = null
    private val lock = Mutex()
    private var text: PdfText? = null
    private var closed = false

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }

    fun show(highlights: List<Highlight>) {
        drawn = highlights.mapNotNull { h ->
            val loc = h.locatorJson.toLocator() ?: return@mapNotNull null
            loc.pdfRects().takeIf { it.isNotEmpty() }?.let { Drawn(h.id, loc.pdfPage(), it, h.color) }
        }
        view()?.invalidate()
    }

    /** Called by the viewer for each page it draws, with the canvas already moved to that page. */
    fun draw(canvas: Canvas, width: Float, height: Float, page: Int) {
        for (d in drawn) if (d.page == page) paintRects(canvas, d.rects, d.color, width, height)
        preview?.takeIf { it.page == page }?.let { paintRects(canvas, it.rects, color, width, height) }
    }

    private fun paintRects(canvas: Canvas, rects: List<RectF>, color: Int, w: Float, h: Float) {
        paint.color = color
        for (r in rects) canvas.drawRect(r.left * w, r.top * h, r.right * w, r.bottom * h, paint)
    }

    /** The highlight under a point on the PDF view, if any. */
    fun hit(point: PointF): Long? {
        val spot = view()?.let { PdfGeometry.at(it, point, -1) } ?: return null
        return drawn.lastOrNull { d -> d.page == spot.page && d.rects.any { spot.x in it.left..it.right && spot.y in it.top..it.bottom } }?.id
    }

    /** Marking by finger. Returns the finished mark through [onDone] when you lift it. */
    fun onTouch(action: Int, point: PointF, onDone: (PdfMark) -> Unit) {
        val v = view() ?: return
        when (action) {
            MotionEvent.ACTION_DOWN -> { cancel(); start = PdfGeometry.at(v, point, -1) }
            MotionEvent.ACTION_MOVE -> {
                val from = start ?: return
                val to = PdfGeometry.at(v, point, from.page) ?: return
                pending = to
                if (job?.isActive != true) job = scope.launch {
                    while (true) {
                        val target = pending ?: break
                        pending = null
                        preview = select(from, target)
                        v.invalidate()
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                val from = start ?: return
                val to = PdfGeometry.at(v, point, from.page) ?: return cancel()
                start = null
                val running = job
                job = scope.launch {
                    running?.join()
                    val mark = select(from, to)
                    preview = null
                    if (mark != null) onDone(mark)
                    v.invalidate()
                }
            }
            MotionEvent.ACTION_CANCEL -> cancel()
        }
    }

    private fun cancel() {
        start = null
        pending = null
        job?.cancel()
        preview = null
        view()?.invalidate()
    }

    private suspend fun select(a: PdfGeometry.Spot, b: PdfGeometry.Spot): PdfMark? {
        if (Build.VERSION.SDK_INT >= 35) {
            runCatching { withContext(Dispatchers.IO) { lock.withLock { if (closed) null else (text ?: PdfText(context, book).also { text = it }).select(a, b) } } }.getOrNull()?.let { return it }
        }
        val area = RectF(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
        if (area.width() < 0.01f && area.height() < 0.01f) return null
        // A straight stroke still leaves a visible line.
        if (area.height() < 0.012f) { area.top -= 0.008f; area.bottom += 0.008f }
        if (area.width() < 0.012f) { area.left -= 0.006f; area.right += 0.006f }
        return PdfMark(a.page, listOf(area), "")
    }

    fun close() {
        closed = true
        cancel()
        CoroutineScope(Dispatchers.IO).launch {
            lock.withLock { if (Build.VERSION.SDK_INT >= 35) text?.close() }
        }
    }
}

/**
 * Finds the words between two points of a page, with the PDF support added in Android 15. It's a class of
 * its own so that older phones, which don't have those parts of Android, never load it.
 */
@androidx.annotation.RequiresApi(35)
private class PdfText(private val context: Context, private val book: Book) {
    private var renderer: PdfRenderer? = null
    private var file: ParcelFileDescriptor? = null

    fun select(a: PdfGeometry.Spot, b: PdfGeometry.Spot): PdfMark? {
        val r = renderer ?: run {
            val fd = if (book.filePath.isNotEmpty()) ParcelFileDescriptor.open(File(book.filePath), ParcelFileDescriptor.MODE_READ_ONLY)
            else context.contentResolver.openFileDescriptor(Uri.parse(book.sourceUri!!), "r") ?: return null
            file = fd
            PdfRenderer(fd).also { renderer = it }
        }
        r.openPage(a.page).use { page ->
            val w = page.width.toFloat()
            val h = page.height.toFloat()
            fun at(s: PdfGeometry.Spot) = SelectionBoundary(Point((s.x * w).toInt(), (s.y * h).toInt()))
            val found = page.selectContent(at(a), at(b)) ?: return null
            val contents = found.selectedTextContents
            val rects = contents.flatMap { it.bounds }.map { RectF(it.left / w, it.top / h, it.right / w, it.bottom / h) }
                .filter { it.width() > 0 && it.height() > 0 }
            val text = contents.joinToString(" ") { it.text }.replace(Regex("\\s+"), " ").trim()
            if (rects.isEmpty() || text.isEmpty()) return null
            return PdfMark(a.page, rects, text)
        }
    }

    fun close() {
        runCatching { renderer?.close() }
        runCatching { file?.close() }
    }
}
