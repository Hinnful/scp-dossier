package app.scpdossier

import android.net.Uri
import android.view.View
import android.view.ViewGroup
import kotlinx.coroutines.*
import app.scpdossier.ui.ArticleEvents
import app.scpdossier.ui.ArticleView

/** Saves an article without showing it: loads it in a hidden view, which fetches pictures and styles. */
class Offline(private val app: App) {
    /** False when the page did not finish loading. Throws what [app.scpdossier.data.Pages.load] throws. */
    suspend fun save(id: String): Boolean {
        val page = app.pages.load(id)
        val ok = withContext(Dispatchers.Main) {
            val done = CompletableDeferred<Unit>()
            val view = ArticleView(app, app.pages, page, dark = false, siteStyle = true, object : ArticleEvents {
                override fun loaded() { done.complete(Unit) }
                override fun link(uri: Uri) {}
            })
            val m = app.resources.displayMetrics
            view.measure(
                View.MeasureSpec.makeMeasureSpec(m.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(m.heightPixels, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, m.widthPixels, m.heightPixels)
            try {
                view.open(null)
                val finished = withTimeoutOrNull(90_000) { done.await() } != null
                if (finished) delay(1500)
                finished
            } finally {
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
            }
        }
        if (ok) app.pages.markReady(id)
        return ok
    }
}
