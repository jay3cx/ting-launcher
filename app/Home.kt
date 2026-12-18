package io.github.jay3cx.ting

import android.app.*
import android.content.*
import android.content.pm.*
import android.graphics.*
import android.graphics.drawable.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.*
import android.util.TypedValue
import android.view.*
import android.view.inputmethod.*
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

class Home : Activity() {
    private external fun metric(i: Int, w: Int, h: Int, top: Int): Int

    private external fun slot(mask: Int, desired: Int): Int

    private external fun gesture(x: Int, y: Int, ms: Int): Int

    private val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    private val density
        get() = resources.displayMetrics.density

    private fun px(dp: Int) = (density * dp).roundToInt()

    private fun dp(p: Int) = (p / density).roundToInt()

    private lateinit var root: FrameLayout
    private lateinit var panel: FrameLayout
    private var overlay: View? = null
    private var modal: Dialog? = null

    private enum class Look(val title: String, val asset: String?) {
        IVORY("柔光", "relief"),
        WHITE("素白", null),
        DAWN("晨光", "dawn"),
        DUSK("暮色", "night"),
    }

    private var look = Look.IVORY
    private val night
        get() = look == Look.DUSK

    private val quiet
        get() = look == Look.IVORY || look == Look.WHITE

    private var names = false
    private var top = 0
    private var bottom = 0
    private var w = 0
    private var h = 0
    private val ink
        get() =
            when {
                night -> 0xfff4f1ea.toInt()
                quiet -> 0xff282929.toInt()
                else -> 0xff202b29.toInt()
            }

    private val muted
        get() =
            when {
                night -> 0xffc2c6c4.toInt()
                quiet -> 0xff656561.toInt()
                else -> 0xff585e59.toInt()
            }

    private val paper
        get() =
            when (look) {
                Look.WHITE -> 0xfff8f8f7.toInt()
                Look.IVORY -> 0xfff6f5f1.toInt()
                Look.DAWN -> 0xfff8f5ee.toInt()
                Look.DUSK -> 0xff161918.toInt()
            }

    private val soft
        get() =
            when {
                night -> 0xff292e2d.toInt()
                quiet -> 0x0e151513
                else -> 0xffebe7df.toInt()
            }

    private val accent
        get() = if (night) 0xffffb596.toInt() else 0xffab4729.toInt()

    private val apps = linkedMapOf<String, Entry>()
    private val targets = hashMapOf<String, ComponentName>()
    private val pinned = arrayOfNulls<Entry>(20)
    private var moving: Entry? = null
    private var revision = 0

    private fun m(i: Int) = metric(i, w, h, top)

