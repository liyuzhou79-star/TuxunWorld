package com.tuxunworld.android

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.SoundPool
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sound effects (v1.11.0): CC0 recordings shipped in assets/sounds
 * (Kenney Impact/Interface Sounds, rubberduck creature SFX and a
 * loopable rain recording from OpenGameArt — see CREDITS.md), played
 * through SoundPool. The old synthesized tones remain as a fallback if
 * an asset fails to load, so the game is never silent or crashy.
 */
object SoundFx {
    /** 0..1 master volume from settings; 0 = muted. */
    @Volatile var volume: Float = 0.9f
    // Bounded queue (v1.22.0 audit): the old unbounded executor let
    // synthesized fallback clips and rain-level updates pile up
    // without limit; excess work is dropped, never queued forever.
    private val executor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(16)
    ) { r -> Thread(r, "sound-fx").apply { isDaemon = true } }
    private val rainQueued = AtomicBoolean(false)
    private val rnd = Random(7)

    private var appContext: Context? = null
    private var pool: SoundPool? = null
    private val soundIds = HashMap<String, Int>()
    private val loaded = HashSet<Int>()
    private var stepVariant = 0

    /** Load the CC0 clips. Safe to call once from the activity. */
    fun init(context: Context) {
        if (pool != null) return
        appContext = context.applicationContext
        try {
            val soundPool = SoundPool.Builder()
                // 6 streams (v3.4.0 heap): fewer
                // concurrent decoders under pressure;
                // priority still keeps hurt/death.
                .setMaxStreams(6)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
            soundPool.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) synchronized(loaded) { loaded.add(sampleId) }
            }
            pool = soundPool
            val names = listOf(
                "break", "place", "click", "pickup", "craft", "denied",
                "step0", "step1", "step2", "jump", "splash", "hurt",
                "monster_warn", "monster_hit", "monster_die", "death",
                "tool_break", "sleep", "eat"
            )
            for (name in names) {
                try {
                    context.assets.openFd("sounds/$name.ogg").use { fd ->
                        soundIds[name] = soundPool.load(fd, 1)
                    }
                } catch (e: Exception) {
                    // Missing clip: synthesized fallback covers it.
                }
            }
        } catch (e: Exception) {
            pool = null
        }
    }

    /** Play a shipped clip; returns false when unavailable. */
    private val lastPlayMs = HashMap<String, Long>()

    private fun playClip(name: String, gain: Float = 1f): Boolean {
        // Per-clip rate limit (v3.4.0 heap): step /
        // click bursts queued decoder work on the
        // OOM stack; 40ms spacing is inaudible.
        val nowMs = System.currentTimeMillis()
        val last = lastPlayMs[name] ?: 0L
        if (nowMs - last < 40L) return true
        lastPlayMs[name] = nowMs
        val soundPool = pool ?: return false
        val id = soundIds[name] ?: return false
        synchronized(loaded) { if (id !in loaded) return false }
        val vol = (volume * gain).coerceIn(0f, 1f)
        if (vol <= 0.01f) return true
        return try {
            soundPool.play(id, vol, vol, 1, 0, 1f) != 0
        } catch (e: Exception) {
            false
        }
    }

    fun playBreak() {
        if (!playClip("break")) play(noiseBurst(0.14f, 900f, 0.85f))
    }
    fun playPlace() {
        if (!playClip("place", 0.9f)) play(tone(180f, 0.07f, 0.6f))
    }
    fun playClick() {
        if (!playClip("click", 0.7f)) play(tone(660f, 0.045f, 0.22f))
    }
    fun playPickup() {
        if (!playClip("pickup", 0.85f)) play(tone(920f, 0.08f, 0.26f))
    }
    fun playDenied() {
        if (!playClip("denied", 0.8f)) play(tone(150f, 0.11f, 0.3f))
    }
    /** Level-up / enchant chime: CC0 confirmation clip, brighter. */
    fun playLevelUp() {
        if (!playClip("craft", 1.2f)) play(tone(880f, 0.18f, 0.35f))
    }

    fun playCraft() {
        if (!playClip("craft", 0.9f)) play(tone(540f, 0.12f, 0.3f))
    }
    fun playStep() {
        stepVariant = (stepVariant + 1) % 3
        if (!playClip("step$stepVariant", 0.55f)) {
            play(noiseBurst(0.05f, 500f, 0.16f))
        }
    }
    fun playJump() {
        if (!playClip("jump", 0.6f)) play(tone(320f, 0.09f, 0.22f))
    }
    fun playSplash() {
        if (!playClip("splash", 0.9f)) play(noiseBurst(0.28f, 1400f, 0.4f))
    }
    fun playHurt() {
        if (!playClip("hurt", 0.9f)) play(tone(210f, 0.13f, 0.42f))
    }
    fun playMonsterWarn() {
        if (!playClip("monster_warn")) play(tone(196f, 0.22f, 0.5f))
    }
    fun playMonsterHit() {
        if (!playClip("monster_hit", 0.9f)) play(noiseBurst(0.1f, 700f, 0.4f))
    }
    fun playMonsterDie() {
        if (!playClip("monster_die")) play(tone(140f, 0.3f, 0.4f))
    }
    fun playDeath() {
        if (!playClip("death")) play(tone(110f, 0.55f, 0.45f))
    }
    fun playToolBreak() {
        if (!playClip("tool_break")) play(noiseBurst(0.22f, 600f, 0.55f))
    }
    fun playSleep() {
        if (!playClip("sleep", 0.8f)) play(tone(392f, 0.45f, 0.28f))
    }
    /**
     * Distant thunder (v1.32.0): synthesized low rumble with a
     * slow swell and long decay; follows master volume/mute.
     */
    fun playThunder() {
        play(thunderSamples())
    }

    private fun thunderSamples(): ShortArray {
        val rate = 22050
        val count = (rate * 2.4f).toInt()
        val out = ShortArray(count)
        var last = 0f
        val r = Random(1234)
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val white = r.nextFloat() * 2f - 1f
            last += 0.045f * (white - last)
            val swell = minOf(1f, t * 6f)
            val decay = (1f - t) * (1f - t)
            val rumble = sin(2.0 * Math.PI * 46.0 * i / rate).toFloat() *
                0.35f * decay
            val sample = (last * 2.6f * swell * decay + rumble) * 0.8f
            out[i] = (sample.coerceIn(-1f, 1f) * 32767f).toInt()
                .toShort()
        }
        return out
    }

    fun playEat() {
        if (!playClip("eat", 0.9f)) play(noiseBurst(0.16f, 500f, 0.35f))
    }

    // Looping rain: real CC0 recording via MediaPlayer, volume follows
    // weather intensity; synthesized loop remains the fallback.
    private var rainPlayer: MediaPlayer? = null
    private var rainTrack: AudioTrack? = null
    @Volatile private var rainLevel = 0f
    @Volatile private var waterfallLevel = 0f

    /** Rain loop level 0..1. Shares one loop with waterfalls. */
    fun setRain(level: Float) {
        rainLevel = level.coerceIn(0f, 1f)
        applyWaterLoop()
    }

    /**
     * Waterfall loop level 0..1 by distance (v1.18.0): reuses the
     * CC0 rain recording on the same loop channel, taking the
     * louder of rain and waterfall so they never stack.
     */
    fun setWaterfall(level: Float) {
        waterfallLevel = level.coerceIn(0f, 1f)
        applyWaterLoop()
    }

    /** Pause the water loop (app backgrounded, v1.22.0). */
    fun pauseWaterLoop() {
        try {
            executor.execute {
                try {
                    rainPlayer?.pause()
                    rainTrack?.pause()
                } catch (e: Exception) {
                    // Best-effort.
                }
            }
        } catch (e: Exception) {
            // Queue full: the next level update will re-apply.
        }
    }

    private fun applyWaterLoop() {
        // Coalesce: one queued update reads the latest levels, so a
        // burst of level changes cannot flood the queue.
        if (!rainQueued.compareAndSet(false, true)) return
        try {
            executor.execute {
                rainQueued.set(false)
                applyWaterLoopNow()
            }
        } catch (e: Exception) {
            rainQueued.set(false)
        }
    }

    private fun applyWaterLoopNow() {
        val level = maxOf(rainLevel, waterfallLevel)
        run {
            try {
                if (level <= 0.02f || volume <= 0.01f) {
                    rainPlayer?.pause()
                    rainTrack?.pause()
                    return@run
                }
                val ctx = appContext
                if (ctx != null && rainPlayer == null) {
                    try {
                        val player = MediaPlayer()
                        ctx.assets.openFd("sounds/rain.ogg").use { fd ->
                            player.setDataSource(
                                fd.fileDescriptor, fd.startOffset, fd.length
                            )
                        }
                        player.isLooping = true
                        player.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(
                                    AudioAttributes.CONTENT_TYPE_SONIFICATION
                                )
                                .build()
                        )
                        player.prepare()
                        rainPlayer = player
                    } catch (e: Exception) {
                        rainPlayer = null
                    }
                }
                val player = rainPlayer
                if (player != null) {
                    val vol = (level * volume * 0.8f).coerceIn(0f, 1f)
                    player.setVolume(vol, vol)
                    if (!player.isPlaying) player.start()
                    return@run
                }
                var track = rainTrack
                if (track == null) {
                    val rate = 22050
                    val samples = ShortArray(rate * 2)
                    var last = 0f
                    val r = Random(99)
                    for (i in samples.indices) {
                        val white = r.nextFloat() * 2f - 1f
                        last += 0.18f * (white - last)
                        val fade = minOf(1f, minOf(i, samples.size - i) / 2205f)
                        samples[i] = (last * fade * 0.5f * 32767f).toInt()
                            .coerceIn(-32768, 32767).toShort()
                    }
                    track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setSampleRate(rate)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(samples.size * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                    track.write(samples, 0, samples.size)
                    track.setLoopPoints(0, samples.size, -1)
                    rainTrack = track
                }
                track.setVolume((level * volume * 0.55f).coerceIn(0f, 1f))
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
            } catch (e: Exception) {
                // Rain sound must never crash the game.
            }
        }
    }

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
        try {
            executor.execute { playNow(samples, vol) }
        } catch (e: Exception) {
            // Queue full: drop the clip instead of piling up.
        }
    }

    private fun playNow(samples: ShortArray, vol: Float) {
        run {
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
