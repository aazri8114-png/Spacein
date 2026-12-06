package dev.noble.spacein;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.NotificationManager;
import android.content.ContentValues;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.util.*;

public class MainActivity extends Activity {
    private int tab = 0, preset = 1;
    private FrameLayout root;
    private LinearLayout content;
    private View picker;
    private volatile boolean recording;
    private boolean splash;
    private short[] voice;
    private AudioTrack track;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) tab = state.getInt("tab");
        splash = state == null;
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override protected void onResume() {
        super.onResume();
        if (picker == null) render();
        if (splash) showSplash();
    }

    private void showSplash() {
        splash = false;
        Intro intro = new Intro(this, "Ruang game kamu");
        root.addView(intro);
        Runnable close = () -> intro.animate().alpha(0f).scaleX(1.15f).scaleY(1.15f).setDuration(350)
                .withEndAction(() -> {
                    if (intro.getParent() != null) ((ViewGroup) intro.getParent()).removeView(intro);
                }).start();
        intro.setOnClickListener(v -> close.run());
        intro.postDelayed(close, 2300);
    }

    @Override protected void onPause() {
        super.onPause();
        recording = false;
        stopSound();
    }

    @Override public void onBackPressed() {
        if (picker != null) { picker = null; render(); }
        else if (tab != 0) { tab = 0; render(); }
        else super.onBackPressed();
    }

    private int dp(int v) { return Ui.dp(this, v); }

    private void render() {
        root = new FrameLayout(this);
        root.addView(new Ui.Space(this));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        content = Ui.column(this);
        content.setPadding(dp(18), dp(22), dp(18), dp(110));
        scroll.addView(content);
        root.addView(scroll);

        LinearLayout nav = new LinearLayout(this);
        nav.setPadding(dp(8), dp(8), dp(8), dp(8));
        nav.setBackground(new Ui.Glass(this, 34, 0xB0141A34));
        String[] names = {"Home", "Game", "Suara", "Settings"};
        String[] icons = {"home", "game", "mic", "gear"};
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            LinearLayout item = Ui.tile(this, icons[i], names[i], i == tab, v -> {
                tab = index;
                recording = false;
                stopSound();
                render();
            });
            if (i != tab) item.setBackground(null);
            item.setPadding(0, dp(8), 0, 0);
            nav.addView(item, new LinearLayout.LayoutParams(0, dp(58), 1));
        }
        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        bottom.setMargins(dp(16), 0, dp(16), dp(14));
        root.addView(nav, bottom);
        setContentView(root);

        if (tab == 0) home(); else if (tab == 1) games(); else if (tab == 2) voicePage(); else settings();
        content.setAlpha(0f);
        content.animate().alpha(1f).setDuration(220).start();
    }

    private void header(String title, String sub) {
        content.addView(Ui.title(this, title, 32));
        content.addView(Ui.text(this, sub, 14, Ui.MUTED));
    }

    private LinearLayout section(String title) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, title, 17));
        content.addView(card);
        return card;
    }

    private View tile(String icon, String label, Runnable action) {
        return Ui.tile(this, icon, label, false, v -> action.run());
    }

    private void home() {
        header("Spacein", "Halo, " + Ui.prefs(this).getString("nick", "Gamer"));
        String last = Ui.prefs(this).getString("last", null);
        if (last != null && getPackageManager().getLaunchIntentForPackage(last) != null)
            content.addView(Ui.button(this, "Lanjut main " + label(last), true, v -> play(last)));

        ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(mem);
        Intent bat = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level = bat == null ? 0 : bat.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
        float temp = bat == null ? 0 : bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        LinearLayout status = section("Status HP");
        List<View> stats = new ArrayList<>();
        stats.add(stat(String.format(Locale.US, "%.1f GB", mem.availMem / 1e9), "RAM kosong"));
        stats.add(stat(level + "%", "Baterai"));
        stats.add(stat(temp + "°", "Suhu"));
        stats.add(stat(String.format(Locale.US, "%.0f GB", fs.getAvailableBytes() / 1e9), "Memori sisa"));
        stats.add(stat(Ui.prefs(this).getInt("launches", 0) + "x", "Main"));
        stats.add(stat(Ui.prefs(this).getLong("playtime", 0) / 60 + " mnt", "Total sesi"));
        Ui.grid(status, stats, 3);

        LinearLayout perm = section("Izin");
        List<View> p = new ArrayList<>();
        p.add(Ui.tile(this, "game", "Tombol melayang", Settings.canDrawOverlays(this),
                v -> own(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)));
        p.add(Ui.tile(this, "moon", "Jangan Ganggu",
                getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted(),
                v -> system(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));
        p.add(Ui.tile(this, "sun", "Kecerahan & rotasi", Settings.System.canWrite(this),
                v -> own(Settings.ACTION_MANAGE_WRITE_SETTINGS)));
        Ui.grid(perm, p, 3);
        perm.addView(Ui.text(this, "Kotak berwarna berarti izin sudah aktif.", 12, Ui.MUTED));

        LinearLayout tools = section("Alat");
        List<View> t = new ArrayList<>();
        t.add(tile("touch", "Tes sentuh", () -> startActivity(new Intent(this, TouchTestActivity.class))));
        t.add(tile("wifi", "Wi-Fi", () -> system(Settings.ACTION_WIFI_SETTINGS)));
        t.add(tile("bt", "Bluetooth", () -> system(Settings.ACTION_BLUETOOTH_SETTINGS)));
        t.add(tile("battery", "Hemat baterai", () -> system(Settings.ACTION_BATTERY_SAVER_SETTINGS)));
        t.add(tile("storage", "Penyimpanan", () -> system(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)));
        t.add(tile("eye", "Layar", () -> system(Settings.ACTION_DISPLAY_SETTINGS)));
        t.add(tile("mute", "Suara HP", () -> system(Settings.ACTION_SOUND_SETTINGS)));
        t.add(tile("gear", "Aplikasi", () -> system(Settings.ACTION_APPLICATION_SETTINGS)));
        t.add(tile("play", "Buka panel", () -> startOverlay(true)));
        t.add(tile("power", "Matikan panel", () -> stopService(new Intent(this, OverlayService.class))));
        Ui.grid(tools, t, 3);
    }

    private View stat(String value, String label) {
        LinearLayout l = Ui.column(this);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, dp(10), 0, dp(10));
        l.setBackground(new Ui.Glass(this, 20, 0x10FFFFFF));
        l.addView(Ui.title(this, value, 17));
        l.addView(Ui.text(this, label, 11, Ui.MUTED));
        return l;
    }

    private void system(String action) {
        try { startActivity(new Intent(action)); }
        catch (Exception e) { toast("Menu ini tidak ada di HP kamu"); }
    }

    private void own(String action) {
        try { startActivity(new Intent(action, Uri.parse("package:" + getPackageName()))); }
        catch (Exception e) { system(action); }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    // ---------- GAME ----------

    private Set<String> saved() {
        return new HashSet<>(Ui.prefs(this).getStringSet("games", new HashSet<>()));
    }

    private void games() {
        header("Game", "Tap untuk main, tekan lama untuk menghapus");
        PackageManager pm = getPackageManager();
        List<View> items = new ArrayList<>();
        List<String> sorted = new ArrayList<>(saved());
        sorted.sort((a, b) -> plays(b) - plays(a));
        for (String pkg : sorted) {
            try {
                ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                View item = appTile(pm.getApplicationIcon(info), pm.getApplicationLabel(info) + "\n" + plays(pkg) + "x main", false);
                ((TextView) ((ViewGroup) item).getChildAt(1)).setLines(3);
                item.setOnClickListener(v -> play(pkg));
                item.setOnLongClickListener(v -> {
                    Set<String> s = saved();
                    s.remove(pkg);
                    Ui.prefs(this).edit().putStringSet("games", s).apply();
                    toast("Dihapus dari Spacein");
                    render();
                    return true;
                });
                items.add(item);
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
        if (items.isEmpty()) section("Belum ada game").addView(
                Ui.text(this, "Tambahkan game yang ada di HP kamu.", 14, Ui.MUTED));
        else Ui.grid(content, items, 3);
        content.addView(Ui.button(this, "+  ADD GAME", true, v -> pick()));
    }

    private View appTile(Drawable image, String label, boolean selected) {
        LinearLayout t = Ui.column(this);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(14), dp(6), dp(10));
        t.setBackground(new Ui.Glass(this, 26, selected ? Ui.alpha(Ui.accent(this), 190) : 0x16FFFFFF));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(image);
        t.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView name = Ui.text(this, label, 12, Color.WHITE);
        name.setGravity(Gravity.CENTER);
        name.setLines(2);
        t.addView(name);
        Ui.press(t);
        return t;
    }

    private void pick() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = new ArrayList<>(pm.queryIntentActivities(main, 0));
        apps.removeIf(a -> a.activityInfo.packageName.equals(getPackageName()));
        Map<ResolveInfo, String> labels = new HashMap<>();
        Map<ResolveInfo, Drawable> icons = new HashMap<>();
        for (ResolveInfo a : apps) {
            labels.put(a, a.loadLabel(pm).toString());
            icons.put(a, a.loadIcon(pm));
        }
        apps.sort((a, b) -> {
            boolean x = a.activityInfo.applicationInfo.category == ApplicationInfo.CATEGORY_GAME;
            boolean y = b.activityInfo.applicationInfo.category == ApplicationInfo.CATEGORY_GAME;
            if (x != y) return x ? -1 : 1;
            return labels.get(a).compareToIgnoreCase(labels.get(b));
        });
        Set<String> chosen = saved();

        FrameLayout page = new FrameLayout(this);
        page.addView(new Ui.Space(this));
        page.setClickable(true);
        LinearLayout column = Ui.column(this);
        column.setPadding(dp(14), dp(18), dp(14), dp(14));
        column.addView(Ui.title(this, "Pilih game", 28));
        EditText search = new EditText(this);
        search.setHint("Cari nama game...");
        search.setSingleLine(true);
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(Ui.MUTED);
        search.setPadding(dp(18), dp(13), dp(18), dp(13));
        search.setBackground(new Ui.Glass(this, 24, 0x20FFFFFF));
        column.addView(search, Ui.margins(this, new LinearLayout.LayoutParams(-1, -2), 0, 8));
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = Ui.column(this);
        scroll.addView(list);
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            list.removeAllViews();
            String q = search.getText().toString().toLowerCase();
            List<View> items = new ArrayList<>();
            for (ResolveInfo a : apps) {
                if (!labels.get(a).toLowerCase().contains(q)) continue;
                String pkg = a.activityInfo.packageName;
                View item = appTile(icons.get(a), labels.get(a), chosen.contains(pkg));
                item.setOnClickListener(v -> {
                    if (!chosen.remove(pkg)) chosen.add(pkg);
                    v.setBackground(new Ui.Glass(this, 26,
                            chosen.contains(pkg) ? Ui.alpha(Ui.accent(this), 190) : 0x16FFFFFF));
                });
                items.add(item);
            }
            Ui.grid(list, items, 3);
        };
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { fill[0].run(); }
            public void afterTextChanged(Editable s) { }
        });
        fill[0].run();
        column.addView(Ui.button(this, "SIMPAN", true, v -> {
            Ui.prefs(this).edit().putStringSet("games", chosen).apply();
            picker = null;
            render();
        }));
        column.addView(Ui.button(this, "Batal", false, v -> { picker = null; render(); }));
        page.addView(column);
        picker = page;
        root.addView(page);
        page.setTranslationY(dp(500));
        page.animate().translationY(0).setDuration(280).start();
    }

    private boolean startOverlay(boolean open) {
        if (!Settings.canDrawOverlays(this)) {
            toast("Aktifkan izin tombol melayang dulu");
            own(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
            return false;
        }
        startForegroundService(new Intent(this, OverlayService.class)
                .setAction(open ? OverlayService.OPEN : null));
        return true;
    }

    private void play(String pkg) {
        Intent game = getPackageManager().getLaunchIntentForPackage(pkg);
        if (game == null) { toast("Game tidak bisa dibuka"); return; }
        if (!Settings.canDrawOverlays(this)) { startOverlay(false); return; }
        startForegroundService(new Intent(this, OverlayService.class).setAction(OverlayService.SESSION));
        Ui.prefs(this).edit().putInt("launches", Ui.prefs(this).getInt("launches", 0) + 1)
                .putInt("plays_" + pkg, plays(pkg) + 1).putString("last", pkg).apply();
        if (Ui.prefs(this).getBoolean("intro", true))
            startActivity(new Intent(this, IntroActivity.class).putExtra("pkg", pkg).putExtra("name", label(pkg)));
        else startActivity(game);
    }

    private int plays(String pkg) { return Ui.prefs(this).getInt("plays_" + pkg, 0); }

    private String label(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return "game";
        }
    }

    private void toggle(LinearLayout parent, String label, String key, boolean def) {
        boolean on = Ui.prefs(this).getBoolean(key, def);
        parent.addView(Ui.button(this, label + (on ? ":  ON" : ":  OFF"), on, v -> {
            Ui.prefs(this).edit().putBoolean(key, !on).apply();
            render();
        }));
    }

    // ---------- SUARA ----------

    private void voicePage() {
        header("Ubah Suara", "Rekam, pilih karakter, putar, lalu kirim");
        LinearLayout record = section("1. Rekam (maks. 30 detik)");
        TextView state = Ui.text(this, voice == null ? "Belum ada rekaman"
                : "Rekaman " + voice.length / Voice.RATE + " detik siap", 13, Ui.MUTED);
        record.addView(state);
        record.addView(Ui.button(this, recording ? "STOP" : "MULAI REKAM", true, v -> {
            if (recording) { recording = false; return; }
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2);
                return;
            }
            stopSound();
            ((TextView) v).setText("STOP");
            state.setText("Merekam...");
            record();
        }));

        LinearLayout pick = section("2. Pilih suara (" + Voice.NAMES.length + ")");
        List<View> items = new ArrayList<>();
        for (int i = 0; i < Voice.NAMES.length; i++) {
            final int index = i;
            TextView b = Ui.button(this, Voice.NAMES[i], i == preset, v -> {
                preset = index;
                for (int k = 0; k < items.size(); k++)
                    items.get(k).setBackground(new Ui.Glass(this, 22,
                            k == preset ? Ui.alpha(Ui.accent(this), 170) : 0x14FFFFFF));
                playVoice();
            });
            b.setTextSize(12);
            b.setLines(2);
            b.setPadding(dp(4), dp(10), dp(4), dp(10));
            items.add(b);
        }
        Ui.grid(pick, items, 3);

        LinearLayout out = section("3. Dengar dan kirim");
        out.addView(Ui.button(this, "PUTAR", true, v -> playVoice()));
        out.addView(Ui.button(this, "Stop", false, v -> stopSound()));
        out.addView(Ui.button(this, "Simpan & kirim", false, v -> shareVoice()));
        out.addView(Ui.text(this, "Untuk kirim rekaman. Tidak mengubah mic voice chat di dalam game.",
                12, Ui.MUTED));
    }

    private void record() {
        recording = true;
        new Thread(() -> {
            int size = Math.max(4096, AudioRecord.getMinBufferSize(Voice.RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT));
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            AudioRecord mic = null;
            try {
                mic = new AudioRecord(MediaRecorder.AudioSource.MIC, Voice.RATE,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size);
                mic.startRecording();
                byte[] buffer = new byte[2048];
                while (recording && data.size() < Voice.RATE * 2 * 30) {
                    int n = mic.read(buffer, 0, buffer.length);
                    if (n <= 0) break;
                    data.write(buffer, 0, n);
                }
            } catch (Exception ignored) {
            } finally {
                if (mic != null) mic.release();
            }
            byte[] bytes = data.toByteArray();
            short[] pcm = new short[bytes.length / 2];
            java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
            runOnUiThread(() -> {
                recording = false;
                if (pcm.length > Voice.RATE / 4) voice = pcm;
                else toast("Rekaman terlalu pendek");
                if (tab == 2 && picker == null) render();
            });
        }).start();
    }

    private void playVoice() {
        if (voice == null || recording) { toast("Rekam suara dulu"); return; }
        stopSound();
        short[] out = Voice.apply(voice, preset);
        track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(Voice.RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(out.length * 2).build();
        track.write(out, 0, out.length);
        track.play();
    }

    private void stopSound() {
        if (track != null) track.release();
        track = null;
    }

    private void shareVoice() {
        if (voice == null || recording) { toast("Rekam suara dulu"); return; }
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Audio.Media.DISPLAY_NAME, "Spacein_" + System.currentTimeMillis() + ".wav");
            v.put(MediaStore.Audio.Media.MIME_TYPE, "audio/x-wav");
            v.put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/Spacein");
            Uri uri = getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v);
            try (OutputStream o = getContentResolver().openOutputStream(uri)) {
                o.write(Voice.wav(Voice.apply(voice, preset)));
            }
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("audio/*")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Kirim suara"));
        } catch (Exception e) {
            toast("Gagal menyimpan suara");
        }
    }

    // ---------- SETTINGS ----------

    private void settings() {
        header("Settings", "Atur Spacein");
        LinearLayout profile = section("Nama gamer");
        EditText nick = new EditText(this);
        nick.setSingleLine(true);
        nick.setText(Ui.prefs(this).getString("nick", "Gamer"));
        nick.setTextColor(Color.WHITE);
        nick.setPadding(dp(18), dp(12), dp(18), dp(12));
        nick.setBackground(new Ui.Glass(this, 22, 0x20FFFFFF));
        profile.addView(nick);
        profile.addView(Ui.button(this, "Simpan nama", true, v -> {
            String n = nick.getText().toString().trim();
            Ui.prefs(this).edit().putString("nick", n.isEmpty() ? "Gamer" : n).apply();
            toast("Nama disimpan");
        }));

        LinearLayout intro = section("Intro");
        toggle(intro, "Intro sebelum game", "intro", true);
        toggle(intro, "Suara intro", "sound", true);
        intro.addView(Ui.button(this, "Lihat animasi", false, v -> showSplash()));

        LinearLayout auto = section("Otomatis saat main");
        toggle(auto, "Jangan Ganggu", "auto_dnd", false);
        toggle(auto, "HUD info", "auto_hud", false);
        toggle(auto, "Layar tetap nyala", "auto_awake", true);
        toggle(auto, "Pengingat istirahat 45 menit", "remind_break", false);
        toggle(auto, "Peringatan HP panas", "remind_heat", true);
        toggle(auto, "Peringatan baterai lemah", "remind_battery", true);
        LinearLayout theme = section("Warna tema");
        List<View> colors = new ArrayList<>();
        for (int i = 0; i < Ui.ACCENTS.length; i++) {
            final int index = i;
            TextView b = Ui.button(this, Ui.ACCENT_NAMES[i], false, v -> {
                Ui.prefs(this).edit().putInt("accent", index).apply();
                render();
            });
            b.setBackground(new Ui.Glass(this, 22, Ui.alpha(Ui.ACCENTS[i],
                    i == Ui.prefs(this).getInt("accent", 0) ? 230 : 80)));
            colors.add(b);
        }
        Ui.grid(theme, colors, 3);

        LinearLayout bubble = section("Tombol melayang");
        Ui.slider(bubble, "Ukuran", 36, 80, Ui.prefs(this).getInt("size", 52),
                n -> Ui.prefs(this).edit().putInt("size", n).apply());
        Ui.slider(bubble, "Ketebalan (%)", 30, 100, Ui.prefs(this).getInt("alpha", 85),
                n -> Ui.prefs(this).edit().putInt("alpha", n).apply());
        bubble.addView(Ui.text(this, "Berlaku setelah panel dimatikan lalu dinyalakan lagi.", 12, Ui.MUTED));

        LinearLayout about = section("Tentang Spacein");
        about.addView(Ui.text(this, "Pengembang: azribahtiar\nTikTok: realajriinii\nTelegram: nobledevelopment\nVersi 3.0",
                15, Color.WHITE));
        about.addView(Ui.button(this, "Traktir Admin", true, v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/62895629156497?text="
                        + Uri.encode("min send qr gw mau traktir 😋"))));
            } catch (Exception e) {
                toast("Tidak ada aplikasi untuk membuka link");
            }
        }));
    }
}
