import groovy.json.JsonSlurper
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import java.security.MessageDigest

/**
 * Closed screens. A screen is put together from :library and has nothing to draw with: no other part of the app is built with Compose UI, so
 * a handmade element does not compile, and this task keeps it so. It refuses a means of drawing among what any part but the library is built
 * with, a way round through Android's own views or @Suppress, which opens the inside of the library, and a number or a colour in the library outside Values.kt. Every part made later is checked too.
 * The library knows nothing of the app: it is built with no other part of it and stores nothing. One name is one component.
 * The root build.gradle.kts applies it: apply(from = "closed-screens/closed-screens.gradle.kts")
 * This file is the core's, the same in every project. What a project sets stands in settings.json beside it: "library", the module that draws,
 * and "contrast": { "apca": false }, which leaves the contrast test to WCAG alone. That one is the owner's call, and is printed at every run.
 */
val home = rootDir.resolve("closed-screens")
val given = JsonSlurper().parse(home.resolve("settings.json")) as Map<*, *>
val library = given["library"] as String
val core = (JsonSlurper().parse(home.resolve("core.json")) as Map<*, *>)["files"] as Map<*, *>

val drawing = Regex("^androidx\\.compose\\.(?!runtime)|^androidx\\.activity:activity-compose|^com\\.google\\.android\\.material|^androidx\\.(appcompat|constraintlayout|recyclerview|cardview|viewpager2?|fragment|glance|leanback|webkit)\\b")
val views = Regex("\\bandroid\\.(view|widget|webkit|graphics|animation|transition|gesture|opengl)\\b|\\bandroid\\.app\\.(\\*|\\w*Dialog\\w*|Fragment\\w*|Presentation|ActionBar)|\\bandroidx\\.compose\\.(?!runtime)\\w+|\\b(setContentView|addContentView|findViewById|decorView|layoutInflater|windowManager)\\b|\\.window\\.|\\bClass\\.forName\\b|\\bloadClass\\b|\\bSuppress\\b")
val value = Regex("\\d\\.(dp|sp|em)\\b|\\b(Dp|TextUnit)\\(|\\bColor(\\(|\\.(?!Unspecified|Transparent)[A-Z])")
val store = Regex("\\b(getSharedPreferences|SharedPreferences|openFileOutput|openOrCreateDatabase|SQLite\\w+)\\b|\\bandroidx\\.(datastore|room|sqlite)\\b")
val component = Regex("^\\s*(?:@\\w+(?:\\([^)]*\\))?\\s+)*(?:public\\s+)?(?:inline\\s+)?fun\\s+(?:<[^>]*>\\s*)?(?:[\\w<>?]+\\.)?([A-Z]\\w*)\\s*\\(")

