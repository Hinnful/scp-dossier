package app.scpdossier.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.scpdossier.AppModel
import app.scpdossier.data.*
import kotlinx.coroutines.launch

val Article.classText get() = classes.joinToString { tagLabel(it) }

/** Tap opens the article, long press shows its actions. */
@Composable
private fun Modifier.article(m: AppModel, a: Article): Modifier {
    val haptic = LocalHapticFeedback.current
    return combinedClickable(
        onLongClickLabel = "Действия",
        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); m.actions.value = a },
        onClick = { m.open(a.id) },
    )
}

@Composable
private fun Dot(a: Article) = Box(Modifier.size(10.dp, 24.dp).semantics { contentDescription = a.classText.ifEmpty { "Без класса" } }, Alignment.Center) {
    Box(Modifier.size(10.dp).background(a.marker.color, CircleShape))
}

@Composable
private fun Marks(read: Boolean, bookmarked: Boolean) = Row {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    if (bookmarked) Icon(Icons.Filled.Bookmark, "В закладках", Modifier.size(16.dp), dim)
    if (read) Icon(Icons.Filled.Check, "Прочитано", Modifier.size(16.dp), linkColor(true))
}

/** Line of a series, as on the site: marker, number and name. */
@Composable
fun SeriesRow(a: Article, s: StateRow?, m: AppModel) {
    val read = s?.read == true
    val bookmarked = s?.bookmarkedAt != null
    ListItem(
        {
            val link = SpanStyle(linkColor(read), fontWeight = FontWeight.SemiBold)
            Text(buildAnnotatedString {
                if (a.number != null) { withStyle(link) { append("SCP-${a.number}") }; append(" - ${a.name}") } else withStyle(link) { append(a.name) }
            })
        },
        Modifier.article(m, a),
        leadingContent = if (a.tale || a.info) null else ({ Dot(a) }),
        trailingContent = if (read || bookmarked) ({ Marks(read, bookmarked) }) else null,
    )
    HorizontalDivider()
}

/** Line with the rating; [progress] or [time] of the last visit replaces the rating. */
@Composable
fun ArticleRow(a: Article, s: StateRow?, m: AppModel, progress: Boolean = false, time: String? = null, container: Color = MaterialTheme.colorScheme.surface) {
    val read = s?.read == true
    val bookmarked = s?.bookmarkedAt != null
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    ListItem(
        { Text(a.number?.let { "SCP-$it" } ?: a.name, color = linkColor(read), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        Modifier.article(m, a),
        supportingContent = if (a.number == null && !progress) null else ({
            Column {
                if (a.number != null) Text(a.name, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (progress) s?.percent?.let { p -> LinearProgressIndicator({ p / 100f }, Modifier.fillMaxWidth().padding(top = 8.dp), trackColor = MaterialTheme.colorScheme.surfaceContainerHighest) }
            }
        }),
        leadingContent = if (a.tale || a.info) null else ({ Dot(a) }),
        trailingContent = {
            if (time != null) Column(horizontalAlignment = Alignment.End) {
                Text(time, style = MaterialTheme.typography.labelLarge)
                Text(if (read) "прочитано" else s?.percent?.takeIf { it > 0 }?.let { "$it %" } ?: "открыта", style = MaterialTheme.typography.bodySmall, color = dim)
            } else if (progress) Text(s?.percent?.let { "$it %" } ?: "начата", style = MaterialTheme.typography.labelLarge)
            else Column(Modifier.widthIn(max = 128.dp), horizontalAlignment = Alignment.End) {
                val rated = a.percentile != null
                Text(a.ratingText, style = MaterialTheme.typography.bodyMedium, fontWeight = if (rated) FontWeight.SemiBold else null, color = if (rated) MaterialTheme.colorScheme.onSurface else dim)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Marks(read, bookmarked)
                    if (!a.tale) Text(a.classText, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodySmall, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = container),
    )
}

/** Actions of an article after a long press in any list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(m: AppModel) {
    val a = m.actions.collectAsStateWithLifecycle().value ?: return
    val states by m.states.collectAsStateWithLifecycle()
    val s = states[a.id]
    val context = LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit) { then(); scope.launch { sheet.hide() }.invokeOnCompletion { m.actions.value = null } }
    ModalBottomSheet({ m.actions.value = null }, sheetState = sheet) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val clear = ListItemDefaults.colors(containerColor = Color.Transparent)
            ListItem(
                { Text(a.number?.let { "SCP-$it" } ?: a.name, color = linkColor(s?.read == true), fontWeight = FontWeight.SemiBold) },
                supportingContent = if (a.number == null) null else ({ Text(a.name) }), leadingContent = if (a.tale || a.info) null else ({ Dot(a) }), colors = clear,
            )
            HorizontalDivider()
            @Composable
            fun row(icon: ImageVector, text: String, act: () -> Unit) = ListItem({ Text(text) }, Modifier.clickable { close(act) }, leadingContent = { Icon(icon, null) }, colors = clear)
            val marked = s?.bookmarkedAt != null
            row(if (marked) Icons.Filled.BookmarkRemove else Icons.Filled.BookmarkAdd, if (marked) "Убрать из закладок" else "В закладки") { m.toggleBookmark(a.id, a.name) }
            val read = s?.read == true
            row(if (read) Icons.Filled.RemoveDone else Icons.Filled.Done, if (read) "Снять отметку о прочтении" else "Отметить прочитанным") { m.setRead(a.id, a.name, !read) }
            row(Icons.Filled.Share, "Поделиться") { share(context, a.id, a.number?.let { "SCP-$it - ${a.name}" } ?: a.name) }
            if (s?.openedAt != null && !read) row(Icons.Filled.PlaylistRemove, "Убрать из начатых") { m.removeUnfinished(a.id) }
            if (s?.downloadedAt != null) row(Icons.Filled.Delete, "Убрать из скачанных") { m.removeDownloads(listOf(a.id)) }
        }
    }
}
