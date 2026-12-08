package com.sappa.ramlens.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.sappa.ramlens.AppAccess
import com.sappa.ramlens.AppCatalog
import com.sappa.ramlens.AppMem
import com.sappa.ramlens.BatteryInsights
import com.sappa.ramlens.BuildConfig
import com.sappa.ramlens.DeviceBattery
import com.sappa.ramlens.Fmt
import com.sappa.ramlens.Monitor
import com.sappa.ramlens.MonitorService
import com.sappa.ramlens.Permissions
import com.sappa.ramlens.PowerResult
import com.sappa.ramlens.Prefs
import com.sappa.ramlens.R
import com.sappa.ramlens.Segment
import com.sappa.ramlens.Snapshot
import com.sappa.ramlens.UsageInsights
import com.sappa.ramlens.UsageReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var p: Pal
    private lateinit var k: Kit
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private lateinit var content: FrameLayout
    private lateinit var nav: LinearLayout
    private var tab = 0
    private var snapshot: Snapshot? = null
    private var appFilter = 0
    private var usageDays = 1
    private var usage: UsageReport? = null
    private var usageLoading = false
    private var power: PowerResult? = null
    private var battery: DeviceBattery? = null
    private var scrollY = IntArray(4)
    private var appliedTheme = -1
    private var appliedDark = false

    private val live = object : Runnable {
        override fun run() {
            if (tab == 0 || tab == 1) load(forceApps = false)
            main.postDelayed(this, 3000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        p = Pal.resolve(this, prefs)
        setTheme(if (p.dark) R.style.Theme_RamLens_Dark else R.style.Theme_RamLens)
        super.onCreate(savedInstanceState)
        appliedTheme = prefs.theme; appliedDark = p.dark
        k = Kit(this, p)
        tab = tabFromIntent(intent) ?: savedInstanceState?.getInt("tab") ?: 0
        buildShell()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
        MonitorService.sync(this)
    }

    private fun tabFromIntent(i: Intent?): Int? = when (i?.getStringExtra("tab")) {
        "memory" -> 0; "apps" -> 1; "insights" -> 2; "settings" -> 3; else -> null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        tabFromIntent(intent)?.let { selectTab(it) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        MonitorService.sync(this)
        render()
    }

    override fun onResume() {
        super.onResume()
        val nowDark = Pal.resolve(this, prefs).dark
        if (prefs.theme != appliedTheme || nowDark != appliedDark) { recreate(); return }
        load(forceApps = true)
        if (tab == 2) loadInsights()
        main.removeCallbacks(live)
        main.postDelayed(live, 3000)
    }

    override fun onPause() {
        super.onPause()
        main.removeCallbacks(live)
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    // ---------- shell ----------

    private fun buildShell() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
        }
        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        nav = k.hbox().apply {
            setBackgroundColor(p.surface)
            setPadding(k.dp(8), k.dp(6), k.dp(8), k.dp(6))
            elevation = k.dp(8).toFloat()
        }
        root.addView(View(this).apply { setBackgroundColor(p.divider) }, LinearLayout.LayoutParams(-1, 1))
        root.addView(nav, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)

        root.setOnApplyWindowInsetsListener { v, insets ->
            var top = 0
            var bottom = 0
            if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(WindowInsets.Type.systemBars())
                top = b.top; bottom = b.bottom
            } else {
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            content.setPadding(0, top, 0, 0)
            nav.setPadding(k.dp(8), k.dp(6), k.dp(8), k.dp(6) + bottom)
            insets
        }
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            (if (!p.dark) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        buildNav()
        render()
    }

    private fun buildNav() {
        nav.removeAllViews()
        val items = listOf(
            Triple("Memory", R.drawable.ic_tab_memory, 0),
            Triple("Apps", R.drawable.ic_tab_apps, 1),
            Triple("Insights", R.drawable.ic_tab_insights, 2),
            Triple("Settings", R.drawable.ic_tab_settings, 3),
        )
        for ((name, icon, idx) in items) {
            val sel = idx == tab
            val col = if (sel) p.accent else p.text3
            val item = k.vbox().apply {
                gravity = Gravity.CENTER
                setPadding(0, k.dp(6), 0, k.dp(4))
                val pill = FrameLayout(context).apply {
                    background = if (sel) k.rounded(p.accentSoft, 14f) else null
                    setPadding(k.dp(18), k.dp(4), k.dp(18), k.dp(4))
                    addView(k.icon(icon, col, 22), FrameLayout.LayoutParams(k.dp(22), k.dp(22)))
                }
                addView(pill)
                addView(k.text(name, 11.5f, col, if (sel) k.medium else k.regular), k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, top = 3))
                (getChildAt(1).layoutParams as LinearLayout.LayoutParams).gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                setOnClickListener { selectTab(idx) }
            }
            nav.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private fun selectTab(i: Int) {
        if (i == tab) return
        tab = i
        buildNav()
        render()
        if (i == 2) loadInsights()
        if (i == 1) load(forceApps = true)
    }

    // ---------- data ----------

    private fun load(forceApps: Boolean) {
        io.execute {
            val s = try { Monitor.collect(this, forceApps) } catch (e: Exception) { null }
            main.post {
                if (isFinishing || isDestroyed || s == null) return@post
                snapshot = s
                if (tab == 0 || tab == 1) render()
            }
        }
    }

    private fun loadInsights() {
        battery = BatteryInsights.device(this)
        if (!Permissions.hasUsageAccess(this)) { usage = null; render(); return }
        if (usageLoading) return
        usageLoading = true
        render()
        val days = usageDays
        io.execute {
            val u = try { UsageInsights.compute(this, days) } catch (e: Exception) { null }
            val pw = try { BatteryInsights.perApp(this) } catch (e: Exception) { PowerResult(false, e.message, emptyList(), null, null) }
            main.post {
                if (isFinishing || isDestroyed) return@post
                usage = u; power = pw; usageLoading = false
                if (tab == 2) render()
            }
        }
    }

    // ---------- rendering ----------

    private fun render() {
        val old = content.getChildAt(0) as? ScrollView
        if (old != null) scrollY[(old.tag as? Int) ?: 0] = old.scrollY
        content.removeAllViews()
        val col = k.vbox().apply { setPadding(k.dp(18), k.dp(14), k.dp(18), k.dp(28)) }
        when (tab) {
            0 -> memoryTab(col)
            1 -> appsTab(col)
            2 -> insightsTab(col)
            else -> settingsTab(col)
        }
        val sv = ScrollView(this).apply {
            tag = tab
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(col)
        }
        content.addView(sv, FrameLayout.LayoutParams(-1, -1))
        val y = scrollY[tab]
        sv.post { sv.scrollTo(0, y) }
    }

    private fun header(col: LinearLayout, title: String, subtitle: String?, onRefresh: (() -> Unit)?) {
        val row = k.hbox()
        val texts = k.vbox()
        texts.addView(k.text(title, 28f, p.text, k.medium))
        if (subtitle != null) texts.addView(k.text(subtitle, 13f, p.text3), k.lp(top = 2))
        row.addView(texts, k.weightLp())
        if (onRefresh != null) {
            val btn = FrameLayout(this).apply {
                background = k.ripple(k.rounded(p.surface, 14f, if (p.dark) p.divider else 0), 14f)
                elevation = if (p.dark) 0f else k.dp(1).toFloat()
                setPadding(k.dp(10), k.dp(10), k.dp(10), k.dp(10))
                addView(k.icon(R.drawable.ic_refresh, p.text2, 20), FrameLayout.LayoutParams(k.dp(20), k.dp(20)))
                contentDescription = "Refresh"
                setOnClickListener {
                    animate().rotationBy(360f).setDuration(450).start()
                    onRefresh()
                }
            }
            row.addView(btn)
        }
        col.addView(row, k.lp(bottom = 16))
    }

    private fun time(t: Long): String {
        val is24 = android.text.format.DateFormat.is24HourFormat(this)
        return SimpleDateFormat(if (is24) "HH:mm:ss" else "h:mm:ss a", Locale.getDefault()).format(Date(t))
    }

    private fun availColor() = if (p.dark) AppCatalog.AVAIL_DARK else AppCatalog.AVAIL_LIGHT

    // ----- Memory tab -----

    private fun memoryTab(col: LinearLayout) {
        val s = snapshot
        header(col, "Memory", s?.let { "Updated ${time(it.mem.time)}" } ?: "Reading memory…") { load(forceApps = true) }
        if (s == null) return
        val m = s.mem

        if (!Permissions.canNotify(this) && prefs.notificationEnabled) {
            val c = k.card()
            c.addView(k.text("Notifications are off", 15f, p.text, k.medium))
            c.addView(k.text("RAM Lens lives in your notification shade. Allow notifications to see the live memory bar there.", 13.5f, p.text2), k.lp(top = 4))
            c.addView(k.button("Allow notifications") { openNotificationSettings() }, k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, top = 12))
            col.addView(c, k.lp(bottom = 14))
        }

        // Hero: gradient card, the in-app twin of the notification
        val white = 0xFFFFFFFF.toInt()
        val soft = 0xCCFFFFFF.toInt()
        val hero = k.gradientCard(p.heroGradient)
        hero.addView(k.text("MEMORY IN USE", 11.5f, soft, k.medium).apply { letterSpacing = 0.1f })
        val top = k.hbox().apply { gravity = Gravity.BOTTOM }
        top.addView(k.text("${Math.round(m.usedFraction * 100)}", 68f, white, k.light).apply { includeFontPadding = false })
        top.addView(k.text("%", 28f, soft, k.light).apply { setPadding(k.dp(2), 0, 0, k.dp(8)) })
        val right = k.vbox().apply { gravity = Gravity.END }
        right.addView(k.text(Fmt.size(m.usedBytes, prefs.unitGb), 22f, white, k.medium).apply { gravity = Gravity.END })
        right.addView(k.text("of ${Fmt.size(m.totalBytes)} usable", 13f, soft).apply { gravity = Gravity.END })
        top.addView(View(this), k.weightLp())
        top.addView(right, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = k.dp(10) })
        hero.addView(top, k.lp(top = 6))

        val pressure = m.lowMemory || m.availBytes < m.thresholdBytes * 1.5
        val tight = !pressure && m.availFraction < 0.15
        val (stTxt, stCol) = when {
            pressure -> "Under pressure · Android is closing background apps" to 0xFFFCA5A5.toInt()
            tight -> "Getting tight · background apps may be reclaimed" to 0xFFFDE68A.toInt()
            else -> "Healthy · plenty of memory available" to 0xFF86EFAC.toInt()
        }
        hero.addView(k.hbox().apply {
            background = k.rounded(0x26FFFFFF, 12f)
            setPadding(k.dp(10), k.dp(5), k.dp(12), k.dp(5))
            addView(k.dot(stCol, 8).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = k.dp(8) })
            addView(k.text(stTxt, 12.5f, white))
        }, k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, top = 4, bottom = 16))

        val segs = Monitor.segments(s, 5)
        val heroAvail = 0x40FFFFFF
        hero.addView(SegmentBarView(this, 22f).apply { set(segs, m.totalBytes, heroAvail) })
        val legend = k.vbox()
        for (seg in segs) legend.addView(legendRow(seg.color, seg.label, seg.bytes, m.totalBytes, white, soft))
        legend.addView(legendRow(0x99FFFFFF.toInt(), "Available", m.availBytes, m.totalBytes, white, soft))
        hero.addView(legend, k.lp(top = 12))
        col.addView(hero, k.lp(bottom = 12))

        val tiles = k.hbox()
        tiles.addView(k.tile("Total", Fmt.size(m.installedBytes, true), 0xFF6366F1.toInt()), k.weightLp())
        tiles.addView(View(this), LinearLayout.LayoutParams(k.dp(10), 1))
        tiles.addView(k.tile("Used", Fmt.size(m.usedBytes, prefs.unitGb), 0xFFEC4899.toInt()), k.weightLp())
        tiles.addView(View(this), LinearLayout.LayoutParams(k.dp(10), 1))
        tiles.addView(k.tile("Available", Fmt.size(m.availBytes, prefs.unitGb), 0xFF10B981.toInt()), k.weightLp())
        col.addView(tiles, k.lp(bottom = 14))

        // Top apps
        val apps = k.card()
        apps.addView(k.cardTitle("Top apps by memory", R.drawable.ic_tab_apps, 0xFFF97316.toInt()))
        if (s.appsAvailable) {
            for (a in s.apps.take(5)) apps.addView(appRow(a, m.totalBytes, compact = true), k.lp(top = 12))
            apps.addView(k.button("See all apps", primary = false) { selectTab(1) }, k.lp(top = 14))
        } else {
            apps.addView(k.text("Android doesn't let apps read other apps' memory, so RAM Lens shows only figures it can measure exactly. You can unlock Android's own per-app numbers in one step.", 13.5f, p.text2), k.lp(top = 8))
            apps.addView(appRow(s.own, m.totalBytes, compact = true), k.lp(top = 12))
            apps.addView(k.button("Unlock per-app memory", primary = false) { selectTab(1) }, k.lp(top = 14))
        }
        col.addView(apps, k.lp(bottom = 14))

        // Explanation
        explainIdx = 0
        val ex = k.card()
        ex.addView(k.cardTitle("What these numbers mean", R.drawable.ic_tab_memory, 0xFF8B5CF6.toInt()))
        explain(ex, "Used", Fmt.size(m.usedBytes, prefs.unitGb), "Usable RAM minus Available. Includes apps, the system, the kernel, graphics and the part of the cache Android can't drop quickly.")
        explain(ex, "Available", Fmt.size(m.availBytes, prefs.unitGb), "What Android can give to apps right now without closing anything: free memory plus cache it can reclaim instantly.")
        if (m.cachedKb >= 0) explain(ex, "Cached", Fmt.size((m.cachedKb + m.buffersKb.coerceAtLeast(0)) * 1024, prefs.unitGb), "Files kept in RAM so apps open faster. Most of it is counted inside Available, because it's dropped the moment memory is needed.")
        if (m.sReclaimableKb >= 0) explain(ex, "Reclaimable kernel", Fmt.mb(m.sReclaimableKb * 1024), "Kernel caches the system can free under pressure. Also counted in Available.")
        if (m.memFreeKb >= 0) explain(ex, "Completely free", Fmt.mb(m.memFreeKb * 1024), "RAM holding nothing at all. Low is normal and good on Android: unused RAM is wasted RAM.")
        if (m.kernelKb > 0) explain(ex, "Kernel", Fmt.mb(m.kernelKb * 1024), "Memory the operating system kernel itself needs: tables, stacks and non-reclaimable caches.")
        if (m.swapTotalKb > 0) explain(ex, "Compressed swap (zRAM)", "${Fmt.mb(m.swapUsedKb * 1024)} of ${Fmt.mb(m.swapTotalKb * 1024)}", "Background app memory Android compressed to make room. It lives inside RAM, which is why apps sum to less than you'd expect.")
        explain(ex, "Low-memory threshold", Fmt.mb(m.thresholdBytes), "When Available falls near this, Android starts closing background apps.")
        explain(ex, "Installed vs usable", "${Fmt.size(m.installedBytes)} / ${Fmt.size(m.totalBytes)}", "Some installed RAM is reserved for firmware, the modem and graphics before Android starts, so usable is a little lower." + if (!m.installedIsExact) " Installed size is rounded from usable RAM on this Android version." else "")
        col.addView(ex, k.lp(bottom = 14))
    }

    private fun legendRow(color: Int, label: String, bytes: Long, total: Long, fg: Int = p.text, fg2: Int = p.text3): View = k.hbox().apply {
        setPadding(0, k.dp(5), 0, k.dp(5))
        addView(k.dot(color, 10))
        addView(k.text(label, 14f, fg, lines = 1), k.weightLp())
        addView(k.text(Fmt.mb(bytes), 14f, fg, k.medium))
        addView(k.text(Fmt.pct1(if (total > 0) bytes.toDouble() / total else 0.0), 13f, fg2).apply {
            gravity = Gravity.END; minWidth = k.dp(44)
        })
    }

    private var explainIdx = 0
    private val explainColors = intArrayOf(0xFFEC4899.toInt(), 0xFF10B981.toInt(), 0xFF38BDF8.toInt(), 0xFFF59E0B.toInt(),
        0xFF8B5CF6.toInt(), 0xFFF472B6.toInt(), 0xFF06B6D4.toInt(), 0xFFEF4444.toInt(), 0xFF6366F1.toInt())

    private fun explain(parent: LinearLayout, title: String, value: String, body: String) {
        val box = k.vbox()
        val row = k.hbox()
        row.addView(k.dot(explainColors[explainIdx++ % explainColors.size], 8))
        row.addView(k.text(title, 14.5f, p.text, k.medium), k.weightLp())
        row.addView(k.text(value, 14.5f, p.text, k.medium))
        box.addView(row)
        box.addView(k.text(body, 13f, p.text2), k.lp(top = 3, start = 18))
        parent.addView(box, k.lp(top = 14))
    }

    private fun stateColors(state: String): Pair<Int, Int> = when (state) {
        "Foreground", "Visible" -> p.good to ((p.good and 0x00FFFFFF) or 0x22000000)
        "Cached" -> p.text3 to p.surface2
        "System" -> p.text2 to p.surface2
        else -> p.accent to p.accentSoft
    }

    private fun appRow(a: AppMem, total: Long, compact: Boolean): View {
        val wrap = k.vbox()
        val row = k.hbox()
        row.addView(k.appIcon(AppCatalog.icon(this, a.key), if (compact) 34 else 40))
        val mid = k.vbox()
        mid.addView(k.text(a.label, 15f, p.text, k.medium, lines = 1))
        val meta = k.hbox()
        val (fg, bg) = stateColors(a.state)
        meta.addView(k.chip(a.state, fg, bg))
        val extra = buildList {
            if (a.measuredNow) add("measured now")
            if (a.processCount > 1) add("${a.processCount} processes")
            if (!compact) add(if (a.isSystem) "system" else "user app")
        }.joinToString(" · ")
        if (extra.isNotEmpty()) meta.addView(k.text(extra, 12f, p.text3, lines = 1), k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, start = 8))
        mid.addView(meta, k.lp(top = 4))
        row.addView(mid, k.weightLp())
        val right = k.vbox().apply { gravity = Gravity.END }
        right.addView(k.text(Fmt.mb(a.bytes), 15f, p.text, k.medium).apply { gravity = Gravity.END })
        right.addView(k.text(Fmt.pct1(a.bytes.toDouble() / total) + " of RAM", 12f, p.text3).apply { gravity = Gravity.END })
        row.addView(right, k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, start = 8))
        wrap.addView(row)
        if (!compact) {
            val bar = SegmentBarView(this, 4f)
            val maxBytes = snapshot?.apps?.firstOrNull()?.bytes ?: a.bytes
            // Bar length relative to the largest app, so small apps stay visible.
            bar.set(listOf(Segment(a.label, a.bytes, AppCatalog.colorFor(a.key))), maxBytes.coerceAtLeast(1), p.surface2)
            wrap.addView(bar, k.lp(top = 10, start = 54))
        }
        return wrap
    }

    // ----- Apps tab -----

    private fun appsTab(col: LinearLayout) {
        val s = snapshot
        header(col, "Apps", s?.takeIf { it.appsAvailable }?.let { "Android's last measurement · scanned ${time(it.appsTime)}" } ?: "Memory used by each app") {
            load(forceApps = true)
        }
        if (s == null) return
        if (!s.appsAvailable) { lockedCard(col, s); return }

        col.addView(k.segmented(listOf("All apps", "User", "System"), appFilter) { appFilter = it; render() }, k.lp(bottom = 14))
        val list = when (appFilter) {
            1 -> s.apps.filter { !it.isSystem }
            2 -> s.apps.filter { it.isSystem }
            else -> s.apps
        }
        val sum = s.apps.sumOf { it.bytes }
        val info = k.gradientCard(p.warmGradient)
        val apr = k.hbox().apply { gravity = Gravity.BOTTOM }
        apr.addView(k.text(Fmt.size(sum, prefs.unitGb), 34f, 0xFFFFFFFF.toInt(), k.light))
        apr.addView(k.text("  in ${s.apps.size} running apps", 14f, 0xDDFFFFFF.toInt()).apply { setPadding(0, 0, 0, k.dp(7)) })
        info.addView(k.text(if (s.apps.any { it.isRss }) "MEASURED BY ANDROID · RSS" else "MEASURED BY ANDROID · PSS", 11.5f, 0xCCFFFFFF.toInt(), k.medium).apply { letterSpacing = 0.1f })
        info.addView(apr, k.lp(top = 4))
        info.addView(k.text(
            (if (sum <= s.mem.usedBytes)
                "Running apps account for ${Fmt.size(sum, prefs.unitGb)} of the ${Fmt.size(s.mem.usedBytes, prefs.unitGb)} in use. " +
                    "The rest is the kernel, graphics buffers and native system services. "
            else
                "App figures add up to more than the ${Fmt.size(s.mem.usedBytes, prefs.unitGb)} in use because they include app files held in RAM, " +
                    "which Android counts as reclaimable cache (part of Available), and older readings. ") +
                (if (s.apps.any { it.isRss }) "This Android version only reports RSS, which counts shared libraries in every app, so figures run high. "
                else "PSS splits shared memory fairly between the apps that share it. ") +
                "Android refreshes these readings every few minutes per app, so a value can be up to a few minutes old.",
            13f, 0xEEFFFFFF.toInt()), k.lp(top = 6))
        col.addView(info, k.lp(bottom = 14))

        val card = k.card()
        card.addView(k.cardTitle("${list.size} ${when (appFilter) { 1 -> "user apps"; 2 -> "system apps"; else -> "running apps" }} · highest first", R.drawable.ic_tab_apps, 0xFFEC4899.toInt()))
        if (list.isEmpty()) card.addView(k.text("Nothing in this group is running right now.", 14f, p.text2), k.lp(top = 10))
        list.forEachIndexed { i, a ->
            if (i > 0) card.addView(k.divider().apply { (layoutParams as LinearLayout.LayoutParams).setMargins(k.dp(54), k.dp(12), 0, k.dp(12)) })
            else card.addView(View(this), k.lp(h = k.dp(12)))
            card.addView(appRow(a, s.mem.totalBytes, compact = false))
        }
        col.addView(card)
    }

    private fun lockedCard(col: LinearLayout, s: Snapshot) {
        val c = k.card()
        c.addView(k.hbox().apply {
            addView(k.badge(R.drawable.ic_tab_apps, 0xFFF97316.toInt(), 34))
            addView(k.text("Per-app memory is locked by Android", 17f, p.text, k.medium), k.weightLp())
        })
        c.addView(k.text(
            "Since Android 10, apps can't read how much memory other apps use. RAM Lens never shows guessed numbers, " +
                "so by default it lists only what it can measure exactly. A one-time grant lets it read Android's own per-app memory report " +
                "(the same one developers use). It also unlocks per-app battery use. It stays granted until you uninstall the app.",
            13.5f, p.text2), k.lp(top = 6))

        val dumpOk = Monitor.hasDump(this)
        step(c, 1, "Turn on USB debugging", "Settings > About phone > tap Build number 7 times, then Developer options > USB debugging", dumpOk, null)
        step(c, 2, "Run this once from a computer", "Connect the phone by USB (or Wireless debugging) and run:", dumpOk, null)
        if (!dumpOk) {
            val code = k.text(Permissions.ADB_COMMAND, 12.5f, p.text, android.graphics.Typeface.MONOSPACE).apply {
                background = k.rounded(p.surface2, 12f)
                setPadding(k.dp(12), k.dp(10), k.dp(12), k.dp(10))
                setTextIsSelectable(true)
            }
            c.addView(code, k.lp(top = 8, start = 36))
            c.addView(k.button("Copy command", primary = false) {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("adb", Permissions.ADB_COMMAND))
                Toast.makeText(this, "Command copied", Toast.LENGTH_SHORT).show()
            }, k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, top = 10, start = 36))
        }
        c.addView(k.text("This only lets RAM Lens read Android's diagnostic report on your phone. Nothing is sent anywhere: the app has no internet permission.", 12.5f, p.text3), k.lp(top = 14))
        if (s.access == AppAccess.FAILED) {
            val msg = if (s.accessError?.contains("Permission Denial") == true)
                "Android refused the memory report. Run the command above again, then tap refresh."
            else "Android didn't return a memory report: ${s.accessError ?: "unknown reason"}"
            c.addView(k.text(msg, 12.5f, p.bad), k.lp(top = 10))
        }
        col.addView(c, k.lp(bottom = 14))

        val own = k.card()
        own.addView(k.cardTitle("Measured exactly", R.drawable.ic_tab_memory, 0xFF10B981.toInt()))
        own.addView(View(this), k.lp(h = k.dp(10)))
        own.addView(appRow(s.own, s.mem.totalBytes, compact = false))
        own.addView(k.text("RAM Lens can always measure its own memory directly (PSS, read just now).", 12.5f, p.text3), k.lp(top = 12))
        col.addView(own)
    }

    private fun step(parent: LinearLayout, n: Int, title: String, body: String, done: Boolean, action: (() -> Unit)?) {
        val row = k.hbox().apply { gravity = Gravity.TOP }
        val badge = k.text(if (done) "✓" else "$n", 13f, if (done) 0xFFFFFFFF.toInt() else p.accent, k.medium).apply {
            gravity = Gravity.CENTER
            background = k.rounded(if (done) p.good else p.accentSoft, 13f)
        }
        row.addView(badge, LinearLayout.LayoutParams(k.dp(26), k.dp(26)).apply { marginEnd = k.dp(10) })
        val texts = k.vbox()
        texts.addView(k.text(title, 14.5f, p.text, k.medium))
        texts.addView(k.text(if (done) "Done" else body, 13f, if (done) p.good else p.text2), k.lp(top = 2))
        row.addView(texts, k.weightLp())
        if (!done && action != null) row.addView(k.button("Open", primary = true, onClick = action))
        parent.addView(row, k.lp(top = 16))
    }

    // ----- Insights tab -----

    private fun insightsTab(col: LinearLayout) {
        header(col, "Insights", "How and when you use your phone", if (Permissions.hasUsageAccess(this)) ({ usage = null; loadInsights() }) else null)
        if (!Permissions.hasUsageAccess(this)) {
            val c = k.card()
            c.addView(k.text("See your daily rhythm", 18f, p.text, k.medium))
            c.addView(k.text("Find out which apps you use most, which part of the day you're most active, and which apps cost the most battery. " +
                "RAM Lens reads Android's own usage records when you open this screen. It doesn't keep a history and nothing leaves your phone.", 13.5f, p.text2), k.lp(top = 6))
            c.addView(k.button("Allow usage access") { openUsageAccess() }, k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, top = 14))
            col.addView(c, k.lp(bottom = 14))
            batteryCard(col)
            return
        }
        col.addView(k.segmented(listOf("Today", "Last 7 days"), if (usageDays == 1) 0 else 1) {
            usageDays = if (it == 0) 1 else 7; usage = null; loadInsights()
        }, k.lp(bottom = 14))

        val u = usage
        if (u == null || usageLoading) {
            col.addView(k.card().apply { addView(k.text("Reading usage records…", 14f, p.text2)) }, k.lp(bottom = 14))
            return
        }
        val perDay = if (u.days > 1) u.days else 1
        val active = k.gradientCard(p.insightGradient)
        active.addView(k.text((if (u.days > 1) "Average screen time per day" else "Screen time today").uppercase(), 11.5f, 0xCCFFFFFF.toInt(), k.medium).apply { letterSpacing = 0.1f })
        active.addView(k.text(Fmt.duration(u.totalMs / perDay), 44f, 0xFFFFFFFF.toInt(), k.light), k.lp(top = 4))
        if (u.totalMs > 0) {
            active.addView(k.hbox().apply {
                background = k.rounded(0x26FFFFFF, 12f)
                setPadding(k.dp(10), k.dp(5), k.dp(12), k.dp(5))
                addView(k.dot(0xFFFDE68A.toInt(), 8).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = k.dp(8) })
                addView(k.text("Most active ${Fmt.hourRange(u.peakHour)}", 13f, 0xFFFFFFFF.toInt()))
            }, k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, top = 4))
        }
        val chart = HourChartView(this, p, 0xFFFFFFFF.toInt(), 0x33FFFFFF, 0xCCFFFFFF.toInt())
        chart.set(LongArray(24) { u.hourly[it] / perDay })
        active.addView(chart, k.lp(top = 16))
        active.addView(k.text(daypartSummary(u), 13f, 0xEEFFFFFF.toInt()), k.lp(top = 10))
        col.addView(active, k.lp(bottom = 14))

        val apps = k.card()
        apps.addView(k.cardTitle("Most used apps", R.drawable.ic_tab_insights, 0xFF3B82F6.toInt()))
        if (u.apps.isEmpty()) apps.addView(k.text("No app use recorded yet in this period.", 14f, p.text2), k.lp(top = 10))
        for ((i, a) in u.apps.take(12).withIndex()) {
            if (i > 0) apps.addView(k.divider().apply { (layoutParams as LinearLayout.LayoutParams).setMargins(k.dp(54), k.dp(12), 0, k.dp(12)) })
            else apps.addView(View(this), k.lp(h = k.dp(12)))
            val wrap = k.vbox()
            val row = k.hbox()
            row.addView(k.appIcon(AppCatalog.icon(this, a.pkg), 40))
            val mid = k.vbox()
            mid.addView(k.text(a.label, 15f, p.text, k.medium, lines = 1))
            mid.addView(k.text("Peak ${Fmt.hourRange(a.peakHour)} · ${a.launches} ${if (a.launches == 1) "open" else "opens"}", 12.5f, p.text3, lines = 1), k.lp(top = 2))
            row.addView(mid, k.weightLp())
            row.addView(k.text(Fmt.duration(a.foregroundMs / perDay), 15f, p.text, k.medium), k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, start = 8))
            wrap.addView(row)
            wrap.addView(HeatStripView(this, p, AppCatalog.colorFor(a.pkg)).apply { set(a.hourly) }, k.lp(top = 10, start = 54))
            apps.addView(wrap)
        }
        if (u.apps.isNotEmpty()) apps.addView(k.text("Strips show each app's use across the day, midnight to midnight.", 12f, p.text3), k.lp(top = 14))
        col.addView(apps, k.lp(bottom = 14))

        batteryCard(col)

        col.addView(k.text("Computed on your phone from Android's own records each time you open this screen. RAM Lens stores none of it.", 12f, p.text3).apply {
            gravity = Gravity.CENTER
        }, k.lp(top = 4))
    }

    private fun daypartSummary(u: UsageReport): String {
        if (u.totalMs <= 0) return "No screen time recorded yet."
        val parts = listOf("Night (12–6 AM)" to (0..5), "Morning (6 AM–12)" to (6..11), "Afternoon (12–6 PM)" to (12..17), "Evening (6 PM–12)" to (18..23))
        val totals = parts.map { (n, r) -> n to r.sumOf { u.hourly[it] } }
        val best = totals.maxByOrNull { it.second }!!
        return "You're most active in the ${best.first.substringBefore(" (").lowercase()}: " +
            "${Fmt.pct(best.second.toDouble() / u.totalMs)} of your screen time. " +
            totals.joinToString(" · ") { "${it.first.substringBefore(" (")} ${Fmt.pct(it.second.toDouble() / u.totalMs)}" }
    }

    private fun batteryCard(col: LinearLayout) {
        val c = k.card()
        c.addView(k.cardTitle("Battery", R.drawable.ic_tab_insights, 0xFF10B981.toInt()))
        battery?.let { b ->
            val lvlColor = when { b.percent >= 50 -> 0xFF10B981.toInt(); b.percent >= 20 -> 0xFFF59E0B.toInt(); else -> 0xFFEF4444.toInt() }
            val row = k.hbox()
            row.addView(k.text("${b.percent}%", 36f, lvlColor, k.light))
            val info = k.vbox().apply { setPadding(k.dp(14), 0, 0, 0) }
            info.addView(k.text(if (b.charging) "Charging${b.plugged?.let { " · $it" } ?: ""}" else "On battery", 14f, p.text, k.medium))
            info.addView(k.text(listOfNotNull(b.tempC?.let { String.format(Locale.US, "%.1f °C", it) }, "Health ${b.health.lowercase()}").joinToString(" · "), 12.5f, p.text3))
            row.addView(info)
            c.addView(row, k.lp(top = 8))
            c.addView(SegmentBarView(this, 10f).apply {
                set(listOf(Segment("Battery", b.percent.toLong().coerceAtLeast(0), lvlColor)), 100, k.tint(lvlColor, if (p.dark) 0x33 else 0x22))
            }, k.lp(top = 10))
        }
        val pw = power
        if (pw != null && pw.ok && pw.apps.isNotEmpty()) {
            c.addView(k.text("Estimated use since last full charge${pw.computedDrainMah?.let { " · ${Math.round(it)} mAh total" } ?: ""}", 13f, p.text2), k.lp(top = 12))
            val max = pw.apps.first().mah
            for (a in pw.apps.take(10)) {
                val row = k.hbox()
                row.addView(k.appIcon(if (a.key.startsWith("uid:")) null else AppCatalog.icon(this, a.key), 32))
                val mid = k.vbox()
                mid.addView(k.text(a.label, 14.5f, p.text, k.medium, lines = 1))
                mid.addView(SegmentBarView(this, 4f).apply {
                    set(listOf(Segment(a.label, Math.round(a.mah * 1000), AppCatalog.colorFor(a.key))), Math.round(max * 1000).coerceAtLeast(1), p.surface2)
                }, k.lp(top = 6))
                row.addView(mid, k.weightLp())
                val right = k.vbox().apply { gravity = Gravity.END }
                right.addView(k.text(Fmt.pct1(a.share), 14.5f, p.text, k.medium).apply { gravity = Gravity.END })
                right.addView(k.text(String.format(Locale.US, "%.0f mAh", a.mah), 12f, p.text3).apply { gravity = Gravity.END })
                row.addView(right, k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, start = 10))
                c.addView(row, k.lp(top = 14))
            }
            c.addView(k.text("Android's own power model estimate (dumpsys batterystats). It's an estimate by design, not a meter reading.", 12f, p.text3), k.lp(top = 14))
        } else {
            val why = when {
                pw == null && !Permissions.hasUsageAccess(this) -> "Per-app battery use needs the same one-time computer step as per-app memory (see the Apps tab)."
                pw?.reason == "dump" -> "Android keeps per-app battery use private. The same one-time computer step that unlocks per-app memory (Apps tab) lets RAM Lens show Android's own estimate here."
                pw?.reason != null -> pw.reason
                else -> "Loading…"
            }
            c.addView(k.text(why ?: "", 13f, p.text2), k.lp(top = 12))
            c.addView(k.button("Open Android battery usage", primary = false) {
                tryStart(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
            }, k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, top = 12))
        }
        col.addView(c, k.lp(bottom = 14))
    }

    // ----- Settings tab -----

    private fun settingsTab(col: LinearLayout) {
        header(col, "Settings", null, null)

        val n = section(col, "Notification")
        toggle(n, "Persistent RAM notification", "Live memory bar in your notification shade", prefs.notificationEnabled) {
            prefs.notificationEnabled = it; MonitorService.sync(this); render()
        }
        choice(n, "Refresh every", "${prefs.intervalSec} seconds", Prefs.INTERVALS.map { "$it seconds" }, Prefs.INTERVALS.indexOf(prefs.intervalSec)) {
            prefs.intervalSec = Prefs.INTERVALS[it]
        }
        choice(n, "Layout", if (prefs.detailedLayout) "Detailed · bar, summary and top apps" else "Compact · bar and summary", listOf("Compact", "Detailed"), if (prefs.detailedLayout) 1 else 0) {
            prefs.detailedLayout = it == 1
        }
        choice(n, "Show sizes in", if (prefs.unitGb) "Gigabytes (GB)" else "Megabytes (MB)", listOf("Gigabytes (GB)", "Megabytes (MB)"), if (prefs.unitGb) 0 else 1) {
            prefs.unitGb = it == 0
        }
        toggle(n, "Show app names", "List the top apps under the bar", prefs.showAppNames) { prefs.showAppNames = it; MonitorService.sync(this) }
        toggle(n, "Show available RAM", "Include free memory in the summary", prefs.showAvailable) { prefs.showAvailable = it; MonitorService.sync(this) }
        toggle(n, "Percentage in status bar", "Show usage as digits instead of the chip icon", prefs.statusPercent) { prefs.statusPercent = it; MonitorService.sync(this) }
        choice(n, "Priority", listOf("Minimal · collapsed at the bottom", "Silent · normal position", "Standard · higher in the list")[prefs.priority],
            listOf("Minimal", "Silent", "Standard"), prefs.priority) { prefs.priority = it }
        choice(n, "On the lock screen", listOf("Show everything", "Hide details", "Hide completely")[prefs.lockVisibility],
            listOf("Show everything", "Hide details", "Hide completely"), prefs.lockVisibility) { prefs.lockVisibility = it }
        n.addView(k.text("Android may delay background updates to save battery. Refreshes pause while the screen is off.", 12f, p.text3), k.lp(top = 10))

        val a = section(col, "Appearance")
        choice(a, "Theme", listOf("Follow system", "Light", "Dark")[prefs.theme], listOf("Follow system", "Light", "Dark"), prefs.theme) {
            prefs.theme = it; recreate()
        }

        val acc = section(col, "Access")
        val batt = Permissions.ignoringBatteryOptimizations(this)
        row(acc, "Battery optimisation", if (batt) "Unrestricted · notification stays reliable" else "Optimised · Android may pause the monitor. Tap to allow unrestricted.", null) {
            tryStart(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        row(acc, "Notifications", if (Permissions.canNotify(this)) "Allowed" else "Blocked · tap to allow", null) { openNotificationSettings() }
        row(acc, "Usage access", if (Permissions.hasUsageAccess(this)) "Allowed · insights and per-app data" else "Not allowed · needed for insights", null) { openUsageAccess() }
        row(acc, "Per-app memory & battery report", if (Monitor.hasDump(this)) "Granted over ADB" else "Not granted · see the Apps tab", null) { selectTab(1) }

        val pr = section(col, "Privacy")
        pr.addView(k.text(
            "RAM Lens works entirely on your phone.\n\n" +
                "•  It has no internet permission, so it physically cannot send data anywhere.\n" +
                "•  No accounts, analytics, tracking, ads or cloud services.\n" +
                "•  No access to contacts, location, microphone, camera or your files.\n" +
                "•  Memory figures are read live from Android and never saved.\n" +
                "•  Usage and battery insights are computed from Android's own records only when you open them. RAM Lens keeps no history.\n" +
                "•  The only things stored are the settings on this screen.",
            13.5f, p.text2), k.lp(top = 6))

        val ab = section(col, "About")
        ab.addView(k.text("RAM Lens ${BuildConfig.VERSION_NAME}", 14.5f, p.text, k.medium), k.lp(top = 6))
        ab.addView(k.text("Device memory: ActivityManager.MemoryInfo and /proc/meminfo. Per-app memory: Android's own process report (PSS), only when granted. Screen time: UsageStatsManager events.", 12.5f, p.text3), k.lp(top = 4))
    }

    private fun section(col: LinearLayout, title: String): LinearLayout {
        val (icon, color) = when (title) {
            "Notification" -> R.drawable.ic_stat_ram to 0xFF6366F1.toInt()
            "Appearance" -> R.drawable.ic_tab_settings to 0xFFEC4899.toInt()
            "Access" -> R.drawable.ic_tab_apps to 0xFFF59E0B.toInt()
            "Privacy" -> R.drawable.ic_tab_memory to 0xFF10B981.toInt()
            else -> R.drawable.ic_tab_insights to 0xFF06B6D4.toInt()
        }
        col.addView(k.hbox().apply {
            addView(k.badge(icon, color, 26))
            addView(k.text(title, 15f, p.text, k.medium))
        }, k.lp(top = 6, bottom = 10, start = 2))
        val c = k.card().apply { setPadding(k.dp(18), k.dp(6), k.dp(18), k.dp(14)) }
        col.addView(c, k.lp(bottom = 18))
        return c
    }

    private fun row(parent: LinearLayout, title: String, sub: String?, trailing: View?, onClick: (() -> Unit)?) {
        val r = k.hbox().apply {
            setPadding(0, k.dp(12), 0, k.dp(4))
            if (onClick != null) { isClickable = true; setOnClickListener { onClick() } }
        }
        val t = k.vbox()
        t.addView(k.text(title, 15f, p.text, k.medium))
        if (sub != null) t.addView(k.text(sub, 13f, p.text2), k.lp(top = 2))
        r.addView(t, k.weightLp())
        if (trailing != null) r.addView(trailing, k.lp(LinearLayout.LayoutParams.WRAP_CONTENT, start = 12))
        parent.addView(r)
    }

    private fun toggle(parent: LinearLayout, title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
        val sw = k.switch(value, onChange)
        row(parent, title, sub, sw) { sw.toggle() }
    }

    private fun choice(parent: LinearLayout, title: String, current: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
        row(parent, title, current, k.text("›", 22f, p.text3)) {
            val theme = if (p.dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
            AlertDialog.Builder(this, theme)
                .setTitle(title)
                .setSingleChoiceItems(options.toTypedArray(), selected) { d, which ->
                    d.dismiss()
                    onPick(which)
                    MonitorService.sync(this)
                    render()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    // ---------- system screens ----------

    private fun openUsageAccess() {
        val i = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        if (Build.VERSION.SDK_INT >= 29) i.data = Uri.parse("package:$packageName")
        if (!tryStart(i)) tryStart(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    private fun openNotificationSettings() {
        tryStart(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    private fun tryStart(i: Intent): Boolean = try {
        startActivity(i); true
    } catch (e: Exception) {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))); true
        } catch (_: Exception) { false }
    }
}
