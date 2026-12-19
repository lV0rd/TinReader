package io.github.lv0rd.tinreader.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.view.View
import android.widget.RemoteViews
import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.TinReaderApp
import io.github.lv0rd.tinreader.library.MainActivity
import io.github.lv0rd.tinreader.ui.tr
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Home screen widget: the book you're reading, its cover and progress. Tap it to keep reading. */
class ContinueReadingWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val container = (context.applicationContext as TinReaderApp).container
        container.appScope.launch {
            try { render(context, manager, ids) } finally { pending.finish() }
        }
    }

    companion object {
        private var lastRefresh = 0L

        /** Redraws all widgets (at most every few seconds while you read). */
        fun refresh(context: Context, force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && now - lastRefresh < 5_000) return
            lastRefresh = now
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ContinueReadingWidget::class.java))
            if (ids.isEmpty()) return
            val container = (context.applicationContext as TinReaderApp).container
            container.appScope.launch { render(context, manager, ids) }
        }

        private suspend fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val container = (context.applicationContext as TinReaderApp).container
            val book = container.db.bookDao().current()
            val views = RemoteViews(context.packageName, R.layout.widget_continue)
            val open = Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_CONTINUE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (book != null) open.putExtra(MainActivity.EXTRA_OPEN_BOOK, book.id)
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(context, 7, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            if (book == null) {
                views.setTextViewText(R.id.widget_title, tr(R.string.widget_nothing))
                views.setTextViewText(R.id.widget_author, tr(R.string.widget_nothing_hint))
                views.setViewVisibility(R.id.widget_progress, View.GONE)
                views.setTextViewText(R.id.widget_percent, "")
                views.setImageViewResource(R.id.widget_cover, R.drawable.logo)
            } else {
                val pct = (book.progression * 100).roundToInt()
                views.setTextViewText(R.id.widget_label, tr(R.string.widget_continue))
                views.setTextViewText(R.id.widget_title, book.title)
                views.setTextViewText(R.id.widget_author, book.author ?: "")
                views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
                views.setProgressBar(R.id.widget_progress, 1000, (book.progression * 1000).roundToInt(), false)
                views.setTextViewText(R.id.widget_percent, "$pct%")
                val cover = book.coverPath?.let { path ->
                    runCatching {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                        BitmapFactory.decodeFile(path, opts)
                    }.getOrNull()
                }
                if (cover != null) views.setImageViewBitmap(R.id.widget_cover, cover)
                else views.setImageViewResource(R.id.widget_cover, R.drawable.logo)
            }
            manager.updateAppWidget(ids, views)
        }
    }
}
