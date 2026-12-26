package app.scpdossier.ui

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import app.scpdossier.AppModel
import app.scpdossier.Theme
import app.scpdossier.Update
import app.scpdossier.data.SITE
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

val TEXT_RANGE = 70..180

@Composable
fun SettingsScreen(m: AppModel) {
    val app = m.app
    val s by app.settings.collectAsStateWithLifecycle()
    val update by app.update.collectAsStateWithLifecycle()
    val updatedAt by app.updatedAt.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cache by remember { mutableStateOf<Long?>(null) }
    var ask by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { cache = app.pages.cacheSize() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Heading("Тема")
        for (t in Theme.entries) ListItem({ Text(t.label) }, Modifier.selectable(s.theme == t) { app.set(s.copy(theme = t)) }, leadingContent = { RadioButton(s.theme == t, null) })
        HorizontalDivider()
        Heading("Размер текста")
        Text("Так выглядит текст статьи.", Modifier.padding(horizontal = 16.dp), fontSize = 17.sp * (s.textPercent / 100f), lineHeight = 25.5.sp * (s.textPercent / 100f))
        Slider(
            s.textPercent.toFloat(), { app.set(s.copy(textPercent = (it / 10).roundToInt() * 10)) }, Modifier.padding(horizontal = 16.dp),
            valueRange = TEXT_RANGE.first.toFloat()..TEXT_RANGE.last.toFloat(), steps = (TEXT_RANGE.last - TEXT_RANGE.first) / 10 - 1,
            colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        HorizontalDivider()
        ListItem(
            { Text("Обновить каталог") }, Modifier.clickable(update !is Update.Running) { app.refresh() },
            supportingContent = {
                Text(when (val u = update) {
                    is Update.Running -> "Обновляю"
                    is Update.Failed -> "Не обновился. ${u.message}."
                    else -> if (updatedAt == 0L) "Ещё не загружен" else "Обновлён " + DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT, Locale.forLanguageTag("ru")).format(Date(updatedAt))
                })
            },
            trailingContent = if (update is Update.Running) ({ CircularProgressIndicator(Modifier.size(24.dp)) }) else null,
        )
        ListItem(
            { Text("Очистить кэш статей") }, Modifier.clickable(cache != 0L) { ask = true },
            supportingContent = { Text((cache?.let { Formatter.formatShortFileSize(context, it) + ". " } ?: "") + "Закладки останутся") },
        )
        HorizontalDivider()
        ListItem({ Text("Источник") }, Modifier.clickable { openInBrowser(context, Uri.parse(SITE)) }, supportingContent = { Text("scpfoundation.net. Статьи написаны и переведены участниками сайта") })
        ListItem({ Text("Лицензия") }, Modifier.clickable { openInBrowser(context, Uri.parse(LICENSE)) }, supportingContent = { Text("CC BY-SA 3.0") })
    }
    if (ask) AlertDialog(
        { ask = false },
        confirmButton = { TextButton({ ask = false; scope.launch { app.pages.clearCache(); cache = app.pages.cacheSize() } }) { Text("Очистить") } },
        dismissButton = { TextButton({ ask = false }) { Text("Отмена") } },
        title = { Text("Очистить кэш статей?") },
        text = { Text("Статьи без закладок снова потребуют интернет. Закладки, прочитанное и место чтения останутся.") },
    )
}

const val LICENSE = "https://creativecommons.org/licenses/by-sa/3.0/deed.ru"

@Composable
private fun Heading(s: String) = Text(s, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
