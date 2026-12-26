package app.scpdossier

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.ui.AppTheme
import app.scpdossier.ui.Root

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by model.app.settings.collectAsStateWithLifecycle()
            val dark = when (settings.theme) { Theme.Dark -> true; Theme.Light -> false; Theme.System -> isSystemInDarkTheme() }
            LaunchedEffect(dark) {
                val t = android.graphics.Color.TRANSPARENT
                val style = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
                enableEdgeToEdge(style, style)
                window.isNavigationBarContrastEnforced = false
            }
            AppTheme(dark) { Root(model, dark) }
        }
    }

    override fun onStart() {
        super.onStart()
        model.app.updater.check()
    }

    override fun onStop() {
        super.onStop()
        model.saveListPlace()
    }
}
