package com.khaled.onelauncher

import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.PowerManager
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
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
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
    box.setPadding(0, (4 * d).toInt(), 0, (4 * d).toInt())
    box.clipChildren = false
    box.clipToPadding = false

    val size = (60 * d).toInt()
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
    lp.topMargin = (6 * d).toInt()
    tv.layoutParams = lp
    tv.visibility = if (showLabel) View.VISIBLE else View.GONE
    box.addView(tv)
    return box
}

/** Line icons drawn with Canvas primitives (no image assets needed). */
fun drawIcon(c: Canvas, kind: String, cx: Float, cy: Float, s: Float, color: Int) {
    val st = Paint(Paint.ANTI_ALIAS_FLAG)
    st.style = Paint.Style.STROKE
    st.strokeCap = Paint.Cap.ROUND
    st.strokeJoin = Paint.Join.ROUND
    st.strokeWidth = s * 0.085f
    st.color = color
    val fl = Paint(Paint.ANTI_ALIAS_FLAG)
    fl.style = Paint.Style.FILL
    fl.color = color
    fun x(v: Float): Float = cx + (v - 0.5f) * s
    fun y(v: Float): Float = cy + (v - 0.5f) * s
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = c.drawLine(x(x1), y(y1), x(x2), y(y2), st)
    fun poly(pts: FloatArray, close: Boolean, paint: Paint) {
        val p = Path()
        p.moveTo(x(pts[0]), y(pts[1]))
        var i = 2
        while (i < pts.size) {
            p.lineTo(x(pts[i]), y(pts[i + 1]))
            i += 2
        }
        if (close) p.close()
        c.drawPath(p, paint)
    }
    when (kind) {
        "wifi" -> {
            val oy = y(0.82f)
            c.drawCircle(x(0.5f), oy, s * 0.05f, fl)
            for (r in floatArrayOf(0.2f, 0.36f, 0.52f)) {
                val rr = r * s
                c.drawArc(RectF(x(0.5f) - rr, oy - rr, x(0.5f) + rr, oy + rr), 225f, 90f, false, st)
            }
        }
        "bt" -> poly(floatArrayOf(0.3f, 0.34f, 0.7f, 0.68f, 0.5f, 0.88f, 0.5f, 0.12f, 0.7f, 0.32f, 0.3f, 0.66f), false, st)
        "rotate" -> {
            val r = s * 0.3f
            val rect = RectF(cx - r, cy - r, cx + r, cy + r)
            c.drawArc(rect, 200f, 130f, false, st)
            c.drawArc(rect, 20f, 130f, false, st)
            for (deg in floatArrayOf(330f, 150f)) {
                val a = Math.toRadians(deg.toDouble())
                val px = (cx + r * Math.cos(a)).toFloat()
                val py = (cy + r * Math.sin(a)).toFloat()
                val tx = (-Math.sin(a)).toFloat()
                val ty = Math.cos(a).toFloat()
                val nx = Math.cos(a).toFloat()
                val ny = Math.sin(a).toFloat()
                val h = s * 0.14f
                c.drawLine(px, py, px - tx * h + nx * h * 0.8f, py - ty * h + ny * h * 0.8f, st)
                c.drawLine(px, py, px - tx * h - nx * h * 0.8f, py - ty * h - ny * h * 0.8f, st)
            }
        }
        "plane" -> {
            c.save()
            c.rotate(45f, cx, cy)
            poly(
                floatArrayOf(
                    0.5f, 0.08f, 0.56f, 0.2f, 0.56f, 0.42f, 0.92f, 0.64f, 0.92f, 0.72f, 0.56f, 0.6f,
                    0.56f, 0.78f, 0.68f, 0.88f, 0.68f, 0.92f, 0.5f, 0.87f, 0.32f, 0.92f, 0.32f, 0.88f,
                    0.44f, 0.78f, 0.44f, 0.6f, 0.08f, 0.72f, 0.08f, 0.64f, 0.44f, 0.42f, 0.44f, 0.2f
                ), true, fl
            )
            c.restore()
        }
        "torch" -> {
            poly(floatArrayOf(0.36f, 0.1f, 0.64f, 0.1f, 0.64f, 0.3f, 0.56f, 0.4f, 0.56f, 0.9f, 0.44f, 0.9f, 0.44f, 0.4f, 0.36f, 0.3f), true, st)
            c.drawCircle(x(0.5f), y(0.55f), s * 0.04f, fl)
        }
        "data" -> {
            line(0.36f, 0.2f, 0.36f, 0.8f)
            line(0.36f, 0.8f, 0.26f, 0.68f)
            line(0.36f, 0.8f, 0.46f, 0.68f)
            line(0.64f, 0.8f, 0.64f, 0.2f)
            line(0.64f, 0.2f, 0.54f, 0.32f)
            line(0.64f, 0.2f, 0.74f, 0.32f)
        }
        "battery" -> {
            c.drawRoundRect(RectF(x(0.3f), y(0.18f), x(0.7f), y(0.9f)), s * 0.08f, s * 0.08f, st)
            line(0.42f, 0.1f, 0.58f, 0.1f)
            line(0.5f, 0.42f, 0.5f, 0.66f)
            line(0.38f, 0.54f, 0.62f, 0.54f)
        }
        "pin" -> {
            val p = Path()
            p.fillType = Path.FillType.EVEN_ODD
            p.moveTo(x(0.5f), y(0.92f))
            p.lineTo(x(0.25f), y(0.37f))
            p.arcTo(RectF(x(0.25f), y(0.12f), x(0.75f), y(0.62f)), 180f, 180f)
            p.lineTo(x(0.5f), y(0.92f))
            p.close()
            p.addCircle(x(0.5f), y(0.37f), s * 0.1f, Path.Direction.CW)
            c.drawPath(p, fl)
        }
        "speaker" -> {
            poly(floatArrayOf(0.14f, 0.4f, 0.3f, 0.4f, 0.48f, 0.24f, 0.48f, 0.76f, 0.3f, 0.6f, 0.14f, 0.6f), true, fl)
            for (r in floatArrayOf(0.18f, 0.32f)) {
                val rr = r * s
                c.drawArc(RectF(x(0.48f) - rr, cy - rr, x(0.48f) + rr, cy + rr), -45f, 90f, false, st)
            }
        }
        "screen" -> {
            c.drawRoundRect(RectF(x(0.28f), y(0.14f), x(0.72f), y(0.86f)), s * 0.09f, s * 0.09f, st)
            line(0.44f, 0.76f, 0.56f, 0.76f)
        }
        "sun" -> {
            c.drawCircle(cx, cy, s * 0.17f, st)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val r1 = s * 0.28f
                val r2 = s * 0.4f
                c.drawLine(
                    (cx + r1 * Math.cos(a)).toFloat(), (cy + r1 * Math.sin(a)).toFloat(),
                    (cx + r2 * Math.cos(a)).toFloat(), (cy + r2 * Math.sin(a)).toFloat(), st
                )
            }
        }
        "moon" -> {
            val m = Path()
            m.addCircle(cx, cy, s * 0.34f, Path.Direction.CW)
            val cut = Path()
            cut.addCircle(cx + s * 0.17f, cy - s * 0.1f, s * 0.3f, Path.Direction.CW)
            m.op(cut, Path.Op.DIFFERENCE)
            c.drawPath(m, fl)
        }
        "gear" -> {
            c.drawCircle(cx, cy, s * 0.13f, st)
            c.drawCircle(cx, cy, s * 0.27f, st)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val r1 = s * 0.27f
                val r2 = s * 0.4f
                c.drawLine(
                    (cx + r1 * Math.cos(a)).toFloat(), (cy + r1 * Math.sin(a)).toFloat(),
                    (cx + r2 * Math.cos(a)).toFloat(), (cy + r2 * Math.sin(a)).toFloat(), st
                )
            }
        }
        else -> c.drawCircle(cx, cy, s * 0.2f, st)
    }
}

