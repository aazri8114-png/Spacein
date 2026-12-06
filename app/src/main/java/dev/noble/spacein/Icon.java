package dev.noble.spacein;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Ikon garis buatan sendiri, koordinat 24x24. */
class Icon extends Drawable {
    private final String name;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Icon(String name) {
        this.name = name;
        p.setColor(Color.WHITE);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.8f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    private void line(Canvas c, float... v) {
        Path path = new Path();
        path.moveTo(v[0], v[1]);
        for (int i = 2; i < v.length; i += 2) path.lineTo(v[i], v[i + 1]);
        c.drawPath(path, p);
    }

    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        c.save();
        c.translate(b.left, b.top);
        c.scale(b.width() / 24f, b.height() / 24f);
        switch (name) {
            case "home": line(c, 3,11, 12,3, 21,11); line(c, 5,10, 5,20, 19,20, 19,10); break;
            case "game": c.drawRoundRect(2,7,22,18,5,5,p); line(c, 6,12.5f, 10,12.5f); line(c, 8,10.5f, 8,14.5f);
                c.drawCircle(16,11,0.8f,p); c.drawCircle(18,14,0.8f,p); break;
            case "mic": c.drawRoundRect(9,3,15,14,3,3,p); c.drawArc(5,6,19,18,0,180,false,p); line(c, 12,18, 12,21); break;
            case "gear": c.drawCircle(12,12,3.5f,p); c.drawCircle(12,12,7.5f,p);
                for (int i = 0; i < 8; i++) { line(c, 12,2.5f, 12,4.5f); c.rotate(45,12,12); } break;
            case "camera": c.drawRoundRect(3,7,21,20,3,3,p); c.drawCircle(12,13.5f,3.5f,p); line(c, 8,7, 9.5f,4, 14.5f,4, 16,7); break;
            case "moon": Path m = new Path(); m.moveTo(15,3); m.cubicTo(2,4,3,22,15,21); m.cubicTo(18,21,20,19,21,17);
                m.cubicTo(11,18,9,7,15,3); c.drawPath(m,p); break;
            case "sun": c.drawCircle(12,12,4,p);
                for (int i = 0; i < 8; i++) { line(c, 12,2, 12,4.5f); c.rotate(45,12,12); } break;
            case "eye": c.drawOval(2,6,22,18,p); c.drawCircle(12,12,3,p); break;
            case "lock": c.drawRoundRect(5,11,19,21,3,3,p); c.drawArc(8,3,16,13,180,180,false,p); break;
            case "clock": c.drawCircle(12,12,9,p); line(c, 12,7, 12,12, 16,14); break;
            case "timer": c.drawCircle(12,14,7.5f,p); line(c, 9,2.5f, 15,2.5f); line(c, 12,14, 15,11); break;
            case "torch": line(c, 7,3, 17,3, 15,9, 15,21, 9,21, 9,9, 7,3); line(c, 12,12, 12,14); break;
            case "play": line(c, 7,4, 20,12, 7,20, 7,4); break;
            case "next": line(c, 5,5, 15,12, 5,19, 5,5); line(c, 19,5, 19,19); break;
            case "prev": line(c, 19,5, 9,12, 19,19, 19,5); line(c, 5,5, 5,19); break;
            case "mute": line(c, 3,9, 7,9, 12,5, 12,19, 7,15, 3,15, 3,9); line(c, 15,9, 21,15); line(c, 21,9, 15,15); break;
            case "wifi": c.drawArc(2,5,22,25,225,90,false,p); c.drawArc(6,9,18,21,225,90,false,p); c.drawCircle(12,18,1,p); break;
            case "bt": line(c, 7,7, 17,17, 12,21, 12,3, 17,7, 7,17); break;
            case "battery": c.drawRoundRect(3,8,19,16,2,2,p); line(c, 21,11, 21,13); line(c, 6,11, 6,13); line(c, 9,11, 9,13); break;
            case "rotate": c.drawArc(4,4,20,20,30,300,false,p); line(c, 20,4, 20,9, 15,9); break;
            case "chart": line(c, 4,20, 4,12); line(c, 10,20, 10,6); line(c, 16,20, 16,14); line(c, 3,21, 21,21); break;
            case "plus": line(c, 12,5, 12,19); line(c, 5,12, 19,12); break;
            case "touch": c.drawCircle(12,9,5,p); line(c, 12,9, 12,18, 16,21); break;
            case "storage": c.drawOval(4,3,20,9,p); line(c, 4,6, 4,18); line(c, 20,6, 20,18); c.drawArc(4,15,20,21,0,180,false,p); break;
            case "close": line(c, 6,6, 18,18); line(c, 18,6, 6,18); break;
            case "power": c.drawArc(4,4,20,20,-60,300,false,p); line(c, 12,2, 12,11); break;
            default: line(c, 12,2, 14.5f,9.5f, 22,12, 14.5f,14.5f, 12,22, 9.5f,14.5f, 2,12, 9.5f,9.5f, 12,2);
        }
        c.restore();
    }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
