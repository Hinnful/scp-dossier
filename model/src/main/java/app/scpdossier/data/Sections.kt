package app.scpdossier.data

/** Articles of a section under one heading: a hundred of numbers or a letter. */
class Group(val label: String, val tab: String, val articles: List<Article>)

/** One line of the catalog, in the order of the site's side menu. */
class Section(val id: String, val label: String, val title: String, articles: List<Article>, byLetter: Boolean, first: List<Article> = emptyList()) {
    val size = articles.size
    val groups: List<Group> = (if (first.isEmpty()) emptyList() else listOf(Group("Главное", "Главное", first))) +
        (articles - first.toSet()).let { if (byLetter) letters(it) else hundreds(it) }
}

class Sections(c: Catalog) {
    private val by = c.articles.groupBy { if (it.tale) taleSection(it) else if (it.info) aboutSection(it) else objectSection(it) }

    val series = by.keys.filter { it.startsWith(SERIES) }.map { it.removePrefix(SERIES).toInt() }.sorted()
        .map { section("$SERIES$it", roman(it), "Серия ${roman(it)}") }
    val ru = section("ru", "Объекты RU", "Объекты RU")
    val special = listOf(section("ex", "Объяснённые", "Объяснённые"), section("j", "Шуточные", "Шуточные"), section("other", "Архив и прочее", "Архив и прочее"))
        .filter { it.size > 0 }
    val branches = (BRANCHES + "int").map { section("branch:$it", it.uppercase(), "Объекты ${it.uppercase()}") }.filter { it.size > 0 }
    val tales = listOf(
        section("tales:ru", "Русский филиал", "Рассказы RU"), section("tales:en", "Английский филиал", "Рассказы EN"),
        section("tales:other", "Прочее", "Прочие рассказы"),
    ).filter { it.size > 0 }
    /** Opens at once: one page lists them all. */
    val taskForces = c.byId["task-forces"]
    val about = listOf(
        about(c, "orgs", "Связанные организации", "groups-of-interest"),
        about(c, "canons", "Каноны и циклы", "canon-hub"),
        about(c, "places", "Учреждения и отделы", "secure-facilities-locations", "departments", "list-of-foundation-s-internal-departments"),
        about(c, "people", "Личные дела", "personals"),
        about(c, "guide", "Справочник", "about-the-scp-foundation", "task-forces", "object-classes", "security-clearance-levels", "amnesiac-classification", "parasciences"),
        about(c, "papers", "Документы организаций", "goi-formats"),
    ).filter { it.size > 0 }
    val all = series + ru + special + branches + about + tales
    val byId = all.associateBy { it.id }

    private fun about(c: Catalog, id: String, label: String, vararg first: String) =
        Section("about:$id", label, label, by["about:$id"].orEmpty(), true, first.mapNotNull { c.byId[it] }.filter { it in by["about:$id"].orEmpty() })

    private fun section(id: String, label: String, title: String) = Section(id, label, title, by[id].orEmpty(), id.startsWith("tales"))
}

private const val SERIES = "series:"
private val BRANCHES = listOf("fr", "jp", "es", "pl", "ua")

private fun taleSection(a: Article): String {
    val b = a.branches.map { it.substringAfter(':') }
    return when { "ru" in b -> "tales:ru"; "en" in b -> "tales:en"; else -> "tales:other" }
}

private fun aboutSection(a: Article): String {
    val t = a.tags; val name = fold(a.name)
    return "about:" + when {
        a.id == "groups-of-interest" || "тип:со" in t || name.startsWith("связанные организации") -> "orgs"
        "структура:личное_дело" in t || a.id == "personals" -> "people"
        "структура:хаб" in t -> "canons"
        "структура:свор_формат" in t || a.id == "goi-formats" -> "papers"
        "структура:лор" in t && Regex("учреждени|отдел[аоы]|внутренние службы").containsMatchIn(name) -> "places"
        "структура:лор" in t || "структура:дополнение" !in t -> "guide"
        else -> "logs" // Logs and interviews are found by search and by links from their objects.
    }
}

private fun objectSection(a: Article): String {
    val number = a.number.orEmpty()
    val foreign = a.branches.map { it.substringAfter(':') }.filter { it != "ru" && it != "en" }
    val digits = number.takeIf { it.isNotEmpty() && it.all(Char::isDigit) } ?: Regex("^scp-(\\d+)$").find(a.id)?.groupValues?.get(1)
    return when {
        "тип:шуточный" in a.tags -> "j"
        "тип:архив" in a.tags -> "other"
        number.endsWith("-EX") -> "ex"
        number.endsWith("-RU") -> "ru"
        digits != null && digits.length <= 5 && digits.toInt() < 20_000 -> SERIES + (digits.toInt() / 1000 + 1)
        foreign.isNotEmpty() -> "branch:" + (foreign.firstOrNull { it in BRANCHES } ?: "int")
        else -> "other"
    }
}

private fun hundreds(l: List<Article>): List<Group> =
    l.sortedWith(compareBy({ it.numberKey }, { it.id })).groupBy { if (it.numberKey == Int.MAX_VALUE) null else it.numberKey / 100 }.map { (h, a) ->
        if (h == null) Group("Без номера", "Без номера", a)
        else {
            val from = maxOf(1, h * 100).toString().padStart(3, '0')
            Group("$from-${(h * 100 + 99).toString().padStart(3, '0')}", from, a)
        }
    }

/** Words that start most titles of a section say nothing about the place in the alphabet. */
private val common = Regex("^(хаб( связанной организации)?|проект|цикл|досье( на организацию| учреждения:?)?|личное дело( (доктора|агента|исследователя|профессора|научного сотрудника|сотрудника))?)\\s+", RegexOption.IGNORE_CASE)
private fun sortName(a: Article) = a.name.trimStart { !it.isLetterOrDigit() }.let { if (a.info) it.replace(common, "") else it }.trimStart { !it.isLetterOrDigit() }

private fun letters(l: List<Article>): List<Group> {
    val order = java.text.Collator.getInstance(java.util.Locale.forLanguageTag("ru"))
    fun letter(a: Article) = sortName(a).firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.let {
        when { it == 'Ё' -> "Е"; it.isDigit() -> "0-9"; it in 'А'..'Я' -> it.toString(); else -> "A-Z" }
    } ?: "0-9"
    return l.groupBy(::letter).toSortedMap(compareBy({ if (it == "0-9") 2 else if (it == "A-Z") 1 else 0 }, { it }))
        .map { (k, a) -> Group(k, k, a.sortedWith { x, y -> order.compare(sortName(x), sortName(y)) }) }
}

fun roman(n: Int): String {
    var left = n
    return buildString {
        for ((v, s) in listOf(50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")) while (left >= v) { append(s); left -= v }
    }
}

/** Colour groups the site uses for the marker next to an object. */
enum class Marker { Safe, Euclid, Keter, Thaumiel, Esoteric, None }

val Article.marker: Marker
    get() = when (classes.firstOrNull()?.substringAfter(':')) {
        null -> Marker.None
        else -> {
            val c = classes.map { it.substringAfter(':') }
            when {
                "таумиэль" in c -> Marker.Thaumiel
                "кетер" in c -> Marker.Keter
                "евклид" in c -> Marker.Euclid
                "безопасный" in c -> Marker.Safe
                c.all { it.startsWith("нейтрализован") || it == "не_назначен" || it == "обоснованный" } -> Marker.None
                else -> Marker.Esoteric
            }
        }
    }
