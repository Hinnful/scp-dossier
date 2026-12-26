package app.scpdossier.ui

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import app.scpdossier.AppModel
import app.scpdossier.BuildConfig
import app.scpdossier.Check
import app.scpdossier.NewVersion
import app.scpdossier.REPO
import app.scpdossier.Theme
import app.scpdossier.Update
import app.scpdossier.data.SITE
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

val TEXT_RANGE = 70..180

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(m: AppModel) {
    val app = m.app
    val s by app.settings.collectAsStateWithLifecycle()
    val update by app.update.collectAsStateWithLifecycle()
    val updatedAt by app.updatedAt.collectAsStateWithLifecycle()
    val newVersion by app.updater.available.collectAsStateWithLifecycle()
    val checked by app.updater.checked.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(m::export) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(m::import) }
    var cache by remember { mutableStateOf<Long?>(null) }
    var ask by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { cache = app.pages.cacheSize() }

    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(topBar = { SiteBar({ HeaderTitle("Настройки") }, scroll, { m.mine.value = null }) }, contentWindowInsets = SideInsets) { pad -> Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())) {
        newVersion?.let { UpdateRow(it, app.updater::install); HorizontalDivider() }
        Heading("Тема")
        for (t in Theme.entries) ListItem({ Text(t.label) }, Modifier.selectable(s.theme == t) { app.set(s.copy(theme = t)) }, supportingContent = { Text(t.note) }, leadingContent = { RadioButton(s.theme == t, null) })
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
            supportingContent = { Text((cache?.let { Formatter.formatShortFileSize(context, it) + ". " } ?: "") + "Закладки и скачанные останутся") },
        )
        HorizontalDivider()
        Heading("Закладки и прочитанное")
        ListItem({ Text("Сохранить в файл") }, Modifier.clickable { save.launch("scp-dossier-" + java.time.LocalDate.now() + ".json") }, supportingContent = { Text("Закладки, прочитанное, история и места в статьях") })
        ListItem({ Text("Восстановить из файла") }, Modifier.clickable { load.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, supportingContent = { Text("Добавит к тому, что уже есть") })
        HorizontalDivider()
        ListItem({ Text("Источник") }, Modifier.clickable { openInBrowser(context, Uri.parse(SITE)) }, supportingContent = { Text("scpfoundation.net. Статьи написаны и переведены участниками сайта") })
        ListItem({ Text("Лицензия статей") }, Modifier.clickable { openInBrowser(context, Uri.parse(LICENSE)) }, supportingContent = { Text("CC BY-SA 3.0") })
        if (newVersion == null) ListItem(
            { Text("Проверить обновления") }, Modifier.clickable(checked != Check.Running) { app.updater.check(asked = true) },
            supportingContent = if (checked.label.isEmpty()) null else ({ Text(checked.label) }),
            trailingContent = if (checked == Check.Running) ({ CircularProgressIndicator(Modifier.size(24.dp)) }) else null,
        )
        ListItem({ Text("Версия ${BuildConfig.VERSION_NAME}") }, Modifier.clickable { openInBrowser(context, Uri.parse(REPO)) }, supportingContent = { Text("Исходный код на GitHub") })
    } }
    if (ask) AlertDialog(
        { ask = false },
        confirmButton = { TextButton({ ask = false; scope.launch { app.pages.clearCache(); cache = app.pages.cacheSize() } }) { Text("Очистить") } },
        dismissButton = { TextButton({ ask = false }) { Text("Отмена") } },
        title = { Text("Очистить кэш статей?") },
        text = { Text("Остальные статьи снова потребуют интернет. Закладки, скачанные, прочитанное и место чтения останутся.") },
    )
}

const val LICENSE = "https://creativecommons.org/licenses/by-sa/3.0/deed.ru"

@Composable
private fun UpdateRow(v: NewVersion, install: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 80.dp).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text("Доступна версия ${v.release.version}", style = MaterialTheme.typography.bodyLarge)
        val percent = v.percent
        Text(
            if (percent != null) "Скачиваю, $percent %" else v.error?.let { "$it." } ?: String.format(Locale.forLanguageTag("ru"), "%.1f МБ", v.release.size / 1e6),
            style = MaterialTheme.typography.bodyMedium, color = if (v.error != null) dotColor else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Button(install, enabled = v.percent == null) { Text("Обновить") }
}

@Composable
private fun Heading(s: String) = Text(s, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
