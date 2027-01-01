package app.scpdossier.screens

import app.scpdossier.AppModel
import app.scpdossier.Listing
import app.scpdossier.TextHits
import app.scpdossier.data.*
import app.library.*

// An article of the catalog, as the library shows one.

private val Article.classText get() = classes.joinToString { tagLabel(it) }
val Article.title get() = number?.let { "SCP-$it" } ?: name
val Article.note: String get() = listOf(classText, "рейтинг $ratingText".takeIf { rated }.orEmpty()).filter { it.isNotEmpty() }.joinToString().replaceFirstChar { it.uppercase() }
val Article.mark get() = Mark.valueOf(marker.name)

enum class Shows { Nothing, Rating, Progress }

fun Article.look(s: StateRow?, shows: Shows = Shows.Nothing, time: String? = null) = ArticleLook(
    number?.let { "SCP-$it" }, name, if (tale || info) null else mark, classText, s?.read == true, s?.bookmarkedAt != null,
    when {
        time != null -> Side.Time(time, if (s?.read == true) "прочитано" else s?.percent?.takeIf { it > 0 }?.let { "$it %" } ?: "открыта")
        shows == Shows.Progress -> Side.Progress(s?.percent, s?.percent?.let { "$it %" } ?: "начата")
        shows == Shows.Rating -> Side.Rating(ratingText, percentile != null, classText.takeIf { !tale })
        else -> null
    },
)

/** What a search found, by name and then in the text. */
fun RowsScope.results(m: AppModel, l: Listing, states: Map<String, StateRow>) {
    fun put(list: List<Article>) = articles(list, { it.id }, { it.look(states[it.id], Shows.Rating) }, { m.actions.value = it }) { m.open(it.id) }
    put(l.found)
    if (l.text is TextHits.None || (l.text is TextHits.Found && l.inText.isEmpty())) return
    one("text") {
        ListHeading("В тексте", when (l.text) {
            is TextHits.Offline -> OFFLINE
            is TextHits.Failed -> "Сайт не ответил на поиск по тексту"
            is TextHits.Loading -> "Ищу"
            else -> null
        })
    }
    put(l.inText)
}
const val OFFLINE = "Поиск по тексту недоступен офлайн"
/** Nothing by name and nothing more to wait for from the text. */
val Listing.nothing get() = all.isEmpty() && text !is TextHits.Loading
