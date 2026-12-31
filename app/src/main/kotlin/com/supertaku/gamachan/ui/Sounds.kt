package com.supertaku.gamachan.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.SoundPool
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.RawRes
import androidx.compose.runtime.staticCompositionLocalOf
import com.supertaku.gamachan.R
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What a touch feels like. */
enum class Touch { TICK, PRESS, ON, OFF, DONE }

/**
 * A short sound for something pressed, like what its icon does or, for a button without one, like what comes of it.
 * It comes from where the button was touched, or else from [side], from -1 at the left edge to 1 at the right. It is
 * one of ours ([file]) or of the Jiggicons library ([library], in its assets). [level] is how loud it is beside the
 * others, the most frequent being the quietest, and [pitch] how high.
 */
enum class Sound(
    val side: Float,
    val touch: Touch,
    @RawRes val file: Int = 0,
    val library: String? = null,
    val level: Float = 1f,
    val pitch: Float = 1f,
) {
    HOME(-0.8f, Touch.TICK, library = "home-1"),
    ACCOUNTS(-0.4f, Touch.TICK, library = "briefcase-1"),
    PLAN(0.4f, Touch.TICK, R.raw.sound_plan),
    HISTORY(0.8f, Touch.TICK, R.raw.sound_history),
    PLUS(0f, Touch.PRESS, R.raw.sound_plus),
    EYE(0.45f, Touch.TICK, library = "eye-1"),
    SETTINGS(0.85f, Touch.TICK, R.raw.sound_settings),
    PURSE(0f, Touch.PRESS, R.raw.sound_purse),
    SEARCH(0.2f, Touch.TICK, R.raw.sound_search),
    CALENDAR(0.5f, Touch.TICK, library = "book-1"),
    STATISTICS(0.85f, Touch.TICK, R.raw.sound_stats),
    FORM(0f, Touch.TICK, library = "feather-1"),
    CAMERA(0.6f, Touch.TICK, R.raw.sound_camera),
    SEND(0.8f, Touch.PRESS, library = "send-1"),
    ACCOUNT(-0.2f, Touch.TICK, R.raw.sound_accounts),
    SAVED(-0.35f, Touch.DONE, R.raw.sound_save),
    MASCOT(-0.6f, Touch.PRESS, R.raw.sound_gama),
    THEME(0f, Touch.DONE, R.raw.sound_theme),

    // The buttons without an icon of their own, by what they do.
    CHOOSE(0f, Touch.TICK, library = "bookmark-1", level = 0.4f),
    ON(0.8f, Touch.ON, library = "toggle-left-1", level = 0.55f, pitch = 1.12f),
    OFF(0.8f, Touch.OFF, library = "toggle-left-1", level = 0.55f, pitch = 0.88f),
    OPEN(0f, Touch.TICK, library = "door-1", level = 0.45f),
    CLOSE(0.8f, Touch.TICK, library = "door-1", level = 0.45f, pitch = 0.8f),
    MONTH(0f, Touch.TICK, library = "calendar-1", level = 0.5f),
    DELETE(0f, Touch.PRESS, library = "eraser-1", level = 0.7f),
    UNLOCKED(0f, Touch.DONE, library = "lock-1", level = 0.8f),
    BILL(-0.35f, Touch.DONE, library = "receipt-1"),
    MONEY(-0.35f, Touch.DONE, library = "money-1"),
    GOAL(-0.35f, Touch.DONE, library = "trophy-1"),
    LOAN(-0.35f, Touch.DONE, library = "handshake-1"),
    ;

    /** What was saved flies to Gama-chan, so it is heard there and not where the button was. */
    val stays: Boolean get() = this in setOf(SAVED, BILL, MONEY, GOAL, LOAN, UNLOCKED, THEME)

    /** Whether it is the sound of an icon. The others are of buttons, and the owner can turn off either kind. */
    val icon: Boolean get() = ordinal < CHOOSE.ordinal && this != SAVED
}

/** Plays a [Sound] and lets it be felt. Does nothing until the app provides a real one, as in a test. */
fun interface Sounds {
    fun play(sound: Sound)
}

val LocalSounds = staticCompositionLocalOf { Sounds {} }

