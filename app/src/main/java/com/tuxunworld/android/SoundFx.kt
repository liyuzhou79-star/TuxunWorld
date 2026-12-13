package com.tuxunworld.android

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.sin
import kotlin.random.Random

/**
 * Tiny synthesized sound effects: every sample is generated here in code,
 * no audio files are shipped.
 */
object SoundFx {
    /** 0..1 master volume from settings; 0 = muted. */
    @Volatile var volume: Float = 0.9f
    private val executor = Executors.newSingleThreadExecutor()
    private val rnd = Random(7)

    fun playBreak() = play(noiseBurst(0.14f, 900f, 0.85f))
    fun playPlace() = play(tone(180f, 0.07f, 0.6f))
    fun playClick() = play(tone(660f, 0.045f, 0.22f))
    fun playPickup() = play(tone(920f, 0.08f, 0.26f))
    fun playDenied() = play(tone(150f, 0.11f, 0.3f))
    fun playCraft() = play(tone(540f, 0.12f, 0.3f))
    fun playStep() = play(noiseBurst(0.05f, 500f, 0.16f))
    fun playJump() = play(tone(320f, 0.09f, 0.22f))
    fun playSplash() = play(noiseBurst(0.28f, 1400f, 0.4f))
    fun playHurt() = play(tone(210f, 0.13f, 0.42f))
    fun playMonsterHit() = play(noiseBurst(0.1f, 700f, 0.4f))
    fun playMonsterDie() = play(tone(140f, 0.3f, 0.4f))
    fun playDeath() = play(tone(110f, 0.55f, 0.45f))
    fun playToolBreak() = play(noiseBurst(0.22f, 600f, 0.55f))
    fun playSleep() = play(tone(392f, 0.45f, 0.28f))
    fun playEat() = play(noiseBurst(0.16f, 500f, 0.35f))

    private fun noiseBurst(seconds: Float, cutoff: Float, volume: Float): ShortArray {
        val rate = 22050
        val count = (rate * seconds).toInt()
        val out = ShortArray(count)
        var last = 0f
        val alpha = (cutoff / rate).coerceIn(0.02f, 0.9f)
        for (i in 0 until count) {
            val white = rnd.nextFloat() * 2f - 1f
            last += alpha * (white - last)
            val envelope = 1f - i.toFloat() / count
            out[i] = (last * envelope * volume * 32767f).toInt()
                .coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    private fun tone(freq: Float, seconds: Float, volume: Float): ShortArray {
        val rate = 22050
        val count = (rate * seconds).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / rate
            val envelope = 1f - i.toFloat() / count
            val sample = sin(2.0 * Math.PI * freq * t).toFloat() * envelope * volume
            out[i] = (sample * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    private fun play(samples: ShortArray) {
        val vol = volume
        if (vol <= 0.01f) return
        executor.execute {
            var track: AudioTrack? = null
            try {
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(22050)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                try {
                    track.setVolume(vol.coerceIn(0f, 1f))
                } catch (e: Exception) {
                    // Volume is best-effort; sound must never crash the game.
                }
                track.play()
                Thread.sleep((samples.size * 1000L / 22050) + 60)
            } catch (e: Exception) {
                // Sound must never crash the game.
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (e: Exception) {
                    // ignore
                }
            }
        }
    }
}
