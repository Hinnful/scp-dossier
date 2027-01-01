package app.scpdossier.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SectionsTest {
    private fun row(id: String, title: String, tags: String, tale: Boolean = false) = ArticleRow(id, title, tale, tags, "", "", 0.0, 0, false)

    private val rows = listOf(
        row("scp-173", "SCP-173 - Скульптура", "класс:евклид|филиал:en"),
        row("scp-002", "SCP-002 - Комната", "класс:евклид|филиал:en"),
        row("scp-1000", "SCP-1000 - Бигфут", "класс:кетер|филиал:en"),
        row("scp-5789", "SCP-𝕐 - Математика", "филиал:en"),
        row("scp-61000", "SCP-61000 - Далеко", "филиал:en"),
        row("scp-1001-ru", "SCP-1001-RU - Сингулярность", "класс:кетер|филиал:ru"),
        row("scp-173-j", "SCP-173-J - Шутка", "тип:шуточный|филиал:en"),
        row("scp-123-ex", "SCP-123-EX - Случайность", "класс:обоснованный|филиал:en"),
        row("scp-715-v", "SCP-715-V - Будка", "тип:архив|филиал:en"),
        row("scp-es-045", "SCP-ES-045 - Кукла", "филиал:es"),
        row("scp-006-ko", "SCP-006-KO - Кровать", "филиал:ko"),
        row("ezh", "Ёж", "филиал:ru", true),
        row("scp-001", "SCP-001", "структура:хаб|тип:001|филиал:en"),
        row("groups-of-interest", "Связанные организации", "структура:лор"),
        row("chaos-hub", "Хаб Повстанцев Хаоса", "структура:хаб|тип:со"),
        row("bright", "Личное дело доктора Гирса", "структура:личное_дело"),
        row("a", "«Арка»", "филиал:en", true),
    )
    private val s = Sections(Catalog(rows, emptyMap()))
    private fun ids(section: String) = s.byId.getValue(section).groups.flatMap { g -> g.articles.map { it.id } }

    @Test fun everyArticleIsInOneSection() =
        assertEquals(rows.map { it.id }.sorted(), s.all.flatMap { x -> x.groups.flatMap { g -> g.articles.map { it.id } } }.sorted())

    @Test fun placesFollowTheSite() {
        assertEquals(listOf("I", "II", "VI"), s.series.map { it.label })
        assertEquals(listOf("scp-001", "scp-002", "scp-173"), ids("series:1"))
        assertEquals(listOf("001-099", "100-199"), s.byId.getValue("series:1").groups.map { it.label })
        assertEquals(listOf("scp-1001-ru"), ids("ru"))
        assertEquals(listOf("scp-173-j"), ids("j"))
        assertEquals(listOf("scp-123-ex"), ids("ex"))
        assertEquals(listOf("scp-es-045"), ids("branch:es"))
        assertEquals(listOf("scp-006-ko"), ids("branch:int"))
        assertEquals(listOf("scp-61000", "scp-715-v"), ids("other").sorted())
        assertEquals(listOf("Главное", "П"), s.byId.getValue("about:orgs").groups.map { it.label })
        assertEquals("Г", s.byId.getValue("about:people").groups.single().label)
        assertEquals("Е", s.byId.getValue("tales:ru").groups.single().label)
        assertEquals("А", s.byId.getValue("tales:en").groups.single().label)
    }

    @Test fun markers() {
        fun m(id: String) = Article(rows.first { it.id == id }, null).marker
        assertEquals(Marker.Euclid, m("scp-173")); assertEquals(Marker.Keter, m("scp-1000")); assertEquals(Marker.None, m("scp-5789"))
    }
}
