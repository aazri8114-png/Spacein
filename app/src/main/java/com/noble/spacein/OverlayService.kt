package com.noble.spacein

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.media.*
import android.os.*
import android.provider.Settings
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.*
import androidx.core.app.ServiceCompat
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.*

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private val h = Handler(Looper.getMainLooper())
    private val voice = VoiceFx()
    private val on = mutableMapOf<String, Boolean>()
    private val ov = mutableMapOf<String, View>()
    private var bubble: View? = null; private var bubbleLp: WindowManager.LayoutParams? = null
    private var panel: FrameLayout? = null; private var body: View? = null
    private var content: LinearLayout? = null; private var statTv: TextView? = null; private var tabRow: LinearLayout? = null
    private var tab = 0; private var panelW = 0; private var mode = 0
    private var macroState = 0; private var mInt = 70L; private var crossStyle = 0
    private var oldRefresh: Pair<Float, Float>? = null; private var fpsCb: Choreographer.FrameCallback? = null
    private var tSec = 0L; private var tMode = 0
    @Volatile private var ping = -1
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
        if (pkg != null) {
            try { packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { startActivity(it) } ?: toast("Game tidak ditemukan") }
            catch (e: Exception) { toast("Gagal membuka game") }
            showBubble()
        }
        return START_NOT_STICKY
    }

    private fun lp(flags: Int = 0, w: Int = -1, hh: Int = -1) =
        WindowManager.LayoutParams(w, hh, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or flags,
            PixelFormat.TRANSLUCENT).apply { if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
    private val NT = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE

    private fun addOv(k: String, v: View, p: WindowManager.LayoutParams) { rmOv(k); try { wm.addView(v, p); ov[k] = v } catch (_: Exception) {} }
    private fun rmOv(k: String) { ov.remove(k)?.let { try { wm.removeView(it) } catch (_: Exception) {} } }

    private fun glass(r: Int, active: Boolean = false) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(if (active) (accent and 0xFFFFFF) or 0xB0000000.toInt() else 0x40FFFFFF, if (active) (accent and 0xFFFFFF) or 0x55000000 else 0x14FFFFFF)).apply {
            cornerRadius = r.dp().toFloat(); setStroke(1.dp(), if (active) 0xAAFFFFFF.toInt() else 0x55FFFFFF)
        }
    private fun tv(t: String, sz: Float, c: Int = Color.WHITE, bold: Boolean = false) = TextView(this).apply { text = t; textSize = sz; setTextColor(c); if (bold) typeface = Typeface.DEFAULT_BOLD }

    // ---------- bubble ----------
    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        if (bubble != null) return
        val b = tv("✦", 20f).apply { gravity = Gravity.CENTER; alpha = .85f; background = glass(23, true).apply { shape = GradientDrawable.OVAL } }
        val p = lp(0, 46.dp(), 46.dp()).apply { gravity = Gravity.TOP or Gravity.START; x = 0; y = 120.dp() }
        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        b.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = p.x; oy = p.y; moved = false; b.alpha = 1f }
                MotionEvent.ACTION_MOVE -> { val dx = e.rawX - sx; val dy = e.rawY - sy; if (Math.abs(dx) + Math.abs(dy) > 12) moved = true
                    if (moved) { p.x = ox + dx.toInt(); p.y = oy + dy.toInt(); wm.updateViewLayout(b, p) } }
                MotionEvent.ACTION_UP -> { b.alpha = .85f
                    if (!moved) { if (panel == null) openPanel() else closePanel() }
                    else { val sw = resources.displayMetrics.widthPixels; val tx = if (p.x + 23.dp() < sw / 2) 0 else sw - 46.dp()
                        ValueAnimator.ofInt(p.x, tx).apply { duration = 220; addUpdateListener { p.x = it.animatedValue as Int; try { wm.updateViewLayout(b, p) } catch (_: Exception) {} }; start() } } }
            }
            true
        }
        wm.addView(b, p); bubble = b; bubbleLp = p
    }

    // ---------- panel ----------
    private val tabs = listOf("⚡ Performa", "🧰 Alat", "🎵 Media", "🎙️ Suara", "⚙️ Sistem")
    private data class Tile(val id: String, val ico: String, val name: String)

    private fun openPanel() {
        if (panel != null) return
        accent = Store.accents[Store.accent(this)].toInt()
        val dm = resources.displayMetrics; val sw = dm.widthPixels; val sh = dm.heightPixels
        mode = Store.side(this)
        panelW = if (mode == 2) sw - 24.dp() else (sw * 0.62f).toInt().coerceIn(340.dp(), 700.dp()).coerceAtMost(sw - 20.dp())
        val root = FrameLayout(this).apply { setBackgroundColor(0x44000000); setOnClickListener { closePanel() } }
        val bd = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = glass(28); isClickable = true; setPadding(16.dp(), 12.dp(), 16.dp(), 12.dp()) }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(tv("✦ Spacein", 19f, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(tv("✕", 18f, 0xCCFFFFFF.toInt()).apply { setPadding(14.dp(), 6.dp(), 6.dp(), 6.dp()); setOnClickListener { closePanel() } })
        bd.addView(head)
        statTv = tv(stats(), 11.5f, 0xB3FFFFFF.toInt()).apply { setPadding(0, 2.dp(), 0, 10.dp()) }
        bd.addView(statTv)
        tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bd.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(tabRow) })
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 10.dp(), 0, 0) }
        bd.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(content) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val fl = when (mode) {
            2 -> FrameLayout.LayoutParams(panelW, (sh * 0.64f).toInt(), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = 10.dp() }
            1 -> FrameLayout.LayoutParams(panelW, -1, Gravity.START).apply { setMargins(10.dp(), 10.dp(), 0, 10.dp()) }
            else -> FrameLayout.LayoutParams(panelW, -1, Gravity.END).apply { setMargins(0, 10.dp(), 10.dp(), 10.dp()) }
        }
        root.addView(bd, fl)
        wm.addView(root, lp(WindowManager.LayoutParams.FLAG_BLUR_BEHIND).apply { if (Build.VERSION.SDK_INT >= 31) blurBehindRadius = 40 })
        panel = root; body = bd
        when (mode) { 0 -> bd.translationX = panelW + 40.dp().toFloat(); 1 -> bd.translationX = -(panelW + 40.dp()).toFloat(); else -> bd.translationY = -sh.toFloat() }
        bd.animate().translationX(0f).translationY(0f).setDuration(320).setInterpolator(DecelerateInterpolator()).start()
        buildTabs(); fillTab(); h.removeCallbacks(statLoop); h.post(statLoop)
    }

    private fun closePanel() {
        val p = panel ?: return; val b = body ?: return
        panel = null
        val a = b.animate().setDuration(240)
        when (mode) { 0 -> a.translationX(panelW + 40.dp().toFloat()); 1 -> a.translationX(-(panelW + 40.dp()).toFloat()); else -> a.translationY(-b.height.toFloat() - 40.dp()) }
        a.withEndAction { try { wm.removeView(p) } catch (_: Exception) {} }.start()
    }

    private fun buildTabs() {
        tabRow!!.removeAllViews()
        tabs.forEachIndexed { i, t ->
            tabRow!!.addView(tv(t, 12.5f, if (i == tab) Color.WHITE else 0xCCFFFFFF.toInt(), i == tab).apply {
                setPadding(16.dp(), 8.dp(), 16.dp(), 8.dp()); background = glass(18, i == tab)
                setOnClickListener { tab = i; buildTabs(); fillTab() } },
                LinearLayout.LayoutParams(-2, -2).apply { rightMargin = 8.dp() })
        }
    }

    private fun tilesFor(t: Int): List<Tile> = when (t) {
        0 -> listOf(Tile("boost", "🚀", "Boost RAM"), Tile("licin", "🧊", "Layar Licin"), Tile("mc", "🎮", "Grafik MC"), Tile("dnd", "🔕", "Mode Fokus"),
            Tile("rot", "🔒", "Kunci Rotasi"), Tile("awake", "💡", "Layar Nyala"), Tile("eye", "👁️", "Filter Mata"), Tile("dim", "🌙", "Redupkan"))
        1 -> listOf(Tile("ss", "📸", "Screenshot"), Tile("macro", "👆", "Makro Tap"), Tile("mspeed", "⏱️", "Makro ${mInt}ms"), Tile("cross", "🎯", "Crosshair"),
            Tile("cstyle", "◎", "Gaya Crosshair"), Tile("fps", "📊", "FPS Meter"), Tile("hud", "🧾", "HUD Info"), Tile("torch", "🔦", "Senter"),
            Tile("sw", "⏲️", "Stopwatch"), Tile("t1", "⏳", "Timer 1 mnt"), Tile("t3", "⏳", "Timer 3 mnt"), Tile("t5", "⏳", "Timer 5 mnt"),
            Tile("t10", "⏳", "Timer 10 mnt"), Tile("t15", "⏳", "Timer 15 mnt"), Tile("tclr", "🗑️", "Hapus Timer"))
        2 -> listOf(Tile("pp", "⏯️", "Putar / Jeda"), Tile("prev", "⏮️", "Lagu Sebelum"), Tile("next", "⏭️", "Lagu Lanjut"), Tile("mute", "🔇", "Bisukan Media"),
            Tile("volup", "🔊", "Volume +"), Tile("voldn", "🔉", "Volume −"), Tile("wifi", "📶", "Wi-Fi"), Tile("bt", "🔵", "Bluetooth"), Tile("bat", "🔋", "Baterai"))
        else -> listOf(Tile("home", "🛰️", "Buka Spacein"), Tile("side", "↔️", "Panel: " + listOf("Kanan", "Kiri", "Atas")[Store.side(this)]),
            Tile("close", "✕", "Tutup Panel"), Tile("exit", "⏻", "Matikan Spacein"))
    }

    private fun isActive(id: String) = on[id] == true || (id == "macro" && macroState != 0) || (id == "sw" && tMode == 2) || (id.startsWith("t") && id.length > 1 && id[1].isDigit() && tMode == 1 && false)

    private fun tile(ico: String, name: String, active: Boolean, click: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = glass(20, active); setPadding(4.dp(), 8.dp(), 4.dp(), 8.dp())
        addView(tv(ico, 22f).apply { gravity = Gravity.CENTER })
        addView(tv(name, 11.5f).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, 4.dp(), 0, 0) })
        setOnTouchListener { v, e -> when (e.action) { MotionEvent.ACTION_DOWN -> v.animate().scaleX(.94f).scaleY(.94f).setDuration(80).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start() }; false }
        setOnClickListener { click() }
    }

    private fun cols() = (panelW / 125.dp()).coerceIn(3, 6)

    private fun grid(items: List<View>) {
        val c = cols()
        items.chunked(c).forEach { row ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.forEach { r.addView(it, LinearLayout.LayoutParams(0, 74.dp(), 1f).apply { setMargins(4.dp(), 4.dp(), 4.dp(), 4.dp()) }) }
            repeat(c - row.size) { r.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
            content!!.addView(r)
        }
    }

    private fun fillTab() {
        val c = content ?: return; c.removeAllViews()
        if (tab == 3) { voiceTab(); return }
        grid(tilesFor(tab).map { t -> tile(t.ico, t.name, isActive(t.id)) { handle(t.id) } })
    }

    private val presets = listOf(
        Triple("👩 Cewek", 1.35f, false), Triple("🎀 Cewek Imut", 1.6f, false), Triple("👨 Cowok", 0.88f, false), Triple("💪 Cowok Berat", 0.7f, false),
        Triple("🧔 Bapak-bapak", 0.75f, false), Triple("👩‍🦱 Ibu-ibu", 1.2f, false), Triple("🧒 Anak Kecil", 1.75f, false), Triple("🧓 Kakek", 0.6f, false),
        Triple("👵 Nenek", 1.12f, false), Triple("🤖 Robot", 1.0f, true), Triple("👹 Monster", 0.5f, false), Triple("🐿️ Chipmunk", 2.0f, false),
        Triple("👽 Alien", 1.4f, true), Triple("🗿 Raksasa", 0.4f, false))

    private fun voiceTab() {
        val c = content!!
        c.addView(tv(if (voice.current != null) "Aktif: ${voice.current}" else "Pilih suara atau atur pitch sendiri", 12f, 0xCCFFFFFF.toInt()).apply { setPadding(4.dp(), 0, 0, 6.dp()) })
        val items = presets.map { (n, p, r) -> tile(n.substringBefore(' '), n.substringAfter(' '), voice.current == n) {
            if (!Perm.mic(this)) toast("Izinkan mikrofon di Settings Spacein") else { voice.start(n, p, r); toast("Suara: $n"); fillTab() } } }.toMutableList()
        items.add(tile("⏹️", "Matikan", false) { voice.stop(); fillTab() })
        grid(items)
        val label = tv("Pitch custom: x1.00", 12f, 0xCCFFFFFF.toInt()).apply { setPadding(4.dp(), 12.dp(), 0, 0) }
        c.addView(label)
        c.addView(SeekBar(this).apply { max = 180; progress = 60
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    val v = 0.4f + p / 100f; label.text = "Pitch custom: x%.2f".format(v)
                    if (!u) return
                    if (!Perm.mic(this@OverlayService)) { toast("Izinkan mikrofon di Settings Spacein"); return }
                    if (voice.current != "Custom") voice.start("Custom", v, false) else voice.setPitch(v)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            }) })
        c.addView(tv("Pakai headset supaya suara tidak menggema.", 10.5f, 0x99FFFFFF.toInt()).apply { setPadding(4.dp(), 8.dp(), 0, 0) })
    }

    // ---------- stats ----------
    private fun stats(): String {
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
        val bi = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lv = bi?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0; val tp = (bi?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val pg = if (ping < 0) "offline" else "$ping ms"
        return "🕒 ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())}  •  🧠 ${mi.availMem / 1048576} MB  •  🔋 $lv%  •  🌡 $tp°C  •  📶 $pg"
    }
    private val statLoop = object : Runnable { override fun run() {
        if (panel == null && !ov.containsKey("hud")) return
        val s = stats(); statTv?.text = s; (ov["hud"] as? TextView)?.text = s
        Thread { ping = try { val t = System.nanoTime(); Socket().use { it.connect(InetSocketAddress("8.8.8.8", 53), 1200) }; ((System.nanoTime() - t) / 1_000_000).toInt() } catch (_: Exception) { -1 } }.start()
        h.postDelayed(this, 2500) } }

    // ---------- actions ----------
    private fun handle(id: String) {
        when (id) {
            "boost" -> boost()
            "ss" -> { closePanel(); h.postDelayed({ if (!SpaceAccessibility.shot()) toast("Aktifkan Aksesibilitas Spacein dulu") }, 450) }
            "macro" -> macroStep()
            "mspeed" -> { mInt = when (mInt) { 40L -> 70L; 70L -> 120L; else -> 40L }; fillTab() }
            "cstyle" -> { crossStyle = (crossStyle + 1) % 3; if (on["cross"] == true) apply("cross", true); toast("Gaya crosshair diganti") }
            "sw" -> startTimer(0, 2)
            "t1" -> startTimer(60, 1); "t3" -> startTimer(180, 1); "t5" -> startTimer(300, 1); "t10" -> startTimer(600, 1); "t15" -> startTimer(900, 1)
            "tclr" -> clearTimer()
            "pp" -> media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); "prev" -> media(KeyEvent.KEYCODE_MEDIA_PREVIOUS); "next" -> media(KeyEvent.KEYCODE_MEDIA_NEXT)
            "volup" -> (getSystemService(AUDIO_SERVICE) as AudioManager).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "voldn" -> (getSystemService(AUDIO_SERVICE) as AudioManager).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "wifi" -> startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "bt" -> startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "bat" -> startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "home" -> startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "side" -> { Store.setSide(this, (Store.side(this) + 1) % 3); val p = panel; if (p != null) { try { wm.removeView(p) } catch (_: Exception) {}; panel = null; openPanel(); tab = 4; buildTabs(); fillTab() } }
            "close" -> closePanel()
            "exit" -> { closePanel(); cleanup(); stopSelf() }
            else -> { val v = !(on[id] ?: false); on[id] = v; apply(id, v); fillTab() }
        }
        if (id.startsWith("t") || id == "sw" || id == "tclr") fillTab()
    }

    private fun media(code: Int) { val am = getSystemService(AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)) }

    private fun needWrite(id: String): Boolean { if (Perm.write(this)) return false; on[id] = false; toast("Izinkan ubah setelan sistem"); Perm.openWrite(this); return true }

    private fun apply(id: String, v: Boolean) {
        when (id) {
            "licin" -> { if (needWrite(id)) return; Settings.System.putInt(contentResolver, "pointer_speed", if (v) 7 else 0) }
            "rot" -> { if (needWrite(id)) return; Settings.System.putInt(contentResolver, "accelerometer_rotation", if (v) 0 else 1) }
            "mc" -> { if (needWrite(id)) return
                if (v) { oldRefresh = Settings.System.getFloat(contentResolver, "min_refresh_rate", 0f) to Settings.System.getFloat(contentResolver, "peak_refresh_rate", 0f)
                    Settings.System.putFloat(contentResolver, "min_refresh_rate", 120f); Settings.System.putFloat(contentResolver, "peak_refresh_rate", 120f)
                } else oldRefresh?.let { Settings.System.putFloat(contentResolver, "min_refresh_rate", it.first); Settings.System.putFloat(contentResolver, "peak_refresh_rate", it.second) } }
            "dnd" -> { val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                if (!nm.isNotificationPolicyAccessGranted) { on[id] = false; toast("Izinkan Jangan Ganggu"); Perm.openDnd(this) }
                else nm.setInterruptionFilter(if (v) NotificationManager.INTERRUPTION_FILTER_NONE else NotificationManager.INTERRUPTION_FILTER_ALL) }
            "awake" -> bubbleLp?.let { p -> p.flags = if (v) p.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON else p.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv(); bubble?.let { wm.updateViewLayout(it, p) } }
            "eye" -> if (v) addOv("eye", View(this).apply { setBackgroundColor(0x33FFA000) }, lp(NT)) else rmOv("eye")
            "dim" -> if (v) addOv("dim", View(this).apply { setBackgroundColor(0x88000000.toInt()) }, lp(NT)) else rmOv("dim")
            "torch" -> try { val cm = getSystemService(CAMERA_SERVICE) as CameraManager; cm.setTorchMode(cm.cameraIdList[0], v) } catch (_: Exception) { on[id] = false; toast("Senter tidak tersedia") }
            "mute" -> (getSystemService(AUDIO_SERVICE) as AudioManager).adjustStreamVolume(AudioManager.STREAM_MUSIC, if (v) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0)
            "cross" -> if (v) { val d = 22.dp(); val f = FrameLayout(this)
                val red = 0xFFFF2D55.toInt()
                when (crossStyle) {
                    0 -> f.addView(View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(red) } }, FrameLayout.LayoutParams(7.dp(), 7.dp(), Gravity.CENTER))
                    1 -> f.addView(View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setStroke(2.dp(), red) } }, FrameLayout.LayoutParams(20.dp(), 20.dp(), Gravity.CENTER))
                    else -> { f.addView(View(this).apply { setBackgroundColor(red) }, FrameLayout.LayoutParams(2.dp(), 18.dp(), Gravity.CENTER)); f.addView(View(this).apply { setBackgroundColor(red) }, FrameLayout.LayoutParams(18.dp(), 2.dp(), Gravity.CENTER)) }
                }
                addOv("cross", f, lp(NT, d, d).apply { gravity = Gravity.CENTER })
            } else rmOv("cross")
            "hud" -> if (v) { addOv("hud", tv(stats(), 12f).apply { setPadding(14.dp(), 6.dp(), 14.dp(), 6.dp()); background = glass(16) }, lp(NT, -2, -2).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 8.dp() })
                h.removeCallbacks(statLoop); h.post(statLoop) } else rmOv("hud")
            "fps" -> if (v) { val t = tv("-- FPS", 12f, 0xFF35F2A0.toInt()).apply { setPadding(10.dp(), 4.dp(), 10.dp(), 4.dp()); background = glass(12) }
                addOv("fps", t, lp(NT, -2, -2).apply { gravity = Gravity.TOP or Gravity.END; x = 14.dp(); y = 8.dp() })
                var last = 0L; var frames = 0
                val cb = object : Choreographer.FrameCallback { override fun doFrame(n: Long) {
                    if (!ov.containsKey("fps")) return; if (last == 0L) last = n; frames++
                    if (n - last >= 1_000_000_000L) { t.text = "$frames FPS"; frames = 0; last = n }
                    Choreographer.getInstance().postFrameCallback(this) } }
                fpsCb = cb; Choreographer.getInstance().postFrameCallback(cb)
            } else { fpsCb?.let { Choreographer.getInstance().removeFrameCallback(it) }; rmOv("fps") }
        }
    }

    private fun boost() {
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val before = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        packageManager.getInstalledApplications(0).filter { it.packageName != packageName && (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }.forEach { am.killBackgroundProcesses(it.packageName) }
        h.postDelayed({ val after = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
            toast("RAM dibersihkan: +${(after - before).coerceAtLeast(0) / 1048576} MB"); statTv?.text = stats() }, 800)
    }

    // ---------- timer ----------
    private val tick = object : Runnable { override fun run() {
        if (tMode == 0) return
        if (tMode == 1) { tSec--; if (tSec <= 0) { endTimer(); return } } else tSec++
        showTimer(); h.postDelayed(this, 1000) } }
    private fun showTimer() { (ov["timer"] as? TextView)?.text = (if (tMode == 2) "⏲️ " else "⏳ ") + "%02d:%02d".format(tSec / 60, tSec % 60) }
    private fun startTimer(sec: Long, m: Int) {
        if (tMode == m && m == 2) { clearTimer(); return }
        h.removeCallbacks(tick); tSec = sec; tMode = m
        addOv("timer", tv("", 14f, bold = true).apply { setPadding(14.dp(), 6.dp(), 14.dp(), 6.dp()); background = glass(16, true) }, lp(NT, -2, -2).apply { gravity = Gravity.TOP or Gravity.START; x = 64.dp(); y = 8.dp() })
        showTimer(); h.postDelayed(tick, 1000); closePanel()
    }
    private fun clearTimer() { tMode = 0; h.removeCallbacks(tick); rmOv("timer") }
    private fun endTimer() {
        tMode = 0; (ov["timer"] as? TextView)?.text = "⏰ Waktu habis!"
        try { (getSystemService(VIBRATOR_SERVICE) as Vibrator).vibrate(VibrationEffect.createOneShot(700, VibrationEffect.DEFAULT_AMPLITUDE)) } catch (_: Exception) {}
        try { ToneGenerator(AudioManager.STREAM_ALARM, 90).startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 800) } catch (_: Exception) {}
        h.postDelayed({ rmOv("timer") }, 4000)
    }

    // ---------- macro ----------
    @SuppressLint("ClickableViewAccessibility")
    private fun macroStep() {
        when (macroState) {
            0 -> { val t = tv("👆", 20f).apply { gravity = Gravity.CENTER; background = glass(25, true).apply { shape = GradientDrawable.OVAL } }
                val p = lp(0, 50.dp(), 50.dp()).apply { gravity = Gravity.TOP or Gravity.START; x = resources.displayMetrics.widthPixels / 2; y = resources.displayMetrics.heightPixels / 2 }
                var sx = 0f; var sy = 0f; var ox = 0; var oy = 0
                t.setOnTouchListener { _, e -> when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = p.x; oy = p.y }
                    MotionEvent.ACTION_MOVE -> { p.x = ox + (e.rawX - sx).toInt(); p.y = oy + (e.rawY - sy).toInt(); wm.updateViewLayout(t, p) } }; true }
                addOv("target", t, p); macroState = 1; closePanel(); toast("Geser 👆 ke tombol, lalu buka menu → Makro Tap untuk mulai") }
            1 -> { if (SpaceAccessibility.inst == null) { toast("Aktifkan Aksesibilitas Spacein dulu"); return }
                val t = ov["target"] ?: return; val p = t.layoutParams as WindowManager.LayoutParams
                p.flags = p.flags or NT; wm.updateViewLayout(t, p); macroState = 2; closePanel()
                val loop = object : Runnable { override fun run() { if (macroState != 2) return
                    val loc = IntArray(2); t.getLocationOnScreen(loc); SpaceAccessibility.tap(loc[0] + t.width / 2f, loc[1] + t.height / 2f); h.postDelayed(this, mInt) } }
                h.post(loop); toast("Makro jalan • buka menu lagi untuk stop") }
            else -> { macroState = 0; rmOv("target"); toast("Makro berhenti"); fillTab() }
        }
    }

    private fun cleanup() {
        voice.stop(); macroState = 0; clearTimer()
        listOf("licin", "mc", "dnd", "cross", "fps", "eye", "dim", "torch", "mute", "rot").forEach { if (on[it] == true) try { apply(it, false) } catch (_: Exception) {} }
        ov.keys.toList().forEach { rmOv(it) }
        listOf(bubble, panel).forEach { v -> v?.let { try { wm.removeView(it) } catch (_: Exception) {} } }
        bubble = null; panel = null
    }
    override fun onDestroy() { cleanup(); super.onDestroy() }
}
