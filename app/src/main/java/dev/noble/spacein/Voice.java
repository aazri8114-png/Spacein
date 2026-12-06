package dev.noble.spacein;

/** Pengolah suara sederhana untuk PCM 16-bit mono. */
final class Voice {
    static final int RATE = 16000;
    // nama, pitch, efek
    static final String[] NAMES = {"Asli", "Cewek", "Cewek Imut", "Cowok", "Cowok Berat", "Bapak-bapak",
            "Anak Kecil", "Bayi", "Kakek", "Nenek", "Chipmunk", "Raksasa", "Monster", "Robot", "Robot Cewek",
            "Alien", "Hantu", "Gema", "Gua", "Telepon", "Radio HT", "Megafon", "Bawah Air", "Kipas Angin"};
    private static final float[] PITCH = {1f, 1.35f, 1.55f, 0.85f, 0.72f, 0.78f,
            1.6f, 1.85f, 0.88f, 1.18f, 2.0f, 0.62f, 0.52f, 1f, 1.35f,
            1.45f, 0.92f, 1f, 0.95f, 1f, 1f, 1.05f, 0.9f, 1f};
    private static final String[] FX = {"", "", "", "", "", "",
            "", "", "tremolo", "tremolo", "", "", "growl", "robot", "robot",
            "alien", "ghost", "echo", "cave", "phone", "radio", "mega", "water", "fan"};

    static short[] apply(short[] in, int preset) {
        float[] x = new float[in.length];
        for (int i = 0; i < in.length; i++) x[i] = in[i] / 32768f;
        if (PITCH[preset] != 1f) x = pitch(x, PITCH[preset]);
        x = effect(x, FX[preset]);
        float peak = 0.01f;
        for (float v : x) peak = Math.max(peak, Math.abs(v));
        float gain = Math.min(4f, 0.92f / peak);
        short[] out = new short[x.length];
        for (int i = 0; i < x.length; i++) out[i] = (short) (x[i] * gain * 32767);
        return out;
    }

    /** Ubah nada tanpa mengubah durasi: regangkan (WSOLA) lalu resample. */
    private static float[] pitch(float[] x, float p) {
        int frame = 640, hop = 320, seek = 160;
        float[] long_ = new float[(int) (x.length * p) + frame * 2];
        int previous = 0;
        for (int out = 0; out + frame < long_.length; out += hop) {
            int target = (int) (out / p);
            int best = target;
            if (out > 0) {
                float score = -Float.MAX_VALUE;
                int natural = previous + hop;
                for (int s = Math.max(0, target - seek); s <= target + seek; s += 4) {
                    if (s + frame >= x.length || natural + hop >= x.length) break;
                    float sum = 0;
                    for (int i = 0; i < hop; i += 4) sum += x[s + i] * x[natural + i];
                    if (sum > score) { score = sum; best = s; }
                }
            }
            for (int i = 0; i < frame && best + i < x.length; i++) {
                float w = 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * i / frame);
                long_[out + i] += x[best + i] * w;
            }
            previous = best;
        }
        float[] y = new float[x.length];
        for (int i = 0; i < y.length; i++) {
            float at = i * p;
            int k = (int) at;
            if (k + 1 >= long_.length) break;
            y[i] = long_[k] + (long_[k + 1] - long_[k]) * (at - k);
        }
        return y;
    }

    private static float[] effect(float[] x, String fx) {
        float[] y = x.clone();
        float low = 0, low2 = 0, slow = 0;
        for (int i = 0; i < y.length; i++) {
            double t = i / (double) RATE;
            switch (fx) {
                case "tremolo": y[i] *= (float) (0.75 + 0.25 * Math.sin(2 * Math.PI * 7 * t)); break;
                case "growl": y[i] *= (float) (0.65 + 0.35 * Math.sin(2 * Math.PI * 32 * t)); break;
                case "robot": y[i] *= (float) Math.sin(2 * Math.PI * 55 * t) * 1.4f; break;
                case "alien": y[i] *= (float) Math.sin(2 * Math.PI * (180 + 90 * Math.sin(2 * Math.PI * 4 * t)) * t); break;
                case "ghost": y[i] *= (float) (0.6 + 0.4 * Math.sin(2 * Math.PI * 5 * t));
                    if (i >= 1900) y[i] += y[i - 1900] * 0.55f; break;
                case "echo": if (i >= 4000) y[i] += y[i - 4000] * 0.5f; break;
                case "cave": if (i >= 1100) y[i] += y[i - 1100] * 0.45f;
                    if (i >= 2900) y[i] += y[i - 2900] * 0.3f; break;
                case "phone": case "radio": case "mega":
                    low += 0.7f * (x[i] - low);
                    slow += 0.12f * (low - slow);
                    y[i] = (low - slow) * 1.6f;
                    if (fx.equals("radio")) y[i] = Math.max(-0.25f, Math.min(0.25f, y[i]))
                            + (float) (Math.random() - 0.5) * 0.025f;
                    if (fx.equals("mega")) y[i] = (float) Math.tanh(y[i] * 6);
                    break;
                case "water": low += 0.15f * (x[i] - low); low2 += 0.15f * (low - low2);
                    y[i] = low2 * (float) (0.7 + 0.3 * Math.sin(2 * Math.PI * 9 * t)); break;
                case "fan": y[i] *= Math.sin(2 * Math.PI * 18 * t) > 0 ? 1f : 0.15f; break;
                default: return y;
            }
        }
        return y;
    }

    static byte[] wav(short[] pcm) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(44 + pcm.length * 2)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + pcm.length * 2).put("WAVEfmt ".getBytes());
        b.putInt(16).putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2);
        b.putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(pcm.length * 2);
        for (short s : pcm) b.putShort(s);
        return b.array();
    }
}
