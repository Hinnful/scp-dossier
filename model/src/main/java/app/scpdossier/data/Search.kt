package app.scpdossier.data

private val split = Regex("[^\\p{L}\\p{N}]+")

fun fold(s: String) = s.lowercase().replace('ё', 'е')
private fun squash(s: String) = fold(s).replace(split, "")

class SearchKey(number: String?, name: String) {
    val number = number?.let(::squash)
    val name = fold(name).replace(split, " ").trim()
    val squashed = this.name.replace(" ", "")
    val words = this.name.split(' ').filter { it.isNotEmpty() }
}

class SearchQuery(text: String) {
    private val words = fold(text).split(split).filter { it.isNotEmpty() }
    private val phrase = words.joinToString(" ")
    private val squashed = words.joinToString("")
    private val number = squashed.removePrefix("scp").takeIf { n -> n.any { it.isDigit() } }
    val isEmpty get() = words.isEmpty()

    /** Lower is better, null is no match. */
    fun rank(k: SearchKey): Int? = when {
        number != null && k.number == number -> 0
        number != null && k.number?.startsWith(number) == true -> 1
        k.name.startsWith(phrase) || k.squashed.startsWith(squashed) -> 2
        words.all { q -> k.words.any { it.startsWith(q) } } -> 3
        squashed.length >= 4 && k.squashed.contains(squashed) -> 4
        words.all { q -> k.words.any { it.startsWith(q) || (q.length >= 5 && oneTypo(q, it)) } } -> 5
        else -> null
    }
}

/** True when the words differ by one inserted, missing, replaced or swapped letter. */
fun oneTypo(a: String, b: String): Boolean {
    if (kotlin.math.abs(a.length - b.length) > 1) return false
    var i = 0
    while (i < a.length && i < b.length && a[i] == b[i]) i++
    if (i == a.length && i == b.length) return true
    fun tail(x: Int, y: Int) = a.length - x == b.length - y && a.regionMatches(x, b, y, a.length - x)
    return when {
        a.length > b.length -> tail(i + 1, i)
        a.length < b.length -> tail(i, i + 1)
        else -> tail(i + 1, i + 1) ||
            (i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && tail(i + 2, i + 2))
    }
}

fun search(list: List<Article>, text: String, order: Comparator<Article>): List<Article> {
    val q = SearchQuery(text)
    if (q.isEmpty) return list.sortedWith(order)
    val byRating = comparator(SortBy.Rating, true)
    return list.mapNotNull { a -> q.rank(a.search)?.let { it to a } }
        .sortedWith(compareBy<Pair<Int, Article>> { it.first }.thenComparing({ it.second }, byRating))
        .map { it.second }
}