class IconView(ctx: Context, private val kind: String) : View(ctx) {
    var color: Int = Color.WHITE
    override fun onDraw(canvas: Canvas) {
        drawIcon(canvas, kind, width / 2f, height / 2f, minOf(width, height) * 0.5f, color)
    }
}

/** One UI style slider: wide rounded track, white fill, icon inside. */
class PillSlider(ctx: Context, private val kind: String, private val cb: (Float, Int) -> Unit) : View(ctx) {
    var value: Float = 0.5f
        set(v) {
            field = v.coerceIn(0f, 1f)
            invalidate()
        }
    private val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40FFFFFF }
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xEBFFFFFF.toInt() }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h / 2
        val rect = RectF(0f, 0f, w, h)
        canvas.drawRoundRect(rect, r, r, trackP)
        canvas.save()
        val clip = Path()
        clip.addRoundRect(rect, r, r, Path.Direction.CW)
        canvas.clipPath(clip)
        canvas.drawRect(0f, 0f, w * value, h, fillP)
        canvas.restore()
        val onFill = w * value > h * 0.55f
        drawIcon(canvas, kind, h / 2, h / 2, h * 0.5f, if (onFill) 0xFF1B1D21.toInt() else Color.WHITE)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                value = e.x / width
                cb(value, 0)
            }
            MotionEvent.ACTION_MOVE -> {
                value = e.x / width
                cb(value, 1)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> cb(value, 2)
            else -> {}
        }
        return true
    }
}