/** The feeling alone. The phone leaves it out when touch feedback is turned off in its settings. */
fun View.feel(touch: Touch) {
    val now = Build.VERSION.SDK_INT
    performHapticFeedback(
        when (touch) {
            Touch.TICK -> HapticFeedbackConstants.CLOCK_TICK
            Touch.PRESS -> HapticFeedbackConstants.VIRTUAL_KEY
            Touch.ON -> if (now >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.VIRTUAL_KEY
            Touch.OFF -> if (now >= 34) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.CLOCK_TICK
            Touch.DONE -> if (now >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
        },
    )
}

/** How much louder the library's sounds are made. They are recorded far quieter than ours. */
private const val LOUDER = 3.4f

/** Above this many Hz they are softened, so that they are as warm as ours. */
private const val WARM = 2_400f

/**
 * Holds every sound ready. They play as the phone's own touch sounds do: as loud as its ringtone volume, and not
 * at all while it is on silent or vibrate.
 */
class SoundPlayer(private val context: Context, scope: CoroutineScope) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val audio = context.getSystemService(AudioManager::class.java)

    @Volatile
    private var loaded: Map<Sound, Int> = emptyMap()

    init {
        scope.launch {
            for (sound in Sound.entries) {
                val id = load(sound)
                if (id != null) loaded = loaded + (sound to id)
            }
        }
    }

    /** One that cannot be read stays silent. */
    private fun load(sound: Sound): Int? = try {
        if (sound.library == null) {
            pool.load(context, sound.file, 1)
        } else {
            pool.load(warmed(sound.library).path, 1)
        }
    } catch (e: Exception) {
        null
    }

    /** [side] is where it comes from, from -1 at the left to 1 at the right. */
    fun play(sound: Sound, side: Float = sound.side) {
        val ringer = audio ?: return
        val most = ringer.getStreamMaxVolume(AudioManager.STREAM_RING)
        if (ringer.ringerMode != AudioManager.RINGER_MODE_NORMAL || most <= 0) return
        if (ringer.getStreamVolume(AudioManager.STREAM_RING) == 0) return
        val id = loaded[sound] ?: return
        // The library's sounds move between the speakers by themselves, so they are only leaned a little.
        val lean = side * if (sound.library == null) 0.75f else 0.5f
        pool.play(id, sound.level * min(1f, 1f - lean), sound.level * min(1f, 1f + lean), 1, 0, sound.pitch)
    }

    /** The library's sound, louder and softer in tone. Made once and kept with what Android may clear. */
    private fun warmed(name: String): File {
        val kept = File(context.cacheDir, "sounds/$name-1.wav")
        if (kept.length() > 0) return kept
        val (samples, rate, channels) = decode("jiggicons/sounds/$name.m4a")
        val soft = 1f - exp(-2f * PI.toFloat() * WARM / rate)
        val last = FloatArray(channels)
        for (index in samples.indices) {
            val channel = index % channels
            last[channel] += soft * (samples[index] / 32_768f - last[channel])
            samples[index] = (tanh(last[channel] * LOUDER) * 32_000f).toInt().toShort()
        }
        kept.parentFile?.mkdirs()
        val making = File.createTempFile(name, null, kept.parentFile)
        making.writeBytes(wav(samples, rate, channels))
        check(making.renameTo(kept)) { "Not kept" }
        return kept
    }

    private data class Pcm(val samples: ShortArray, val rate: Int, val channels: Int)

    private fun decode(asset: String): Pcm {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            context.assets.openFd(asset).use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            val format = extractor.getTrackFormat(0)
            extractor.selectTrack(0)
            val reader = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
            codec = reader
            reader.configure(format, null, null, 0)
            reader.start()
            val out = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var fed = false
            var idle = 0
            while (idle < 200) {
                if (!fed) {
                    val slot = reader.dequeueInputBuffer(5_000)
                    if (slot >= 0) {
                        val size = extractor.readSampleData(requireNotNull(reader.getInputBuffer(slot)), 0)
                        fed = size < 0
                        reader.queueInputBuffer(
                            slot,
                            0,
                            max(size, 0),
                            max(extractor.sampleTime, 0),
                            if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0,
                        )
                        extractor.advance()
                    }
                }
                val slot = reader.dequeueOutputBuffer(info, 5_000)
                if (slot < 0) {
                    idle++
                    continue
                }
                idle = 0
                val bytes = ByteArray(info.size)
                requireNotNull(reader.getOutputBuffer(slot)).apply { position(info.offset) }.get(bytes)
                out.write(bytes)
                reader.releaseOutputBuffer(slot, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
            val made = reader.outputFormat
            val kind = if (made.containsKey(MediaFormat.KEY_PCM_ENCODING)) made.getInteger(MediaFormat.KEY_PCM_ENCODING) else null
            check(out.size() > 0 && (kind == null || kind == AudioFormat.ENCODING_PCM_16BIT)) { "Not read" }
            val samples = ShortArray(out.size() / 2)
            ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.nativeOrder()).asShortBuffer().get(samples)
            return Pcm(samples, made.getInteger(MediaFormat.KEY_SAMPLE_RATE), made.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
        } finally {
            codec?.release()
            extractor.release()
        }
    }
}

/** 16-bit samples as a WAV file. */
internal fun wav(samples: ShortArray, rate: Int, channels: Int): ByteArray {
    val size = samples.size * 2
    return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16)
        putShort(1).putShort(channels.toShort()).putInt(rate).putInt(rate * channels * 2)
        putShort((channels * 2).toShort()).putShort(16)
        put("data".toByteArray()).putInt(size)
        samples.forEach { putShort(it) }
    }.array()
}
