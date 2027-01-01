package app.scpdossier

import app.scpdossier.data.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Runs against a real catalog when CATALOG_TSV and RATINGS_TSV are set. */
class RealCatalogTest {
    private fun load(): Catalog {
        val f = System.getenv("CATALOG_TSV"); assumeTrue(f != null)
        val r = File(System.getenv("RATINGS_TSV")).readLines().associate { it.split('\t').let { (a, b) -> a to b.toInt() } }
        return Catalog(File(f!!).readLines().map { it.split('\t').let { p -> ArticleRow(p[0], p[1], p[2] == "1", p[3], p[4], p[5], p[6].toDouble(), p[7].toInt(), p[8] == "1") } }, r)
    }
    @Test fun checklist() {
        val c = load(); val o = comparator(SortBy.Rating, true)
        val objects = c.articles.filter { Filters().matches(it, c, emptySet()) }
        assertEquals(5015, objects.size)
        for (q in listOf("173", "scp173", "SCP-173", "скульптура", "скульптрура")) assertEquals(q, "scp-173", search(objects, q, o).first().id)
        val top = objects.sortedWith(o).take(100)
        println("TOP " + top.take(25).joinToString { it.id + " " + it.ratingText })
        assertTrue(top.none { it.upvotes == null && it.votes < 16 })
        val keter = Filters(classes = setOf("класс:кетер"), unread = true, threshold = 1000)
        val read = setOf("scp-2521", "scp-682")
        val l = objects.filter { keter.matches(it, c, read) }
        println("KETER " + l.size)
        assertTrue(l.isNotEmpty() && l.all { "класс:кетер" in it.classes && it.id !in read && ':' !in it.id })
        val t = System.nanoTime(); repeat(20) { search(objects, "скульптрура", o) }; println("SEARCH ms " + (System.nanoTime() - t) / 20_000_000)
    }
}
