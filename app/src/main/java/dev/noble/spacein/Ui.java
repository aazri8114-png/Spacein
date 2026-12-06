package dev.noble.spacein;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

/** Komponen tampilan bertema kaca. */
final class Ui {
    static final int BG = 0xFF070A18, MUTED = 0xFFAEB8DA;
    static final int[] ACCENTS = {0xFF8B6CFF, 0xFF22C3E6, 0xFFFF5D73, 0xFF35C98A, 0xFFFFA14A, 0xFFF062C0};
    static final String[] ACCENT_NAMES = {"Nebula", "Aqua", "Nova", "Aurora", "Solar", "Sakura"};

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("spacein", 0); }
    static int accent(Context c) { return ACCENTS[prefs(c).getInt("accent", 0) % ACCENTS.length]; }
    static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static int alpha(int color, int a) { return (color & 0x00FFFFFF) | (a << 24); }

    /** Lapisan kaca: isi tembus pandang, kilau atas, dan tepi terang. */
    static class Glass extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float radius, density;
        private final int tint;
        Glass(Context c, int radiusDp, int tint) {
            density = c.getResources().getDisplayMetrics().density;
            radius = radiusDp * density;
            this.tint = tint;
        }
        @Override public void draw(Canvas canvas) {
            RectF r = new RectF(getBounds());
            r.inset(density, density);
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(tint);
            canvas.drawRoundRect(r, radius, radius, p);
            p.setColor(Color.WHITE);
            p.setShader(new LinearGradient(r.left, r.top, r.left, r.bottom,
                    new int[]{0x38FFFFFF, 0x0CFFFFFF, 0x03FFFFFF, 0x16FFFFFF},
                    new float[]{0f, 0.35f, 0.75f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, radius, radius, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(density * 1.2f);
            p.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                    new int[]{0xB0FFFFFF, 0x18FFFFFF, 0x10FFFFFF, 0x70FFFFFF},
                    new float[]{0f, 0.35f, 0.65f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, radius, radius, p);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Latar bola cahaya yang bergerak pelan supaya efek kacanya terasa. */
    static class Space extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Space(Context c) { super(c); }
        private void orb(Canvas c, float x, float y, float r, int color) {
            p.setShader(new RadialGradient(x, y, r, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, r, p);
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            double t = SystemClock.uptimeMillis() / 4000.0;
            int a = accent(getContext());
            c.drawColor(BG);
            orb(c, w * (0.15f + 0.12f * (float) Math.sin(t)), h * 0.16f, w * 0.85f, alpha(a, 150));
            orb(c, w * 0.95f, h * (0.46f + 0.07f * (float) Math.cos(t)), w * 0.75f, 0x7722C3E6);
            orb(c, w * (0.3f + 0.15f * (float) Math.cos(t * 0.7)), h * 0.92f, w * 0.8f, 0x66F062C0);
            p.setShader(null);
            p.setColor(0x66FFFFFF);
            for (int i = 0; i < 60; i++)
                c.drawCircle((i * 197 % 997) / 997f * w, (i * 463 % 991) / 991f * h, i % 3 + 1, p);
            postInvalidateDelayed(50);
        }
    }

    static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, dp(c, 3), 0, dp(c, 3));
        return t;
    }

    static TextView title(Context c, String s, int sp) {
        TextView t = text(c, s, sp, Color.WHITE);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    static void press(View v) {
        v.setOnTouchListener((view, e) -> {
            boolean down = e.getAction() == MotionEvent.ACTION_DOWN;
            if (down || e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL)
                view.animate().scaleX(down ? 0.94f : 1f).scaleY(down ? 0.94f : 1f).setDuration(110).start();
            return false;
        });
    }

    static TextView button(Context c, String s, boolean primary, View.OnClickListener l) {
        TextView b = title(c, s, 14);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 16), dp(c, 13), dp(c, 16), dp(c, 13));
        b.setBackground(new Glass(c, 22, primary ? alpha(accent(c), 170) : 0x14FFFFFF));
        b.setOnClickListener(l);
        press(b);
        b.setLayoutParams(margins(c, new LinearLayout.LayoutParams(-1, -2), 0, 5));
        return b;
    }

    static LinearLayout.LayoutParams margins(Context c, LinearLayout.LayoutParams p, int h, int v) {
        p.setMargins(dp(c, h), dp(c, v), dp(c, h), dp(c, v));
        return p;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setPadding(dp(c, 18), dp(c, 14), dp(c, 18), dp(c, 14));
        l.setBackground(new Glass(c, 28, 0x1AFFFFFF));
        l.setLayoutParams(margins(c, new LinearLayout.LayoutParams(-1, -2), 0, 7));
        return l;
    }

    static LinearLayout tile(Context c, String icon, String label, boolean on, View.OnClickListener l) {
        LinearLayout t = column(c);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 4), dp(c, 12), dp(c, 4), dp(c, 10));
        t.setBackground(new Glass(c, 22, on ? alpha(accent(c), 180) : 0x16FFFFFF));
        ImageView i = new ImageView(c);
        i.setImageDrawable(new Icon(icon));
        t.addView(i, new LinearLayout.LayoutParams(dp(c, 26), dp(c, 26)));
        TextView name = text(c, label, 11, Color.WHITE);
        name.setGravity(Gravity.CENTER);
        name.setLines(2);
        t.addView(name);
        t.setOnClickListener(l);
        press(t);
        return t;
    }

    static void grid(LinearLayout parent, java.util.List<? extends View> items, int columns) {
        Context c = parent.getContext();
        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(c);
                parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            row.addView(items.get(i), margins(c, new LinearLayout.LayoutParams(0, -2, 1), 4, 4));
        }
        for (int i = items.size(); i % columns != 0; i++)
            row.addView(new View(c), margins(c, new LinearLayout.LayoutParams(0, 1, 1), 4, 4));
    }

    static SeekBar slider(LinearLayout parent, String label, int min, int max, int now,
                          java.util.function.IntConsumer change) {
        Context c = parent.getContext();
        TextView t = text(c, label + "  " + now, 13, Color.WHITE);
        SeekBar bar = new SeekBar(c);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(now);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(Color.WHITE);
        thumb.setSize(dp(c, 22), dp(c, 22));
        bar.setThumb(thumb);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent(c)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                t.setText(label + "  " + v);
                if (user) change.accept(v);
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        parent.addView(t);
        parent.addView(bar, new LinearLayout.LayoutParams(-1, dp(c, 36)));
        return bar;
    }
}
