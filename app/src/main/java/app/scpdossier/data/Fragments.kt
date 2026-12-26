package app.scpdossier.data

/**
 * Articles that the site shows part by part. The source holds [[module ListPages parent="." category="fragment"]],
 * and the parts are child pages. The address /scp-6000/offset/2 opens the third one.
 */
object Fragments {
    private val module = Regex("""\[\[module\s+ListPages\b([^\]]*)]](.*?)\[\[/module]]""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private fun param(s: String, name: String) = Regex("""\b$name\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE).find(s)?.groupValues?.get(1)?.trim()?.lowercase()
    private fun ours(m: MatchResult) = param(m.groupValues[1], "parent") == "." && param(m.groupValues[1], "category") == "fragment"

    enum class Order { Name, Created, Random }

    /** null when the article is an ordinary one. */
    fun order(source: String): Order? {
        val p = module.findAll(source).firstOrNull(::ours)?.groupValues?.get(1) ?: return null
        val o = param(p, "order").orEmpty()
        return when { o.startsWith("random") -> Order.Random; o.startsWith("created") -> Order.Created; else -> Order.Name }
    }

    fun sort(children: List<String>, order: Order, created: (String) -> String?): List<String> {
        val parts = children.filter { it.startsWith("fragment:") }
        return if (order == Order.Created) parts.sortedBy { created(it) ?: "9" } else parts.sorted()
    }

    fun fill(source: String, title: String, content: String): String = module.replace(source) { m ->
        if (!ours(m)) m.value else m.groupValues[2].trim('\n', '\r').replace("%%title%%", title).replace("%%content%%", content)
    }
}
