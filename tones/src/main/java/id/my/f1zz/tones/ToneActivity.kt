package id.my.f1zz.tones

import android.app.Activity
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.sin

/** Independent test APK. No focus request, IPC, audio input or changes to system volume. */
class ToneActivity : Activity() {
    private val tracks = mutableListOf<AudioTrack>()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private val game get() = packageName.endsWith(".game")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 140, 48, 48)
        }
        status = TextView(this)
        layout.addView(status)
        fun button(label: String, count: Int, audible: Boolean = false) {
            layout.addView(Button(this).apply {
                text = label
                setOnClickListener { restart(count, audible) }
            })
        }
        button("Silent • one player", 1)
        button("Silent • two players", 2)
        button("Stop", 0)
        button("Audible • one tone", 1, true)
        button("Audible • two tones", 2, true)
        setContentView(layout)
        restart(0)
    }

    private fun stop() {
        handler.removeCallbacksAndMessages(null)
        tracks.forEach { it.release() }
        tracks.clear()
    }

    private fun restart(count: Int, audible: Boolean = false) {
        stop()
        val hz = if (game) 880 else 440
        try {
            repeat(count) { index ->
                val samples = ShortArray(48000) { i ->
                    if (!audible) 0 else (600 * sin(2 * PI * (hz + index * 220) * i / 48000)).toInt().toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(
                        if (game) AudioAttributes.USAGE_GAME else AudioAttributes.USAGE_MEDIA
                    ).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(48000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(samples.size * 2)
                    .build()
                tracks.add(track)
                check(track.write(samples, 0, samples.size) == samples.size)
                check(track.setLoopPoints(0, samples.size, -1) == AudioTrack.SUCCESS)
                track.play()
            }
            if (count > 0) handler.postDelayed({ restart(0) }, 120_000)
            status.text = "${if (audible) "$hz Hz" else "Silent"} • $count playing\nSecond player adds 220 Hz to the base frequency. " +
                "Use low speaker volume. Playback continues in the background for up to two minutes."
        } catch (e: RuntimeException) {
            stop()
            status.text = "Playback failed • ${e.javaClass.simpleName}"
        }
    }

    override fun onDestroy() {
        stop()
        super.onDestroy()
    }
}
