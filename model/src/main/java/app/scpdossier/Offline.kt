package app.scpdossier

import app.library.loadUnseen
import app.scpdossier.data.Page

/** Saves an article without showing it: loads it in a hidden view, which fetches pictures and styles. */
class Offline(private val app: App) {
    /** False when the page did not finish loading. Throws what [app.scpdossier.data.Pages.load] throws. */
    suspend fun save(id: String): Boolean {
        val first = app.pages.load(id, whole = true)
        if (!show(first)) return false
        for (i in 1 until first.parts) if (!show(app.pages.load(id, i))) return false
        app.pages.markReady(id)
        return true
    }

    private suspend fun show(page: Page) = app.loadUnseen(app.pages.sitePage(page))
}
