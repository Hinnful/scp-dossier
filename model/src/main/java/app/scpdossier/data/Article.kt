package app.scpdossier.data

private val INFO_TAGS = setOf("структура:хаб", "структура:лор", "структура:личное_дело", "структура:свор_формат", "структура:дополнение")
private val INFO_IDS = setOf("object-classes", "personals", "goi-formats", "scp-objects-classification", "logs-of-anomalies")

/** Pages about the Foundation: hubs, lore, personnel files, documents of other organizations and logs. */
fun isInfo(id: String, tags: List<String>) = "структура:объект" !in tags && "структура:рассказ" !in tags && "структура:публичный_черновик" !in tags &&
    (id in INFO_IDS || tags.any { it in INFO_TAGS })

/** scp-001 and its versions are lists of articles, but the site shows them among objects. */
private val PROPOSALS = Regex("^scp-001(-[a-z]+)?$")

/** A catalog entry prepared for the list: split title, classes, rating and its place among others. */
class Article(row: ArticleRow, val upvotes: Int?) {
    val id = row.id
    val tale = row.tale
    val tags: List<String> = row.tags.split('|').filter { it.isNotEmpty() }
    private val proposals = !tale && isInfo(id, tags) && PROPOSALS.matches(id)
    val info = !tale && !proposals && isInfo(id, tags)
    val created = row.created
    val stars = row.stars
    val votes = row.votes
    val number: String?
    val name: String
    val classes = tags.filter { it.startsWith("класс:") }
    val branches = tags.filter { it.startsWith("филиал:") }

    /** 0..1, null when there is no rating. */
    var percentile: Double? = null
    val rated get() = upvotes != null || (votes > 0 && !hidden)
    private val hidden = row.hidden
    val weighted get() = (votes * stars + 16 * 3.64) / (votes + 16)

    val numberKey: Int
    val search: SearchKey

    init {
        val cut = row.title.indexOf(" - ")
        when {
            tale || info -> { number = null; name = row.title }
            proposals -> { number = id.removePrefix("scp-").uppercase(); name = "Все варианты" }
            cut > 0 && row.title.startsWith("SCP-") -> { number = row.title.substring(0, cut).trim().removePrefix("SCP-"); name = row.title.substring(cut + 3).trim() }
            else -> { number = if (id.startsWith("scp-")) id.removePrefix("scp-").uppercase() else null; name = row.title }
        }
        numberKey = number?.let { n -> Regex("\\d+").find(n)?.value?.toIntOrNull() } ?: Int.MAX_VALUE
        search = SearchKey(number, name)
    }

    val ratingText: String
        get() = when {
            upvotes != null -> signed(upvotes)
            rated -> "★ " + String.format(java.util.Locale.ROOT, "%.1f", stars) + " · " + votes
            else -> "без оценки"
        }
}

const val NBSP = '\u00a0'

fun grouped(n: Int): String {
    val s = kotlin.math.abs(n).toString()
    return s.reversed().chunked(3).joinToString(NBSP.toString()).reversed()
}

fun signed(n: Int) = (if (n < 0) "−" else "+") + grouped(n)

fun tagLabel(tag: String): String {
    val s = tag.substringAfter(':').replace('_', ' ')
    return s.replaceFirstChar { it.uppercase() }
}

/** The whole catalog in memory, with percentiles counted over it. */
class Catalog(rows: List<ArticleRow>, ratings: Map<String, Int>) {
    val articles = rows.map { Article(it, ratings[it.id]) }
    val byId = articles.associateBy { it.id }
    private val upvotes = articles.mapNotNull { it.upvotes }.sorted().toIntArray()

    init {
        val starred = articles.filter { it.upvotes == null && it.rated && !it.info }
        val w = starred.map { it.weighted }.sorted().toDoubleArray()
        starred.forEach { a -> a.percentile = share(w.size) { w[it] < a.weighted } }
        articles.forEach { a -> a.upvotes?.let { a.percentile = upvotePercentile(it) } }
    }

    /** Share of articles with upvotes that have fewer than [n]. */
    fun upvotePercentile(n: Int) = share(upvotes.size) { upvotes[it] < n }

    fun passes(a: Article, threshold: Int?): Boolean = when {
        threshold == null -> true
        a.upvotes != null -> a.upvotes >= threshold
        else -> a.percentile?.let { it >= upvotePercentile(threshold) } ?: false
    }

    private inline fun share(size: Int, less: (Int) -> Boolean): Double {
        if (size == 0) return 0.0
        var lo = 0; var hi = size
        while (lo < hi) { val m = (lo + hi) / 2; if (less(m)) lo = m + 1 else hi = m }
        return lo.toDouble() / size
    }
}

enum class Kind(val label: String) { Objects("Объекты"), Tales("Рассказы"), All("Всё") }
enum class SortBy(val label: String) { Rating("Рейтинг"), Number("Номер"), Date("Дата") }

data class Filters(
    val classes: Set<String> = emptySet(),
    val threshold: Int? = null,
    val unread: Boolean = false,
    val kind: Kind = Kind.Objects,
    val branches: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(),
    val sort: SortBy = SortBy.Rating,
    val descending: Boolean = true,
) {
    val extra get() = (if (kind != Kind.Objects) 1 else 0) + branches.size + tags.size

    fun matches(a: Article, c: Catalog, read: Set<String>) =
        (kind == Kind.All || !a.info && a.tale == (kind == Kind.Tales)) &&
            (classes.isEmpty() || a.classes.any { it in classes }) &&
            (branches.isEmpty() || a.branches.any { it in branches }) &&
            a.tags.containsAll(tags) &&
            !(unread && a.id in read) &&
            c.passes(a, threshold)
}

/** Unrated articles go last in both directions; so do entries without a number. */
fun comparator(sort: SortBy, descending: Boolean): Comparator<Article> {
    val tie = compareBy<Article>({ it.numberKey }, { it.id })
    val main: Comparator<Article> = when (sort) {
        SortBy.Rating -> compareBy<Article> { it.percentile ?: 0.0 }.thenBy { it.upvotes ?: 0 }
        SortBy.Number -> compareBy { it.numberKey }
        SortBy.Date -> compareBy { it.created }
    }
    val last = when (sort) {
        SortBy.Rating -> compareBy<Article> { it.percentile == null }
        SortBy.Number -> compareBy { it.numberKey == Int.MAX_VALUE }
        SortBy.Date -> compareBy { false }
    }
    return last.then(if (descending) main.reversed() else main).then(tie)
}
