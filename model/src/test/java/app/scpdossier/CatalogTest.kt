package app.scpdossier

import app.scpdossier.data.*
import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    private fun row(id: String, title: String, stars: Double = 4.0, votes: Int = 50, hidden: Boolean = false, tags: String = "класс:евклид|структура:объект") =
        ArticleRow(id, title, "рассказ" in tags, tags, "2020", "2020", stars, votes, hidden)

    private val rows = listOf(
        row("scp-173", "SCP-173 - Скульптура"), row("scp-087", "SCP-087 - Лестница"),
        row("scp-1730", "SCP-1730 - Что случилось с Зоной 13?"), row("scp-1173", "SCP-1173 - Живая скульптура"),
        row("scp-1389-ru", "SCP-1389-RU - Пингвин после пингвина", 3.3, 54),
        row("scp-5-ru", "SCP-5-RU - Новинка", 5.0, 2), row("scp-6-ru", "SCP-6-RU - Любимица", 4.8, 300),
        row("scp-7-ru", "SCP-7-RU - Тишина", 0.0, 0), row("scp-8-ru", "SCP-8-RU - Ёжик", 4.0, 9, hidden = true),
        row("scp-4853", "SCP-4853"),
    )
    private val c = Catalog(rows, mapOf("scp-173" to 11248, "scp-087" to 3923, "scp-1730" to 2000, "scp-1173" to 90))
    private val order = comparator(SortBy.Rating, true)
    private fun find(q: String) = search(c.articles, q, order).map { it.id }

    @Test fun ratingText() {
        assertEquals("+11 248", c.byId["scp-173"]!!.ratingText.replace(NBSP, ' '))
        assertEquals("★ 3.3 · 54", c.byId["scp-1389-ru"]!!.ratingText)
        assertEquals("без оценки", c.byId["scp-7-ru"]!!.ratingText)
        assertEquals("без оценки", c.byId["scp-8-ru"]!!.ratingText)
    }
    @Test fun fewPerfectVotesDoNotWin() {
        val ids = c.articles.sortedWith(order).map { it.id }
        assertTrue(ids.indexOf("scp-6-ru") < ids.indexOf("scp-5-ru"))
        assertEquals(setOf("scp-7-ru", "scp-8-ru"), ids.filter { !c.byId[it]!!.rated }.toSet())
        for (d in listOf(true, false)) assertNull(c.articles.sortedWith(comparator(SortBy.Rating, d)).last().percentile)
    }
    @Test fun threshold() {
        assertTrue(c.passes(c.byId["scp-173"]!!, 1000))
        assertFalse(c.passes(c.byId["scp-1173"]!!, 100))
        assertFalse(c.passes(c.byId["scp-7-ru"]!!, 100))
        assertEquals(0.5, c.upvotePercentile(3000), 1e-9)
        assertTrue(c.passes(c.byId["scp-6-ru"]!!, 3000))
        assertFalse(c.passes(c.byId["scp-1389-ru"]!!, 3000))
    }
    @Test fun titles() {
        val a = c.byId["scp-1389-ru"]!!
        assertEquals("1389-RU", a.number); assertEquals("Пингвин после пингвина", a.name)
        assertEquals("4853", c.byId["scp-4853"]!!.number)
    }
    @Test fun searchOrder() {
        for (q in listOf("173", "scp173", "SCP-173", "scp 173", "скульптура", "скульптрура", "СКУЛЬПТУРА")) assertEquals(q, "scp-173", find(q).first())
        assertEquals("scp-1389-ru", find("1389ru").first())
        assertEquals("scp-8-ru", find("ежик").first())
        assertTrue(find("абракадабра").isEmpty())
        assertEquals(listOf("scp-173", "scp-1173"), find("скульптура"))
    }
    @Test fun typo() {
        assertTrue(oneTypo("скульптрура", "скульптура")); assertTrue(oneTypo("лестинца", "лестница"))
        assertFalse(oneTypo("лестница", "ресница"))
    }
}
