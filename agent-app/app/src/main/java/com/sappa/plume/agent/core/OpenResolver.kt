package com.sappa.plume.agent.core

data class App(val label: String, val pkg: String)

/** A page inside an app that the app itself offers a direct way into. */
data class Place(val pkg: String, val appLabel: String, val label: String, val id: String, val how: How) {
    enum class How { SHORTCUT, MANIFEST_SHORTCUT, SCREEN }
}

/** What "open ..." turned out to mean on this phone. */
sealed interface Target {
    data class OpenApp(val app: App) : Target
    data class OpenPlace(val place: Place) : Target
    /** The app is here but offers no direct way to [missing]. */
    data class AppOnly(val app: App, val missing: String) : Target
    data class OpenSettings(val page: Places.SettingsPage) : Target
    /** The system page of one app: permissions, storage, notifications. */
    data class AppInfo(val app: App) : Target
    data class Website(val label: String, val url: String, val browser: String?) : Target
    /** No known address, so search for it in the browser. */
    data class WebSearch(val query: String, val browser: String?) : Target
    data class Choose(val options: List<Target>) : Target
    data class NotFound(val name: String) : Target
}

/** Matches the words after "open" to an app, a place in an app, a settings page or a website. */
class OpenResolver(private val apps: List<App>, private val placesOf: (App) -> List<Place>) {

    private fun namesOf(app: App) = listOf(app.label) + Places.heardAs[Text.norm(app.label)].orEmpty()
    private fun appScore(spoken: String, app: App) = namesOf(app).maxOf { Text.nameScore(spoken, it) }

    /** Apps closest to a spoken name. */
    fun apps(spoken: String, min: Double = SURE) = apps.map { Text.Match(it, appScore(spoken, it)) }.filter { it.score >= min }.sortedByDescending { it.score }

    fun resolve(cmd: Command.Open): Target {
        val q = Text.norm(cmd.target)
        if (q in Places.AI_MODE_NAMES) return Target.Website("Google AI Mode", Places.AI_MODE_URL, cmd.browser)
        if (cmd.website || '.' in cmd.target.trim('.')) return website(cmd.target, cmd.browser)
        settings(q)?.let { return it }

        val direct = apps(q, 0.0)
        val top = direct.firstOrNull()
        if (top != null && top.score >= 0.9) return Target.OpenApp(top.item)

        val inside = insideApp(q)
        if (inside != null && inside.second >= maxOf(SURE, (top?.score ?: 0.0))) return inside.first

        // An app that is close enough beats a website of the same name.
        val site = site(q)
        if (top != null && top.score >= SURE && top.score >= (site?.second ?: 0.0) - 0.05) {
            val rivals = direct.filter { it.score >= SURE && top.score - it.score < 0.04 }.take(3)
            return if (rivals.size > 1) Target.Choose(rivals.map { Target.OpenApp(it.item) }) else Target.OpenApp(top.item)
        }
        if (site != null && site.second >= SURE) return site.first
        if (inside != null) return inside.first

        val maybe = (direct.filter { it.score >= MAYBE }.take(3).map { Target.OpenApp(it.item) to it.score } +
            listOfNotNull(site?.takeIf { it.second >= MAYBE })).sortedByDescending { it.second }.map { it.first }.take(3)
        return if (maybe.isNotEmpty()) Target.Choose(maybe) else Target.NotFound(cmd.target)
    }

    private fun settings(q: String): Target? {
        val asked = q.endsWith(" settings") || q.endsWith(" setting")
        val name = if (asked) q.substringBeforeLast(' ') else q
        Places.settings.firstOrNull { q in it.names || (asked && name in it.names) }?.let { p ->
            // "open camera", "open phone": only names that can't be an app on this phone.
            if (asked || p.names[0] == "settings" || apps.none { Text.norm(it.label) == q }) return Target.OpenSettings(p)
        }
        if (!asked) return null
        val app = apps(name).firstOrNull()
        val page = Places.settings.map { p -> p to p.names.maxOf { Text.similarity(name, it) } }.maxBy { it.second }
        return when {
            app != null && app.score >= page.second -> Target.AppInfo(app.item)
            page.second >= SURE -> Target.OpenSettings(page.first)
            else -> null
        }
    }

    /** "phonepe scanner": an app's name followed or preceded by a place in it. */
    private fun insideApp(q: String): Pair<Target, Double>? {
        val w = q.split(' ')
        if (w.size < 2) return null
        val splits = (1 until w.size).flatMap { n ->
            listOf(w.take(n).joinToString(" ") to w.drop(n).joinToString(" "), w.drop(n).joinToString(" ") to w.take(n).joinToString(" "))
        }
        val (app, place) = splits.mapNotNull { (a, p) ->
            // The whole name has to match here: "scanner" alone must not stand for some other app.
            apps.map { app -> Text.Match(app, namesOf(app).maxOf { Text.similarity(a, it) }) }.maxByOrNull { it.score }?.takeIf { it.score >= SURE }?.let { it to p }
        }.maxByOrNull { (m, p) -> m.score - 0.001 * p.length } ?: return null
        val best = placesOf(app.item).map { it to Places.placeScore(place, it.label) }.filter { it.second >= 0.6 }
            .maxWithOrNull(compareBy<Pair<Place, Double>> { it.second }.thenBy { -it.first.how.ordinal })
        return (if (best != null) Target.OpenPlace(best.first) else Target.AppOnly(app.item, place)) to app.score
    }

    private fun site(q: String): Pair<Target, Double>? = Places.sites.entries
        .map { (name, url) -> Target.Website(name, url, null) to (listOf(name) + Places.heardAs[Text.norm(name)].orEmpty()).maxOf { Text.similarity(q, it) } }
        .maxByOrNull { it.second }

    private fun website(target: String, browser: String?): Target {
        val t = target.trim().trim('.')
        if ('.' in t && ' ' !in t) {
            val host = t.lowercase()
            return Target.Website(host, "https://$host", browser)
        }
        val s = site(Text.norm(t))
        if (s != null && s.second >= SURE) return (s.first as Target.Website).copy(browser = browser)
        return Target.WebSearch(t, browser)
    }

    companion object {
        /** Scores at or above this are acted on; between [MAYBE] and this the user picks. */
        const val SURE = 0.74
        const val MAYBE = 0.55
    }
}
