package com.khaled.onelauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Path
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.text.TextUtils
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

data class AppInfo(val label: String, val pkg: String, val cls: String, val icon: Drawable)

/** Superellipse ("squircle") like One UI icons. */
fun squirclePath(w: Float, h: Float): Path {
    val p = Path()
    val n = 4.6
    val steps = 72
    for (i in 0 until steps) {
        val t = 2 * Math.PI * i / steps
        val c = Math.cos(t)
        val sn = Math.sin(t)
        val x = Math.signum(c) * Math.pow(Math.abs(c), 2.0 / n)
        val y = Math.signum(sn) * Math.pow(Math.abs(sn), 2.0 / n)
        val px = (w / 2 * (1 + x)).toFloat()
        val py = (h / 2 * (1 + y)).toFloat()
        if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
    }
    p.close()
    return p
}

/** One app cell: squircle icon with a soft raised shadow, label below. */
fun makeItem(ctx: Context, showLabel: Boolean): LinearLayout {
    val d = ctx.resources.displayMetrics.density
    val box = LinearLayout(ctx)
    box.orientation = LinearLayout.VERTICAL
    box.gravity = Gravity.CENTER_HORIZONTAL
    box.setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
    box.clipChildren = false
    box.clipToPadding = false

    val size = (54 * d).toInt()
    val img = ImageView(ctx)
    img.layoutParams = LinearLayout.LayoutParams(size, size)
    img.outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setConvexPath(squirclePath(view.width.toFloat(), view.height.toFloat()))
        }
    }
    img.clipToOutline = true
    img.elevation = 3 * d
    box.addView(img)

    val tv = TextView(ctx)
    tv.setTextColor(Color.WHITE)
    tv.textSize = 12f
    tv.maxLines = 1
    tv.ellipsize = TextUtils.TruncateAt.END
    tv.gravity = Gravity.CENTER
    tv.setShadowLayer(3f, 0f, 1f, 0x99000000.toInt())
    val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    lp.topMargin = (4 * d).toInt()
    tv.layoutParams = lp
    tv.visibility = if (showLabel) View.VISIBLE else View.GONE
    box.addView(tv)
    return box
}

/**
 * Home-screen-only launcher (no app drawer), like One UI "Home screen only":
 * every app lives on a paged 5x6 home grid, plus a dock at the bottom.
 */
class MainActivity : Activity() {

    private var apps: List<AppInfo> = emptyList()
    private var lastCount = -1
    private var pageCount = 1
    private var curPage = 0

    private lateinit var home: LinearLayout
    private lateinit var pager: HorizontalScrollView
    private lateinit var pagesBox: LinearLayout
    private lateinit var dots: LinearLayout
    private lateinit var dock: LinearLayout

