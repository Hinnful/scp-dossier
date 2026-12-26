package app.scpdossier

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import app.scpdossier.ui.AppTheme
import app.scpdossier.ui.Root

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) model.app.updater.launched()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                val ask = model.app.updater.ask
                ask.filterNotNull().collect { ask.value = null; runCatching { startActivity(it) } }
            }
        }
        setContent {
            val settings by model.app.settings.collectAsStateWithLifecycle()
            val dark = when (settings.theme) { Theme.Dark -> true; Theme.Site -> false; Theme.System -> isSystemInDarkTheme() }
            LaunchedEffect(Unit) {
                // The header and the bottom bar are dark in both themes.
                val style = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
                window.isNavigationBarContrastEnforced = false
            }
            AppTheme(dark) { Root(model, dark) }
        }
    }

    override fun onStart() {
        super.onStart()
        model.app.updater.check()
        model.app.updater.resume()
    }

    override fun onStop() {
        super.onStop()
        model.saveListPlace()
    }
}
