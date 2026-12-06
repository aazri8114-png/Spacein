package dev.noble.spacein;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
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

public class OverlayService extends Service {
    static final String GRANT = "grant", STOP = "stop";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private ImageView bubble;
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
        bubble.setImageResource(R.drawable.ic_logo);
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
        LinearLayout box = Ui.card(this);
        box.addView(Ui.title(this, "Spacein"));
        info = Ui.text(this, "", 13, Color.WHITE);
        box.addView(info);
        int c = Ui.accent(this);
        box.addView(Ui.button(this, "Screenshot", c, v -> screenshot()));
        box.addView(Ui.button(this, "Jangan Ganggu on/off", c, v -> toggleDnd()));
        box.addView(Ui.button(this, "Layar tetap nyala on/off", c, v -> toggleKeepOn()));
        box.addView(Ui.button(this, "Stopwatch mulai/reset", c, v ->
                timerStart = timerStart == 0 ? SystemClock.elapsedRealtime() : 0));
        box.addView(Ui.button(this, "Buka Spacein", c, v -> {
            hideMenu();
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }));
        box.addView(Ui.button(this, "Tutup menu", Ui.BG, v -> hideMenu()));
        box.addView(Ui.button(this, "Matikan Spacein", Ui.BG, v -> stopSelf()));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        menu = scroll;
        WindowManager.LayoutParams p = params(Ui.dp(this, 280), -2);
        p.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        wm.addView(menu, p);
        handler.post(tick);
    }

    private void hideMenu() {
        handler.removeCallbacks(tick);
        if (menu != null) wm.removeView(menu);
        menu = null;
    }

    private final Runnable tick = new Runnable() {
        int n = 0;
        public void run() {
            if (menu == null) return;
            ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
            getSystemService(ActivityManager.class).getMemoryInfo(mem);
            Intent bat = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int level = bat == null ? 0 : bat.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
            float temp = bat == null ? 0 : bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            String s = "RAM kosong: " + mem.availMem / 1048576 + " MB\nBaterai: " + level
                    + "%  Suhu: " + temp + "°C\nPing internet: " + ping;
            if (timerStart != 0) {
                long sec = (SystemClock.elapsedRealtime() - timerStart) / 1000;
                s += "\nStopwatch: " + sec / 60 + "m " + sec % 60 + "d";
            }
            info.setText(s);
            if (n++ % 3 == 0) measurePing();
            handler.postDelayed(this, 1000);
        }
    };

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
        if (bubble != null) wm.removeView(bubble);
        bubble = null;
        if (projection != null) projection.stop();
        releaseCapture();
        super.onDestroy();
    }
}
