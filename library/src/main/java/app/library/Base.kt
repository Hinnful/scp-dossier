package app.library

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

// The base of the library: how the app is drawn, how a screen names an action, how words are written. Every component is built on these.
// What a screen may use is public and speaks of the app: words, facts, actions. What draws is `internal`, and no public function takes a
// Modifier, a colour, a size or a space: the screens are built without those types.

/** The whole app in its place. An activity calls this in onCreate and draws nothing else. */
fun ComponentActivity.start(content: @Composable () -> Unit) {
    enableEdgeToEdge()
    setContent { Themed(isSystemInDarkTheme()) { Surface(Modifier.fillMaxSize(), color = Ground.Page.color) { Box(Modifier.safeDrawingPadding()) { content() } } } }
}

/** An action: its words and what it does. */
class Act(val label: String, val enabled: Boolean = true, val press: () -> Unit)

/** Words in one of the app's styles; without an [ink] they take the one of what they lie on, a button's for example. */
@Composable
internal fun Words(text: String, say: Say = Say.Body, ink: Ink? = null, modifier: Modifier = Modifier) =
    Text(text, modifier, ink?.color ?: Color.Unspecified, style = say.style)