    private val detector by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dy = e2.y - e1.y
                if (dy > dp(80) && vy > 600 && Math.abs(vy) > Math.abs(vx)) {
                    val w = resources.displayMetrics.widthPixels
                    expandPanel(e1.x > w * 0.7f)
                    return true
                }
                return false
            }
        })
    }

    private fun expandPanel(quickSettings: Boolean) {
        try {
            val sb = getSystemService("statusbar")
            val m = Class.forName("android.app.StatusBarManager")
                .getMethod(if (quickSettings) "expandSettingsPanel" else "expandNotificationsPanel")
            m.invoke(sb)
        } catch (e: Exception) {
            Toast.makeText(this, "غير مدعوم في هذا الجوال", Toast.LENGTH_SHORT).show()
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        detector.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = radius.toFloat()
        return g
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        buildUi()
        refreshApps(true)
    }

    private fun buildUi() {
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

        home = LinearLayout(this)
        home.orientation = LinearLayout.VERTICAL

        pagesBox = LinearLayout(this)
        pagesBox.orientation = LinearLayout.HORIZONTAL
        pagesBox.clipChildren = false
        pager = HorizontalScrollView(this)
        pager.layoutDirection = View.LAYOUT_DIRECTION_LTR
        pager.isHorizontalScrollBarEnabled = false
        pager.overScrollMode = View.OVER_SCROLL_NEVER
        pager.addView(pagesBox, ViewGroup.LayoutParams(wrap, match))
        pager.setOnTouchListener { _, ev ->
            if (ev.action == MotionEvent.ACTION_UP || ev.action == MotionEvent.ACTION_CANCEL) {
                val w = resources.displayMetrics.widthPixels
                val delta = pager.scrollX - curPage * w
                var page = curPage
                if (delta > w * 0.15f) page++ else if (delta < -w * 0.15f) page--
                page = page.coerceIn(0, pageCount - 1)
                curPage = page
                pager.smoothScrollTo(page * w, 0)
                updateDots()
                true
            } else {
                false
            }
        }
        val pagerLp = LinearLayout.LayoutParams(match, 0, 1f)
        pagerLp.topMargin = dp(12)
        home.addView(pager, pagerLp)

        dots = LinearLayout(this)
        dots.gravity = Gravity.CENTER
        home.addView(dots, LinearLayout.LayoutParams(match, dp(24)))

        dock = LinearLayout(this)
        dock.orientation = LinearLayout.HORIZONTAL
        dock.gravity = Gravity.CENTER
        dock.background = rounded(0x33FFFFFF, dp(28))
        dock.setPadding(dp(8), dp(6), dp(8), dp(6))
        val dockLp = LinearLayout.LayoutParams(match, wrap)
        dockLp.setMargins(dp(12), dp(4), dp(12), dp(12))
        home.addView(dock, dockLp)

        val root = FrameLayout(this)
        root.addView(home, FrameLayout.LayoutParams(match, match))
        root.setOnApplyWindowInsetsListener { _, ins ->
            home.setPadding(0, ins.systemWindowInsetTop, 0, ins.systemWindowInsetBottom)
            ins
        }
        setContentView(root)
    }

    // ---- Data ----

    private fun refreshApps(force: Boolean) {
        val pm = packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val res = pm.queryIntentActivities(main, 0)
        if (!force && res.size == lastCount) return
        lastCount = res.size
        apps = res
            .filter { it.activityInfo.packageName != packageName }
            .map {
                AppInfo(
                    it.loadLabel(pm).toString(),
                    it.activityInfo.packageName,
                    it.activityInfo.name,
                    it.loadIcon(pm)
                )
            }
            .sortedBy { it.label.lowercase() }
        val dockList = dockApps()
        buildDock(dockList)
        buildPages(apps.filter { a -> dockList.none { it.pkg == a.pkg } })
    }

    private fun dockApps(): List<AppInfo> {
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_VIEW, Uri.parse("sms:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://")),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        )
        return intents.mapNotNull { i ->
            val p = packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
            apps.firstOrNull { it.pkg == p }
        }.distinctBy { it.pkg }
    }

    private fun bindItem(item: LinearLayout, app: AppInfo) {
        (item.getChildAt(0) as ImageView).setImageDrawable(app.icon)
        (item.getChildAt(1) as TextView).text = app.label
        item.setOnClickListener { launch(app) }
        item.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                else -> {}
            }
            false
        }
        item.setOnLongClickListener {
            appMenu(app)
            true
        }
    }

    private fun buildDock(list: List<AppInfo>) {
        dock.removeAllViews()
        for (app in list) {
            val item = makeItem(this, false)
            bindItem(item, app)
            dock.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun buildPages(list: List<AppInfo>) {
        val w = resources.displayMetrics.widthPixels
        val cols = 5
        val rows = 6
        val per = cols * rows
        pageCount = maxOf(1, (list.size + per - 1) / per)
        curPage = curPage.coerceIn(0, pageCount - 1)
        pagesBox.removeAllViews()
        for (p in 0 until pageCount) {
            val g = GridLayout(this)
            g.columnCount = cols
            g.rowCount = rows
            g.setPadding(dp(8), 0, dp(8), 0)
            g.clipChildren = false
            g.clipToPadding = false
            list.drop(p * per).take(per).forEachIndexed { i, app ->
                val item = makeItem(this, true)
                bindItem(item, app)
                val lp = GridLayout.LayoutParams(
                    GridLayout.spec(i / cols, 1f),
                    GridLayout.spec(i % cols, 1f)
                )
                lp.width = 0
                lp.height = 0
                g.addView(item, lp)
            }
            pagesBox.addView(g, LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        pager.post { pager.scrollTo(curPage * w, 0) }
        updateDots()
    }

    private fun updateDots() {
        dots.removeAllViews()
        if (pageCount < 2) return
        for (i in 0 until pageCount) {
            val d = View(this)
            d.background = rounded(if (i == curPage) Color.WHITE else 0x55FFFFFF, dp(4))
            val lp = LinearLayout.LayoutParams(dp(7), dp(7))
            lp.setMargins(dp(4), 0, dp(4), 0)
            dots.addView(d, lp)
        }
    }

    // ---- Actions ----

    private fun launch(app: AppInfo) {
        try {
            val i = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(app.pkg, app.cls)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(this, "تعذّر فتح التطبيق", Toast.LENGTH_SHORT).show()
        }
    }

    private fun appMenu(app: AppInfo) {
        val items = arrayOf("معلومات التطبيق", "إلغاء التثبيت")
        AlertDialog.Builder(this).setTitle(app.label).setItems(items) { _, which ->
            when (which) {
                0 -> startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))
                )
                1 -> startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}")))
                else -> {}
            }
        }.show()
    }

    // ---- Lifecycle ----

    override fun onResume() {
        super.onResume()
        refreshApps(false)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // Home button: go back to the first page
        curPage = 0
        pager.smoothScrollTo(0, 0)
        updateDots()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // launcher: never leave home
    }
}