/** Small house glyph used for the default home page in the page indicator. */
class HouseView(ctx: Context, private val color: Int) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        paint.color = color
        val w = width.toFloat()
        val h = height.toFloat()
        val p = Path()
        p.moveTo(w / 2, 0f)
        p.lineTo(w, h * 0.48f)
        p.lineTo(w * 0.84f, h * 0.48f)
        p.lineTo(w * 0.84f, h)
        p.lineTo(w * 0.16f, h)
        p.lineTo(w * 0.16f, h * 0.48f)
        p.lineTo(0f, h * 0.48f)
        p.close()
        canvas.drawPath(p, paint)
    }
}

/**
 * Home-screen-only launcher (no app drawer), One UI style:
 * paged 4x5 home grid, search pill, page indicator, dock, and a custom quick-settings panel.
 */
class MainActivity : Activity() {

    private var apps: List<AppInfo> = emptyList()
    private var lastCount = -1
    private var pageCount = 1
    private var curPage = 0
    private var panelOpen = false
    private var torchOn = false

    private lateinit var home: LinearLayout
    private lateinit var pager: HorizontalScrollView
    private lateinit var pagesBox: LinearLayout
    private lateinit var dots: LinearLayout
    private lateinit var dock: LinearLayout
    private lateinit var scrim: FrameLayout
    private lateinit var panel: LinearLayout
    private lateinit var wifiIcon: IconView
    private lateinit var wifiSub: TextView
    private lateinit var btIcon: IconView
    private lateinit var btSub: TextView
    private lateinit var brightSlider: PillSlider
    private lateinit var volSlider: PillSlider
    private val tiles = mutableListOf<Pair<IconView, () -> Boolean>>()

