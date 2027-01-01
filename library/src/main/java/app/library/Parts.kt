package app.library

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp

// Parts: what every component is laid of. A word, a drawing, a line of the list, a stack, a middle, a rule. Each is drawn here once.

/** A drawing by its meaning. */
enum class Pic(internal val image: ImageVector) {
    Back(Icons.AutoMirrored.Filled.ArrowBack), Next(Icons.AutoMirrored.Filled.KeyboardArrowRight), Catalog(Icons.AutoMirrored.Filled.List), Star(Icons.Filled.Star),
    Search(Icons.Filled.Search), Clear(Icons.Filled.Close), Random(Icons.Filled.Shuffle), Menu(Icons.Filled.MoreVert), Check(Icons.Filled.Check),
    History(Icons.Filled.History), Bookmark(Icons.Filled.Bookmark), BookmarkOff(Icons.Outlined.BookmarkBorder), BookmarkAdd(Icons.Filled.BookmarkAdd), BookmarkRemove(Icons.Filled.BookmarkRemove),
    Download(Icons.Filled.Download), Settings(Icons.Filled.Settings), Delete(Icons.Filled.Delete), Share(Icons.Filled.Share),
    Read(Icons.Filled.Done), Unread(Icons.Filled.RemoveDone), Unlist(Icons.Filled.PlaylistRemove), TextSize(Icons.Filled.FormatSize), Less(Icons.Filled.Remove), More(Icons.Filled.Add),
}

internal enum class Say { Plain, Large, Medium, Small, Strong, Title, SheetTitle, Label, Motto }

/** Words in one of the app's styles. */
@Composable
internal fun Words(text: String, say: Say = Say.Plain, ink: Ink? = null, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE, middle: Boolean = false, strong: Boolean = false) {
    val type = MaterialTheme.typography
    val style = when (say) {
        Say.Plain, Say.Strong -> LocalTextStyle.current; Say.Large -> type.bodyLarge; Say.Medium -> type.bodyMedium; Say.Small -> type.bodySmall
        Say.Title -> type.titleSmall; Say.SheetTitle -> type.titleMedium; Say.Label -> type.labelLarge; Say.Motto -> type.labelMedium
    }
    Text(
        text, modifier, if (say == Say.Motto) mottoColor else ink?.color ?: Color.Unspecified, style = style, maxLines = lines, overflow = if (lines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
        textAlign = if (middle) TextAlign.Center else null, fontWeight = if (say == Say.Motto) FontWeight.Bold else if (strong || say == Say.Strong) FontWeight.SemiBold else null,
    )
}

@Composable
internal fun Glyph(pic: Pic, label: String? = null, modifier: Modifier = Modifier, ink: Ink? = null) =
    if (ink == null) Icon(pic.image, label, modifier) else Icon(pic.image, label, modifier, ink.color)

@Composable
internal fun Rule(inset: Boolean = false) = HorizontalDivider(if (inset) Modifier.padding(horizontal = Space.l) else Modifier)

/** Things one under another. */
@Composable
internal fun Stack(modifier: Modifier = Modifier, gap: Dp = Space.none, side: Alignment.Horizontal = Alignment.Start, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier, Arrangement.spacedBy(gap), side, content)

/** Things side by side, each on the middle of the line unless [side] says otherwise. */
@Composable
internal fun Line(modifier: Modifier = Modifier, gap: Dp = Space.none, side: Alignment.Vertical = Alignment.CenterVertically, content: @Composable RowScope.() -> Unit) =
    Row(modifier, Arrangement.spacedBy(gap), side, content)

/** One thing in the middle of all the room there is. */
@Composable
internal fun Middle(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Box(modifier.fillMaxSize().padding(Space.xl), Alignment.Center, content = content)

@Composable
internal fun Spin(small: Boolean = false) = CircularProgressIndicator(if (small) Modifier.size(Measure.wait) else Modifier)

@Composable
internal fun Track(share: Float, modifier: Modifier = Modifier) = LinearProgressIndicator({ share }, modifier.fillMaxWidth(), trackColor = MaterialTheme.colorScheme.surfaceContainerHighest)

@Composable
internal fun Dot(mark: Mark, label: String) = Box(Modifier.size(Measure.mark, Measure.markLine).semantics { contentDescription = label }, Alignment.Center) {
    Box(Modifier.size(Measure.mark).background(mark.color(LocalDark.current), CircleShape))
}

/** A line of a list: what stands before the words, the words with a note under them, what stands after. Every row of the app is one. */
@Composable
internal fun Item(
    modifier: Modifier = Modifier, ground: Ground? = Ground.Page, before: (@Composable () -> Unit)? = null, after: (@Composable () -> Unit)? = null,
    note: (@Composable () -> Unit)? = null, words: @Composable () -> Unit,
) = ListItem(words, modifier, supportingContent = note, leadingContent = before, trailingContent = after, colors = ListItemDefaults.colors(containerColor = ground?.color ?: Color.Transparent))

@Composable
internal fun Modifier.horizontalScrolled() = horizontalScroll(rememberScrollState())
