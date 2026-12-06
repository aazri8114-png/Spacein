package dev.noble.spacein;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;

public class TouchTestActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(new Pad(this));
    }

    static class Pad extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private MotionEvent last;
        private int most = 0;

        Pad(Context c) { super(c); setBackgroundColor(Ui.BG); }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (last != null) last.recycle();
            last = MotionEvent.obtain(e);
            most = Math.max(most, e.getPointerCount());
            invalidate();
            return true;
        }

        @Override protected void onDraw(Canvas canvas) {
            paint.setColor(Color.WHITE);
            paint.setTextSize(Ui.dp(getContext(), 18));
            canvas.drawText("Sentuh dengan beberapa jari. Maksimal terdeteksi: " + most,
                    Ui.dp(getContext(), 24), Ui.dp(getContext(), 40), paint);
            if (last == null || last.getActionMasked() == MotionEvent.ACTION_UP) return;
            paint.setColor(Ui.accent(getContext()));
            for (int i = 0; i < last.getPointerCount(); i++)
                canvas.drawCircle(last.getX(i), last.getY(i), Ui.dp(getContext(), 36), paint);
        }
    }
}
