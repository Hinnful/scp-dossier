package app.scpdossier.data

import org.junit.Assert.*
import org.junit.Test

class ListPagesTest {
    private fun a(id: String, title: String, tags: String, created: String) = Article(ArticleRow(id, title, "структура:рассказ" in tags, tags, created, "", 4.5, 40, false), null)
    private val all = listOf(
        a("scp-10", "SCP-10 - Бета", "структура:объект|со_лпи:хаос", "2020-01-02T00:00:00"),
        a("scp-9", "SCP-9 - Альфа", "структура:объект|со_лпи:хаос", "2021-01-02T00:00:00"),
        a("story", "Рассказ", "структура:рассказ|со_лпи:хаос", "2019-05-06T00:00:00"),
        a("paper", "Письмо", "структура:рассказ|со_формат:хаос", "2022-01-01T00:00:00"),
    )
    private fun x(s: String) = ListPages.expand(s, all)
    private fun link(id: String, t: String) = "[[a href=\"/$id\"]]@@$t@@[[/a]]"

    @Test fun listByTags() = assertEquals(
        "до\n* ${link("scp-9", "SCP-9 - Альфа")}\n* ${link("scp-10", "SCP-10 - Бета")}\nпосле",
        x("до\n[[module ListPages order=\"titleAsc\" limit=\"100\" tags=\"структура:объект +со_лпи:хаос\" separate=\"no\" perPage=\"100\"]]\n* %%title_linked%%\n[[/module]]\nпосле"),
    )
    @Test fun excludedTagsAndTable() = assertEquals(
        "||~ Статья ||\n|| ${link("story", "Рассказ")} || ★ 4.5 · 40 || - || 06.05.2019 ||",
        x("[[module ListPages category=\"_default\" tags=\"+хаос -структура:объект -со_формат:хаос\" separate=\"no\" order=\"created_at\" prependLine=\"||~ Статья ||\"]]\n|| %%title_linked%% || %%rating%% || %%created_by%% || %%created_at%% ||\n[[/module]]"),
    )
    @Test fun unknownListsStay() {
        for (s in listOf(
            "[[module ListPages range=\".\"]]%%title%%[[/module]]", "[[module ListPages tags=\"хаос\"]]%%content%%[[/module]]",
            "[[module ListPages tags=\"=\"]]%%title%%[[/module]]", "[[module ListPages order=\"title\"]]%%title%%[[/module]]", "без списков",
        )) assertEquals(s, x(s))
    }
}