    private fun surface(color: Int, r: Int) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = px(r).toFloat()
        }

    private fun text(s: String, size: Int, color: Int = ink, bold: Boolean = false) =
        TextView(this).apply {
            text = s
            setTextColor(color)
            includeFontPadding = false
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, size.toFloat())
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    private fun FrameLayout.place(v: View, x: Int, y: Int, width: Int, height: Int) {
        addView(
            v,
            FrameLayout.LayoutParams(px(width), px(height)).apply {
                leftMargin = px(x)
                topMargin = px(y)
            },
        )
    }

    private fun View.press(action: () -> Unit) {
        isFocusable = true
        setOnClickListener { action() }
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    v.animate().scaleX(.94f).scaleY(.94f).alpha(.8f).setDuration(75).start()
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(130).start()
            }
            false
        }
    }

    private fun scan() {
        val pm = packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = pm.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(0))
        targets.clear()
        for (info in infos) {
            val a = info.activityInfo
            if (a.packageName != packageName && a.exported)
                targets.putIfAbsent(a.packageName, ComponentName(a.packageName, a.name))
        }
        apps.clear()
        glyphs.clear()
        val entries =
            infos
                .distinctBy { it.activityInfo.packageName }
                .mapNotNull { info ->
                    val pkg = info.activityInfo.packageName
                    if (pkg !in targets) return@mapNotNull null
                    val label = info.loadLabel(pm).toString().trim().take(48).ifEmpty { pkg }
                    val art = systemTile(pkg, info.activityInfo.applicationInfo.flags)
                    Entry(pkg, label, art)
                }
        val collator = java.text.Collator.getInstance()
        entries
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
            .forEach { apps[it.pkg] = it }
        assemble()
        if (w > 0) {
            closeLibrary()
            moving = null
            buildPage()
        }
    }

    private fun assemble() {
        pinned.fill(null)
        var mask = 0
        val used = hashSetOf<String>()
        fun take(a: Entry, desired: Int) {
            if (a.pkg in used) return
            val i = slot(mask, desired)
            if (i >= 0) {
                mask = mask or (1 shl i)
                pinned[i] = a
                used.add(a.pkg)
            }
        }
        for (i in pinned.indices) apps[prefs.getString("p$i", "")]?.let { take(it, i) }
        for (e in apps.values) when (e.art) {
            "date" -> take(e, 0)
            "clock" -> take(e, 1)
        }
        for (e in apps.values) take(e, -1)
    }

    private fun swap(e: Entry, i: Int) {
        val j = pinned.indexOf(e)
        if (j >= 0) pinned[j] = pinned[i]
        pinned[i] = e
        val edit = prefs.edit()
        pinned.forEachIndexed { n, a -> edit.putString("p$n", a?.pkg) }
        edit.apply()
        moving = null
        buildPage()
    }

    private fun launch(e: Entry) {
        val cn = targets[e.pkg] ?: return
        try {
            startActivity(
                Intent.makeMainActivity(cn)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                    )
            )
            closeLibrary()
        } catch (_: ActivityNotFoundException) {
            scan()
            toast("应用已变更，请重新选择")
        } catch (_: SecurityException) {
            toast("系统限制了这个应用的启动")
        }
    }

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    }

    private fun open(i: Intent) {
        try {
            startActivity(i)
        } catch (_: ActivityNotFoundException) {
            toast("系统没有提供这个入口")
        } catch (_: SecurityException) {
            toast("系统限制了这个应用的启动")
        }
    }

    private fun openArt(id: String) {
        val app = apps.values.firstOrNull { it.art == id }
        if (app != null) launch(app)
        else if (id == "clock") open(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))
        else
            open(
                Intent(
                    Intent.ACTION_VIEW,
                    android.provider.CalendarContract.CONTENT_URI.buildUpon()
                        .appendPath("time")
                        .appendPath(System.currentTimeMillis().toString())
                        .build(),
                )
            )
    }

    // One render node and accessibility target per cell, shared drawing tools per page.
    private val pen =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            textAlign = Paint.Align.CENTER
        }
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private var weekday = ""
    private var dateNumber = ""
    private var hour = 0
    private var minute = 0

    private fun drawable(name: String) = resources.getIdentifier(name, "drawable", packageName)

    private val glyphs = HashMap<String, Drawable>()
    private val contour =
        Path().apply {
            moveTo(50f, 0f)
            for (i in 0..3) {
                lineTo(65f, 0f)
                cubicTo(76.5f, 0f, 82.8f, .25f, 88.4f, 3.25f)
                cubicTo(92.1f, 5.17f, 94.83f, 7.9f, 96.75f, 11.6f)
                cubicTo(99.75f, 17.2f, 100f, 23.5f, 100f, 35f)
                transform(Matrix().apply { setRotate(-90f, 50f, 50f) })
            }
            close()
        }
    private val thin = Typeface.create("sans-serif-light", Typeface.NORMAL)

    private fun original(a: Entry): Drawable {
        val side = px(m(0))
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val raw =
            try {
                packageManager.getActivityIcon(targets.getValue(a.pkg))
            } catch (_: PackageManager.NameNotFoundException) {
                getDrawable(drawable("i_ting"))!!
            }
        val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val bounds =
            Path(contour).apply { transform(Matrix().apply { setScale(side / 100f, side / 100f) }) }
        // Render each original only once. Remove Android's circular mask at the layer boundary.
        c.drawColor(Color.WHITE)
        fun paintLayer(layer: Drawable?, border: Int) {
            if (layer == null) return
            layer.setBounds(-border, -border, side + border, side + border)
            layer.setFilterBitmap(true)
            layer.draw(c)
        }
        if (raw is AdaptiveIconDrawable) {
            val padding = (side * AdaptiveIconDrawable.getExtraInsetFraction()).roundToInt()
            paintLayer(raw.background, padding)
            paintLayer(raw.foreground, padding)
        } else paintLayer(raw, 0)
        val outside = Path(bounds).apply { fillType = Path.FillType.INVERSE_EVEN_ODD }
        brush.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        c.drawPath(outside, brush)
        brush.xfermode = null
        brush.color = 0x0f101010
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = side * .009f
        c.drawPath(bounds, brush)
        return BitmapDrawable(resources, bitmap)
    }

    private fun glyph(a: Entry): Drawable {
        return glyphs.getOrPut(a.pkg) {
            val id = if (a.art.isEmpty()) 0 else drawable("i_" + a.art)
            if (id == 0) original(a) else getDrawable(id) ?: original(a)
        }
    }

    private inner class Tile(private val entry: Entry, side: Int, private val labeled: Boolean) :
        View(this@Home) {
        private val size = px(side)
        private val titleSize = px(if (side < 54) 11 else 13).toFloat()

        init {
            contentDescription = entry.label
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
            tag = entry.art
        }

        private fun hand(c: Canvas, deg: Float, len: Float, thick: Float) {
            c.save()
            c.rotate(deg, 50f, 50f)
            pen.strokeWidth = thick
            pen.color = Color.BLACK
            c.drawLine(50f, 50f, 50f, 50f - len, pen)
            c.restore()
        }

        private fun mark(c: Canvas, s: String, f: Float, y: Float, col: Int, bold: Boolean) {
            pen.typeface = if (bold) medium else thin
            pen.textSize = f
            pen.color = col
            pen.letterSpacing = -.02f
            c.drawText(s, 50f, y - (pen.ascent() + pen.descent()) * .5f, pen)
        }

        override fun onDraw(c: Canvas) {
            c.save()
            c.translate((width - size) * .5f, 0f)
            val icon = glyph(entry)
            icon.setBounds(0, 0, size, size)
            icon.draw(c)
            c.scale(size / 100f, size / 100f)
            when (entry.art) {
                "clock" -> {
                    for (n in 1..12) {
                        val t = n * Math.PI / 6
                        pen.color = Color.BLACK
                        pen.typeface = medium
                        pen.textSize = 12f
                        pen.letterSpacing = -.04f
                        c.drawText(
                            n.toString(),
                            50f + 34.5f * Math.sin(t).toFloat(),
                            54.2f - 34.5f * Math.cos(t).toFloat(),
                            pen,
                        )
                    }
                    hand(c, hour * 30f + minute * .5f, 21f, 3.7f)
                    hand(c, minute * 6f, 38f, 3.2f)
                    pen.color = Color.BLACK
                    c.drawCircle(50f, 50f, 3.4f, pen)
                    pen.color = 0xfff48919.toInt()
                    c.drawCircle(50f, 50f, 2f, pen)
                }
                "date" -> {
                    mark(c, weekday, 19f, 19f, 0xffff3b30.toInt(), true)
                    mark(c, dateNumber, 59f, 60f, 0xff242424.toInt(), false)
                }
            }
            c.restore()
            if (labeled) {
                pen.color = ink
                pen.textSize = titleSize
                pen.typeface = Typeface.DEFAULT
                pen.letterSpacing = 0f
                val label = entry.label
                val max = (width - px(3)).toFloat()
                val text =
                    if (pen.measureText(label) <= max) label
                    else
                        label.take(pen.breakText(label, true, max - pen.measureText("…"), null)) +
                            "…"
                c.drawText(
                    text,
                    width * .5f,
                    size + px(13) - (pen.ascent() + pen.descent()) * .5f,
                    pen,
                )
            }
        }
    }

    private fun cell(a: Entry, size: Int, label: Boolean, index: Int): View {
        return Tile(a, size, label).apply {
            press {
                val from = moving
                if (from != null && index >= 0) swap(from, index) else launch(a)
            }
            setOnLongClickListener {
                actionSheet(a)
                true
            }
        }
    }

    private fun repaintTime() {
        val now = Calendar.getInstance()
        hour = now.get(Calendar.HOUR)
        minute = now.get(Calendar.MINUTE)
        fun format(pattern: String) = SimpleDateFormat(pattern, Locale.CHINA).format(now.time)
        root.findViewWithTag<TextView>("time")?.text = format("HH:mm")
        root.findViewWithTag<TextView>("caption")?.text =
            format(if (quiet) "M月d日  ·  EEEE" else "M月d日   EEEE")
        val next = format("d")
        val day = format("EEE")
        val changed = next != dateNumber || weekday != day
        dateNumber = next
        weekday = day
        for (p in listOf(panel, overlay)) {
            if (changed) p?.findViewWithTag<View>("date")?.invalidate()
            p?.findViewWithTag<View>("clock")?.invalidate()
        }
    }

    private fun bars() {
        root.setBackgroundColor(paper)
        val mask =
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (night) 0 else mask, mask)
    }

    private fun quietHeader(start: Int, col: Int) {
        val centered = look == Look.WHITE
        val room = start - top
        val fs = minOf(if (centered) 84 else 74, room * 34 / 100, w / 5)
        val cap = minOf(16, maxOf(12, fs / 5))
        val timeHeight = fs * 5 / 4
        val y = top + (room - timeHeight - 36) * (if (centered) 49 else 42) / 100
        val left = (w - 4 * col) / 2 + (col - m(0)) / 2
        val gravityMode = if (centered) Gravity.CENTER else Gravity.START or Gravity.CENTER_VERTICAL
        val time =
            text("", fs).apply {
                typeface = thin
                letterSpacing = -.058f
                fontFeatureSettings = "tnum"
                gravity = gravityMode
                tag = "time"
                press { openArt("clock") }
            }
        val caption =
            text("", cap, muted).apply {
                gravity = gravityMode
                tag = "caption"
                letterSpacing = .038f
                press { openArt("date") }
            }
        val width = minOf(w - 2 * left, fs * 3 + 15)
        panel.place(time, if (centered) (w - width) / 2 else left - 4, y, width, timeHeight)
        panel.place(
            caption,
            if (centered) (w - width) / 2 else left + 1,
            y + timeHeight - 4,
            width,
            40,
        )
    }

    private fun landscapeHeader(start: Int, edge: Int, col: Int) {
        val fs = m(8)
        val titleTop = top + ((start - top) * .05f).toInt()
        val left = edge + col / 8
        val time =
            text("", fs).apply {
                typeface = Typeface.create("serif", Typeface.NORMAL)
                letterSpacing = -.055f
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                tag = "time"
                press { openArt("clock") }
            }
        panel.place(time, left - 2, titleTop, w * 56 / 100, fs * 13 / 10)
        val caption =
            text("", if (w < 360) 14 else 16, ink, true).apply {
                tag = "caption"
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                letterSpacing = .045f
                press { openArt("date") }
            }
        panel.place(caption, left + 2, titleTop + fs * 11 / 10, w / 2, 32)
    }

    private fun buildPage() {
        if (w == 0 || h == 0) return
        bars()
        panel.removeAllViews()
        val size = m(0)
        val edge = m(1)
        val col = m(2)
        val start = m(3)
        val pitch = m(4)
        val dock = m(6)
        val labels = names || !quiet
        val hero =
            ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_XY
                look.asset?.let { setImageResource(drawable(it)) }
                contentDescription = "长按打开桌面设置"
                setOnLongClickListener {
                    preferences()
                    true
                }
            }
        panel.place(hero, 0, 0, w, m(7))
        if (quiet) quietHeader(start, col) else landscapeHeader(start, edge, col)
        val tray =
            View(this).apply {
                background =
                    surface(
                        when {
                            night -> 0xff292f2e.toInt()
                            quiet -> 0x0c151513
                            else -> 0xffe9e5dc.toInt()
                        },
                        32,
                    )
            }
        panel.place(tray, edge - 5, dock - 2, w - 2 * edge + 10, size + 32)
        pinned.forEachIndexed { i, a ->
            if (a != null) {
                val inDock = i >= 16
                val x = (w - 4 * col) / 2 + (i % 4) * col
                val y = if (inDock) dock + 14 else start + (i / 4) * pitch + (if (labels) 0 else 9)
                panel.place(
                    cell(a, size, !inDock && labels, i),
                    x,
                    y,
                    col,
                    if (inDock || !labels) size else size + 24,
                )
            }
        }
        val tool = moving
        if (tool == null) {
            val search =
                LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    if (!quiet) background = surface(soft, 18)
                    contentDescription = "搜索应用"
                    addView(
                        object : View(this@Home) {
                            val pen =
                                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    style = Paint.Style.STROKE
                                    strokeCap = Paint.Cap.ROUND
                                    color = muted
                                    strokeWidth = 1.65f
                                }

                            override fun onDraw(c: Canvas) {
                                c.scale(density, density)
                                c.drawCircle(7f, 6.8f, 4.75f, pen)
                                c.drawLine(10.6f, 10.4f, 14.3f, 14.3f, pen)
                            }
                        },
                        px(17),
                        px(17),
                    )
                    if (!quiet) addView(text(" 搜索", 13, muted, true))
                    press { library(true) }
                    setOnLongClickListener {
                        preferences()
                        true
                    }
                }
            panel.place(search, w / 2 - 39, m(5) + 6, 78, 32)
            search.post {
                val r = Rect()
                search.getHitRect(r)
                r.inset(-px(10), -px(8))
                panel.touchDelegate = TouchDelegate(r, search)
            }
        } else {
            panel.touchDelegate = null
            val hint = text("点选位置放置「" + tool.label + "」  ·  取消", 14, accent, true)
            hint.background = surface(soft, 18)
            hint.press {
                moving = null
                buildPage()
            }
            panel.place(hint, edge, m(5) + 4, w - 2 * edge, 36)
        }
        repaintTime()
    }

    private fun chooseLook() {
        sheet(
            "桌面主题",
            Look.values().map { next ->
                (if (next == look) "✓  " + next.title else next.title) to
                    {
                        look = next
                        prefs.edit().putString("look", look.name).apply()
                        closeLibrary()
                        buildPage()
                    }
            },
        )
    }

    private fun sheet(title: String, actions: List<Pair<String, () -> Unit>>) {
        modal?.dismiss()
        val dialog = Dialog(this, android.R.style.Theme_Material_Light_Dialog_NoActionBar)
        val body =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = surface(paper, 28)
                setPadding(px(18), px(17), px(18), px(16))
            }
        body.addView(text(title, 19, ink, true), -1, px(46))
        for ((name, action) in actions) {
            val b =
                text(name, 16, ink).apply {
                    background = surface(soft, 17)
                    press {
                        dialog.dismiss()
                        action()
                    }
                }
            body.addView(b, LinearLayout.LayoutParams(-1, px(50)).apply { topMargin = px(8) })
        }
        dialog.setContentView(body)
        dialog.window?.apply {
            setGravity(Gravity.BOTTOM)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(.26f)
            attributes = attributes.apply { y = px(14) }
        }
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnDismissListener { if (modal === dialog) modal = null }
        dialog.show()
        dialog.window?.setLayout(px(w - 30), -2)
        modal = dialog
    }

    private fun actionSheet(e: Entry) {
        sheet(
            e.label,
            listOf(
                (if (e in pinned) "移动位置" else "放到主屏幕") to
                    {
                        closeLibrary()
                        moving = e
                        buildPage()
                    },
                "应用信息" to
                    {
                        open(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + e.pkg),
                            )
                        )
                    },
                "桌面设置" to { preferences() },
            ),
        )
    }

    private fun preferences() {
        sheet(
            "汀桌面",
            listOf(
                "桌面主题  ·  ${look.title}" to { chooseLook() },
                (if (names) "隐藏极简桌面的应用名" else "显示极简桌面的应用名") to
                    {
                        names = !names
                        prefs.edit().putBoolean("quietLabels", names).apply()
                        closeLibrary()
                        buildPage()
                    },
                "全部应用" to
                    {
                        closeLibrary()
                        library(false)
                    },
                "恢复图标排列" to
                    {
                        sheet(
                            "恢复最初的排列？",
                            listOf(
                                "恢复排列" to
                                    {
                                        val edit = prefs.edit()
                                        for (i in pinned.indices) edit.remove("p$i")
                                        edit.apply()
                                        moving = null
                                        closeLibrary()
                                        assemble()
                                        buildPage()
                                    },
                                "取消" to {},
                            ),
                        )
                    },
                "系统默认桌面" to { open(Intent(Settings.ACTION_HOME_SETTINGS)) },
            ),
        )
    }

    private fun library(focus: Boolean) {
        if (overlay != null) return
        if (moving != null) {
            moving = null
            buildPage()
        }
        val frame = FrameLayout(this).apply { setBackgroundColor(paper) }
        val x = 24
        val y = top + 17
        val title =
            text("应用", 30, ink, true).apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL }
        frame.place(title, x, y, w / 2, 44)
        val options = text("桌面设置", 15, accent, true)
        options.press { preferences() }
        frame.place(options, w - x - 72, y, 76, 44)
        val field =
            EditText(this).apply {
                hint = "搜索名称或拼音"
                setHintTextColor(muted)
                setTextColor(ink)
                background = surface(soft, 19)
                setPadding(px(17), 0, px(14), 0)
                isSingleLine = true
                imeOptions = EditorInfo.IME_ACTION_SEARCH
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            }
        frame.place(field, x, y + 57, w - 2 * x - 57, 48)
        val back = text("返回", 16, accent, true)
        back.press { closeLibrary() }
        frame.place(back, w - x - 50, y + 57, 54, 48)
        val list =
            ScrollView(this).apply {
                tag = "list"
                isVerticalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            }
        frame.addView(
            list,
            FrameLayout.LayoutParams(-1, -1).apply {
                topMargin = px(y + 124)
                bottomMargin = px(bottom)
            },
        )
        val grid = FrameLayout(this)
        list.addView(grid, -1, -2)
        var matches = emptyList<Entry>()
        fun render(query: String) {
            val q = query.trim()
            matches = apps.values.filter { it.matches(q) }
            grid.removeAllViews()
            list.scrollTo(0, 0)
            val col = m(2)
            val size = m(0) - 5
            for ((i, e) in matches.withIndex()) {
                grid.place(
                    cell(e, size, true, -1),
                    (w - col * 4) / 2 + (i % 4) * col,
                    4 + i / 4 * (size + 49),
                    col,
                    size + 26,
                )
            }
            if (matches.isEmpty()) grid.place(text("没有找到应用", 16, muted), 0, 54, w, 44)
            grid.setPadding(0, 0, 0, px(20))
            repaintTime()
        }
        field.addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}

                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}

                override fun afterTextChanged(s: Editable?) {
                    render(s.toString())
                }
            }
        )
        field.setOnEditorActionListener { _, _, _ ->
            if (matches.size == 1) launch(matches[0])
            true
        }
        frame.setOnApplyWindowInsetsListener { _, insets ->
            val ime = insets.getInsets(WindowInsets.Type.ime()).bottom
            list.setPadding(0, 0, 0, (ime - px(bottom)).coerceAtLeast(0))
            insets
        }
        panel.visibility = View.GONE
        root.addView(frame, -1, -1)
        overlay = frame
        frame.translationY = px(20).toFloat()
        frame.alpha = 0f
        frame.animate().translationY(0f).alpha(1f).setDuration(175).start()
        render("")
        if (focus) {
            field.requestFocus()
            field.post { field.windowInsetsController?.show(WindowInsets.Type.ime()) }
        }
    }

    private fun closeLibrary() {
        val v = overlay ?: return
        v.windowInsetsController?.hide(WindowInsets.Type.ime())
        panel.visibility = View.VISIBLE
        root.removeView(v)
        overlay = null
    }

    private fun goHome() {
        modal?.dismiss()
        closeLibrary()
        if (moving != null) {
            moving = null
            buildPage()
        }
    }

    private var downX = 0f
    private var downY = 0f
    private var eligible = false
    private var swiped = false
    private var dismissible = false

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            downX = e.x
            downY = e.y
            swiped = false
            eligible = overlay == null && moving == null && downY > px(top) && downY < px(h - 8)
            dismissible =
                overlay?.findViewWithTag<ScrollView>("list")?.scrollY == 0 && downY > px(top + 120)
        }
        if (e.pointerCount != 1) {
            eligible = false
            dismissible = false
        }
        if (dismissible && !swiped && e.actionMasked == MotionEvent.ACTION_MOVE) {
            val dy = dp((e.y - downY).toInt())
            if (dy < -6) dismissible = false
            if (dy > 76 && dy > kotlin.math.abs(dp((e.x - downX).toInt())) * 2) {
                val cancel = MotionEvent.obtain(e)
                cancel.action = MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
                swiped = true
                closeLibrary()
            }
        }
        if (eligible && !swiped && e.actionMasked == MotionEvent.ACTION_MOVE) {
            val dx = dp((e.x - downX).toInt())
            val dy = dp((e.y - downY).toInt())
            val action = gesture(dx, dy, (e.eventTime - e.downTime).toInt())
            if (action > 0) {
                val cancel = MotionEvent.obtain(e)
                cancel.action = MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
                swiped = true
                if (action != 3) library(action == 2)
            }
        }
        return swiped || super.dispatchTouchEvent(e)
    }

    private val events =
        object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.data?.scheme == "package") {
                    revision++
                    val current = revision
                    root.postDelayed({ if (revision == current && !isDestroyed) scan() }, 250)
                } else repaintTime()
            }
        }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        System.loadLibrary("ting")
        val savedLook = prefs.getString("look", null)
        look = Look.values().firstOrNull { it.name == savedLook } ?: Look.IVORY
        names = prefs.getBoolean("quietLabels", false)
        window.setDecorFitsSystemWindows(false)
        window.isNavigationBarContrastEnforced = false
        root = FrameLayout(this)
        panel = FrameLayout(this)
        root.addView(panel, -1, -1)
        panel.setOnLongClickListener {
            preferences()
            true
        }
        root.setOnApplyWindowInsetsListener { v, i ->
            val bounds = windowManager.currentWindowMetrics.bounds
            val insets =
                i.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
            val nw = dp(bounds.width())
            val nh = dp(bounds.height() - insets.bottom)
            if (nw != w || nh != h || top != dp(insets.top) || bottom != dp(insets.bottom)) {
                w = nw
                h = nh
                top = dp(insets.top)
                bottom = dp(insets.bottom)
                closeLibrary()
                buildPage()
            }
            i
        }
        setContentView(root)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { goHome() }
        registerReceiver(
            events,
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addDataScheme("package")
            },
            RECEIVER_NOT_EXPORTED,
        )
        scan()
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(
            clockEvents,
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
            RECEIVER_NOT_EXPORTED,
        )
        repaintTime()
    }

    private val clockEvents =
        object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                repaintTime()
            }
        }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        goHome()
    }

    override fun onStop() {
        unregisterReceiver(clockEvents)
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(events)
        modal?.dismiss()
        super.onDestroy()
    }
}