    private val detector by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dy = e2.y - e1.y
                val vertical = Math.abs(vy) > Math.abs(vx)
                if (!vertical) return false
                if (panelOpen && dy < -dp(60) && vy < -500) {
                    closePanel()
                    return true
                }
                if (!panelOpen && dy > dp(80) && vy > 600) {
                    val w = resources.displayMetrics.widthPixels
                    if (e1.x > w * 0.7f) openPanel() else expandNotifications()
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

    private fun circle(color: Int): GradientDrawable {
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(color)
        return g
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        buildUi()
        refreshApps(true)
    }

    // ---------------------------------------------------------------- UI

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
        pagerLp.topMargin = dp(8)
        home.addView(pager, pagerLp)

        // Search pill (Google)
        val search = LinearLayout(this)
        search.orientation = LinearLayout.HORIZONTAL
        search.gravity = Gravity.CENTER_VERTICAL
        search.background = rounded(0xEBF1F3F6.toInt(), dp(26))
        search.setPadding(dp(18), 0, dp(18), 0)
        val g = TextView(this)
        g.text = "G"
        g.textSize = 22f
        g.typeface = Typeface.DEFAULT_BOLD
        g.setTextColor(0xFF4285F4.toInt())
        search.addView(g, LinearLayout.LayoutParams(0, wrap, 1f))
        val mic = TextView(this)
        mic.text = "🎙"
        mic.textSize = 18f
        search.addView(mic, LinearLayout.LayoutParams(wrap, wrap))
        search.setOnClickListener { openSearch() }
        val searchLp = LinearLayout.LayoutParams(match, dp(50))
        searchLp.setMargins(dp(16), dp(4), dp(16), dp(2))
        home.addView(search, searchLp)

        dots = LinearLayout(this)
        dots.gravity = Gravity.CENTER
        home.addView(dots, LinearLayout.LayoutParams(match, dp(26)))

        // Dock: no background panel, like One UI
        dock = LinearLayout(this)
        dock.orientation = LinearLayout.HORIZONTAL
        dock.gravity = Gravity.CENTER
        dock.setPadding(dp(8), dp(4), dp(8), dp(4))
        dock.clipChildren = false
        val dockLp = LinearLayout.LayoutParams(match, wrap)
        dockLp.setMargins(dp(8), dp(2), dp(8), dp(10))
        home.addView(dock, dockLp)

        buildPanel()

        val root = FrameLayout(this)
        root.addView(home, FrameLayout.LayoutParams(match, match))
        root.addView(scrim, FrameLayout.LayoutParams(match, match))
        root.setOnApplyWindowInsetsListener { _, ins ->
            home.setPadding(0, ins.systemWindowInsetTop, 0, ins.systemWindowInsetBottom)
            panel.setPadding(dp(16), ins.systemWindowInsetTop + dp(8), dp(16), dp(20))
            ins
        }
        setContentView(root)
    }

    // ---------------------------------------------------------------- Quick settings panel

    private fun iconCircle(kind: String, size: Int): IconView {
        val v = IconView(this, kind)
        v.layoutParams = LinearLayout.LayoutParams(size, size)
        setTile(v, false)
        return v
    }

    private fun setTile(t: IconView, on: Boolean) {
        t.background = circle(if (on) 0xFFFFFFFF.toInt() else 0x80303236.toInt())
        t.color = if (on) 0xFF1B1D21.toInt() else Color.WHITE
        t.invalidate()
    }

    private fun bigPill(kind: String, title: String, onClick: () -> Unit): Triple<LinearLayout, IconView, TextView> {
        val pill = LinearLayout(this)
        pill.layoutDirection = View.LAYOUT_DIRECTION_LTR
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.background = rounded(0x2EFFFFFF, dp(34))
        pill.setPadding(dp(10), dp(8), dp(14), dp(8))
        val icon = iconCircle(kind, dp(48))
        pill.addView(icon)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val t = TextView(this)
        t.text = title
        t.setTextColor(Color.WHITE)
        t.textSize = 15f
        t.typeface = Typeface.DEFAULT_BOLD
        col.addView(t)
        val sub = TextView(this)
        sub.setTextColor(0xB3FFFFFF.toInt())
        sub.textSize = 12f
        col.addView(sub)
        val cl = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        cl.leftMargin = dp(10)
        pill.addView(col, cl)
        pill.setOnClickListener { onClick() }
        return Triple(pill, icon, sub)
    }

