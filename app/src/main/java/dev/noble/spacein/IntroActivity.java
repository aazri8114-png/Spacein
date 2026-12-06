package dev.noble.spacein;

import android.app.Activity;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

/** Intro Spacein, setelah itu baru game dibuka (game menampilkan intronya sendiri). */
public class IntroActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable go = this::launch;
    private AudioTrack sound;
    private boolean launched;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String name = Ui.prefs(this).getString("nick", "Gamer");
        String game = getIntent().getStringExtra("name");
        Intro view = new Intro(this, "Selamat main " + game + ", " + name);
        view.setOnClickListener(v -> launch());
        setContentView(view);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        if (Ui.prefs(this).getBoolean("sound", true)) chime();
    }

    @Override protected void onResume() { super.onResume(); handler.postDelayed(go, 2800); }

    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(go); }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (sound != null) sound.release();
    }

    private void launch() {
        if (launched) return;
        launched = true;
        Intent game = getPackageManager().getLaunchIntentForPackage(getIntent().getStringExtra("pkg"));
        if (game != null) startActivity(game);
        finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void chime() {
        int rate = 22050;
        short[] pcm = new short[rate * 2];
        double[] notes = {392, 523.25, 659.25, 783.99};
        for (int n = 0; n < notes.length; n++)
            for (int i = n * rate / 6; i < pcm.length; i++) {
                double t = (i - n * rate / 6) / (double) rate;
                pcm[i] += (short) (4500 * Math.sin(2 * Math.PI * notes[n] * t)
                        * Math.min(1, t * 60) * Math.exp(-3 * t));
            }
        sound = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.length * 2).build();
        sound.write(pcm, 0, pcm.length);
        sound.play();
    }
}
