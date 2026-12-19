package io.github.lv0rd.tinreader.reader

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Keeps read-aloud going with the screen off or while you use other apps, and shows play/pause/skip
 * controls in the notification shade and on the lock screen. Runs only while a book is being read aloud.
 */
@OptIn(UnstableApi::class)
class TtsService : MediaSessionService() {

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        TtsPlayback.player?.let(::attach)
    }

    fun attach(player: Player) {
        session?.let { removeSession(it); it.release() }
        val open = Intent(this, ReaderActivity::class.java)
            .putExtra(ReaderActivity.EXTRA_BOOK_ID, TtsPlayback.bookId)
            .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, player)
            .setId("tinreader-tts-${System.nanoTime()}")
            .setSessionActivity(pending)
            .build()
            .also { addSession(it) }
    }

    fun detach() {
        session?.let { removeSession(it); it.release() }
        session = null
        stopSelf()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping the app away stops reading.
        TtsPlayback.onStopRequested?.invoke()
        detach()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        internal var instance: TtsService? = null
    }
}

/** Connects the read-aloud voice of the open book to [TtsService]. */
object TtsPlayback {
    var player: Player? = null
        private set
    var bookId: Long = -1
        private set
    var onStopRequested: (() -> Unit)? = null

    fun start(context: Context, player: Player, bookId: Long, onStop: () -> Unit) {
        this.player = player
        this.bookId = bookId
        onStopRequested = onStop
        val service = TtsService.instance
        if (service != null) service.attach(player)
        else runCatching { context.startService(Intent(context, TtsService::class.java)) }
    }

    fun stop() {
        player = null
        onStopRequested = null
        TtsService.instance?.detach()
    }
}