    private fun sliderRow(
        kind: String, btnKind: String, onBtn: () -> Unit, change: (Float, Int) -> Unit
    ): Pair<LinearLayout, PillSlider> {
        val row = LinearLayout(this)
        row.layoutDirection = View.LAYOUT_DIRECTION_LTR
        row.gravity = Gravity.CENTER_VERTICAL
        val s = PillSlider(this, kind, change)
        row.addView(s, LinearLayout.LayoutParams(0, dp(50), 1f))
        val btn = iconCircle(btnKind, dp(50))
        btn.setOnClickListener { onBtn() }
        val lp = LinearLayout.LayoutParams(dp(50), dp(50))
        lp.leftMargin = dp(10)
        row.addView(btn, lp)
        return Pair(row, s)
    }

    private fun addTile(row: LinearLayout, kind: String, state: () -> Boolean, action: () -> Unit) {
        val t = iconCircle(kind, dp(56))
        t.setOnClickListener { action() }
        val holder = FrameLayout(this)
        val tl = FrameLayout.LayoutParams(dp(56), dp(56))
        tl.gravity = Gravity.CENTER
        holder.addView(t, tl)
        row.addView(holder, LinearLayout.LayoutParams(0, dp(68), 1f))
        tiles.add(Pair(t, state))
    }

