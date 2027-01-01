package app.scpdossier

import android.app.Activity
import android.os.Bundle
import android.util.Log
import app.library.PageCheck
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.File

/** Opens the given articles in both themes and writes what looks broken to check.jsonl. Debug builds only. */
class CheckActivity : Activity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pages = PageCheck(this)
        val app = application as App
        val ids = intent.getStringExtra("ids").orEmpty().split(',').filter { it.isNotEmpty() }
        val out = File(filesDir, "check.jsonl").apply { if (!intent.getBooleanExtra("append", false)) delete() }
        val shots = File(filesDir, "shots").apply { mkdirs() }
        scope.launch {
            app.catalog.first { !it?.articles.isNullOrEmpty() }
            for (id in ids) {
                val page = try { app.pages.load(id) } catch (e: java.io.IOException) {
                    out.appendText(JSONObject().put("id", id).put("failed", "$e").toString() + "\n"); delay(3000); continue
                }
                for (dark in listOf(false, true)) {
                    val r = pages.check(app.pages.sitePage(page), dark) { i, jpg -> shots.resolve("$id-${if (dark) "dark" else "site"}-$i.jpg").writeBytes(jpg) }
                    out.appendText(r.put("id", id).put("dark", dark).toString() + "\n")
                }
                delay(3000)
            }
            out.appendText("{\"done\":true}\n")
            Log.i("Check", "done")
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
