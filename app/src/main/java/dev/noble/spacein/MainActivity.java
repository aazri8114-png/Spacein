package dev.noble.spacein;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private int tab = 0;
    private LinearLayout content;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) tab = state.getInt("tab");
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override protected void onResume() { super.onResume(); render(); }

    private void render() {
        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout nav = Ui.column(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        nav.setBackgroundColor(Ui.CARD);
        String[] names = {"Home", "Game", "Settings"};
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            nav.addView(Ui.button(this, names[i], i == tab ? Ui.accent(this) : Ui.BG,
                    v -> { tab = index; render(); }));
        }
        root.addView(nav, new LinearLayout.LayoutParams(Ui.dp(this, 130), -1));

        ScrollView scroll = new ScrollView(this);
        content = Ui.column(this);
        content.setPadding(Ui.dp(this, 24), Ui.dp(this, 16), Ui.dp(this, 24), Ui.dp(this, 16));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1));
        setContentView(root);

        if (tab == 0) home(); else if (tab == 1) games(); else settings();
    }

    private void home() {
        content.addView(Ui.title(this, "SPACEIN"));
        content.addView(Ui.text(this, "Ruang game kamu", 14, Ui.MUTED));

        LinearLayout perm = Ui.card(this);
        perm.addView(Ui.title(this, "Izin"));
        boolean overlay = Settings.canDrawOverlays(this);
        perm.addView(Ui.button(this, overlay ? "Tombol melayang: AKTIF" : "Izinkan tombol melayang",
                overlay ? Ui.BG : Ui.accent(this), v -> askOverlay()));
        boolean dnd = getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted();
        perm.addView(Ui.button(this, dnd ? "Jangan Ganggu: DIIZINKAN" : "Izinkan mode Jangan Ganggu",
                dnd ? Ui.BG : Ui.accent(this),
                v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))));
        content.addView(perm);

        LinearLayout tools = Ui.card(this);
        tools.addView(Ui.title(this, "Alat"));
        tools.addView(Ui.button(this, "Tes layar sentuh", Ui.accent(this),
                v -> startActivity(new Intent(this, TouchTestActivity.class))));
        tools.addView(Ui.button(this, "Pengaturan baterai HP", Ui.accent(this),
                v -> startActivity(new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))));
        tools.addView(Ui.button(this, "Cek penyimpanan", Ui.accent(this),
                v -> startActivity(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))));
        tools.addView(Ui.button(this, "Matikan tombol melayang", Ui.BG,
                v -> stopService(new Intent(this, OverlayService.class))));
        content.addView(tools);
    }

    private Set<String> saved() {
        return new HashSet<>(Ui.prefs(this).getStringSet("games", new HashSet<>()));
    }

    private void games() {
        content.addView(Ui.title(this, "Game Kamu"));
        PackageManager pm = getPackageManager();
        int count = 0;
        for (String pkg : saved()) {
            try {
                ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                LinearLayout row = Ui.card(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                ImageView icon = new ImageView(this);
                icon.setImageDrawable(pm.getApplicationIcon(info));
                row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
                TextView name = Ui.text(this, pm.getApplicationLabel(info).toString(), 16, Color.WHITE);
                name.setPadding(Ui.dp(this, 14), 0, 0, 0);
                row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                View play = Ui.button(this, "MAIN", Ui.accent(this), v -> play(pkg));
                row.addView(play, new LinearLayout.LayoutParams(Ui.dp(this, 100), -2));
                row.setOnClickListener(v -> play(pkg));
                row.setOnLongClickListener(v -> { remove(pkg); return true; });
                content.addView(row);
                count++;
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
        if (count == 0) content.addView(Ui.text(this, "Belum ada game. Tambahkan dulu.", 15, Ui.MUTED));
        else content.addView(Ui.text(this, "Tekan lama untuk menghapus.", 12, Ui.MUTED));
        content.addView(Ui.button(this, "+ ADD GAME", Ui.accent(this), v -> pick()));
    }

    private void pick() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = new ArrayList<>(pm.queryIntentActivities(main, 0));
        apps.removeIf(a -> a.activityInfo.packageName.equals(getPackageName()));
        // Game ditaruh paling atas, sisanya urut nama
        apps.sort((a, b) -> {
            boolean x = a.activityInfo.applicationInfo.category == ApplicationInfo.CATEGORY_GAME;
            boolean y = b.activityInfo.applicationInfo.category == ApplicationInfo.CATEGORY_GAME;
            if (x != y) return x ? -1 : 1;
            return a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString());
        });
        String[] labels = new String[apps.size()];
        boolean[] checked = new boolean[apps.size()];
        Set<String> chosen = saved();
        for (int i = 0; i < apps.size(); i++) {
            labels[i] = apps.get(i).loadLabel(pm).toString();
            checked[i] = chosen.contains(apps.get(i).activityInfo.packageName);
        }
        new AlertDialog.Builder(this).setTitle("Pilih game")
                .setMultiChoiceItems(labels, checked, (d, i, on) -> {
                    String pkg = apps.get(i).activityInfo.packageName;
                    if (on) chosen.add(pkg); else chosen.remove(pkg);
                })
                .setPositiveButton("Simpan", (d, w) -> {
                    Ui.prefs(this).edit().putStringSet("games", chosen).apply();
                    render();
                })
                .setNegativeButton("Batal", null).show();
    }

    private void remove(String pkg) {
        new AlertDialog.Builder(this).setMessage("Hapus dari Spacein?")
                .setPositiveButton("Hapus", (d, w) -> {
                    Set<String> s = saved();
                    s.remove(pkg);
                    Ui.prefs(this).edit().putStringSet("games", s).apply();
                    render();
                })
                .setNegativeButton("Batal", null).show();
    }

    private void askOverlay() {
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    private void play(String pkg) {
        if (!Settings.canDrawOverlays(this)) { askOverlay(); return; }
        Intent game = getPackageManager().getLaunchIntentForPackage(pkg);
        if (game == null) {
            Toast.makeText(this, "Game tidak bisa dibuka", Toast.LENGTH_SHORT).show();
            return;
        }
        startForegroundService(new Intent(this, OverlayService.class));
        startActivity(game);
    }

    private void settings() {
        content.addView(Ui.title(this, "Tampilan Aplikasi"));
        LinearLayout look = Ui.card(this);
        int a = Ui.prefs(this).getInt("accent", 0);
        look.addView(Ui.button(this, "Warna tema: " + Ui.ACCENT_NAMES[a], Ui.accent(this), v -> {
            Ui.prefs(this).edit().putInt("accent", (a + 1) % Ui.ACCENTS.length).apply();
            render();
        }));
        slider(look, "Ukuran tombol melayang", "size", 36, 80, 52);
        slider(look, "Transparansi tombol (%)", "alpha", 30, 100, 85);
        look.addView(Ui.text(this, "Berlaku saat tombol melayang dinyalakan ulang.", 12, Ui.MUTED));
        content.addView(look);

        LinearLayout about = Ui.card(this);
        about.addView(Ui.title(this, "Tentang Spacein"));
        about.addView(Ui.text(this, "Pengembang: azribahtiar\nTikTok: realajriinii\nTelegram: nobledevelopment\nVersi 1.0", 15, Color.WHITE));
        about.addView(Ui.button(this, "Traktir Admin", Ui.accent(this), v -> open(
                "https://wa.me/62895629156497?text=" + Uri.encode("min send qr gw mau traktir 😋"))));
        content.addView(about);
    }

    private void slider(LinearLayout parent, String label, String key, int min, int max, int def) {
        int now = Ui.prefs(this).getInt(key, def);
        TextView t = Ui.text(this, label + ": " + now, 14, Color.WHITE);
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(now);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                t.setText(label + ": " + v);
                Ui.prefs(MainActivity.this).edit().putInt(key, v).apply();
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        parent.addView(t);
        parent.addView(bar, new ViewGroup.LayoutParams(-1, -2));
    }

    private void open(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "Tidak ada aplikasi untuk membuka link", Toast.LENGTH_SHORT).show();
        }
    }
}
