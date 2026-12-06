package dev.noble.spacein;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

/** Layar transparan hanya untuk meminta izin screenshot. */
public class CaptureActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state == null) startActivityForResult(
                getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(), 7);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result == RESULT_OK && data != null)
            startForegroundService(new Intent(this, OverlayService.class)
                    .setAction(OverlayService.GRANT)
                    .putExtra("code", result).putExtra("data", data));
        finish();
    }
}
