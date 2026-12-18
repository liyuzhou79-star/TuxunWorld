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
    // Material ids for playBreakBlock & friends.
    const val MAT_STONE = 0
    const val MAT_WOOD = 1
    const val MAT_SOIL = 2
    const val MAT_SAND = 3
    const val MAT_SNOW = 4
    const val MAT_GLASS = 5
    const val MAT_ORE = 6
    const val MAT_LEAF = 7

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
                "tool_break", "sleep", "eat",
                // Material sounds (v6.86.0, Kenney CC0):
                // dig/break per material + steps per surface,
                // three takes each. See CREDITS.md ledger.
                "dig_stone0", "dig_stone1", "dig_stone2",
                "dig_wood0", "dig_wood1", "dig_wood2",
                "dig_soil0", "dig_soil1", "dig_soil2",
                "dig_glass0", "dig_glass1", "dig_glass2",
                "dig_ore0", "dig_ore1", "dig_ore2",
                "break_wood0", "break_wood1", "break_wood2",
                "break_glass0", "break_glass1", "break_glass2",
                "break_ore0", "break_ore1", "break_ore2",
                "break_soil0", "break_soil1", "break_soil2",
                "break_plank0", "break_plank1", "break_plank2",
                "step_grass0", "step_grass1", "step_grass2",
                "step_snow0", "step_snow1", "step_snow2",
                "step_wood0", "step_wood1", "step_wood2",
                "step_stone0", "step_stone1", "step_stone2",
                "step_carpet0", "step_carpet1", "step_carpet2"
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

    private fun playClip(
        name: String, gain: Float = 1f, rate: Float = 1f
    ): Boolean {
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
            soundPool.play(id, vol, vol, 1, 0, rate) != 0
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

    /**
     * Material sounds (v6.3.0): digging used to sound
     * identical for everything. Each block maps to a
     * material; break/place/dig-tick pick a clip and
     * a pitch band per material, with random pitch
     * inside the band so repeats never sound cloned.
     * Existing CC0 clips only, no new assets.
     */
    fun materialOf(block: Int): Int = when (block) {
        Blocks.LOG, Blocks.PLANKS, Blocks.WORKBENCH,
        Blocks.STUMP, Blocks.BAMBOO,
        Blocks.PINE_LOG, Blocks.CHERRY_LOG,
        Blocks.MANGROVE_LOG, Blocks.PALM_LOG,
        Blocks.DEAD_LOG -> MAT_WOOD
        Blocks.DIRT, Blocks.GRASS, Blocks.JUNGLE_GRASS,
        Blocks.RAIN_GRASS, Blocks.MYCELIUM,
        Blocks.FARMLAND_DRY, Blocks.FARMLAND_WET,
        Blocks.MUSHROOM_DIRT, Blocks.TWIG_DIRT -> MAT_SOIL
        Blocks.SAND, Blocks.GRAVEL, Blocks.STAR_SAND,
        Blocks.SHELL_SAND -> MAT_SAND
        Blocks.SNOW, Blocks.SNOW_LAYER, Blocks.ICE -> MAT_SNOW
        Blocks.GLASS -> MAT_GLASS
        Blocks.COAL, Blocks.GOLD, Blocks.CRYSTAL,
        Blocks.IRON_ORE, Blocks.EMBER_ORE,
        Blocks.COPPER_ORE, Blocks.AZURE_ORE,
        Blocks.STARLIGHT_ORE, Blocks.JADE_ORE,
        Blocks.YAO_DIAMOND_ORE -> MAT_ORE
        Blocks.LEAVES, Blocks.LEAVES_DARK,
        Blocks.LEAVES_LIGHT, Blocks.CHERRY_LEAVES,
        Blocks.MAPLE_LEAVES, Blocks.FLOWER,
        Blocks.GRASS_TUFT, Blocks.VINE,
        Blocks.BIG_LEAF, Blocks.FLOWER_YELLOW,
        Blocks.FLOWER_BLUE, Blocks.MUSHROOM_RED,
        Blocks.MUSHROOM_BROWN, Blocks.DEAD_BUSH,
        Blocks.REED, Blocks.RAIN_FLOWER,
        Blocks.BERRY_BUSH, Blocks.CACTUS,
        Blocks.CLOVER_PATCH, Blocks.DESERT_BLOOM,
        Blocks.SNOWDROP, Blocks.CANYON_AGAVE -> MAT_LEAF
        // Mossy stone stays stone (v6.149.0 audit:
        // surface/plants added in v6.145/v6.148 had
        // fallen through to the stone default).
        Blocks.MOSS_STONE -> MAT_STONE
        // Building variants by kind (v6.61.0):
        // soft cloth, glass, and wood furniture
        // no longer sound like stone.
        // Range bounds hoist (v6.304.0): direct
        // comparisons, no range contains.
        else -> when (if (block >= 0 &&
            block <= Blocks.MAX_ID) Building.kindOf(block) else -1) {
            Building.WOOL_RED, Building.WOOL_BLUE,
            Building.WOOL_YELLOW, Building.WOOL_GREEN,
            Building.CARPET_RED, Building.CARPET_BLUE,
            Building.CARPET_YELLOW, Building.CARPET_GREEN,
            Building.CARPET_PURPLE, Building.CARPET_WHITE,
            Building.AWNING -> MAT_SOIL
            Building.WINDOW, Building.LANTERN,
            Building.GLASS_CYAN, Building.GLASS_PINK ->
                MAT_GLASS
            Building.FENCE_GATE, Building.BOOKSHELF,
            Building.FRAME, Building.TABLE,
            Building.CHAIR, Building.BENCH,
            Building.CABINET, Building.LOG_STAIRS,
            Building.MAPLE_STAIRS, Building.CHERRY_STAIRS,
            Building.BAMBOO_STAIRS, Building.BEAM,
            Building.DISPLAY_CABINET -> MAT_WOOD
            else -> MAT_STONE
        }
    }

    /** Pitch band centre per material (1 = clip as-is). */
    fun materialRate(material: Int): Float = when (material) {
        MAT_WOOD -> 0.72f
        MAT_SOIL -> 0.58f
        MAT_SAND -> 0.86f
        MAT_SNOW -> 1.18f
        MAT_GLASS -> 1.55f
        MAT_ORE -> 1.28f
        MAT_LEAF -> 1.42f
        else -> 0.95f
    }

    private fun jitterRate(material: Int): Float =
        materialRate(material) * (0.92f + rnd.nextFloat() * 0.16f)

    private var variantCounter = 0
    private fun variant(): Int {
        variantCounter = (variantCounter + 1) % 3
        return variantCounter
    }

    /** Break clip per material (v6.86.0 real CC0 takes). */
    fun breakClip(material: Int, variant: Int): String =
        when (material) {
            MAT_WOOD -> "break_wood$variant"
            MAT_SOIL, MAT_SAND, MAT_SNOW, MAT_LEAF ->
                "break_soil$variant"
            MAT_GLASS -> "break_glass$variant"
            MAT_ORE -> "break_ore$variant"
            else -> "dig_stone$variant"
        }

    /** Dig-tick clip per material (v6.86.0). */
    fun digClip(material: Int, variant: Int): String =
        when (material) {
            MAT_WOOD -> "dig_wood$variant"
            MAT_SOIL, MAT_SAND, MAT_LEAF -> "dig_soil$variant"
            MAT_SNOW -> "step_snow$variant"
            MAT_GLASS -> "dig_glass$variant"
            MAT_ORE -> "dig_ore$variant"
            else -> "dig_stone$variant"
        }

    /** Footstep clip per ground material (v6.86.0). */
    fun stepClip(material: Int, variant: Int): String =
        when (material) {
            MAT_WOOD -> "step_wood$variant"
            MAT_SOIL, MAT_LEAF -> "step_grass$variant"
            MAT_SAND -> "step_snow$variant"
            MAT_SNOW -> "step_snow$variant"
            MAT_GLASS, MAT_ORE, MAT_STONE -> "step_stone$variant"
            else -> "step_grass$variant"
        }

    fun playBreakBlock(block: Int) {
        val mat = materialOf(block)
        val clip = breakClip(mat, variant())
        if (!playClip(clip, 1f, jitterRate(mat))) {
            play(noiseBurst(0.14f, 900f, 0.85f))
        }
    }

    fun playPlaceBlock(block: Int) {
        val mat = materialOf(block)
        if (!playClip("place", 0.9f, jitterRate(mat))) {
            play(tone(180f, 0.07f, 0.6f))
        }
    }

    /** Short digging tick while holding dig (throttled). */
    fun playDigTick(block: Int) {
        val mat = materialOf(block)
        playClip(digClip(mat, variant()), 0.5f, jitterRate(mat))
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
    fun playStep() = playStepOn(Blocks.GRASS)

    /** Footstep on the actual ground block (v6.86.0). */
    fun playStepOn(groundBlock: Int) {
        stepVariant = (stepVariant + 1) % 3
        val clip = stepClip(materialOf(groundBlock), stepVariant)
        if (!playClip(clip, 0.55f)) {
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
                    // Rain sample scan hoist (v6.284.0):
                    // count once, no indices range.
                    val sampleCount = samples.size
                    var i = -1
                    while (++i < sampleCount) {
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

    // ---- ambience + music (v4.1.0) -------------------------
    // Original loops/tracks in assets/sounds (see
    // Ambience.kt and CREDITS.md), streamed by MediaPlayer
    // so decoding stays in native code and out of the Java
    // heap. One ambience player (two briefly while
    // crossfading) plus one music player, on a dedicated
    // serial executor so fades never block sound effects.

    @Volatile var musicOn: Boolean = true
    @Volatile var ambienceOn: Boolean = true

    private val loopExecutor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(8)
    ) { r -> Thread(r, "sound-loops").apply { isDaemon = true } }
    private val loopQueued = AtomicBoolean(false)
    @Volatile private var foreground = true
    @Volatile private var ambChoice: Ambience.Choice? = null
    @Volatile private var musicChoice: Ambience.Choice? = null
    private var ambPlayer: MediaPlayer? = null
    private var ambName: String? = null
    private var musicPlayer: MediaPlayer? = null
    private var musicName: String? = null
    @Volatile private var musicGapUntilMs = 0L
    @Volatile private var musicToken = 0

    /** Latest ambience context from the renderer. */
    fun setAmbience(choice: Ambience.Choice) {
        ambChoice = choice
        queueLoopApply()
    }

    /** Latest music context (menu / day / night). */
    fun setMusic(choice: Ambience.Choice) {
        musicChoice = choice
        queueLoopApply()
    }

    /** Master volume/mute or toggles changed. */
    fun refreshLoops() {
        queueLoopApply()
    }

    /** Pause every loop (app backgrounded). */
    fun pauseLoops() {
        foreground = false
        pauseWaterLoop()
        queueLoopApply()
    }

    /** Resume loops after returning to the foreground. */
    fun resumeLoops() {
        foreground = true
        queueLoopApply()
    }

    private fun queueLoopApply() {
        if (!loopQueued.compareAndSet(false, true)) return
        try {
            loopExecutor.execute {
                loopQueued.set(false)
                applyLoopsNow()
            }
        } catch (e: Exception) {
            loopQueued.set(false)
        }
    }

    private fun newLoopPlayer(
        name: String, looping: Boolean, music: Boolean
    ): MediaPlayer? {
        val ctx = appContext ?: return null
        return try {
            val player = MediaPlayer()
            ctx.assets.openFd("sounds/$name.ogg").use { fd ->
                player.setDataSource(
                    fd.fileDescriptor, fd.startOffset, fd.length
                )
            }
            player.isLooping = looping
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(
                        if (music) {
                            AudioAttributes.CONTENT_TYPE_MUSIC
                        } else {
                            AudioAttributes.CONTENT_TYPE_SONIFICATION
                        }
                    )
                    .build()
            )
            player.prepare()
            player
        } catch (e: Exception) {
            null
        }
    }

    private fun applyLoopsNow() {
        try {
            applyAmbienceNow()
            applyMusicNow()
        } catch (e: Exception) {
            // Loops must never crash the game.
        }
    }

    private fun applyAmbienceNow() {
        val choice = ambChoice
        val target = if (!foreground || !ambienceOn ||
            volume <= 0.01f || choice == null
        ) {
            0f
        } else {
            (volume * choice.gain * 0.9f).coerceIn(0f, 1f)
        }
        val player = ambPlayer
        if (choice == null || target <= 0.01f) {
            try {
                player?.pause()
            } catch (e: Exception) {
                // Best-effort.
            }
            return
        }
        if (player != null && ambName == choice.loop) {
            player.setVolume(target, target)
            if (!player.isPlaying) player.start()
            return
        }
        // Crossfade to the new loop over ~2 seconds.
        val next = newLoopPlayer(choice.loop, true, false)
            ?: return
        next.setVolume(0f, 0f)
        next.start()
        val old = ambPlayer
        ambPlayer = next
        ambName = choice.loop
        if (old != null) {
            var step = 0
            while (step < 20) {
                step++
                val f = step / 20f
                try {
                    old.setVolume(target * (1f - f),
                        target * (1f - f))
                    next.setVolume(target * f, target * f)
                } catch (e: Exception) {
                    break
                }
                Thread.sleep(100)
            }
            try {
                old.stop()
                old.release()
            } catch (e: Exception) {
                // Best-effort.
            }
        } else {
            next.setVolume(target, target)
        }
    }

    private fun applyMusicNow() {
        val choice = musicChoice
        val target = if (!foreground || !musicOn ||
            volume <= 0.01f || choice == null
        ) {
            0f
        } else {
            (volume * choice.gain * 0.85f).coerceIn(0f, 1f)
        }
        val player = musicPlayer
        if (choice == null || target <= 0.01f) {
            try {
                player?.pause()
            } catch (e: Exception) {
                // Best-effort.
            }
            return
        }
        if (player != null && musicName == choice.loop) {
            player.setVolume(target, target)
            if (!player.isPlaying) player.start()
            return
        }
        if (System.currentTimeMillis() < musicGapUntilMs &&
            player == null
        ) {
            return // silence between tracks
        }
        // Fade the old track out, start the wanted one.
        if (player != null) {
            try {
                player.pause()
                player.release()
            } catch (e: Exception) {
                // Best-effort.
            }
            musicPlayer = null
            musicName = null
        }
        val next = newLoopPlayer(choice.loop, false, true)
            ?: return
        val token = ++musicToken
        next.setOnCompletionListener {
            musicGapUntilMs = System.currentTimeMillis() +
                Ambience.MUSIC_GAP_SECONDS * 1000L
            try {
                loopExecutor.execute {
                    try {
                        if (musicPlayer === next) {
                            musicPlayer = null
                            musicName = null
                        }
                        next.release()
                    } catch (e: Exception) {
                        // Best-effort.
                    }
                    Thread.sleep(
                        Ambience.MUSIC_GAP_SECONDS * 1000L
                    )
                    if (token == musicToken) applyLoopsNow()
                }
            } catch (e: Exception) {
                // Queue full: next context update restarts.
            }
        }
        next.setVolume(target, target)
        next.start()
        musicPlayer = next
        musicName = choice.loop
    }
}
