package dev.noble.spacein;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** Animasi pembuka: bintang melesat, cincin, logo, lalu nama. */
class Intro extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Icon star = new Icon("star");
    private final String line;
    private long start;

    Intro(Context c, String line) {
        super(c);
        this.line = line;
        setClickable(true);
    }

    private static float ease(float v) {
        v = Math.max(0, Math.min(1, v));
        return 1 - (1 - v) * (1 - v) * (1 - v);
    }

    @Override protected void onDraw(Canvas c) {
        if (start == 0) start = SystemClock.uptimeMillis();
        float t = (SystemClock.uptimeMillis() - start) / 1000f;
        float w = getWidth(), h = getHeight(), cx = w / 2, cy = h * 0.42f, u = Math.min(w, h);
        int accent = Ui.accent(getContext());
        c.drawColor(Ui.BG);

        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(cx, cy, u * 0.8f, Ui.alpha(accent, (int) (150 * ease(t))),
                accent & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 90; i++) {
            double angle = i * 2.39996;
            float d = ((i * 37 % 100) / 100f + t * 0.55f) % 1f;
            float far = d * d * Math.max(w, h) * 0.75f;
            float x = (float) Math.cos(angle), y = (float) Math.sin(angle);
            p.setColor(Ui.alpha(Color.WHITE, (int) (200 * d)));
            p.setStrokeWidth(1 + d * 4);
            c.drawLine(cx + x * far, cy + y * far, cx + x * far * 1.08f, cy + y * far * 1.08f, p);
        }

        float grow = ease(t / 0.8f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 0.008f);
        for (int i = 0; i < 3; i++) {
            float r = u * (0.15f + i * 0.045f) * grow;
            p.setColor(Ui.alpha(i == 1 ? accent : Color.WHITE, 200 - i * 55));
            c.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), t * (140 - i * 90) + i * 80, 230, false, p);
        }

        int size = (int) (u * 0.2f * grow);
        c.save();
        c.rotate((1 - grow) * -180, cx, cy);
        star.setBounds((int) cx - size / 2, (int) cy - size / 2, (int) cx + size / 2, (int) cy + size / 2);
        star.draw(c);
        c.restore();

        float text = ease((t - 0.6f) / 0.6f);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        p.setColor(Ui.alpha(Color.WHITE, (int) (255 * text)));
        p.setTextSize(u * 0.11f);
        p.setLetterSpacing(0.55f - 0.3f * text);
        c.drawText("SPACEIN", cx, h * 0.76f, p);
        p.setLetterSpacing(0.05f);
        p.setTextSize(u * 0.042f);
        p.setColor(Ui.alpha(Ui.MUTED, (int) (255 * ease((t - 1.1f) / 0.5f))));
        c.drawText(line, cx, h * 0.84f, p);

        float bar = ease(t / 2.6f), half = w * 0.18f;
        p.setStrokeWidth(u * 0.012f);
        p.setColor(0x30FFFFFF);
        c.drawLine(cx - half, h * 0.91f, cx + half, h * 0.91f, p);
        p.setColor(accent);
        c.drawLine(cx - half, h * 0.91f, cx - half + 2 * half * bar, h * 0.91f, p);
        postInvalidateOnAnimation();
    }
}
