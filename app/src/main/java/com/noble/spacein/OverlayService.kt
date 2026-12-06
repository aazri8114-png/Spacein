package com.noble.spacein

import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import androidx.core.app.ServiceCompat
import java.text.SimpleDateFormat
import java.util.*

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private val h = Handler(Looper.getMainLooper())
    private val voice = VoiceFx()
    private val on = mutableMapOf<String, Boolean>()
    private var bubble: View? = null; private var bubbleLp: WindowManager.LayoutParams? = null
    private var panel: FrameLayout? = null; private var side: View? = null; private var topBar: View? = null
    private var box: LinearLayout? = null
    private var intro: View? = null; private var cross: View? = null; private var fps: TextView? = null
    private var target: View? = null; private var macroState = 0
    private var oldRefresh: Pair<Float, Float>? = null
    private var fpsCb: Choreographer.FrameCallback? = null
    private var accent = 0xFF7C5CFF.toInt()

    private fun Int.dp() = (this * resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() { super.onCreate(); wm = getSystemService(WINDOW_SERVICE) as WindowManager }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val ch = "spacein"
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(NotificationChannel(ch, "Spacein", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch).setContentTitle("Spacein aktif").setContentText("Mode game berjalan").setSmallIcon(android.R.drawable.ic_menu_compass).build()
        ServiceCompat.startForeground(this, 1, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        accent = Store.accents[Store.accent(this)].toInt()
        val pkg = i?.getStringExtra("pkg")
        if (pkg != null) begin(pkg)
        return START_STICKY
    }

    private fun overlayLp(flags: Int = 0, w: Int = WindowManager.LayoutParams.MATCH_PARENT, hh: Int = WindowManager.LayoutParams.MATCH_PARENT) =
        WindowManager.LayoutParams(w, hh, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or flags,
            PixelFormat.TRANSLUCENT).apply { if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }

    private fun glass(r: Int, active: Boolean = false) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(if (active) (accent and 0xFFFFFF) or 0x77000000 else 0x44FFFFFF, 0x15FFFFFF)).apply {
            cornerRadius = r.dp().toFloat(); setStroke(1.dp(), 0x66FFFFFF)
        }

    // ---------- intro + launch ----------
    private fun begin(pkg: String) {
        fun go() { packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { startActivity(it) } ?: toast("Game tidak ditemukan") }
        if (!Store.intro(this)) { go(); showBubble(); return }
        val v = FrameLayout(this).apply { setBackgroundColor(0xFF05060F.toInt()) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val ring = TextView(this).apply { text = "✦"; textSize = 54f; setTextColor(accent); gravity = Gravity.CENTER }
        val t = TextView(this).apply { text = "SPACEIN"; textSize = 34f; setTextColor(Color.WHITE); letterSpacing = 0.45f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER }
        val s = TextView(this).apply { text = "GAME BOOSTER • LIQUID GLASS"; textSize = 11f; setTextColor(0xAAFFFFFF.toInt()); letterSpacing = 0.3f; gravity = Gravity.CENTER }
        col.addView(ring); col.addView(t); col.addView(s)
        v.addView(col, FrameLayout.LayoutParams(-1, -1))
        col.alpha = 0f; col.scaleX = .7f; col.scaleY = .7f
        wm.addView(v, overlayLp(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)); intro = v
        col.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(700).start()
        ring.animate().rotation(360f).setDuration(1600).start()
        h.postDelayed({
            go()
            h.postDelayed({
                v.animate().alpha(0f).setDuration(450).withEndAction { try { wm.removeView(v) } catch (_: Exception) {}; intro = null; showBubble() }.start()
            }, 900)
        }, 1800)
    }

    // ---------- bubble ----------
    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        if (bubble != null) return
        val b = TextView(this).apply { text = "✦"; textSize = 20f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; background = glass(22, true).apply { shape = GradientDrawable.OVAL } }
        val lp = overlayLp(0, 46.dp(), 46.dp()).apply { gravity = Gravity.TOP or Gravity.START; x = 0; y = 120.dp() }
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        b.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false }
                MotionEvent.ACTION_MOVE -> { val dx = e.rawX - sx; val dy = e.rawY - sy; if (Math.abs(dx) + Math.abs(dy) > 12) moved = true
                    if (moved) { lp.x = ox + dx.toInt(); lp.y = oy + dy.toInt(); wm.updateViewLayout(b, lp) } }
                MotionEvent.ACTION_UP -> if (!moved) { if (panel == null) openPanel() else closePanel() }
            }
            true
        }
        wm.addView(b, lp); bubble = b; bubbleLp = lp
    }

    // ---------- panel ----------
    private fun openPanel() {
        if (panel != null) return
        val root = FrameLayout(this).apply { setBackgroundColor(0x55000000); setOnClickListener { closePanel() } }
        val w = (resources.displayMetrics.widthPixels * 0.5f).toInt().coerceIn(320.dp(), 480.dp())
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(14.dp(), 14.dp(), 14.dp(), 14.dp()) }
        sv.addView(box)
        val sd = FrameLayout(this).apply { background = glass(26); isClickable = true; addView(sv) }
        root.addView(sd, FrameLayout.LayoutParams(w, -1, Gravity.END).apply { setMargins(0, 10.dp(), 10.dp(), 10.dp()) })
        val tb = TextView(this).apply { textSize = 13f; setTextColor(Color.WHITE); setPadding(18.dp(), 12.dp(), 18.dp(), 12.dp()); background = glass(20); text = stats() }
        root.addView(tb, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { setMargins(14.dp(), 14.dp(), 0, 0) })
        val lp = overlayLp(WindowManager.LayoutParams.FLAG_BLUR_BEHIND).apply { if (Build.VERSION.SDK_INT >= 31) blurBehindRadius = 40 }
        wm.addView(root, lp); panel = root; side = sd; topBar = tb
        sd.translationX = w.toFloat(); sd.animate().translationX(0f).setDuration(280).start()
        tb.translationY = -200f; tb.animate().translationY(0f).setDuration(320).start()
        buildMain()
    }

    private fun closePanel() {
        val p = panel ?: return
        side?.animate()?.translationX(side!!.width.toFloat() + 40)?.setDuration(220)?.withEndAction { try { wm.removeView(p) } catch (_: Exception) {} }?.start()
        topBar?.animate()?.translationY(-200f)?.setDuration(220)?.start()
        panel = null
    }

    private fun stats(): String {
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
        val bat = (getSystemService(BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return "🕒 ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())}   🔋 $bat%   🧠 RAM bebas ${mi.availMem / 1048576} MB"
    }

    private data class Tile(val id: String, val ico: String, val name: String, val toggle: Boolean)
    private val tiles = listOf(
        Tile("boost", "🚀", "Boost RAM", false), Tile("licin", "🧊", "Layar Licin", true), Tile("mc", "🎮", "Grafik MC", true),
        Tile("dnd", "🔕", "Mode Fokus", true), Tile("ss", "📸", "Screenshot", false), Tile("macro", "👆", "Makro Tap", false),
        Tile("cross", "🎯", "Crosshair", true), Tile("fps", "📊", "FPS Meter", true), Tile("voice", "🎙️", "Ubah Suara", false),
        Tile("awake", "💡", "Layar Nyala", true), Tile("home", "🛰️", "Buka Spacein", false), Tile("exit", "⏻", "Tutup", false))

    private fun title(t: String) = TextView(this).apply { text = t; textSize = 16f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; setPadding(4.dp(), 2.dp(), 0, 10.dp()) }

    private fun tileView(ico: String, name: String, active: Boolean, click: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = glass(18, active); setPadding(4.dp(), 12.dp(), 4.dp(), 12.dp())
        addView(TextView(context).apply { text = ico; textSize = 24f; gravity = Gravity.CENTER })
        addView(TextView(context).apply { text = name; textSize = 11f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; maxLines = 1 })
        setOnClickListener { click() }
    }

    private fun grid(items: List<View>, cols: Int) {
        items.chunked(cols).forEach { row ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.forEach { r.addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(4.dp(), 4.dp(), 4.dp(), 4.dp()) }) }
            repeat(cols - row.size) { r.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
            box!!.addView(r)
        }
    }

    private fun buildMain() {
        box!!.removeAllViews(); box!!.addView(title("✦ Spacein Control"))
        grid(tiles.map { t -> tileView(t.ico, t.name, on[t.id] == true || (t.id == "voice" && voice.current != null)) { handle(t.id) } }, 3)
    }

    private val presets = listOf(
        Triple("👩 Cewek", 1.35f, false), Triple("👨 Cowok", 0.88f, false), Triple("👴 Bapak-bapak", 0.72f, false),
        Triple("🧒 Anak Kecil", 1.7f, false), Triple("🧓 Kakek", 0.6f, false), Triple("🤖 Robot", 1.0f, true),
        Triple("👹 Monster", 0.5f, false), Triple("🐿️ Chipmunk", 2.0f, false), Triple("👽 Alien", 1.4f, true), Triple("🗿 Raksasa", 0.4f, false))

    private fun buildVoice() {
        box!!.removeAllViews()
        box!!.addView(TextView(this).apply { text = "←  Kembali"; setTextColor(accent); textSize = 13f; setPadding(4.dp(), 0, 0, 8.dp()); setOnClickListener { buildMain() } })
        box!!.addView(title("🎙️ Ubah Suara"))
        val items = presets.map { (n, p, r) -> tileView(n.substringBefore(' '), n.substringAfter(' '), voice.current == n) {
            if (!Perm.mic(this)) { toast("Izinkan mikrofon di Settings Spacein"); return@tileView }
            voice.start(n, p, r); toast("Suara: $n"); buildVoice() } }.toMutableList()
        items.add(tileView("⏹️", "Matikan", false) { voice.stop(); buildVoice() })
        grid(items, 2)
        box!!.addView(TextView(this).apply { text = "Pakai headset supaya suara tidak menggema."; textSize = 10f; setTextColor(0x99FFFFFF.toInt()); setPadding(6.dp(), 10.dp(), 0, 0) })
    }

    // ---------- actions ----------
    private fun handle(id: String) {
        when (id) {
            "boost" -> boost()
            "ss" -> { closePanel(); h.postDelayed({ if (!SpaceAccessibility.shot()) toast("Aktifkan Aksesibilitas Spacein dulu") }, 450) }
            "voice" -> buildVoice()
            "home" -> startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "exit" -> { closePanel(); cleanup(); stopSelf() }
            "macro" -> macroStep()
            else -> { val v = !(on[id] ?: false); on[id] = v; apply(id, v); buildMain() }
        }
    }

    private fun needWrite(id: String): Boolean { if (Perm.write(this)) return false; on[id] = false; toast("Izinkan ubah setelan sistem"); Perm.openWrite(this); return true }

    private fun apply(id: String, v: Boolean) {
        when (id) {
            "licin" -> { if (needWrite(id)) return; Settings.System.putInt(contentResolver, "pointer_speed", if (v) 7 else 0) }
            "mc" -> { if (needWrite(id)) return
                if (v) { oldRefresh = Settings.System.getFloat(contentResolver, "min_refresh_rate", 0f) to Settings.System.getFloat(contentResolver, "peak_refresh_rate", 0f)
                    Settings.System.putFloat(contentResolver, "min_refresh_rate", 120f); Settings.System.putFloat(contentResolver, "peak_refresh_rate", 120f)
                } else oldRefresh?.let { Settings.System.putFloat(contentResolver, "min_refresh_rate", it.first); Settings.System.putFloat(contentResolver, "peak_refresh_rate", it.second) } }
            "dnd" -> { val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                if (!nm.isNotificationPolicyAccessGranted) { on[id] = false; toast("Izinkan Jangan Ganggu"); Perm.openDnd(this) }
                else nm.setInterruptionFilter(if (v) NotificationManager.INTERRUPTION_FILTER_NONE else NotificationManager.INTERRUPTION_FILTER_ALL) }
            "cross" -> if (v) { val d = View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFFFF2D55.toInt()) } }
                wm.addView(d, overlayLp(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, 7.dp(), 7.dp()).apply { gravity = Gravity.CENTER }); cross = d
            } else { cross?.let { try { wm.removeView(it) } catch (_: Exception) {} }; cross = null }
            "fps" -> if (v) { val t = TextView(this).apply { setTextColor(0xFF35F2A0.toInt()); textSize = 12f; setPadding(10.dp(), 4.dp(), 10.dp(), 4.dp()); background = glass(12); text = "-- FPS" }
                wm.addView(t, overlayLp(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, -2, -2).apply { gravity = Gravity.TOP or Gravity.END; x = 80.dp(); y = 10.dp() }); fps = t
                var last = 0L; var frames = 0
                val cb = object : Choreographer.FrameCallback { override fun doFrame(n: Long) {
                    if (fps == null) return; if (last == 0L) last = n; frames++
                    if (n - last >= 1_000_000_000L) { fps?.text = "$frames FPS"; frames = 0; last = n }
                    Choreographer.getInstance().postFrameCallback(this) } }
                fpsCb = cb; Choreographer.getInstance().postFrameCallback(cb)
            } else { fpsCb?.let { Choreographer.getInstance().removeFrameCallback(it) }; fps?.let { try { wm.removeView(it) } catch (_: Exception) {} }; fps = null }
            "awake" -> bubbleLp?.let { lp -> lp.flags = if (v) lp.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON else lp.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv(); bubble?.let { wm.updateViewLayout(it, lp) } }
        }
    }

    private fun boost() {
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val before = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        packageManager.getInstalledApplications(0).filter { it.packageName != packageName && (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0 }
            .forEach { am.killBackgroundProcesses(it.packageName) }
        h.postDelayed({
            val after = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
            toast("RAM dibersihkan: +${((after - before).coerceAtLeast(0)) / 1048576} MB"); topBar?.let { (it as TextView).text = stats() }
        }, 800)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun macroStep() {
        when (macroState) {
            0 -> { val t = TextView(this).apply { text = "👆"; textSize = 20f; gravity = Gravity.CENTER; background = glass(22, true).apply { shape = GradientDrawable.OVAL } }
                val lp = overlayLp(0, 50.dp(), 50.dp()).apply { gravity = Gravity.TOP or Gravity.START; x = resources.displayMetrics.widthPixels / 2; y = resources.displayMetrics.heightPixels / 2 }
                var sx = 0f; var sy = 0f; var ox = 0; var oy = 0
                t.setOnTouchListener { _, e -> when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y }
                    MotionEvent.ACTION_MOVE -> { lp.x = ox + (e.rawX - sx).toInt(); lp.y = oy + (e.rawY - sy).toInt(); wm.updateViewLayout(t, lp) } }; true }
                wm.addView(t, lp); target = t; macroState = 1; closePanel(); toast("Geser 👆 ke tombol, lalu buka menu → Makro Tap untuk mulai") }
            1 -> { if (SpaceAccessibility.inst == null) { toast("Aktifkan Aksesibilitas Spacein dulu"); return }
                val t = target!!; val lp = t.layoutParams as WindowManager.LayoutParams
                lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE; wm.updateViewLayout(t, lp); macroState = 2; closePanel()
                val loop = object : Runnable { override fun run() { if (macroState != 2) return
                    val loc = IntArray(2); t.getLocationOnScreen(loc); SpaceAccessibility.tap(loc[0] + t.width / 2f, loc[1] + t.height / 2f); h.postDelayed(this, 70) } }
                h.post(loop); toast("Makro jalan • buka menu lagi untuk stop") }
            else -> { macroState = 0; target?.let { try { wm.removeView(it) } catch (_: Exception) {} }; target = null; toast("Makro berhenti"); closePanel() }
        }
    }

    private fun cleanup() {
        voice.stop(); macroState = 0
        listOf("licin", "mc", "dnd", "cross", "fps").forEach { if (on[it] == true) try { apply(it, false) } catch (_: Exception) {} }
        listOf(target, bubble, panel, intro).forEach { it?.let { v -> try { wm.removeView(v) } catch (_: Exception) {} } }
        target = null; bubble = null; panel = null; intro = null
    }

    override fun onDestroy() { cleanup(); super.onDestroy() }
}