val closedScreens = tasks.register("closedScreens") {
    group = "verification"
    description = "Refuses a screen that can draw anything of its own"
    val parts = subprojects.filter { it.path != library && it.buildFile.exists() }
    val built = parts.map { p ->
        p.path to p.configurations.matching { it.isCanBeResolved && it.name.endsWith("ompileClasspath") && !it.name.contains("Test") }.map { it.incoming.resolutionResult.rootComponent }
    }
    val code = files(parts.map { p -> p.fileTree("src") { include("**/*.kt", "**/*.java"); exclude("test/**", "androidTest/**") } })
    val drawn = files(parts.map { p -> p.fileTree("src") { include("**/res/layout*/**", "**/res/anim*/**", "**/res/transition*/**") } })
    val whole = project(library).fileTree("src/main") { include("**/*.kt", "**/*.java") }
    val own = project(library).fileTree("src/main") { include("**/*.kt"); exclude("**/Values.kt") }
    val ownParts = project(library).configurations.matching { it.isCanBeResolved && it.name.endsWith("ompileClasspath") && !it.name.contains("Test") }.map { it.incoming.resolutionResult.rootComponent }
    inputs.files(code, drawn, whole)
    val root = rootDir
    val came = core.map { (f, sum) -> "$f" to "$sum" }
    val unknown = given.keys.map { "$it" } - setOf("technology", "library", "contrast", "action", "moving")
    val eased = (given["contrast"] as? Map<*, *>)?.get("apca") == false
    doLast {
        val faults = mutableListOf<String>()
        // The core's own files are the ones it came with. A shared repository may keep the rules out of it.
        for ((f, sum) in came) {
            val file = root.resolve(f)
            val now = if (file.exists()) MessageDigest.getInstance("SHA-256").digest(file.readText().replace("\r\n", "\n").toByteArray()).joinToString("") { "%02x".format(it) } else null
            if (if (now == null) !f.startsWith(".claude/") else now != sum) faults += "$f: ${if (now == null) "gone" else "changed"} in this project, and it is a file of the core. Take it back from git: a change of the core is made in Playbook"
        }
        unknown.forEach { faults += "closed-screens/settings.json sets \"$it\", which the core does not know" }
        for ((part, roots) in built) {
            val seen = mutableSetOf<String>()
            fun walk(c: ResolvedComponentResult) {
                if (!seen.add(c.id.displayName)) return
                val name = c.moduleVersion?.run { "$group:$name" }.orEmpty()
                if (drawing.containsMatchIn(name)) faults += "$part is built with $name, which draws. Only $library may have it, as `implementation`"
                c.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { walk(it.selected) }
            }
            roots.forEach { walk(it.get()) }
        }
        fun scan(files: FileCollection, what: Regex, say: String) = files.forEach { f ->
            f.readLines().forEachIndexed { i, l -> what.find(l)?.let { faults += "${f.relativeTo(root)}:${i + 1}: ${it.value.trim()}. $say" } }
        }
        scan(code, views, "A screen draws nothing of its own: use a part of the library, or add one there first")
        drawn.forEach { faults += "${it.relativeTo(root)}: a layout of its own. A screen is put together from the library" }
        for (c in ownParts) for (d in c.get().dependencies.filterIsInstance<ResolvedDependencyResult>()) (d.selected.id as? ProjectComponentIdentifier)?.let {
            if (it.projectPath != library) faults += "$library is built with ${it.projectPath}: the library knows nothing of the app. Hand it what it needs"
        }
        scan(whole, store, "The library stores nothing")
        // A second component under a taken name is an overload to Kotlin, and a screen gets whichever its arguments fit.
        val made = mutableMapOf<String, String>()
        whole.files.sorted().forEach { f ->
            f.readLines().forEachIndexed { i, l ->
                val at = "${f.relativeTo(root)}:${i + 1}"
                component.find(l)?.groupValues?.get(1)?.let { n -> made[n]?.let { faults += "$at: $n, which $it has made already. One name, one component" } ?: made.put(n, at) }
            }
        }
        scan(own, value, "A size or a colour is a value of Values.kt")
        if (eased) println("Eased in the contrast test, contrast.apca: APCA is switched off, WCAG alone")
        println("closed screens: ${built.size} parts and ${code.files.size} files of screens, ${own.files.size} of the library read, ${faults.distinct().size} refused")
        if (faults.isNotEmpty()) throw GradleException(faults.distinct().joinToString("\n", "\n"))
        if (built.isEmpty() || code.isEmpty || own.isEmpty) throw GradleException("Nothing to read: the screens or $library are not where this task looks")
    }
}
// The contrast test reads the settings, so a change of them runs it again.
project(library) { tasks.withType<Test>().configureEach { inputs.file(home.resolve("settings.json")) } }
// No part is compiled before the check, the library's own aside.
subprojects { if (path != library) tasks.matching { it.name.startsWith("compile") && (it.name.endsWith("Kotlin") || it.name.endsWith("JavaWithJavac")) }.configureEach { dependsOn(closedScreens) } }
