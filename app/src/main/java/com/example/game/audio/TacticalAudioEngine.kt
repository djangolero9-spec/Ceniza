package com.example.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class SfxEvent {
    SNIPER_SHOT,
    TURRET_SHOT,
    MORTAR_FIRE,
    CANNON_FIRE,
    EXPLOSION,
    ALARM_OUTBREAK,
    RADIO_PING,
    GATE_TOGGLE,
    BUILD_CONFIRM,
    PARATROOP_DROP,
    SUPPLY_INCOME,
    VICTORY,
    DEFEAT
}

/**
 * Motor de audio procedural 100% offline.
 * Genera muestras WAV PCM 16-bit realistas en segundo plano y las carga en SoundPool
 * con latencia mínima, además de un bucle ambiental militar opcional en AudioTrack.
 */
class TacticalAudioEngine(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var soundPool: SoundPool? = null
    private val soundIds = HashMap<SfxEvent, Int>()
    private val lastPlayedMs = HashMap<SfxEvent, Long>()

    private var ambientTrack: AudioTrack? = null
    private var ambientJob: Job? = null
    @Volatile private var ambientActive = false
    @Volatile private var soundEnabled = true
    @Volatile private var hapticsEnabled = true
    @Volatile private var sfxVolume = 0.85f
    @Volatile private var ambientVolume = 0.35f

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    init {
        initSoundPool()
    }

    fun updateSettings(sound: Boolean, haptics: Boolean, sfxVol: Float, ambVol: Float) {
        soundEnabled = sound
        hapticsEnabled = haptics
        sfxVolume = sfxVol.coerceIn(0f, 1f)
        ambientVolume = ambVol.coerceIn(0f, 1f)
        if (!sound || ambientVolume <= 0.01f) {
            stopAmbient()
        } else if (ambientActive && ambientJob == null) {
            startAmbientLoop()
        }
    }

    fun setAmbientActive(active: Boolean) {
        ambientActive = active
        if (active && soundEnabled && ambientVolume > 0.01f) {
            startAmbientLoop()
        } else {
            stopAmbient()
        }
    }

    fun play(event: SfxEvent, volumeScale: Float = 1f) {
        if (hapticsEnabled) {
            vibrateFor(event)
        }
        if (!soundEnabled || sfxVolume <= 0.01f) return

        // Anti-saturación para ráfagas rápidas
        val now = System.currentTimeMillis()
        val minGap = when (event) {
            SfxEvent.TURRET_SHOT -> 65L
            SfxEvent.SNIPER_SHOT -> 110L
            SfxEvent.EXPLOSION -> 90L
            else -> 40L
        }
        val prev = lastPlayedMs[event] ?: 0L
        if (now - prev < minGap) return
        lastPlayedMs[event] = now

        val id = soundIds[event] ?: return
        val baseVol = when (event) {
            SfxEvent.TURRET_SHOT -> 0.42f
            SfxEvent.SNIPER_SHOT -> 0.72f
            SfxEvent.EXPLOSION -> 0.95f
            SfxEvent.ALARM_OUTBREAK -> 0.85f
            SfxEvent.CANNON_FIRE -> 0.82f
            SfxEvent.MORTAR_FIRE -> 0.65f
            SfxEvent.SUPPLY_INCOME -> 0.35f
            SfxEvent.RADIO_PING -> 0.50f
            else -> 0.65f
        }
        val finalVol = (baseVol * sfxVolume * volumeScale).coerceIn(0f, 1f)
        val pitch = when (event) {
            SfxEvent.TURRET_SHOT -> 0.94f + Random.nextFloat() * 0.14f
            SfxEvent.EXPLOSION -> 0.88f + Random.nextFloat() * 0.22f
            else -> 1f
        }
        runCatching {
            soundPool?.play(id, finalVol, finalVol, 1, 0, pitch)
        }
    }

    private fun vibrateFor(event: SfxEvent) {
        val ms = when (event) {
            SfxEvent.EXPLOSION, SfxEvent.ALARM_OUTBREAK -> 75L
            SfxEvent.CANNON_FIRE, SfxEvent.PARATROOP_DROP -> 45L
            SfxEvent.VICTORY, SfxEvent.DEFEAT -> 120L
            SfxEvent.BUILD_CONFIRM, SfxEvent.GATE_TOGGLE -> 20L
            else -> return
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(ms)
            }
        }
    }

    private fun initSoundPool() {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            soundPool = SoundPool.Builder()
                .setMaxStreams(10)
                .setAudioAttributes(attrs)
                .build()
        }
        scope.launch {
            val pool = soundPool ?: return@launch
            val dir = File(appContext.cacheDir, "pcm_sfx_v2").apply { mkdirs() }
            SfxEvent.entries.forEach { ev ->
                runCatching {
                    val file = File(dir, "${ev.name.lowercase()}.wav")
                    if (!file.exists() || file.length() < 64L) {
                        val pcm = synthesize(ev)
                        file.writeBytes(wrapWav(pcm, SAMPLE_RATE))
                    }
                    val loadedId = pool.load(file.absolutePath, 1)
                    if (loadedId != 0) {
                        soundIds[ev] = loadedId
                    }
                }
            }
        }
    }

    private fun startAmbientLoop() {
        if (ambientJob != null) return
        ambientJob = scope.launch {
            runCatching {
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(SAMPLE_RATE / 2)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                ambientTrack = track
                track.play()

                val chunk = ShortArray(2048)
                var sampleIdx = 0L
                var brown = 0.0
                val rng = Random(77)

                while (isActive && ambientActive && soundEnabled && ambientVolume > 0.01f) {
                    val gain = ambientVolume * 0.14
                    for (i in chunk.indices) {
                        val t = sampleIdx.toDouble() / SAMPLE_RATE
                        // Zumbido sutil de sala de radar + ruido marrón filtrado
                        val white = rng.nextDouble(-1.0, 1.0)
                        brown = (brown + 0.025 * white) / 1.025
                        val drone = sin(2.0 * PI * 54.0 * t) * 0.30 + sin(2.0 * PI * 108.0 * t) * 0.08
                        // Pulso suave de radar cada 4.2 s
                        val phase = t % 4.2
                        val ping = if (phase < 0.22) {
                            sin(2.0 * PI * 720.0 * phase) * exp(-phase * 18.0) * 0.18
                        } else 0.0
                        val s = ((drone + brown * 0.9 + ping) * gain).coerceIn(-0.95, 0.95)
                        chunk[i] = (s * 32767.0).toInt().toShort()
                        sampleIdx++
                    }
                    track.write(chunk, 0, chunk.size)
                }
            }
            stopAmbient()
        }
    }

    private fun stopAmbient() {
        ambientJob?.cancel()
        ambientJob = null
        runCatching {
            ambientTrack?.stop()
            ambientTrack?.release()
        }
        ambientTrack = null
    }

    fun release() {
        ambientActive = false
        stopAmbient()
        scope.cancel()
        runCatching { soundPool?.release() }
        soundPool = null
    }

    private fun synthesize(event: SfxEvent): ShortArray {
        val rng = Random(event.ordinal * 997 + 13)
        return when (event) {
            SfxEvent.SNIPER_SHOT -> genSamples(0.28f) { t ->
                val crack = rng.nextDouble(-1.0, 1.0) * exp(-t * 42.0) * 0.95
                val punch = sin(2.0 * PI * (260.0 * exp(-t * 14.0) + 55.0) * t) * exp(-t * 20.0) * 0.85
                val tail = rng.nextDouble(-1.0, 1.0) * exp(-t * 8.5) * 0.18
                crack + punch + tail
            }
            SfxEvent.TURRET_SHOT -> genSamples(0.085f) { t ->
                val pop = sin(2.0 * PI * (380.0 * exp(-t * 36.0) + 95.0) * t) * exp(-t * 45.0) * 0.78
                val hiss = rng.nextDouble(-1.0, 1.0) * exp(-t * 55.0) * 0.45
                pop + hiss
            }
            SfxEvent.MORTAR_FIRE -> genSamples(0.32f) { t ->
                val thump = sin(2.0 * PI * (120.0 * exp(-t * 10.0) + 38.0) * t) * exp(-t * 9.0) * 0.95
                val puff = rng.nextDouble(-1.0, 1.0) * exp(-t * 16.0) * 0.25
                thump + puff
            }
            SfxEvent.CANNON_FIRE -> genSamples(0.45f) { t ->
                val boom = sin(2.0 * PI * (150.0 * exp(-t * 11.0) + 34.0) * t) * exp(-t * 6.8) * 1.0
                val blast = rng.nextDouble(-1.0, 1.0) * exp(-t * 12.0) * 0.55
                boom + blast
            }
            SfxEvent.EXPLOSION -> {
                var lp = 0.0
                genSamples(0.85f) { t ->
                    val white = rng.nextDouble(-1.0, 1.0)
                    lp = lp * 0.86 + white * 0.14
                    val rumble = lp * 2.8 * exp(-t * 3.1)
                    val sub = sin(2.0 * PI * (72.0 * exp(-t * 5.0) + 26.0) * t) * exp(-t * 4.5) * 0.85
                    val crack = white * exp(-t * 28.0) * 0.65
                    rumble + sub + crack
                }
            }
            SfxEvent.ALARM_OUTBREAK -> genSamples(1.05f) { t ->
                val sweep = 520.0 + 340.0 * sin(2.0 * PI * 2.6 * t)
                val env = if (t < 0.95) 1.0 else (1.05 - t) / 0.1
                sin(2.0 * PI * sweep * t) * 0.58 * env + sin(2.0 * PI * sweep * 0.5 * t) * 0.22 * env
            }
            SfxEvent.RADIO_PING -> genSamples(0.32f) { t ->
                val freq = if (t < 0.12) 980.0 else 1320.0
                val lt = if (t < 0.12) t else t - 0.12
                sin(2.0 * PI * freq * lt) * exp(-lt * 16.0) * 0.65
            }
            SfxEvent.GATE_TOGGLE -> genSamples(0.18f) { t ->
                val clack1 = sin(2.0 * PI * 220.0 * t) * exp(-t * 35.0) * 0.7
                val slide = rng.nextDouble(-1.0, 1.0) * exp(-t * 18.0) * 0.35
                val clack2 = if (t > 0.08) sin(2.0 * PI * 150.0 * (t - 0.08)) * exp(-(t - 0.08) * 32.0) * 0.8 else 0.0
                clack1 + slide + clack2
            }
            SfxEvent.BUILD_CONFIRM -> genSamples(0.16f) { t ->
                val tone = sin(2.0 * PI * 420.0 * t) * exp(-t * 22.0) * 0.45
                val tick = rng.nextDouble(-1.0, 1.0) * exp(-t * 60.0) * 0.35
                val hi = if (t > 0.05) sin(2.0 * PI * 640.0 * (t - 0.05)) * exp(-(t - 0.05) * 26.0) * 0.5 else 0.0
                tone + tick + hi
            }
            SfxEvent.PARATROOP_DROP -> genSamples(0.45f) { t ->
                val whoosh = rng.nextDouble(-1.0, 1.0) * sin(PI * (t / 0.45).coerceIn(0.0, 1.0)) * 0.48
                val snap = if (t > 0.25) sin(2.0 * PI * 190.0 * (t - 0.25)) * exp(-(t - 0.25) * 26.0) * 0.65 else 0.0
                whoosh + snap
            }
            SfxEvent.SUPPLY_INCOME -> genSamples(0.22f) { t ->
                val f = if (t < 0.09) 660.0 else 880.0
                val lt = if (t < 0.09) t else t - 0.09
                sin(2.0 * PI * f * lt) * exp(-lt * 18.0) * 0.45
            }
            SfxEvent.VICTORY -> genSamples(0.8f) { t ->
                val note = when {
                    t < 0.2 -> 523.25
                    t < 0.4 -> 659.25
                    else -> 783.99
                }
                val lt = when {
                    t < 0.2 -> t
                    t < 0.4 -> t - 0.2
                    else -> t - 0.4
                }
                sin(2.0 * PI * note * lt) * exp(-lt * 5.2) * 0.65
            }
            SfxEvent.DEFEAT -> genSamples(0.85f) { t ->
                val f = 310.0 - 150.0 * (t / 0.85)
                sin(2.0 * PI * f * t) * exp(-t * 2.2) * 0.65
            }
        }
    }

    private fun genSamples(durationSec: Float, sampleFn: (Double) -> Double): ShortArray {
        val count = (durationSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val v = sampleFn(t).coerceIn(-0.98, 0.98)
            out[i] = (v * 32767.0).toInt().toShort()
        }
        return out
    }

    private fun wrapWav(pcm: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = pcm.size * 2
        val byteSize = 44 + dataSize
        val baos = ByteArrayOutputStream(byteSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(1) // mono
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        baos.write(header.array())

        val dataBuf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) dataBuf.putShort(s)
        baos.write(dataBuf.array())
        return baos.toByteArray()
    }

    companion object {
        private const val SAMPLE_RATE = 22_050
    }
}
