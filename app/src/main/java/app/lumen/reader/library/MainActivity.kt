package app.lumen.reader.library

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
import app.lumen.reader.LumenApp
import app.lumen.reader.reader.ReaderActivity
import app.lumen.reader.ui.LumenTheme

class MainActivity : ComponentActivity() {

    private val vm: LibraryViewModel by viewModels {
        viewModelFactory { initializer { LibraryViewModel((application as LumenApp).container) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleViewIntent(intent)

        val themeStore = (application as LumenApp).container.appTheme
        setContent {
            val theme by themeStore.settings.collectAsStateWithLifecycle()
            LumenTheme(theme) {
                LibraryScreen(
                    vm = vm,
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

    /** A file opened from another app ("Open with Lumen") is imported into the library. */
    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) intent.data?.let { vm.import(listOf(it)) }
    }
}
