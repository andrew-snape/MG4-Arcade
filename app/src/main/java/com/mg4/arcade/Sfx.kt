package com.mg4.arcade

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sound effects, made in code rather than loaded from files.
 * Uses the system sound channel at low gain, as SnapeOS does: that works in the car, and music keeps playing.
 */
class Sfx(var on: Boolean) {
    enum class Id { CLICK, PLACE, FIRE, BOOM, BIG_BOOM, DIRT, WIN, LOSE, DRAW }

    private val worker = Executors.newSingleThreadExecutor()
    private val tracks = HashMap<Id, AudioTrack>()

    init { worker.execute { for (id in Id.values()) runCatching { tracks[id] = load(make(id)) }.onFailure { Log.w("MG4_ARCADE", "sound $id: $it") } } }

    fun play(id: Id) {
        if (!on) return
        post { tracks[id]?.run { if (playState != AudioTrack.PLAYSTATE_STOPPED) stop(); reloadStaticData(); play() } }
    }

    fun stopAll() = post { tracks.values.forEach { if (it.playState != AudioTrack.PLAYSTATE_STOPPED) it.stop() } }

    fun release() { post { tracks.values.forEach { it.release() }; tracks.clear() }; worker.shutdown() }

    private fun post(job: () -> Unit) {
        if (!worker.isShutdown) worker.execute { runCatching(job).onFailure { Log.w("MG4_ARCADE", "sound: $it") } }
    }

    private fun load(pcm: ShortArray): AudioTrack {
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
        t.write(pcm, 0, pcm.size)
        t.setVolume(GAIN)
        return t
    }

    private fun make(id: Id): ShortArray = when (id) {
        Id.CLICK -> tone(0.05f, 0.4f, 880f)
        Id.PLACE -> thud(0.16f, 190f, 0.25f)
        Id.FIRE -> thud(0.32f, 260f, 0.7f)
        Id.BOOM -> thud(0.7f, 95f, 1f)
        Id.BIG_BOOM -> thud(1.3f, 60f, 1f)
        Id.DIRT -> thud(0.45f, 70f, 0.35f)
        Id.WIN -> tone(0.13f, 0.5f, 523f, 659f, 784f, 1047f)
        Id.LOSE -> tone(0.18f, 0.5f, 392f, 330f, 262f)
        Id.DRAW -> tone(0.16f, 0.5f, 440f, 440f)
    }

    /** Chiptune-style square notes. */
    private fun tone(each: Float, level: Float, vararg notes: Float): ShortArray {
        val n = (each * RATE).toInt()
        return ShortArray(n * notes.size) { i ->
            val t = (i % n).toFloat() / RATE
            val square = if ((t * notes[i / n]) % 1f < 0.5f) 1f else -1f
            val fade = min(1f, min(i % n, n - i % n) / 90f) * exp(-t * 5)
            (square * fade * level * 14_000).toInt().toShort()
        }
    }

    /** A falling low note mixed with softened noise: shots, bangs and discs landing. */
    private fun thud(seconds: Float, pitch: Float, noise: Float): ShortArray {
        val n = (seconds * RATE).toInt()
        val rnd = Random(7)
        var soft = 0f
        var phase = 0.0
        return ShortArray(n) { i ->
            val p = i.toFloat() / n
            soft += (rnd.nextFloat() * 2 - 1 - soft) * (0.35f - 0.3f * p)
            phase += 2 * PI * pitch * (1 - 0.6f * p) / RATE
            val v = (soft * noise * 1.6f + sin(phase).toFloat() * 0.7f) * exp(-4.5f * p) * min(1f, i / 40f) * min(1f, (n - i) / 200f)
            (v.coerceIn(-1f, 1f) * 28_000).toInt().toShort()
        }
    }

    private companion object { const val RATE = 22_050; const val GAIN = 0.3f }
}
