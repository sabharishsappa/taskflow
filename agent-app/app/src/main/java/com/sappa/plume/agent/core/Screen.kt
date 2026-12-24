package com.sappa.plume.agent.core

/** One thing on the screen of another app, as Android's accessibility service describes it. */
data class UiNode(
    val index: Int, val parent: Int,
    val text: String = "", val desc: String = "", val hint: String = "",
    /** The developer's name for it, such as "menu_item_search". */
    val id: String = "", val cls: String = "",
    val clickable: Boolean = false, val editable: Boolean = false, val scrollable: Boolean = false, val password: Boolean = false,
    /** Null when it isn't a switch or tick box. */
    val checked: Boolean? = null, val selected: Boolean = false,
    val l: Int = 0, val t: Int = 0, val r: Int = 0, val b: Int = 0,
) {
    val w get() = r - l
    val h get() = b - t
    val idWords get() = id.substringAfterLast('/').replace(Regex("([a-z])([A-Z])"), "$1 $2").replace('_', ' ').lowercase()
}

/** Finds things on a screen. Plain Kotlin, so it can be tested without a phone. */
class Screen(val pkg: String, val nodes: List<UiNode>, val width: Int, val height: Int) {

    /** The nearest thing at or above [n] that reacts to a tap. */
    fun clickTarget(n: UiNode): UiNode? {
        var x: UiNode? = n
        var steps = 0
        while (x != null && steps++ < 8) {
            if (x.clickable) return x
            x = nodes.getOrNull(x.parent)
        }
        return null
    }

    /** What "tap [label]" means here, or null when nothing on the screen fits. */
    fun find(label: String): UiNode? {
        val want = Text.norm(label)
        if (want.isEmpty()) return null
        return nodes.filter { !it.password && it.w > 0 && it.h > 0 }.mapNotNull { n ->
            val shown = maxOf(score(want, n.text), score(want, n.desc), score(want, n.hint) * 0.95)
            // Icons often have no label, only the developer's name for them.
            val s = maxOf(shown, if (n.clickable && n.text.isEmpty()) Places.placeScore(want, n.idWords) * 0.85 else 0.0)
            if (s < 0.76) null else n to s + (if (clickTarget(n) != null) 0.05 else 0.0)
        }.maxWithOrNull(compareBy<Pair<UiNode, Double>> { it.second }.thenBy { -it.first.t })?.first
    }

    private fun score(want: String, shown: String): Double {
        val s = Text.norm(shown)
        if (s.isEmpty()) return 0.0
        if (s == want) return 1.0
        // "Like this video along with 2.1 million other people" is the Like button; a long paragraph that mentions it isn't.
        if (s.startsWith("$want ")) return if (s.length < want.length + 60) 0.9 else 0.78
        if (" $want " in " $s ") return if (s.length < want.length + 40) 0.85 else 0.0
        return if (s.length <= want.length * 2) Text.similarity(want, s) * 0.97 else 0.0
    }

    private fun isSearch(n: UiNode): Boolean = listOf(n.text, n.desc, n.hint, n.idWords).any { s ->
        val k = Text.norm(s).split(' ')
        k.size <= 12 && k.any { it == "search" || it == "find" || it == "searchbar" || it == "vetuku" }
    }

    /** The box to type a search into. */
    fun searchField(): UiNode? {
        val boxes = nodes.filter { it.editable && !it.password && it.w > 0 }
        return boxes.firstOrNull { isSearch(it) || isSearch(nodes.getOrNull(it.parent) ?: it) } ?: boxes.singleOrNull()?.takeIf { it.t < height / 4 }
    }

