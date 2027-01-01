package app.scpdossier

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.scpdossier.data.SITE

// What leaves the app: a link for the browser, an article for another app.

fun openInBrowser(c: Context, uri: Uri) {
    if (uri.scheme !in setOf("http", "https", "mailto")) return
    val i = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { c.startActivity(i) }
}

fun share(c: Context, id: String, title: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, "$title\n$SITE/$id")
    c.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
