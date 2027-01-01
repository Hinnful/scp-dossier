package app.scpdossier.screens

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.*
import app.scpdossier.data.SITE
import app.library.*
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

val TEXT_RANGE = 70..180
const val LICENSE = "https://creativecommons.org/licenses/by-sa/3.0/deed.ru"
private val RU = Locale.forLanguageTag("ru")

@Composable
fun SettingsScreen(m: AppModel) {
    val app = m.app
    val s by app.settings.collectAsStateWithLifecycle()
    val update by app.update.collectAsStateWithLifecycle()
    val updatedAt by app.updatedAt.collectAsStateWithLifecycle()
    val newVersion by app.updater.available.collectAsStateWithLifecycle()
    val checked by app.updater.checked.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val save = askWhereToSave("application/json", m::export)
    val load = askForFile(listOf("application/json", "text/plain", "application/octet-stream"), m::import)
    var cache by remember { mutableStateOf<Long?>(null) }
    var ask by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { cache = app.pages.cacheSize() }
    fun browse(address: String) = openInBrowser(app, Uri.parse(address))

    Page("Настройки", back = { m.mine.value = null }) { Form {
        newVersion?.release?.let { v -> Offer("Доступна версия ${v.version}", String.format(RU, "%.1f МБ. Скачается в браузере, потом открой файл", v.size / 1e6), Act("Скачать", press = app.updater::install)); Divider() }
        Heading("Тема")
        for (t in Theme.entries) Option(t.label, t.note, s.theme == t) { app.set(s.copy(theme = t)) }
        Divider()
        Heading("Размер текста")
        Sample("Так выглядит текст статьи.", s.textPercent)
        Slide(s.textPercent, TEXT_RANGE, 10) { app.set(s.copy(textPercent = it)) }
        Divider()
        Entry("Обновить каталог", when (val u = update) {
            is Update.Running -> "Обновляю"
            is Update.Failed -> "Не обновился. ${u.message}."
            else -> if (updatedAt == 0L) "Ещё не загружен" else "Обновлён " + DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT, RU).format(Date(updatedAt))
        }, enabled = update !is Update.Running, busy = update is Update.Running) { app.refresh() }
        Entry("Очистить кэш статей", (cache?.let { Formatter.formatShortFileSize(app, it) + ". " } ?: "") + "Закладки и скачанные останутся", enabled = cache != 0L) { ask = true }
        Divider()
        Heading("Закладки и прочитанное")
        Entry("Сохранить в файл", "Закладки, прочитанное, история и места в статьях") { save("scp-dossier-" + LocalDate.now() + ".json") }
        Entry("Восстановить из файла", "Добавит к тому, что уже есть", press = load)
        Divider()
        Entry("Источник", "scpfoundation.net. Статьи написаны и переведены участниками сайта") { browse(SITE) }
        Entry("Лицензия статей", "CC BY-SA 3.0") { browse(LICENSE) }
        if (newVersion == null) Entry("Проверить обновления", checked.label.ifEmpty { null }, enabled = checked != Check.Running, busy = checked == Check.Running) { app.updater.check(asked = true) }
        Entry("Версия ${app.version}", "Исходный код на GitHub") { browse(REPO) }
    } }
    if (ask) Question(
        "Очистить кэш статей?", listOf("Остальные статьи снова потребуют интернет. Закладки, скачанные, прочитанное и место чтения останутся."),
        Act("Очистить") { ask = false; scope.launch { app.pages.clearCache(); cache = app.pages.cacheSize() } }, Act("Отмена") { ask = false },
    ) { ask = false }
}