    /** The magnifying glass or the "Search for..." bar that leads to the box. */
    fun searchButton(): UiNode? = nodes.filter { !it.editable && it.w > 0 && it.h > 0 && isSearch(it) && VOICE.none { v -> v in (it.desc + it.idWords + it.text).lowercase() } }
        .mapNotNull { n -> clickTarget(n)?.let { n to it } }
        .filter { (_, c) -> c.h < height / 4 }
        .minByOrNull { (n, _) ->
            val exact = Text.norm(n.desc) == "search" || Text.norm(n.text) == "search"
            (if (exact) 0 else 1) * 10_000 + n.t
        }?.second

    /** Where text would be typed. */
    fun input(): UiNode? = nodes.filter { it.editable && !it.password && it.w > 0 }.let { f -> f.singleOrNull() ?: f.maxByOrNull { it.t } }

    fun scroller(sideways: Boolean): UiNode? = nodes.filter { it.scrollable && it.w > 0 && (if (sideways) it.w > it.h else it.h > height / 5) }.maxByOrNull { it.w.toLong() * it.h }

    /** Everything written on or under [n], for telling results from adverts. */
    private fun words(n: UiNode): String {
        val own = (n.desc + " " + n.text).trim()
        if (own.length > 25) return own
        return nodes.filter { x -> generateSequence(x) { nodes.getOrNull(it.parent) }.take(10).any { it.index == n.index } }.joinToString(" ") { (it.text + " " + it.desc).trim() }.trim()
    }

    /** The results or posts on screen, from the top, without adverts. Videos only when there are any. */
    fun items(): List<UiNode> {
        val videos = nodes.filter { n -> n.w > width / 3 && VIDEO.containsMatchIn(n.desc) && !AD.containsMatchIn(n.desc) && "shorts" !in n.desc.lowercase() }
            .mapNotNull { clickTarget(it) }.distinctBy { it.index }.sortedWith(compareBy({ it.t }, { it.l }))
        if (videos.isNotEmpty()) return videos
        val list = scroller(false) ?: return emptyList()
        fun inside(n: UiNode) = generateSequence(nodes.getOrNull(n.parent)) { nodes.getOrNull(it.parent) }.take(30).any { it.index == list.index }
        val tall = nodes.filter { it.clickable && inside(it) && it.w >= width * 2 / 5 && it.h >= height / 28 && it.h < height * 9 / 10 }
        // Of a card inside a card, keep the outer one.
        return tall.filter { n -> generateSequence(nodes.getOrNull(n.parent)) { nodes.getOrNull(it.parent) }.take(30).none { p -> p in tall } }
            .filter { n -> words(n).let { it.isNotEmpty() && !AD.containsMatchIn(it) } }
            .sortedWith(compareBy({ it.t }, { it.l }))
    }

    /** The screen as a short list for the language model: things to tap with everything written on them, then loose text. */
    fun describe(max: Int = 45): List<Planner.Item> {
        // A tappable background as large as the screen is not a button.
        val touch = nodes.filter { (it.clickable || it.editable) && it.w > 0 && it.h > 0 && it.h < height * 7 / 10 }.map { it.index }.toHashSet()
        fun owner(n: UiNode): Int? = generateSequence(n) { nodes.getOrNull(it.parent) }.take(40).firstOrNull { it.index in touch }?.index
        val below = nodes.filter { it.index !in touch }.groupBy { owner(it) }
        val out = mutableListOf<Planner.Item>()
        for (n in nodes) {
            if (out.size >= max) break
            if (n.w <= 0 || n.h <= 0 || n.password) continue
            if (n.index in touch) {
                val inner = below[n.index].orEmpty()
                val written = listOf(n.desc, n.text).filter { it.isNotBlank() }.distinct().ifEmpty { inner.map { it.text.ifBlank { it.desc } }.filter { it.isNotBlank() }.distinct() }.joinToString(", ")
                val label = tidy(written.ifEmpty { n.hint.ifBlank { n.idWords } })
                val check = n.checked ?: inner.firstNotNullOfOrNull { it.checked }
                if (label.isEmpty() && !n.editable && check == null) continue
                val state = when {
                    n.editable && n.text.isBlank() -> "empty"
                    check != null -> if (check) "on" else "off"
                    n.selected || inner.any { it.selected } -> "selected"
                    else -> ""
                }
                val kind = when { n.editable -> "box"; check != null -> "switch"; n.w < width / 2 -> "button"; else -> "item" }
                out += Planner.Item(n, kind, label, state)
            } else if (owner(n) == null && n.text.isNotBlank()) {
                val label = tidy(n.text)
                if (out.none { it.label == label }) out += Planner.Item(n, "text", label, "")
            }
        }
        return out
    }

