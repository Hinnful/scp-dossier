package app.scpdossier.data

/**
 * Builds the lists of [[module ListPages]] from the catalog, because the site's API leaves them out.
 * Handles lists by tag. A module with anything else stays as it is and becomes a note in the text.
 */
object ListPages {
    private val module = Regex("""\[\[module\s+ListPages\b([^\]]*)]](.*?)\[\[/module]]""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val param = Regex("""([\w-]+)\s*=\s*"([^"]*)"""")
    private val variable = Regex("""%%(\w+)(?:\|[^%]*(?:%[^%]+)*)?%%""")
    private val known = setOf("tags", "category", "order", "limit", "perpage", "separate", "wrapper", "prependline", "appendline", "rating", "tag")
    private const val MOST = 300

    fun expand(text: String, articles: Collection<Article>): String =
        if (!text.contains("ListPages", ignoreCase = true) && !text.contains("CountPages", ignoreCase = true)) text
        else module.replace(countModule(text, articles)) { m -> list(m.groupValues[1], m.groupValues[2], articles) ?: m.value }

    private val count = Regex("""\[\[module\s+CountPages\b([^\]]*)]](.*?)\[\[/module]]""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private fun countModule(text: String, articles: Collection<Article>) = count.replace(text) { m ->
        val p = param.findAll(m.groupValues[1]).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
        val fits = if (p.keys.all { it == "tags" || it == "category" }) p["tags"]?.let(::tags) else null
        if (fits == null) m.value else m.groupValues[2].trim('\n', '\r').replace(Regex("%%(total|count)%%", RegexOption.IGNORE_CASE), articles.count(fits).toString())
    }

    private fun list(params: String, body: String, articles: Collection<Article>): String? {
        val p = param.findAll(params).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
        if (p.keys.any { it !in known } || variable.findAll(body).any { value(it.groupValues[1].lowercase(), null) == null }) return null
        if (p["category"].let { it != null && it.lowercase() !in setOf("_default", "*", "-sandbox", "_default, wl", "") }) return null
        val fits = tags(p["tags"] ?: p["tag"] ?: return null) ?: return null
        val order = order(p["order"].orEmpty()) ?: return null
        val limit = p["limit"]?.let { it.toIntOrNull() ?: return null } ?: MOST
        val found = articles.filter(fits).sortedWith(order).take(minOf(limit, MOST))
        val between = if (p["separate"]?.lowercase() in setOf("no", "false")) "\n" else "\n\n"
        val item = body.trim('\n', '\r')
        return found.joinToString(between, p["prependline"]?.let { "$it\n" }.orEmpty(), p["appendline"]?.let { "\n$it" }.orEmpty()) { a ->
            variable.replace(item) { value(it.groupValues[1].lowercase(), a)!! }
        }
    }

    /** null for an unknown name; [a] is null when only the name is checked. */
    private fun value(name: String, a: Article?): String? = when (name) {
        "title_linked", "linked_title" -> a?.let { "[[a href=\"/${it.id}\"]]@@${full(it)}@@[[/a]]" } ?: ""
        "title" -> a?.let { "@@${full(it)}@@" } ?: ""
        "fullname", "name", "page_name" -> a?.id ?: ""
        "link" -> a?.let { "$SITE/${it.id}" } ?: ""
        "rating" -> a?.ratingText ?: ""
        "created_at", "date" -> a?.created?.take(10)?.split('-')?.reversed()?.joinToString(".") ?: ""
        "created_by", "created_by_linked", "author" -> "-"
        else -> null
    }

    private fun full(a: Article) = (if (a.number != null) "SCP-${a.number} - ${a.name}" else a.name).replace("@@", "@")

    private fun tags(s: String): ((Article) -> Boolean)? {
        val all = ArrayList<String>(); val any = ArrayList<String>(); val none = ArrayList<String>()
        for (t in s.lowercase().split(' ', ',').filter { it.isNotEmpty() }) when {
            t[0] == '=' || t == "-" || t == "+" || t.contains("%%") -> return null
            t[0] == '+' -> all += t.drop(1)
            t[0] == '-' -> none += t.drop(1)
            else -> any += t
        }
        if (all.isEmpty() && any.isEmpty()) return null
        return { a ->
            fun has(t: String) = if (':' in t) t in a.tags else a.tags.any { it.substringAfter(':') == t }
            all.all(::has) && none.none(::has) && (any.isEmpty() || any.any(::has))
        }
    }

    private fun order(s: String): Comparator<Article>? {
        val t = s.lowercase().replace("_", "").replace(" ", "")
        val down = t.endsWith("desc") || t.isEmpty()
        val by: Comparator<Article> = when (t.removeSuffix("desc").removeSuffix("asc")) {
            "", "createdat", "datecreated" -> compareBy { it.created }
            "title", "name", "fullname" -> compareBy({ it.numberKey }, { fold(it.name) })
            "rating" -> compareBy { it.percentile ?: 0.0 }
            "random" -> compareBy { it.id.hashCode() }
            else -> return null
        }
        return if (down) by.reversed() else by
    }
}
