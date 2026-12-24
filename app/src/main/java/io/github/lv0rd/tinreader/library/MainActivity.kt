package io.github.lv0rd.tinreader.library

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lv0rd.tinreader.TinReaderApp
import io.github.lv0rd.tinreader.data.Book
import io.github.lv0rd.tinreader.reader.ReaderActivity
import io.github.lv0rd.tinreader.screens.BackupScreen
import io.github.lv0rd.tinreader.screens.BookSearchScreen
import io.github.lv0rd.tinreader.screens.CatalogScreen
import io.github.lv0rd.tinreader.screens.StatsScreen
import io.github.lv0rd.tinreader.ui.TinReaderTheme
import io.github.lv0rd.tinreader.widget.ContinueReadingWidget
import kotlinx.coroutines.launch

/** Screens reached from the side menu. */
enum class Screen { LIBRARY, STATS, SEARCH, CATALOGS, BACKUP, RECAP }

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_CONTINUE = "io.github.lv0rd.tinreader.CONTINUE"
        const val EXTRA_OPEN_BOOK = "openBook"
    }

    private val container get() = (application as TinReaderApp).container

    private val vm: LibraryViewModel by viewModels {
        viewModelFactory { initializer { LibraryViewModel((application as TinReaderApp).container, applicationContext) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handleIntent(intent)
            container.updater.checkOnLaunch()
            container.appScope.launch { container.sync.syncIfAuto() }
            ContinueReadingWidget.refresh(this, force = true)
        }

        val themeStore = container.appTheme
        setContent {
            val theme by themeStore.settings.collectAsStateWithLifecycle()
            var screen by rememberSaveable { mutableStateOf(Screen.LIBRARY) }
            BackHandler(screen != Screen.LIBRARY) { screen = if (screen == Screen.RECAP) Screen.STATS else Screen.LIBRARY }
            val back = { screen = Screen.LIBRARY }
            TinReaderTheme(theme) {
                when (screen) {
                    Screen.LIBRARY -> LibraryScreen(
                        vm = vm,
                        updater = container.updater,
                        themeSettings = theme,
                        onThemeChange = themeStore::update,
                        onOpen = { book -> openBook(book) },
                        onNavigate = { screen = it },
                    )
                    Screen.STATS -> StatsScreen(container, onBack = back, onRecap = { screen = Screen.RECAP })
                    Screen.RECAP -> io.github.lv0rd.tinreader.screens.RecapScreen(container, onBack = { screen = Screen.STATS })
                    Screen.SEARCH -> BookSearchScreen(container, onBack = back, onOpen = { book, loc -> openBook(book, loc) })
                    Screen.CATALOGS -> CatalogScreen(container, onBack = back)
                    Screen.BACKUP -> BackupScreen(container, onBack = back)
                }
            }
        }
    }

    private fun openBook(book: Book, locatorJson: String? = null) {
        vm.open(book) { id -> startActivity(ReaderActivity.intent(this, id, locatorJson)) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        ContinueReadingWidget.refresh(this)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            // A file opened from another app ("Open with TinReader") is imported into the library.
            Intent.ACTION_VIEW -> intent.data?.let { vm.import(listOf(it)) }
            // The home screen widget: jump back into the book you're reading.
            ACTION_CONTINUE -> {
                val id = intent.getLongExtra(EXTRA_OPEN_BOOK, -1L)
                if (id > 0) lifecycleScope.launch {
                    container.db.bookDao().get(id)?.let { openBook(it) }
                }
            }
        }
    }
}
