package com.khaled.onelauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast

data class AppInfo(val label: String, val pkg: String, val cls: String, val icon: Drawable) {
    val key: String get() = "$pkg/$cls"
}

/** One app cell: rounded-square icon on top, label below. */
fun makeItem(ctx: Context, showLabel: Boolean): LinearLayout {
    val d = ctx.resources.displayMetrics.density
    val box = LinearLayout(ctx)
    box.orientation = LinearLayout.VERTICAL
    box.gravity = Gravity.CENTER_HORIZONTAL
    box.setPadding(0, (8 * d).toInt(), 0, (8 * d).toInt())

    val size = (56 * d).toInt()
    val img = ImageView(ctx)
    img.layoutParams = LinearLayout.LayoutParams(size, size)
    img.outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, view.width * 0.30f)
        }
    }
    img.clipToOutline = true
    box.addView(img)

    val tv = TextView(ctx)
    tv.setTextColor(Color.WHITE)
    tv.textSize = 11f
    tv.maxLines = 1
    tv.ellipsize = TextUtils.TruncateAt.END
    tv.gravity = Gravity.CENTER
    tv.setShadowLayer(3f, 0f, 1f, 0x99000000.toInt())
    val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    lp.topMargin = (5 * d).toInt()
    tv.layoutParams = lp
    tv.visibility = if (showLabel) View.VISIBLE else View.GONE
    box.addView(tv)
    return box
}

class AppAdapter(private val ctx: Context) : BaseAdapter() {
    var items: List<AppInfo> = emptyList()

    override fun getCount(): Int = items.size
    override fun getItem(position: Int): Any = items[position]
    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val v = (convertView as? LinearLayout) ?: makeItem(ctx, true)
        val app = items[position]
        (v.getChildAt(0) as ImageView).setImageDrawable(app.icon)
        (v.getChildAt(1) as TextView).text = app.label
        return v
    }
}

class MainActivity : Activity() {

    private var apps: List<AppInfo> = emptyList()
    private var lastCount = -1
    private var drawerOpen = false

    private lateinit var root: FrameLayout
    private lateinit var home: LinearLayout
    private lateinit var homeGrid: GridView
    private lateinit var dock: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var drawerGrid: GridView
    private lateinit var search: EditText
    private lateinit var homeAdapter: AppAdapter
    private lateinit var drawerAdapter: AppAdapter