    private fun buildPanel() {
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

        scrim = FrameLayout(this)
        scrim.setBackgroundColor(0xE0101216.toInt())
        scrim.visibility = View.GONE
        scrim.setOnClickListener { closePanel() }

        panel = LinearLayout(this)
        panel.layoutDirection = View.LAYOUT_DIRECTION_LTR
        panel.orientation = LinearLayout.VERTICAL
        panel.isClickable = true

        // Top row: gear
        val top = LinearLayout(this)
        top.gravity = Gravity.END
        val gear = IconView(this, "gear")
        gear.setOnClickListener { openSettings(Settings.ACTION_SETTINGS) }
        top.addView(gear, LinearLayout.LayoutParams(dp(44), dp(44)))
        panel.addView(top, LinearLayout.LayoutParams(match, wrap))

        // Wi-Fi + Bluetooth pills
        val pills = LinearLayout(this)
        pills.orientation = LinearLayout.HORIZONTAL
        val wifi = bigPill("wifi", "Wi-Fi") { openSettings(Settings.ACTION_WIFI_SETTINGS) }
        wifiIcon = wifi.second
        wifiSub = wifi.third
        val bt = bigPill("bt", "Bluetooth") { openSettings(Settings.ACTION_BLUETOOTH_SETTINGS) }
        btIcon = bt.second
        btSub = bt.third
        val pl = LinearLayout.LayoutParams(0, wrap, 1f)
        pl.rightMargin = dp(5)
        pills.addView(wifi.first, pl)
        val pr = LinearLayout.LayoutParams(0, wrap, 1f)
        pr.leftMargin = dp(5)
        pills.addView(bt.first, pr)
        val pillsLp = LinearLayout.LayoutParams(match, wrap)
        pillsLp.bottomMargin = dp(10)
        panel.addView(pills, pillsLp)

        // Tiles (2 rows x 4) + handle
        tiles.clear()
        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        grid.background = rounded(0x24FFFFFF, dp(30))
        grid.setPadding(dp(6), dp(10), dp(6), dp(8))
        val r1 = LinearLayout(this)
        val r2 = LinearLayout(this)
        addTile(r1, "rotate", {
            Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        }, { toggleRotation() })
        addTile(r1, "plane", {
            Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        }, { openSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS) })
        addTile(r1, "torch", { torchOn }, { toggleTorch() })
        addTile(r1, "data", { false }, { openSettings(Settings.ACTION_WIRELESS_SETTINGS) })
        addTile(r2, "battery", {
            (getSystemService(POWER_SERVICE) as PowerManager).isPowerSaveMode
        }, { openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS) })
        addTile(r2, "pin", {
            Settings.Secure.getInt(contentResolver, Settings.Secure.LOCATION_MODE, 0) != 0
        }, { openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS) })
        addTile(r2, "speaker", {
            (getSystemService(AUDIO_SERVICE) as AudioManager).ringerMode == AudioManager.RINGER_MODE_NORMAL
        }, { openSettings(Settings.ACTION_SOUND_SETTINGS) })
        addTile(r2, "screen", { false }, { openSettings(Settings.ACTION_DISPLAY_SETTINGS) })
        grid.addView(r1, LinearLayout.LayoutParams(match, wrap))
        grid.addView(r2, LinearLayout.LayoutParams(match, wrap))
        val handle = View(this)
        handle.background = rounded(0x66FFFFFF, dp(2))
        val hLp = LinearLayout.LayoutParams(dp(30), dp(4))
        hLp.gravity = Gravity.CENTER_HORIZONTAL
        hLp.topMargin = dp(6)
        grid.addView(handle, hLp)
        val gridLp = LinearLayout.LayoutParams(match, wrap)
        gridLp.bottomMargin = dp(10)
        panel.addView(grid, gridLp)

        // Brightness slider (+ moon button)
        val b = sliderRow("sun", "moon", { openSettings(Settings.ACTION_DISPLAY_SETTINGS) }) { v, phase ->
            if (!Settings.System.canWrite(this)) {
                if (phase == 0) askWriteSettings()
            } else {
                Settings.System.putInt(
                    contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, maxOf((v * 255).toInt(), 5))
            }
        }
        brightSlider = b.second
        val bLp = LinearLayout.LayoutParams(match, wrap)
        bLp.bottomMargin = dp(10)
        panel.addView(b.first, bLp)

        // Volume slider (+ speaker button)
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val v = sliderRow("speaker", "speaker", { openSettings(Settings.ACTION_SOUND_SETTINGS) }) { x, _ ->
            try {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(x * maxVol), 0)
            } catch (e: Exception) {
            }
        }
        volSlider = v.second
        panel.addView(v.first, LinearLayout.LayoutParams(match, wrap))

        val pLp = FrameLayout.LayoutParams(match, wrap)
        pLp.gravity = Gravity.TOP
        scrim.addView(panel, pLp)
    }

    private fun refreshPanel() {
        for ((t, state) in tiles) setTile(t, try { state() } catch (e: Exception) { false })
        val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
        val wOn = wm.isWifiEnabled
        wifiSub.text = if (wOn) "On" else "Off"
        setTile(wifiIcon, wOn)
        val bt = BluetoothAdapter.getDefaultAdapter()
        val bOn = bt != null && bt.isEnabled
        btSub.text = if (bOn) "On" else "Off"
        setTile(btIcon, bOn)
        try {
            brightSlider.value = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
        } catch (e: Exception) {
        }
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        val maxVol = maxOf(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        volSlider.value = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
    }

    private fun openPanel() {
        if (panelOpen) return
        panelOpen = true
        refreshPanel()
        scrim.visibility = View.VISIBLE
        scrim.alpha = 0f
        val h = if (panel.height > 0) panel.height else dp(420)
        panel.translationY = -h.toFloat()
        scrim.animate().alpha(1f).setDuration(200).start()
        panel.animate().translationY(0f).setDuration(240).start()
    }

    private fun closePanel() {
        if (!panelOpen) return
        panelOpen = false
        panel.animate().translationY(-panel.height.toFloat()).setDuration(190).start()
        scrim.animate().alpha(0f).setDuration(190).withEndAction {
            if (!panelOpen) scrim.visibility = View.GONE
        }.start()
    }

    private fun openSettings(action: String) {
        try {
            startActivity(Intent(action))
            closePanel()
        } catch (e: Exception) {
            Toast.makeText(this, "غير مدعوم في هذا الجوال", Toast.LENGTH_SHORT).show()
        }
    }

    private fun askWriteSettings() {
        Toast.makeText(this, "فعّل صلاحية تعديل إعدادات النظام ثم ارجع", Toast.LENGTH_LONG).show()
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
            closePanel()
        } catch (e: Exception) {
        }
    }

    private fun toggleRotation() {
        if (!Settings.System.canWrite(this)) {
            askWriteSettings()
            return
        }
        val cur = Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0)
        Settings.System.putInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (cur == 1) 0 else 1)
        refreshPanel()
    }

    private fun toggleTorch() {
        try {
            val cm = getSystemService(CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (id == null) {
                Toast.makeText(this, "ما فيه فلاش", Toast.LENGTH_SHORT).show()
                return
            }
            torchOn = !torchOn
            cm.setTorchMode(id, torchOn)
        } catch (e: Exception) {
            torchOn = false
            Toast.makeText(this, "تعذّر تشغيل الكشاف", Toast.LENGTH_SHORT).show()
        }
        refreshPanel()
    }

    /** Opens the real system notification panel (reflection; may not work on every phone). */
    private fun expandNotifications() {
        try {
            val sb = getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb)
        } catch (e: Exception) {
            openPanel()
        }
    }

    private fun openSearch() {
        try {
            val i = packageManager.getLaunchIntentForPackage("com.google.android.googlequicksearchbox")
                ?: Intent(Intent.ACTION_WEB_SEARCH)
            startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(this, "تعذّر فتح البحث", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------------------------------------------------------------- Data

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
        val result = intents.mapNotNull { i ->
            val p = packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
            apps.firstOrNull { it.pkg == p }
        }.distinctBy { it.pkg }.toMutableList()
        val fallbacks = listOf(
            "com.google.android.apps.messaging", "com.android.mms", "com.huawei.message",
            "com.samsung.android.messaging", "com.android.chrome", "com.whatsapp"
        )
        for (f in fallbacks) {
            if (result.size >= 4) break
            val a = apps.firstOrNull { it.pkg == f }
            if (a != null && result.none { it.pkg == f }) result.add(a)
        }
        return result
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
        val cols = 4
        val rows = 5
        val per = cols * rows
        pageCount = maxOf(1, (list.size + per - 1) / per)
        curPage = curPage.coerceIn(0, pageCount - 1)
        pagesBox.removeAllViews()
        for (p in 0 until pageCount) {
            val page = LinearLayout(this)
            page.orientation = LinearLayout.VERTICAL
            page.clipChildren = false
            page.setPadding(dp(8), 0, dp(8), 0)
            for (r in 0 until rows) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.weightSum = cols.toFloat()
                row.gravity = Gravity.CENTER_VERTICAL
                row.clipChildren = false
                for (c in 0 until cols) {
                    val idx = p * per + r * cols + c
                    if (idx >= list.size) break
                    val item = makeItem(this, true)
                    bindItem(item, list[idx])
                    row.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }
                page.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            }
            pagesBox.addView(page, LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        pager.post { pager.scrollTo(curPage * w, 0) }
        updateDots()
    }

    private fun updateDots() {
        dots.removeAllViews()
        if (pageCount < 2) return
        for (i in 0 until pageCount) {
            val col = if (i == curPage) Color.WHITE else 0x66FFFFFF
            val v: View
            val lp: LinearLayout.LayoutParams
            if (i == 0) {
                v = HouseView(this, col)
                lp = LinearLayout.LayoutParams(dp(11), dp(11))
            } else {
                v = View(this)
                v.background = circle(col)
                lp = LinearLayout.LayoutParams(dp(7), dp(7))
            }
            lp.setMargins(dp(5), 0, dp(5), 0)
            dots.addView(v, lp)
        }
    }

    // ---------------------------------------------------------------- Actions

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

    // ---------------------------------------------------------------- Lifecycle

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        detector.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        refreshApps(false)
        if (panelOpen) refreshPanel()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        closePanel()
        curPage = 0
        pager.smoothScrollTo(0, 0)
        updateDots()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (panelOpen) closePanel()
        // launcher: never leave home
    }
}
