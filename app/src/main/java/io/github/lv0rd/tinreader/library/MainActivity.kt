package io.github.lv0rd.tinreader.library

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lv0rd.tinreader.TinReaderApp
import io.github.lv0rd.tinreader.reader.ReaderActivity
import io.github.lv0rd.tinreader.ui.TinReaderTheme

class MainActivity : ComponentActivity() {

    private val vm: LibraryViewModel by viewModels {
        viewModelFactory { initializer { LibraryViewModel((application as TinReaderApp).container, applicationContext) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handleViewIntent(intent)
            (application as TinReaderApp).container.updater.checkOnLaunch()
        }

        val themeStore = (application as TinReaderApp).container.appTheme
        setContent {
            val theme by themeStore.settings.collectAsStateWithLifecycle()
            TinReaderTheme(theme) {
                LibraryScreen(
                    vm = vm,
                    updater = (application as TinReaderApp).container.updater,
                    themeSettings = theme,
                    onThemeChange = themeStore::update,
                    onOpen = { book ->
                        vm.open(book) { id -> startActivity(ReaderActivity.intent(this, id)) }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleViewIntent(intent)
    }

    /** A file opened from another app ("Open with TinReader") is imported into the library. */
    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) intent.data?.let { vm.import(listOf(it)) }
    }
}
