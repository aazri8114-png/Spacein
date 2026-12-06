package dev.noble.spacein;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

public class OverlayService extends Service {
    static final String GRANT = "grant", STOP = "stop", OPEN = "open", SESSION = "session";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private ImageView bubble;
    private TextView hud;
    private View filter, dim;
    private boolean torch = false;
    private long timerEnd = 0, born;
    private int ticks = 0;
    private boolean session, restoreDnd;
    private long nextBreak, nextHeat, nextBattery;
    private View menu;
    private TextView info;
    private WindowManager.LayoutParams bubbleParams;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private String ping = "...";
    private long timerStart = 0;
    private boolean keepOn = false;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        wm = getSystemService(WindowManager.class);
        born = SystemClock.elapsedRealtime();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("overlay", "Spacein", NotificationManager.IMPORTANCE_LOW));
    }

    private void foreground(boolean capture) {
        PendingIntent stop = PendingIntent.getService(this, 0,
                new Intent(this, OverlayService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "overlay")
                .setSmallIcon(R.drawable.ic_logo).setContentTitle("Spacein aktif")
                .addAction(new Notification.Action.Builder(null, "Matikan", stop).build()).build();
        int type = 0;
        if (Build.VERSION.SDK_INT >= 34) type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
        if (capture) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
        startForeground(1, n, type);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        String action = intent == null ? null : intent.getAction();
        if (STOP.equals(action)) { stopSelf(); return START_NOT_STICKY; }
        foreground(GRANT.equals(action) || projection != null);
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY; }
        if (bubble == null) addBubble();
        if (OPEN.equals(action) && menu == null) showMenu();
        if (SESSION.equals(action)) startSession();
        if (GRANT.equals(action)) setupCapture(intent.getIntExtra("code", 0), intent.getParcelableExtra("data"));
        return START_NOT_STICKY;
    }

    private WindowManager.LayoutParams params(int w, int h) {
        return new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
    }

    private void addBubble() {
        int size = Ui.dp(this, Ui.prefs(this).getInt("size", 52));
        bubble = new ImageView(this);
        bubble.setImageDrawable(new Icon("star"));
        bubble.setBackground(new Ui.Glass(this, 40, Ui.alpha(Ui.accent(this), 200)));
        int pad = size / 5;
        bubble.setPadding(pad, pad, pad, pad);
        bubble.setAlpha(Ui.prefs(this).getInt("alpha", 85) / 100f);
        bubbleParams = params(size, size);
        bubbleParams.gravity = Gravity.TOP | Gravity.START;
        bubbleParams.y = Ui.dp(this, 80);
        bubble.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY; int startX, startY; boolean moved;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = e.getRawX(); downY = e.getRawY();
                    startX = bubbleParams.x; startY = bubbleParams.y; moved = false;
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (Math.abs(dx) + Math.abs(dy) > Ui.dp(OverlayService.this, 8)) moved = true;
                    if (moved) {
                        bubbleParams.x = startX + (int) dx;
                        bubbleParams.y = startY + (int) dy;
                        wm.updateViewLayout(bubble, bubbleParams);
                    }
                } else if (e.getAction() == MotionEvent.ACTION_UP && !moved) {
                    if (menu == null) showMenu(); else hideMenu();
                }
                return true;
            }
        });
        wm.addView(bubble, bubbleParams);
    }

    private void showMenu() {
        boolean wide = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(0x55000000);
        screen.setOnClickListener(v -> hideMenu());

        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 14));
        box.setBackground(new Ui.Glass(this, 30, 0xCC131933));
        box.setClickable(true);

        box.addView(Ui.title(this, "Spacein", 20));
        info = Ui.text(this, "", 12, Ui.MUTED);
        box.addView(info);

        AudioManager audio = getSystemService(AudioManager.class);
        List<View> tiles = new ArrayList<>();
        tiles.add(item("camera", "Screenshot", false, this::screenshot));
        tiles.add(item("moon", "Jangan Ganggu", dndOn(), () -> { toggleDnd(); refresh(); }));
        tiles.add(item("lock", "Layar nyala", keepOn, () -> { toggleKeepOn(); refresh(); }));
        tiles.add(item("chart", "HUD info", hud != null, () -> { toggleHud(); refresh(); }));
        tiles.add(item("eye", "Filter mata", filter != null, () -> {
            filter = toggleShade(filter, 0x55FF8A00); refresh(); }));
        tiles.add(item("moon", "Redupkan", dim != null, () -> {
            dim = toggleShade(dim, 0x99000000); refresh(); }));
        tiles.add(item("torch", "Senter", torch, () -> { toggleTorch(); refresh(); }));
        tiles.add(item("rotate", "Kunci rotasi", rotationLocked(), () -> { toggleRotation(); refresh(); }));
        tiles.add(item("clock", "Stopwatch", timerStart != 0, () -> {
            timerStart = timerStart == 0 ? SystemClock.elapsedRealtime() : 0; refresh(); }));
        tiles.add(item("timer", "Timer 1 mnt", false, () -> countdown(60)));
        tiles.add(item("timer", "Timer 3 mnt", false, () -> countdown(180)));
        tiles.add(item("timer", "Timer 5 mnt", false, () -> countdown(300)));
        tiles.add(item("timer", "Timer 10 mnt", false, () -> countdown(600)));
        tiles.add(item("timer", "Timer 15 mnt", false, () -> countdown(900)));
        tiles.add(item("close", "Hapus timer", false, () -> { timerEnd = 0; timerStart = 0; refresh(); }));
        tiles.add(item("prev", "Lagu sebelum", false, () -> media(KeyEvent.KEYCODE_MEDIA_PREVIOUS)));
        tiles.add(item("play", "Putar / jeda", false, () -> media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)));
        tiles.add(item("next", "Lagu lanjut", false, () -> media(KeyEvent.KEYCODE_MEDIA_NEXT)));
        tiles.add(item("mute", "Bisukan media", audio.isStreamMute(AudioManager.STREAM_MUSIC), () -> {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0); refresh(); }));
        tiles.add(item("wifi", "Wi-Fi", false, () -> openSettings(Settings.ACTION_WIFI_SETTINGS)));
        tiles.add(item("bt", "Bluetooth", false, () -> openSettings(Settings.ACTION_BLUETOOTH_SETTINGS)));
        tiles.add(item("battery", "Baterai", false, () -> openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS)));
        tiles.add(item("mic", "Ubah suara", false, this::openApp));
        tiles.add(item("home", "Buka Spacein", false, this::openApp));
        tiles.add(item("close", "Tutup panel", false, this::hideMenu));
        tiles.add(item("power", "Matikan", false, () -> stopSelf()));
        Ui.grid(box, tiles, wide ? 8 : 4);

        Ui.slider(box, "Volume media", 0, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                audio.getStreamVolume(AudioManager.STREAM_MUSIC),
                n -> audio.setStreamVolume(AudioManager.STREAM_MUSIC, n, 0));
        if (Settings.System.canWrite(this))
            Ui.slider(box, "Kecerahan", 1, 255,
                    Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128), n -> {
                        Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
                        Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, n);
                    });

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        top.setMargins(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        screen.addView(scroll, top);
        menu = screen;
        WindowManager.LayoutParams p = params(-1, -1);
        if (Build.VERSION.SDK_INT >= 31) {
            p.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            p.setBlurBehindRadius(40);
        }
        wm.addView(menu, p);
        scroll.setTranslationY(-getResources().getDisplayMetrics().heightPixels);
        scroll.animate().translationY(0).setDuration(300).start();
        startTick();
    }

    private View item(String icon, String label, boolean on, Runnable action) {
        return Ui.tile(this, icon, label, on, v -> action.run());
    }

    private void hideMenu() {
        if (menu != null) wm.removeView(menu);
        menu = null;
    }

    private void refresh() {
        if (menu == null) return;
        hideMenu();
        showMenu();
        ((ViewGroup) menu).getChildAt(0).animate().cancel();
        ((ViewGroup) menu).getChildAt(0).setTranslationY(0);
    }

    private void startTick() {
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            if (menu == null && hud == null && timerEnd == 0 && !session) return;
            ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
            getSystemService(ActivityManager.class).getMemoryInfo(mem);
            Intent bat = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int level = bat == null ? 0 : bat.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
            float temp = bat == null ? 0 : bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            String clock = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date());
            String s = clock + "  |  RAM " + mem.availMem / 1048576 + " MB  |  Baterai " + level
                    + "%  |  " + temp + "°C  |  Ping " + ping;
            long now = SystemClock.elapsedRealtime();
            if (timerStart != 0) s += "  |  Stopwatch " + time((now - timerStart) / 1000);
            if (timerEnd != 0) {
                if (now >= timerEnd) { timerEnd = 0; toast("Waktu timer habis!"); }
                else s += "  |  Timer " + time((timerEnd - now + 999) / 1000);
            }
            remind(now, level, temp);
            if (menu != null) info.setText(s);
            if (hud != null) hud.setText(s);
            if (ticks++ % 3 == 0) measurePing();
            handler.postDelayed(this, 1000);
        }
    };

    private void startSession() {
        session = true;
        SharedPreferences prefs = Ui.prefs(this);
        nextBreak = SystemClock.elapsedRealtime() + 45 * 60000L;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (prefs.getBoolean("auto_dnd", false) && nm.isNotificationPolicyAccessGranted() && !dndOn()) {
            toggleDnd();
            restoreDnd = true;
        }
        if (prefs.getBoolean("auto_hud", false) && hud == null) toggleHud();
        if (prefs.getBoolean("auto_awake", true) && !keepOn) toggleKeepOn();
        startTick();
    }

    private void remind(long now, int level, float temp) {
        if (!session) return;
        SharedPreferences prefs = Ui.prefs(this);
        if (prefs.getBoolean("remind_break", false) && now >= nextBreak) {
            nextBreak = now + 45 * 60000L;
            toast("Udah 45 menit, istirahat sebentar ya");
        }
        if (prefs.getBoolean("remind_heat", true) && temp >= 42 && now >= nextHeat) {
            nextHeat = now + 5 * 60000L;
            toast("HP panas (" + temp + "°C). Istirahatkan dulu");
        }
        if (prefs.getBoolean("remind_battery", true) && level > 0 && level <= 15 && now >= nextBattery) {
            nextBattery = now + 10 * 60000L;
            toast("Baterai tinggal " + level + "%");
        }
    }

    private String time(long sec) {
        return String.format(java.util.Locale.US, "%02d:%02d", sec / 60, sec % 60);
    }

    private void countdown(int seconds) {
        timerEnd = SystemClock.elapsedRealtime() + seconds * 1000L;
        toast("Timer " + seconds / 60 + " menit dimulai");
        startTick();
    }

    /** Lapisan yang tidak menangkap sentuhan. Alpha jendela dibatasi agar sentuhan tetap tembus. */
    private WindowManager.LayoutParams passThrough(int w, int h) {
        WindowManager.LayoutParams p = params(w, h);
        p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        p.alpha = 0.75f;
        return p;
    }

    private View toggleShade(View current, int color) {
        if (current != null) { wm.removeView(current); return null; }
        View v = new View(this);
        v.setBackgroundColor(color);
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        int side = Math.max(m.widthPixels, m.heightPixels) + Ui.dp(this, 200);
        wm.addView(v, passThrough(side, side));
        return v;
    }

    private void toggleHud() {
        if (hud != null) { wm.removeView(hud); hud = null; return; }
        hud = Ui.text(this, "...", 11, Color.WHITE);
        hud.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        hud.setBackground(new Ui.Glass(this, 14, 0xAA101428));
        WindowManager.LayoutParams p = passThrough(-2, -2);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        wm.addView(hud, p);
        startTick();
    }

    private void toggleTorch() {
        try {
            CameraManager cm = getSystemService(CameraManager.class);
            for (String id : cm.getCameraIdList()) {
                if (Boolean.TRUE.equals(cm.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
                    cm.setTorchMode(id, !torch);
                    torch = !torch;
                    return;
                }
            }
            toast("HP ini tidak punya senter");
        } catch (Exception e) {
            toast("Senter sedang dipakai");
        }
    }

    private boolean rotationLocked() {
        return Settings.System.getInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 1) == 0;
    }

    private void toggleRotation() {
        if (!Settings.System.canWrite(this)) { toast("Beri izin Kecerahan & rotasi di Home"); return; }
        boolean locked = rotationLocked();
        if (!locked) Settings.System.putInt(getContentResolver(), Settings.System.USER_ROTATION,
                wm.getDefaultDisplay().getRotation());
        Settings.System.putInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, locked ? 1 : 0);
    }

    private void media(int key) {
        AudioManager audio = getSystemService(AudioManager.class);
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
    }

    private void openSettings(String action) {
        hideMenu();
        try { startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { toast("Menu ini tidak ada di HP kamu"); }
    }

    private void openApp() {
        hideMenu();
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private boolean dndOn() {
        return getSystemService(NotificationManager.class).getCurrentInterruptionFilter()
                != NotificationManager.INTERRUPTION_FILTER_ALL;
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        refresh();
        if (display == null) return;
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        ImageReader old = reader;
        reader = ImageReader.newInstance(m.widthPixels, m.heightPixels, PixelFormat.RGBA_8888, 2);
        display.resize(m.widthPixels, m.heightPixels, m.densityDpi);
        display.setSurface(reader.getSurface());
        old.close();
    }

    private void measurePing() {
        new Thread(() -> {
            long start = SystemClock.elapsedRealtime();
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("1.1.1.1", 443), 2000);
                String result = (SystemClock.elapsedRealtime() - start) + " ms";
                handler.post(() -> ping = result);
            } catch (Exception e) {
                handler.post(() -> ping = "offline");
            }
        }).start();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void toggleDnd() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.isNotificationPolicyAccessGranted()) { toast("Beri izin dulu di menu Home"); return; }
        boolean off = nm.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL;
        nm.setInterruptionFilter(off ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                : NotificationManager.INTERRUPTION_FILTER_ALL);
        toast(off ? "Jangan Ganggu aktif" : "Jangan Ganggu mati");
    }

    private void toggleKeepOn() {
        keepOn = !keepOn;
        if (keepOn) bubbleParams.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        else bubbleParams.flags &= ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        wm.updateViewLayout(bubble, bubbleParams);
        toast(keepOn ? "Layar tetap nyala" : "Layar normal");
    }

    private void setupCapture(int code, Intent data) {
        if (projection != null || data == null) return;
        projection = getSystemService(MediaProjectionManager.class).getMediaProjection(code, data);
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { releaseCapture(); }
        }, handler);
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        reader = ImageReader.newInstance(m.widthPixels, m.heightPixels, PixelFormat.RGBA_8888, 2);
        display = projection.createVirtualDisplay("spacein", m.widthPixels, m.heightPixels,
                m.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.getSurface(), null, handler);
        toast("Izin siap. Tekan Screenshot lagi.");
    }

    private void screenshot() {
        hideMenu();
        if (projection == null) {
            startActivity(new Intent(this, CaptureActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        bubble.setVisibility(View.INVISIBLE);
        // Buang frame lama, lalu tunggu frame baru tanpa menu
        handler.postDelayed(() -> {
            if (reader != null) save();
            if (bubble != null) bubble.setVisibility(View.VISIBLE);
        }, 500);
    }

    private void save() {
        try (Image image = reader.acquireLatestImage()) {
            if (image == null) { toast("Layar belum berubah, coba lagi"); return; }
            Image.Plane plane = image.getPlanes()[0];
            ByteBuffer buffer = plane.getBuffer();
            int rowWidth = plane.getRowStride() / plane.getPixelStride();
            Bitmap raw = Bitmap.createBitmap(rowWidth, image.getHeight(), Bitmap.Config.ARGB_8888);
            raw.copyPixelsFromBuffer(buffer);
            Bitmap shot = Bitmap.createBitmap(raw, 0, 0, image.getWidth(), image.getHeight());
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "Spacein_" + System.currentTimeMillis() + ".png");
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Spacein");
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                shot.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            toast("Tersimpan di Pictures/Spacein");
        } catch (Exception e) {
            toast("Screenshot gagal");
        }
    }

    private void releaseCapture() {
        if (display != null) display.release();
        if (reader != null) reader.close();
        display = null;
        reader = null;
        projection = null;
    }

    @Override public void onDestroy() {
        hideMenu();
        handler.removeCallbacksAndMessages(null);
        if (restoreDnd && dndOn()) toggleDnd();
        if (hud != null) wm.removeView(hud);
        if (filter != null) wm.removeView(filter);
        if (dim != null) wm.removeView(dim);
        hud = null;
        if (torch) toggleTorch();
        Ui.prefs(this).edit().putLong("playtime", Ui.prefs(this).getLong("playtime", 0)
                + (SystemClock.elapsedRealtime() - born) / 1000).apply();
        if (bubble != null) wm.removeView(bubble);
        bubble = null;
        if (projection != null) projection.stop();
        releaseCapture();
        super.onDestroy();
    }
}
