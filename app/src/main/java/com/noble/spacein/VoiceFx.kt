package com.noble.spacein

import android.annotation.SuppressLint
import android.media.*
import kotlin.math.PI
import kotlin.math.sin

class VoiceFx {
    @Volatile private var run = false
    private var th: Thread? = null
    var current: String? = null

    @SuppressLint("MissingPermission")
    fun start(name: String, pitch: Float, robot: Boolean) {
        stop(); run = true; current = name
        th = Thread {
            val sr = 16000
            val min = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 2)
            val trk = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(min * 2).setTransferMode(AudioTrack.MODE_STREAM).build()
            try { trk.playbackParams = PlaybackParams().setPitch(pitch).setSpeed(1f) } catch (_: Exception) {}
            val buf = ShortArray(min / 2); var ph = 0.0
            rec.startRecording(); trk.play()
            while (run) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) continue
                if (robot) for (i in 0 until n) { ph += 2 * PI * 60 / sr; buf[i] = (buf[i] * (0.4 + 0.6 * sin(ph))).toInt().toShort() }
                trk.write(buf, 0, n)
            }
            try { rec.stop(); rec.release(); trk.stop(); trk.release() } catch (_: Exception) {}
        }.also { it.start() }
    }
    fun stop() { run = false; th?.join(300); th = null; current = null }
}