    private fun tidy(s: String) = s.replace(Regex("\\s+"), " ").replace('"', '\'').trim().let { if (it.length > 110) it.take(110) + "..." else it }

    fun searchLike(n: UiNode) = isSearch(n) || isSearch(nodes.getOrNull(n.parent) ?: n)

    fun title(n: UiNode): String = words(n).substringBefore(" - ").take(60).trim()

    /** A PIN, password or payment step: hands off, whatever the app. */
    fun isSensitive(): Boolean = nodes.any { it.password } || nodes.any { n -> n.text.length < 80 && SENSITIVE.containsMatchIn(n.text) }

    companion object {
        private val VOICE = listOf("voice", "mic", "camera", "lens", "image search")
        private val VIDEO = Regex("\\d+ (hours?|minutes?|seconds?)|play video", RegexOption.IGNORE_CASE)
        private val AD = Regex("\\b(sponsored|ad|advertisement|promoted)\\b", RegexOption.IGNORE_CASE)
        private val SENSITIVE = Regex("\\b(upi pin|enter pin|enter your pin|m-?pin|cvv|otp|one[- ]time password|card number|net ?banking)\\b", RegexOption.IGNORE_CASE)

        /** Buttons that do something hard to take back, so the user is asked first. */
        private val RISKY = setOf("send", "pay", "buy", "order", "purchase", "checkout", "delete", "remove", "erase", "clear", "uninstall", "transfer", "book", "submit", "post", "publish", "call",
            "block", "report", "unfollow", "unsubscribe", "logout", "leave", "confirm", "accept", "agree", "allow", "install", "reset", "discard", "donate", "recharge", "withdraw", "proceed", "place", "share", "follow", "tweet", "reply", "comment")

        fun isRisky(label: String): Boolean {
            val k = Text.norm(label).split(' ')
            return k.size <= 8 && k.any { it in RISKY } || "log out" in Text.norm(label) || "sign out" in Text.norm(label)
        }

        private val MONEY_APPS = setOf("com.phonepe.app", "com.phonepe.app.business", "com.google.android.apps.nbu.paisa.user", "net.one97.paytm", "in.org.npci.upiapp", "com.dreamplug.androidapp",
            "in.amazon.mShop.android.shopping.pay", "com.mobikwik_new", "com.freecharge.android", "com.whatsapp.payments", "com.sbi.lotusintouch", "com.sbi.upi", "com.snapwork.hdfc", "com.csam.icici.bank.imobile",
            "com.axis.mobile", "com.msf.kbank.mobile", "com.zerodha.kite3", "com.nextbillion.groww", "com.paypal.android.p2pmobile", "com.google.android.apps.walletnfcrel", "com.jio.myjio.bank", "money.super.payments", "com.naviapp", "com.jupiter.money")
        private val MONEY_WORDS = Regex("(^|[^a-z])(bank|banking|upi|wallet|pay|paisa|payments|netbanking|bhim|credit|loan|trading|authenticator|password|passwords)($|[^a-z])")

        /** Payment, bank and password apps are never read or tapped. */
        fun isMoneyApp(pkg: String, label: String): Boolean = pkg in MONEY_APPS || MONEY_WORDS.containsMatchIn(label.lowercase()) || MONEY_WORDS.containsMatchIn(pkg.lowercase()) || "bank" in pkg.lowercase()
    }
}
