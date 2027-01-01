package app.scpdossier

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.library.start
import app.scpdossier.screens.Root
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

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
        start({
            val s by model.app.settings.collectAsStateWithLifecycle()
            when (s.theme) { Theme.Dark -> true; Theme.Site -> false; Theme.System -> null }
        }) { dark -> Root(model, dark) }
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