    private val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }

    private val detector by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dy = e2.y - e1.y
                val vertical = Math.abs(vy) > Math.abs(vx)
                if (!drawerOpen && vertical && dy < -dp(80) && vy < -600) {
                    openDrawer()
                    return true
                }
                if (drawerOpen && vertical && dy > dp(80) && vy > 600 && !drawerGrid.canScrollVertically(-1)) {
                    closeDrawer()
                    return true
                }
                return false
            }
        })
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

        // ---- Home ----
        home = LinearLayout(this)
        home.orientation = LinearLayout.VERTICAL

        val clock = TextClock(this)
        clock.format12Hour = "h:mm"
        clock.format24Hour = "HH:mm"
        clock.textSize = 64f
        clock.setTextColor(Color.WHITE)
        clock.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        clock.gravity = Gravity.CENTER_HORIZONTAL
        val clockLp = LinearLayout.LayoutParams(match, wrap)
        clockLp.topMargin = dp(40)
        home.addView(clock, clockLp)

        val date = TextClock(this)
        date.format12Hour = "EEEE, d MMMM"
        date.format24Hour = "EEEE, d MMMM"
        date.textSize = 16f
        date.setTextColor(0xCCFFFFFF.toInt())
        date.gravity = Gravity.CENTER_HORIZONTAL
        home.addView(date, LinearLayout.LayoutParams(match, wrap))

        homeAdapter = AppAdapter(this)
        homeGrid = GridView(this)
        homeGrid.numColumns = 5
        homeGrid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        homeGrid.verticalSpacing = dp(4)
        homeGrid.setSelector(android.R.color.transparent)
        homeGrid.setPadding(dp(8), dp(16), dp(8), 0)
        homeGrid.clipToPadding = false
        homeGrid.overScrollMode = View.OVER_SCROLL_NEVER
        homeGrid.adapter = homeAdapter
        homeGrid.setOnItemClickListener { _, _, p, _ -> launch(homeAdapter.items[p]) }
        homeGrid.setOnItemLongClickListener { _, _, p, _ ->
            homeMenu(homeAdapter.items[p])
            true
        }
        home.addView(homeGrid, LinearLayout.LayoutParams(match, 0, 1f))

        dock = LinearLayout(this)
        dock.orientation = LinearLayout.HORIZONTAL
        dock.gravity = Gravity.CENTER
        dock.background = rounded(0x33FFFFFF, dp(28))
        dock.setPadding(dp(8), dp(6), dp(8), dp(6))
        val dockLp = LinearLayout.LayoutParams(match, wrap)
        dockLp.setMargins(dp(12), dp(8), dp(12), dp(12))
        home.addView(dock, dockLp)

        // ---- Drawer ----
        drawer = LinearLayout(this)
        drawer.orientation = LinearLayout.VERTICAL
        drawer.setBackgroundColor(0xEE0F1216.toInt())
        drawer.visibility = View.GONE

        search = EditText(this)
        search.hint = "ابحث عن تطبيق"
        search.setHintTextColor(0x99FFFFFF.toInt())
        search.setTextColor(Color.WHITE)
        search.textSize = 16f
        search.isSingleLine = true
        search.background = rounded(0x26FFFFFF, dp(24))
        search.setPadding(dp(20), dp(12), dp(20), dp(12))
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filterDrawer(s?.toString() ?: "")
            }
        })
        val searchLp = LinearLayout.LayoutParams(match, wrap)
        searchLp.bottomMargin = dp(8)
        drawer.addView(search, searchLp)

        drawerAdapter = AppAdapter(this)
        drawerGrid = GridView(this)
        drawerGrid.numColumns = 4
        drawerGrid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        drawerGrid.verticalSpacing = dp(8)
        drawerGrid.setSelector(android.R.color.transparent)
        drawerGrid.adapter = drawerAdapter
        drawerGrid.setOnItemClickListener { _, _, p, _ -> launch(drawerAdapter.items[p]) }
        drawerGrid.setOnItemLongClickListener { _, _, p, _ ->
            drawerMenu(drawerAdapter.items[p])
            true
        }
        drawer.addView(drawerGrid, LinearLayout.LayoutParams(match, 0, 1f))

        root = FrameLayout(this)
        root.addView(home, FrameLayout.LayoutParams(match, match))
        root.addView(drawer, FrameLayout.LayoutParams(match, match))
        root.setOnApplyWindowInsetsListener { _, ins ->
            val t = ins.systemWindowInsetTop
            val b = ins.systemWindowInsetBottom
            home.setPadding(0, t, 0, b)
            drawer.setPadding(dp(16), t + dp(12), dp(16), b)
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

        if (!prefs.contains("pinned")) {
            savePinned(apps.take(15).map { it.key })
        }
        updateHome()
        filterDrawer(search.text?.toString() ?: "")
        buildDock()
    }

    private fun pinned(): List<String> =
        (prefs.getString("pinned", "") ?: "").split("\n").filter { it.isNotBlank() }

    private fun savePinned(list: List<String>) {
        prefs.edit().putString("pinned", list.joinToString("\n")).apply()
    }

    private fun updateHome() {
        homeAdapter.items = pinned().mapNotNull { k -> apps.firstOrNull { it.key == k } }
        homeAdapter.notifyDataSetChanged()
    }

    private fun filterDrawer(q: String) {
        drawerAdapter.items = if (q.isBlank()) apps else apps.filter { it.label.contains(q.trim(), true) }
        drawerAdapter.notifyDataSetChanged()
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

    private fun buildDock() {
        dock.removeAllViews()
        for (app in dockApps()) {
            val item = makeItem(this, false)
            (item.getChildAt(0) as ImageView).setImageDrawable(app.icon)
            item.setOnClickListener { launch(app) }
            dock.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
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
            if (drawerOpen) closeDrawer()
        } catch (e: Exception) {
            Toast.makeText(this, "تعذّر فتح التطبيق", Toast.LENGTH_SHORT).show()
        }
    }

    private fun appInfoIntent(app: AppInfo) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))

    private fun drawerMenu(app: AppInfo) {
        val items = arrayOf("إضافة للشاشة الرئيسية", "معلومات التطبيق", "إلغاء التثبيت")
        AlertDialog.Builder(this).setTitle(app.label).setItems(items) { _, which ->
            when (which) {
                0 -> {
                    val l = pinned().toMutableList()
                    if (!l.contains(app.key)) {
                        l.add(app.key)
                        savePinned(l)
                        updateHome()
                    }
                    Toast.makeText(this, "تمت الإضافة", Toast.LENGTH_SHORT).show()
                }
                1 -> startActivity(appInfoIntent(app))
                2 -> startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}")))
                else -> {}
            }
        }.show()
    }

    private fun homeMenu(app: AppInfo) {
        val items = arrayOf("إزالة من الشاشة الرئيسية", "معلومات التطبيق")
        AlertDialog.Builder(this).setTitle(app.label).setItems(items) { _, which ->
            when (which) {
                0 -> {
                    savePinned(pinned().filter { it != app.key })
                    updateHome()
                }
                1 -> startActivity(appInfoIntent(app))
                else -> {}
            }
        }.show()
    }

    // ---- Drawer open/close ----

    private fun openDrawer() {
        if (drawerOpen) return
        drawerOpen = true
        search.setText("")
        search.clearFocus()
        drawerGrid.setSelection(0)
        drawer.visibility = View.VISIBLE
        drawer.translationY = root.height.toFloat()
        drawer.animate().translationY(0f).setDuration(220).start()
    }

    private fun closeDrawer() {
        if (!drawerOpen) return
        drawerOpen = false
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(search.windowToken, 0)
        drawer.animate()
            .translationY(root.height.toFloat())
            .setDuration(200)
            .withEndAction { if (!drawerOpen) drawer.visibility = View.GONE }
            .start()
    }

    // ---- Lifecycle ----

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        detector.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        refreshApps(false)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        closeDrawer()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (drawerOpen) closeDrawer()
        // launcher: never leave home
    }
}
