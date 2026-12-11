package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.SoundPool
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time polyphonic stereo PCM synthesizer + SoundPool bridge for user audio library clips,
 * with automatic headphone/speaker stereo scaling, binaural ITD, decorrelated stereo ambient soundscapes,
 * and strict foreground lifecycle management.
 */
class SereneAudioEngine(private val appContext: Context) {

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val BUFFER_SAMPLES = 512
        private const val MAX_VOICES = 28
    }

    private data class ActiveVoice(
        val samples: FloatArray,
        var position: Int = 0,
        val gain: Float = 1f,
        var delaySamples: Int = 0,
        val pan: Float = 0f, // -1f = left ear, 0f = center, +1f = right ear
        val binaural: Boolean = false,
        val reverbSend: Float = 0f
    )

    private val preRenderedTriggers = HashMap<AsmrTriggerSound, FloatArray>()
    private val activeVoices = ArrayList<ActiveVoice>(MAX_VOICES)
    private val voiceLock = Any()

    private val audioManager: AudioManager? = try {
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    } catch (_: Throwable) {
        null
    }

    private val _isHeadphonesConnected = MutableStateFlow(false)
    val isHeadphonesConnected: StateFlow<Boolean> = _isHeadphonesConnected.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshHeadphoneConnection()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshHeadphoneConnection()
        }
    }
    private var deviceCallbackRegistered = false

    // SoundPool for user-picked short local ASMR audio library clips
    private val soundPool: SoundPool? = try {
        SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
    } catch (_: Throwable) {
        null
    }
    private val customTriggerSoundIds = ConcurrentHashMap<String, Int>()
    private val loadedSoundIds = ConcurrentHashMap.newKeySet<Int>()
    @Volatile private var pendingPreviewSampleId: Int? = null
    @Volatile private var pendingPreviewPan: Float = 0f

    @Volatile private var _currentSoundscape: AmbientSoundscape = AmbientSoundscape.NONE
    var currentSoundscape: AmbientSoundscape
        get() = _currentSoundscape
        set(value) {
            _currentSoundscape = value
            if (value != AmbientSoundscape.NONE) signalAudioWake()
        }

    @Volatile var stereoMode: StereoMode = StereoMode.AUTO

    @Volatile private var _ambientVolume: Float = 0.45f
    var ambientVolume: Float
        get() = _ambientVolume
        set(value) {
            _ambientVolume = value
            if (value > 0.005f && _currentSoundscape != AmbientSoundscape.NONE) signalAudioWake()
        }

    @Volatile private var _sleepFadeMultiplier: Float = 1f
    var sleepFadeMultiplier: Float
        get() = _sleepFadeMultiplier
        set(value) {
            _sleepFadeMultiplier = value
            if (value > 0.005f && _currentSoundscape != AmbientSoundscape.NONE) signalAudioWake()
        }

    @Volatile var asmrVolume: Float = 0.85f

    @Volatile private var _isMuted: Boolean = false
    var isMuted: Boolean
        get() = _isMuted
        set(value) {
            _isMuted = value
            if (!value) signalAudioWake()
        }

    @Volatile private var _isForeground: Boolean = true
    var isForeground: Boolean
        get() = _isForeground
        set(value) {
            _isForeground = value
            if (value) signalAudioWake()
        }

    @Volatile private var _particleMusicActivity: Float = 0f
    var particleMusicActivity: Float
        get() = _particleMusicActivity
        set(value) {
            _particleMusicActivity = value
            if (value > 0.01f) signalAudioWake()
        }

    private var audioTrack: AudioTrack? = null
    @Volatile private var isRunning = false
    private var renderThread: Thread? = null
    private val audioWakeLock = Object()

    private fun signalAudioWake() {
        synchronized(audioWakeLock) {
            audioWakeLock.notifyAll()
        }
    }

    private fun hasPendingAudioWork(): Boolean {
        if (!_isForeground || _isMuted) return false
        if (_currentSoundscape != AmbientSoundscape.NONE && (_ambientVolume * _sleepFadeMultiplier) > 0.005f) {
            return true
        }
        if (_particleMusicActivity > 0.01f) return true
        return synchronized(voiceLock) { activeVoices.isNotEmpty() }
    }

    private val pentatonicHz = floatArrayOf(
        261.63f, 293.66f, 329.63f, 392.00f, 440.00f,
        523.25f, 587.33f, 659.25f, 783.99f, 880.00f, 1046.50f
    )

    init {
        refreshHeadphoneConnection()
        soundPool?.setOnLoadCompleteListener { pool, sampleId, status ->
            if (status == 0) {
                loadedSoundIds.add(sampleId)
                if (pendingPreviewSampleId == sampleId && !isMuted && isForeground) {
                    pendingPreviewSampleId = null
                    val pan = pendingPreviewPan
                    pendingPreviewPan = 0f
                    val v = (0.85f * asmrVolume).coerceIn(0f, 1f)
                    val (leftGain, rightGain) = computeConstantPowerGains(pan, currentStereoWidth())
                    pool.play(
                        sampleId,
                        (v * leftGain).coerceIn(0f, 1f),
                        (v * rightGain).coerceIn(0f, 1f),
                        1,
                        0,
                        1.0f
                    )
                }
            }
        }
        preRenderAllAsmrTriggers()
    }

    fun refreshHeadphoneConnection() {
        val am = audioManager ?: return
        val connected = try {
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            devices.any { info ->
                when (info.type) {
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_HEARING_AID -> true
                    else -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        info.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
            }
        } catch (_: Throwable) {
            false
        }
        _isHeadphonesConnected.value = connected
    }

    fun currentStereoWidth(): Float = when (stereoMode) {
        StereoMode.OFF -> 0f
        StereoMode.SOFT -> 0.55f
        StereoMode.WIDE -> 1.0f
        StereoMode.AUTO -> if (_isHeadphonesConnected.value) 1.0f else 0.42f
    }

    private fun computeConstantPowerGains(pan: Float, width: Float): Pair<Float, Float> {
        val effPan = (pan * width).coerceIn(-1f, 1f)
        val angle = (effPan + 1f) * (PI / 4.0)
        // 1.18 boost preserves rich center loudness on single-speaker phones while keeping constant acoustic power
        val scale = 1.18f
        return (cos(angle).toFloat() * scale) to (sin(angle).toFloat() * scale)
    }

    fun start() {
        isForeground = true
        refreshHeadphoneConnection()
        if (!deviceCallbackRegistered) {
            try {
                audioManager?.registerAudioDeviceCallback(deviceCallback, null)
                deviceCallbackRegistered = true
            } catch (_: Throwable) {
            }
        }
        if (isRunning) return

        val track = try {
            val rawMinBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val minBufBytes = if (rawMinBuf > 0) {
                rawMinBuf.coerceAtLeast(BUFFER_SAMPLES * 4)
            } else {
                BUFFER_SAMPLES * 8
            }

            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            null
        } ?: return

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            try {
                track.release()
            } catch (_: Throwable) {
            }
            return
        }

        try {
            track.play()
        } catch (_: Throwable) {
            try {
                track.release()
            } catch (_: Throwable) {
            }
            return
        }

        audioTrack = track
        isRunning = true
        renderThread = Thread({
            try {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
            } catch (_: Throwable) {
            }
            runSynthesisLoop(track)
        }, "SereneAudioThread").apply { start() }
    }

    fun pauseForBackground() {
        isForeground = false
        clearContinuousAudio()
        if (deviceCallbackRegistered) {
            try {
                audioManager?.unregisterAudioDeviceCallback(deviceCallback)
            } catch (_: Throwable) {
            }
            deviceCallbackRegistered = false
        }
        synchronized(voiceLock) {
            activeVoices.clear()
        }
        isRunning = false
        signalAudioWake()
        try {
            renderThread?.join(200)
        } catch (_: InterruptedException) {
        }
        renderThread = null
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        } catch (_: Throwable) {
        }
        audioTrack = null
    }

    fun release() {
        pauseForBackground()
        try {
            soundPool?.release()
        } catch (_: Throwable) {
        }
    }

    fun clearContinuousAudio() {
        particleMusicActivity = 0f
    }

    fun preloadCustomTriggerUri(uriString: String): Int? {
        if (uriString.isBlank()) return null
        val pool = soundPool ?: return null
        customTriggerSoundIds[uriString]?.let { return it }
        try {
            val afd = appContext.contentResolver.openAssetFileDescriptor(Uri.parse(uriString), "r")
            if (afd != null) {
                val id = pool.load(afd, 1)
                customTriggerSoundIds[uriString] = id
                afd.close()
                return id
            }
        } catch (_: Throwable) {
        }
        return null
    }

    fun playCustomTriggerPreview(uriString: String, pan: Float = 0f) {
        if (isMuted || !isForeground || uriString.isBlank()) return
        val pool = soundPool ?: return
        val existingId = customTriggerSoundIds[uriString]
        if (existingId != null && loadedSoundIds.contains(existingId)) {
            val v = (0.85f * asmrVolume).coerceIn(0f, 1f)
            val (leftGain, rightGain) = computeConstantPowerGains(pan, currentStereoWidth())
            pool.play(
                existingId,
                (v * leftGain).coerceIn(0f, 1f),
                (v * rightGain).coerceIn(0f, 1f),
                1,
                0,
                1.0f
            )
        } else {
            val id = existingId ?: preloadCustomTriggerUri(uriString)
            if (id != null) {
                pendingPreviewSampleId = id
                pendingPreviewPan = pan
            }
        }
    }

    fun playGearTrigger(
        sound: AsmrTriggerSound,
        customUri: String?,
        velocityFactor: Float = 0.8f,
        gearVolume: Float = 1.0f,
        delayMs: Float = 0f,
        pan: Float = 0f
    ) {
        if (isMuted || !isForeground) return
        val effectiveVol = (0.35f + velocityFactor.coerceIn(0f, 1f) * 0.65f) *
            asmrVolume * gearVolume.coerceIn(0f, 1f)
        if (effectiveVol <= 0.01f) return

        val pool = soundPool
        if (!customUri.isNullOrBlank() && pool != null) {
            val id = customTriggerSoundIds[customUri]
            if (id != null && loadedSoundIds.contains(id)) {
                val v = effectiveVol.coerceIn(0f, 1f)
                val (leftGain, rightGain) = computeConstantPowerGains(pan, currentStereoWidth())
                pool.play(
                    id,
                    (v * leftGain).coerceIn(0f, 1f),
                    (v * rightGain).coerceIn(0f, 1f),
                    1,
                    0,
                    0.96f + velocityFactor * 0.08f
                )
                return
            } else {
                // Start async SoundPool decode and fall through to built-in ASMR sound so first tick never drops
                preloadCustomTriggerUri(customUri)
            }
        }

        val buffer = preRenderedTriggers[sound] ?: return
        val delaySamples = ((delayMs / 1000f) * SAMPLE_RATE).toInt().coerceAtLeast(0)
        enqueueVoice(buffer, effectiveVol, delaySamples, pan, binaural = true, reverbSend = 0.06f)
    }

    fun playAsmrPreview(sound: AsmrTriggerSound, pan: Float = 0f) {
        if (isMuted || !isForeground) return
        val buffer = preRenderedTriggers[sound] ?: return
        enqueueVoice(buffer, 0.85f * asmrVolume, pan = pan, binaural = true)
    }

    fun playBubblePop(
        pitchScale: Float = 1.0f,
        volumeScale: Float = 1.0f,
        pan: Float = 0f
    ) {
        if (isMuted || !isForeground) return
        val len = (SAMPLE_RATE * 0.085f).toInt()
        val buf = FloatArray(len)
        var phase = 0.0
        val startFreq = 320f * pitchScale
        val endFreq = 980f * pitchScale
        val rng = Random(System.nanoTime())
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val freq = startFreq + (endFreq - startFreq) * (t * t)
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = exp(-t * 14f) * (1f - exp(-t * 120f))
            val airSnap = if (t < 0.14f) (rng.nextFloat() * 2f - 1f) * exp(-t * 45f) * 0.35f else 0f
            buf[i] = (sin(phase).toFloat() * 0.85f * env + airSnap).coerceIn(-1f, 1f)
        }
        enqueueVoice(buf, 0.82f * asmrVolume * volumeScale.coerceIn(0f, 1f), pan = pan, binaural = true, reverbSend = 0.10f)
    }

    /**
     * Plays configured bubble pop sound (default soap pop or any AsmrTriggerSound) with spatial pan.
     */
    fun playBubbleCollisionSound(
        soundId: String,
        pitchScale: Float = 1.0f,
        volumeScale: Float = 1.0f,
        pan: Float = 0f
    ) {
        if (isMuted || !isForeground) return
        if (soundId == "DEFAULT_BUBBLE") {
            playBubblePop(pitchScale, volumeScale, pan)
        } else {
            val trigger = AsmrTriggerSound.entries.find { it.name == soundId }
            if (trigger != null) {
                playGearTrigger(
                    sound = trigger,
                    customUri = null,
                    velocityFactor = 0.85f,
                    gearVolume = volumeScale.coerceIn(0f, 1f),
                    pan = pan
                )
            } else {
                playBubblePop(pitchScale, volumeScale, pan)
            }
        }
    }

    fun playParticleNote(
        timbre: ParticleTimbre,
        normalizedY: Float,
        speed: Float,
        pan: Float = 0f
    ) {
        if (isMuted || !isForeground) return
        val index = ((1f - normalizedY.coerceIn(0f, 1f)) * (pentatonicHz.size - 1)).toInt()
            .coerceIn(0, pentatonicHz.size - 1)
        val freq = pentatonicHz[index]
        val twoPi = 2.0 * PI

        val buf: FloatArray = when (timbre) {
            ParticleTimbre.HARP -> {
                val len = (SAMPLE_RATE * 0.45f).toInt()
                FloatArray(len) { i ->
                    val t = i.toFloat() / SAMPLE_RATE
                    val env = (1f - exp(-t * 180f)) * exp(-t * 6.2f)
                    (sin(twoPi * freq * t).toFloat() +
                        sin(twoPi * freq * 2.0 * t).toFloat() * 0.28f * exp(-t * 12f) +
                        sin(twoPi * freq * 3.0 * t).toFloat() * 0.09f * exp(-t * 20f)) * env * 0.44f
                }
            }

            ParticleTimbre.XYLOPHONE -> {
                val len = (SAMPLE_RATE * 0.24f).toInt()
                FloatArray(len) { i ->
                    val t = i.toFloat() / SAMPLE_RATE
                    val env = (1f - exp(-t * 420f)) * exp(-t * 14f)
                    (sin(twoPi * freq * 2.0 * t).toFloat() * 0.65f +
                        sin(twoPi * freq * 6.0 * t).toFloat() * 0.22f * exp(-t * 32f)) * env * 0.46f
                }
            }

            ParticleTimbre.MUSIC_BOX -> {
                val len = (SAMPLE_RATE * 0.38f).toInt()
                FloatArray(len) { i ->
                    val t = i.toFloat() / SAMPLE_RATE
                    val env = (1f - exp(-t * 500f)) * exp(-t * 8.5f)
                    val f = freq * 2.0
                    (sin(twoPi * f * t).toFloat() * 0.65f +
                        sin(twoPi * f * 2.75 * t).toFloat() * 0.24f * exp(-t * 24f)) * env * 0.42f
                }
            }

            ParticleTimbre.GLASS_HARMONICA -> {
                val len = (SAMPLE_RATE * 0.60f).toInt()
                FloatArray(len) { i ->
                    val t = i.toFloat() / SAMPLE_RATE
                    val env = (1f - exp(-t * 18f)) * exp(-t * 4.2f)
                    (sin(twoPi * freq * t).toFloat() * 0.6f +
                        sin(twoPi * freq * 1.003 * t).toFloat() * 0.35f +
                        sin(twoPi * freq * 3.0 * t).toFloat() * 0.08f) * env * 0.42f
                }
            }

            ParticleTimbre.GUZHENG -> {
                val len = (SAMPLE_RATE * 0.55f).toInt()
                FloatArray(len) { i ->
                    val t = i.toFloat() / SAMPLE_RATE
                    val env = (1f - exp(-t * 260f)) * exp(-t * 4.8f)
                    val vibrato = sin(twoPi * 5.2 * t).toFloat() * 0.004f * t.coerceAtMost(0.4f)
                    val f = freq * (1.0 + vibrato)
                    (sin(twoPi * f * t).toFloat() * 0.55f +
                        sin(twoPi * f * 2.0 * t).toFloat() * 0.32f * exp(-t * 8f) +
                        sin(twoPi * f * 4.0 * t).toFloat() * 0.14f * exp(-t * 18f)) * env * 0.44f
                }
            }

            ParticleTimbre.WIND_CHIME -> {
                val len = (SAMPLE_RATE * 0.52f).toInt()
                FloatArray(len) { i ->
                    val t = i.toFloat() / SAMPLE_RATE
                    val env = (1f - exp(-t * 360f)) * exp(-t * 5.5f)
                    val f = freq * 2.0
                    (sin(twoPi * f * t).toFloat() * 0.45f +
                        sin(twoPi * f * 2.41 * t).toFloat() * 0.35f +
                        sin(twoPi * f * 3.87 * t).toFloat() * 0.18f * exp(-t * 15f)) * env * 0.4f
                }
            }

            ParticleTimbre.WARM_PAD -> {
                val len = (SAMPLE_RATE * 0.72f).toInt()
                FloatArray(len) { i ->
                    val t = i.toFloat() / SAMPLE_RATE
                    val env = (1f - exp(-t * 12f)) * exp(-t * 3.0f)
                    (sin(twoPi * freq * 0.5 * t).toFloat() * 0.5f +
                        sin(twoPi * freq * t).toFloat() * 0.35f +
                        sin(twoPi * freq * 1.498 * t).toFloat() * 0.25f) * env * 0.38f
                }
            }
        }

        val gain = (0.28f + speed.coerceIn(0f, 1f) * 0.48f) * asmrVolume
        enqueueVoice(buf, gain, pan = pan, binaural = true, reverbSend = 0.26f)
    }

    /**
     * Realistic crisp stone-on-stone pebble collision clack with spatial panning.
     */
    fun playPebbleClack(
        intensity: Float = 0.75f,
        pitchScale: Float = 1.0f,
        pan: Float = 0f
    ) {
        if (isMuted || !isForeground) return
        val len = (SAMPLE_RATE * 0.032f).toInt()
        val buf = FloatArray(len)
        val rng = Random(System.nanoTime())
        val f1 = 1480.0 * pitchScale
        val f2 = 2890.0 * pitchScale
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val env = exp(-t * 195f)
            val stone = sin(2.0 * PI * f1 * t).toFloat() * 0.55f +
                sin(2.0 * PI * f2 * t).toFloat() * 0.38f
            val impact = if (t < 0.0018f) (rng.nextFloat() * 2f - 1f) * 0.65f else 0f
            buf[i] = (stone * env + impact).coerceIn(-1f, 1f)
        }
        enqueueVoice(buf, (0.34f + intensity.coerceIn(0f, 1f) * 0.65f) * asmrVolume, pan = pan, binaural = true, reverbSend = 0.08f)
    }

    /**
     * Distinct hollow glass/ceramic wall knock for pebbles bouncing off the container boundary.
     */
    fun playPebbleWallTap(
        intensity: Float = 0.75f,
        pitchScale: Float = 1.0f,
        pan: Float = 0f
    ) {
        if (isMuted || !isForeground) return
        val len = (SAMPLE_RATE * 0.050f).toInt()
        val buf = FloatArray(len)
        val rng = Random(System.nanoTime())
        val f1 = 560.0 * pitchScale
        val f2 = 1180.0 * pitchScale
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val env = exp(-t * 125f)
            val glass = sin(2.0 * PI * f1 * t).toFloat() * 0.62f +
                sin(2.0 * PI * f2 * t).toFloat() * 0.28f * exp(-t * 210f)
            val tap = if (t < 0.0015f) (rng.nextFloat() * 2f - 1f) * 0.40f else 0f
            buf[i] = (glass * env + tap).coerceIn(-1f, 1f)
        }
        enqueueVoice(buf, (0.32f + intensity.coerceIn(0f, 1f) * 0.62f) * asmrVolume, pan = pan, binaural = true, reverbSend = 0.12f)
    }

    /**
     * Plays configured pebble or wall collision sound (built-in default or any AsmrTriggerSound) with spatial pan.
     */
    fun playWaterCollisionSound(
        soundId: String,
        intensity: Float = 0.75f,
        pitchScale: Float = 1.0f,
        pan: Float = 0f
    ) {
        if (isMuted || !isForeground) return
        when (soundId) {
            "DEFAULT_STONE" -> playPebbleClack(intensity, pitchScale, pan)
            "DEFAULT_WALL" -> playPebbleWallTap(intensity, pitchScale, pan)
            else -> {
                val trigger = AsmrTriggerSound.entries.find { it.name == soundId }
                if (trigger != null) {
                    playGearTrigger(trigger, customUri = null, velocityFactor = intensity, gearVolume = 0.90f, pan = pan)
                } else {
                    playPebbleClack(intensity, pitchScale, pan)
                }
            }
        }
    }

    private fun enqueueVoice(
        samples: FloatArray,
        gain: Float,
        delaySamples: Int = 0,
        pan: Float = 0f,
        binaural: Boolean = false,
        reverbSend: Float = 0f
    ) {
        if (!isForeground) return
        synchronized(voiceLock) {
            if (activeVoices.size >= MAX_VOICES) {
                activeVoices.removeAt(0)
            }
            activeVoices.add(
                ActiveVoice(
                    samples = samples,
                    position = 0,
                    gain = gain,
                    delaySamples = delaySamples,
                    pan = pan.coerceIn(-1f, 1f),
                    binaural = binaural,
                    reverbSend = reverbSend.coerceIn(0f, 0.5f)
                )
            )
        }
        signalAudioWake()
    }

    private fun runSynthesisLoop(track: AudioTrack) {
        val leftBuf = FloatArray(BUFFER_SAMPLES)
        val rightBuf = FloatArray(BUFFER_SAMPLES)
        val reverbSendL = FloatArray(BUFFER_SAMPLES)
        val reverbSendR = FloatArray(BUFFER_SAMPLES)
        val shortBuf = ShortArray(BUFFER_SAMPLES * 2)

        // Lightweight cross-channel spatial echo ring buffer (24ms / 33ms)
        val delayCap = 2048
        val delayRingL = FloatArray(delayCap)
        val delayRingR = FloatArray(delayCap)
        var delayWriteIdx = 0

        val rngL = Random(42)
        val rngR = Random(137)

        // Left & Right decorrelated pink-noise & filter states
        var b0L = 0f; var b1L = 0f; var b2L = 0f; var b3L = 0f; var b4L = 0f; var b5L = 0f; var b6L = 0f
        var b0R = 0f; var b1R = 0f; var b2R = 0f; var b3R = 0f; var b4R = 0f; var b5R = 0f; var b6R = 0f
        var lowPassL = 0f
        var lowPassR = 0f
        var highPassPrevL = 0f
        var highPassPrevR = 0f
        var streamLpL = 0f
        var streamLpR = 0f
        var streamHpL = 0f
        var streamHpR = 0f

        var lfoPhase = 0.0
        var bowlPhase = 0.0

        var rainCooldownL = 0; var dropEnvL = 0f; var dropPhaseL = 0.0; var dropFreqL = 1200f
        var rainCooldownR = 240; var dropEnvR = 0f; var dropPhaseR = 0.0; var dropFreqR = 1380f

        // Dual 5-slot overlapping micro-gurgle banks for lush stereo flowing stream
        val gurgleCount = 5
        val gurgleEnvL = FloatArray(gurgleCount); val gurglePhaseL = DoubleArray(gurgleCount); val gurgleFreqL = FloatArray(gurgleCount)
        val gurgleEnvR = FloatArray(gurgleCount); val gurglePhaseR = DoubleArray(gurgleCount); val gurgleFreqR = FloatArray(gurgleCount)
        var gurglePointerL = 0; var gurgleSpawnL = 0
        var gurglePointerR = 0; var gurgleSpawnR = 230

        var crackleCooldownL = 0; var crackleEnvL = 0f; var snapEnvL = 0f
        var crackleCooldownR = 180; var crackleEnvR = 0f; var snapEnvR = 0f

        var silentBlocks = 0

        while (isRunning) {
            val soundscape = _currentSoundscape
            val ambVol = if (_isMuted || !_isForeground) 0f else (_ambientVolume * _sleepFadeMultiplier).coerceIn(0f, 1f)
            val particleAct = if (_isForeground && !_isMuted) _particleMusicActivity else 0f
            val stereoWidth = currentStereoWidth()
            val hasAmbient = ambVol > 0.005f && soundscape != AmbientSoundscape.NONE
            val hasParticle = particleAct > 0.01f
            val hasVoices = synchronized(voiceLock) { activeVoices.isNotEmpty() }

            if (!hasAmbient && !hasParticle && !hasVoices) {
                silentBlocks++
                if (silentBlocks > 25) {
                    delayRingL.fill(0f)
                    delayRingR.fill(0f)
                    try {
                        track.pause()
                        track.flush()
                    } catch (_: Throwable) {
                    }
                    synchronized(audioWakeLock) {
                        while (isRunning && !hasPendingAudioWork()) {
                            try {
                                audioWakeLock.wait()
                            } catch (_: InterruptedException) {
                                break
                            }
                        }
                    }
                    if (!isRunning) break
                    try {
                        track.play()
                    } catch (_: Throwable) {
                        break
                    }
                    silentBlocks = 0
                    continue
                }
            } else {
                silentBlocks = 0
            }

            if (hasAmbient) {
                for (i in 0 until BUFFER_SAMPLES) {
                    val whiteL = rngL.nextFloat() * 2f - 1f
                    b0L = 0.99886f * b0L + whiteL * 0.0555179f
                    b1L = 0.99332f * b1L + whiteL * 0.0750759f
                    b2L = 0.96900f * b2L + whiteL * 0.1538520f
                    b3L = 0.86650f * b3L + whiteL * 0.3104856f
                    b4L = 0.55000f * b4L + whiteL * 0.5329522f
                    b5L = -0.7616f * b5L - whiteL * 0.0168980f
                    val pinkL = (b0L + b1L + b2L + b3L + b4L + b5L + b6L + whiteL * 0.5362f) * 0.11f
                    b6L = whiteL * 0.115926f

                    val whiteR = rngR.nextFloat() * 2f - 1f
                    b0R = 0.99886f * b0R + whiteR * 0.0555179f
                    b1R = 0.99332f * b1R + whiteR * 0.0750759f
                    b2R = 0.96900f * b2R + whiteR * 0.1538520f
                    b3R = 0.86650f * b3R + whiteR * 0.3104856f
                    b4R = 0.55000f * b4R + whiteR * 0.5329522f
                    b5R = -0.7616f * b5R - whiteR * 0.0168980f
                    val pinkR = (b0R + b1R + b2R + b3R + b4R + b5R + b6R + whiteR * 0.5362f) * 0.11f
                    b6R = whiteR * 0.115926f

                    var rawL = 0f
                    var rawR = 0f

                    when (soundscape) {
                        AmbientSoundscape.NONE -> {}

                        AmbientSoundscape.SOFT_RAIN -> {
                            lowPassL += 0.22f * (pinkL - lowPassL)
                            lowPassR += 0.22f * (pinkR - lowPassR)
                            if (rainCooldownL <= 0 && rngL.nextFloat() < 0.00058f) {
                                dropEnvL = 0.18f + rngL.nextFloat() * 0.16f
                                dropFreqL = 1000f + rngL.nextFloat() * 1500f
                                rainCooldownL = 460
                            }
                            if (rainCooldownL > 0) rainCooldownL--
                            var dropL = 0f
                            if (dropEnvL > 0.001f) {
                                dropPhaseL += 2.0 * PI * dropFreqL / SAMPLE_RATE
                                dropL = sin(dropPhaseL).toFloat() * dropEnvL
                                dropEnvL *= 0.992f
                            }

                            if (rainCooldownR <= 0 && rngR.nextFloat() < 0.00058f) {
                                dropEnvR = 0.18f + rngR.nextFloat() * 0.16f
                                dropFreqR = 1020f + rngR.nextFloat() * 1520f
                                rainCooldownR = 460
                            }
                            if (rainCooldownR > 0) rainCooldownR--
                            var dropR = 0f
                            if (dropEnvR > 0.001f) {
                                dropPhaseR += 2.0 * PI * dropFreqR / SAMPLE_RATE
                                dropR = sin(dropPhaseR).toFloat() * dropEnvR
                                dropEnvR *= 0.992f
                            }

                            rawL += (lowPassL * 0.60f + dropL * 0.45f) * ambVol
                            rawR += (lowPassR * 0.60f + dropR * 0.45f) * ambVol
                        }

                        AmbientSoundscape.FOREST_STREAM -> {
                            streamLpL += 0.18f * (pinkL - streamLpL)
                            streamHpL += 0.045f * (streamLpL - streamHpL)
                            val bedL = (streamLpL - streamHpL) * 1.15f + streamLpL * 0.22f

                            streamLpR += 0.18f * (pinkR - streamLpR)
                            streamHpR += 0.045f * (streamLpR - streamHpR)
                            val bedR = (streamLpR - streamHpR) * 1.15f + streamLpR * 0.22f

                            gurgleSpawnL++
                            if (gurgleSpawnL >= 480) {
                                gurgleSpawnL = rngL.nextInt(140)
                                gurgleEnvL[gurglePointerL] = 0.11f + rngL.nextFloat() * 0.09f
                                gurgleFreqL[gurglePointerL] = 440f + rngL.nextFloat() * 980f
                                gurglePointerL = (gurglePointerL + 1) % gurgleCount
                            }
                            var gurgleSumL = 0f
                            for (g in 0 until gurgleCount) {
                                if (gurgleEnvL[g] > 0.002f) {
                                    gurgleFreqL[g] *= 1.0006f
                                    gurglePhaseL[g] += 2.0 * PI * gurgleFreqL[g] / SAMPLE_RATE
                                    gurgleSumL += sin(gurglePhaseL[g]).toFloat() * gurgleEnvL[g]
                                    gurgleEnvL[g] *= 0.9945f
                                }
                            }

                            gurgleSpawnR++
                            if (gurgleSpawnR >= 495) {
                                gurgleSpawnR = rngR.nextInt(140)
                                gurgleEnvR[gurglePointerR] = 0.11f + rngR.nextFloat() * 0.09f
                                gurgleFreqR[gurglePointerR] = 455f + rngR.nextFloat() * 980f
                                gurglePointerR = (gurglePointerR + 1) % gurgleCount
                            }
                            var gurgleSumR = 0f
                            for (g in 0 until gurgleCount) {
                                if (gurgleEnvR[g] > 0.002f) {
                                    gurgleFreqR[g] *= 1.0006f
                                    gurglePhaseR[g] += 2.0 * PI * gurgleFreqR[g] / SAMPLE_RATE
                                    gurgleSumR += sin(gurglePhaseR[g]).toFloat() * gurgleEnvR[g]
                                    gurgleEnvR[g] *= 0.9945f
                                }
                            }

                            rawL += (bedL + gurgleSumL * 0.62f) * ambVol
                            rawR += (bedR + gurgleSumR * 0.62f) * ambVol
                        }

                        AmbientSoundscape.COZY_HEARTH -> {
                            lowPassL += 0.025f * (pinkL - lowPassL)
                            lowPassR += 0.025f * (pinkR - lowPassR)
                            if (crackleCooldownL <= 0 && rngL.nextFloat() < 0.0012f) {
                                crackleEnvL = 0.55f + rngL.nextFloat() * 0.45f
                                snapEnvL = if (rngL.nextFloat() < 0.45f) 0.7f else 0f
                                crackleCooldownL = 240 + rngL.nextInt(520)
                            }
                            if (crackleCooldownL > 0) crackleCooldownL--
                            var crackleL = 0f
                            if (crackleEnvL > 0.002f) {
                                val hp = whiteL - highPassPrevL
                                highPassPrevL = whiteL * 0.85f
                                crackleL = hp * crackleEnvL + (sin(crackleEnvL * 45f) * snapEnvL * 0.3f)
                                crackleEnvL *= 0.92f
                                snapEnvL *= 0.86f
                            }

                            if (crackleCooldownR <= 0 && rngR.nextFloat() < 0.0012f) {
                                crackleEnvR = 0.55f + rngR.nextFloat() * 0.45f
                                snapEnvR = if (rngR.nextFloat() < 0.45f) 0.7f else 0f
                                crackleCooldownR = 240 + rngR.nextInt(520)
                            }
                            if (crackleCooldownR > 0) crackleCooldownR--
                            var crackleR = 0f
                            if (crackleEnvR > 0.002f) {
                                val hp = whiteR - highPassPrevR
                                highPassPrevR = whiteR * 0.85f
                                crackleR = hp * crackleEnvR + (sin(crackleEnvR * 45f) * snapEnvR * 0.3f)
                                crackleEnvR *= 0.92f
                                snapEnvR *= 0.86f
                            }

                            rawL += (lowPassL * 0.72f + crackleL * 0.55f) * ambVol
                            rawR += (lowPassR * 0.72f + crackleR * 0.55f) * ambVol
                        }

                        AmbientSoundscape.OCEAN_WAVES -> {
                            lfoPhase += 2.0 * PI * 0.11 / SAMPLE_RATE
                            val waveEnvL = ((sin(lfoPhase).toFloat() + 1f) * 0.5f).let { it * it }
                            val waveEnvR = ((sin(lfoPhase + 0.35).toFloat() + 1f) * 0.5f).let { it * it }
                            lowPassL += (0.03f + waveEnvL * 0.22f) * (pinkL - lowPassL)
                            lowPassR += (0.03f + waveEnvR * 0.22f) * (pinkR - lowPassR)
                            rawL += lowPassL * (0.28f + waveEnvL * 0.92f) * ambVol
                            rawR += lowPassR * (0.28f + waveEnvR * 0.92f) * ambVol
                        }

                        AmbientSoundscape.TEMPLE_BOWL -> {
                            bowlPhase += 2.0 * PI / SAMPLE_RATE
                            lfoPhase += 2.0 * PI * 0.13 / SAMPLE_RATE
                            val swellL = 0.65f + 0.35f * sin(lfoPhase).toFloat()
                            val swellR = 0.65f + 0.35f * sin(lfoPhase + 0.45).toFloat()
                            val f1L = sin(bowlPhase * 174.0).toFloat() * 0.45f
                            val f2L = sin(bowlPhase * 175.8).toFloat() * 0.35f
                            val f3L = sin(bowlPhase * 348.5).toFloat() * 0.18f
                            val f4L = sin(bowlPhase * 522.0).toFloat() * 0.08f
                            val f1R = sin(bowlPhase * 174.0 + 0.35).toFloat() * 0.45f
                            val f2R = sin(bowlPhase * 175.8 - 0.25).toFloat() * 0.35f
                            val f3R = sin(bowlPhase * 348.5 + 0.4).toFloat() * 0.18f
                            val f4R = sin(bowlPhase * 522.0).toFloat() * 0.08f
                            rawL += (f1L + f2L + f3L + f4L) * swellL * 0.55f * ambVol
                            rawR += (f1R + f2R + f3R + f4R) * swellR * 0.55f * ambVol
                        }
                    }

                    // Mid-Side stereo width blend (width=0 -> pure mono; width=1 -> full true stereo)
                    val mid = (rawL + rawR) * 0.5f
                    val side = (rawL - rawR) * 0.5f
                    var outL = mid + side * stereoWidth
                    var outR = mid - side * stereoWidth

                    if (hasParticle) {
                        bowlPhase += 2.0 * PI / SAMPLE_RATE
                        val padL = (sin(bowlPhase * 261.63).toFloat() * 0.4f +
                            sin(bowlPhase * 329.63 + 0.22 * stereoWidth).toFloat() * 0.35f +
                            sin(bowlPhase * 392.00).toFloat() * 0.25f) * 0.2f
                        val padR = (sin(bowlPhase * 261.63).toFloat() * 0.4f +
                            sin(bowlPhase * 329.63 - 0.22 * stereoWidth).toFloat() * 0.35f +
                            sin(bowlPhase * 392.00 + 0.15 * stereoWidth).toFloat() * 0.25f) * 0.2f
                        outL += padL * particleAct * asmrVolume
                        outR += padR * particleAct * asmrVolume
                    }

                    leftBuf[i] = outL
                    rightBuf[i] = outR
                    reverbSendL[i] = 0f
                    reverbSendR[i] = 0f
                }
            } else if (hasParticle) {
                for (i in 0 until BUFFER_SAMPLES) {
                    bowlPhase += 2.0 * PI / SAMPLE_RATE
                    val padL = (sin(bowlPhase * 261.63).toFloat() * 0.4f +
                        sin(bowlPhase * 329.63 + 0.22 * stereoWidth).toFloat() * 0.35f +
                        sin(bowlPhase * 392.00).toFloat() * 0.25f) * 0.2f
                    val padR = (sin(bowlPhase * 261.63).toFloat() * 0.4f +
                        sin(bowlPhase * 329.63 - 0.22 * stereoWidth).toFloat() * 0.35f +
                        sin(bowlPhase * 392.00 + 0.15 * stereoWidth).toFloat() * 0.25f) * 0.2f
                    leftBuf[i] = padL * particleAct * asmrVolume
                    rightBuf[i] = padR * particleAct * asmrVolume
                    reverbSendL[i] = 0f
                    reverbSendR[i] = 0f
                }
            } else {
                leftBuf.fill(0f)
                rightBuf.fill(0f)
                reverbSendL.fill(0f)
                reverbSendR.fill(0f)
            }

            synchronized(voiceLock) {
                val iter = activeVoices.iterator()
                while (iter.hasNext()) {
                    val v = iter.next()
                    if (v.delaySamples >= BUFFER_SAMPLES) {
                        v.delaySamples -= BUFFER_SAMPLES
                        continue
                    }
                    val bufStart = v.delaySamples.coerceAtLeast(0)
                    v.delaySamples = 0
                    val availableBuf = BUFFER_SAMPLES - bufStart

                    val effPan = (v.pan * stereoWidth).coerceIn(-1f, 1f)
                    val (normL, normR) = computeConstantPowerGains(v.pan, stereoWidth)
                    val leftGain = v.gain * normL
                    val rightGain = v.gain * normR

                    val itdSamples = if (abs(effPan) > 0.04f && stereoWidth > 0.08f) {
                        (abs(effPan) * (if (v.binaural) 26f else 13f) * stereoWidth).roundToInt()
                    } else 0
                    val leftLag = if (effPan > 0f) itdSamples else 0
                    val rightLag = if (effPan < 0f) itdSamples else 0
                    val totalLenWithItd = v.samples.size + itdSamples
                    val remaining = totalLenWithItd - v.position
                    val count = remaining.coerceAtMost(availableBuf).coerceAtLeast(0)
                    val rev = v.reverbSend * stereoWidth

                    for (i in 0 until count) {
                        val posBase = v.position + i
                        val idxL = posBase - leftLag
                        val idxR = posBase - rightLag
                        val sL = if (idxL in 0 until v.samples.size) v.samples[idxL] * leftGain else 0f
                        val sR = if (idxR in 0 until v.samples.size) v.samples[idxR] * rightGain else 0f
                        if (sL != 0f) {
                            leftBuf[bufStart + i] += sL
                            if (rev > 0.002f) reverbSendL[bufStart + i] += sL * rev
                        }
                        if (sR != 0f) {
                            rightBuf[bufStart + i] += sR
                            if (rev > 0.002f) reverbSendR[bufStart + i] += sR * rev
                        }
                    }
                    v.position += count
                    if (v.position >= totalLenWithItd) {
                        iter.remove()
                    }
                }
            }

            // Cross-channel spatial tail (Haas / light binaural room reflection)
            val tapDelayL = 1058 // ~24ms
            val tapDelayR = 1411 // ~32ms
            for (i in 0 until BUFFER_SAMPLES) {
                val readL = (delayWriteIdx - tapDelayL + delayCap) % delayCap
                val readR = (delayWriteIdx - tapDelayR + delayCap) % delayCap
                val wetL = delayRingR[readR] * 0.24f
                val wetR = delayRingL[readL] * 0.24f
                delayRingL[delayWriteIdx] = reverbSendL[i] + delayRingR[readR] * 0.22f
                delayRingR[delayWriteIdx] = reverbSendR[i] + delayRingL[readL] * 0.22f
                delayWriteIdx = (delayWriteIdx + 1) % delayCap

                val sl = leftBuf[i] + wetL
                val limitedL = when {
                    sl > 1f -> 1f - 0.1f / sl
                    sl < -1f -> -1f + 0.1f / (-sl)
                    else -> sl
                }.coerceIn(-0.98f, 0.98f)
                shortBuf[i * 2] = (limitedL * 32767f).toInt().toShort()

                val sr = rightBuf[i] + wetR
                val limitedR = when {
                    sr > 1f -> 1f - 0.1f / sr
                    sr < -1f -> -1f + 0.1f / (-sr)
                    else -> sr
                }.coerceIn(-0.98f, 0.98f)
                shortBuf[i * 2 + 1] = (limitedR * 32767f).toInt().toShort()
            }

            try {
                track.write(shortBuf, 0, BUFFER_SAMPLES * 2)
            } catch (_: Exception) {
                break
            }
        }
    }

    private fun preRenderAllAsmrTriggers() {
        val rng = Random(1337)
        preRenderedTriggers[AsmrTriggerSound.WOODEN_FISH] = synthesizeSample(0.085f) { t, _ ->
            val env = exp(-t * 52f)
            val body = sin(2.0 * PI * 485.0 * t).toFloat() * 0.72f +
                sin(2.0 * PI * 970.0 * t).toFloat() * 0.32f * exp(-t * 95f)
            val click = (rng.nextFloat() * 2f - 1f) * exp(-t * 420f) * 0.35f
            (body * env + click) * 0.9f
        }
        preRenderedTriggers[AsmrTriggerSound.MECH_SWITCH] = synthesizeSample(0.055f) { t, _ ->
            val click1 = (sin(2.0 * PI * 2750.0 * t).toFloat() + (rng.nextFloat() * 2f - 1f) * 0.6f) *
                exp(-t * 320f) * 0.8f
            val t2 = (t - 0.006f).coerceAtLeast(0f)
            val click2 = if (t >= 0.006f) {
                (sin(2.0 * PI * 1620.0 * t2).toFloat() * 0.7f + sin(2.0 * PI * 420.0 * t2).toFloat() * 0.5f) *
                    exp(-t2 * 220f) * 0.85f
            } else 0f
            (click1 + click2) * 0.85f
        }
        preRenderedTriggers[AsmrTriggerSound.GLASS_NAIL] = synthesizeSample(0.065f) { t, _ ->
            val env = exp(-t * 95f)
            val ring = sin(2.0 * PI * 3420.0 * t).toFloat() * 0.5f +
                sin(2.0 * PI * 5180.0 * t).toFloat() * 0.35f +
                sin(2.0 * PI * 2140.0 * t).toFloat() * 0.25f
            val tap = (rng.nextFloat() * 2f - 1f) * exp(-t * 600f) * 0.45f
            (ring * env + tap) * 0.8f
        }
        preRenderedTriggers[AsmrTriggerSound.BAMBOO_PICK] = synthesizeSample(0.050f) { t, _ ->
            val env = exp(-t * 140f)
            val wood = sin(2.0 * PI * 860.0 * t).toFloat() * 0.45f +
                sin(2.0 * PI * 2450.0 * t).toFloat() * 0.35f
            val brush = (rng.nextFloat() * 2f - 1f) * exp(-t * 210f) * 0.5f
            (wood * env + brush) * 0.85f
        }
        preRenderedTriggers[AsmrTriggerSound.QUARTZ_CLINK] = synthesizeSample(0.11f) { t, _ ->
            val env = exp(-t * 42f)
            val clink = sin(2.0 * PI * 2980.0 * t).toFloat() * 0.45f +
                sin(2.0 * PI * 4470.0 * t).toFloat() * 0.35f +
                sin(2.0 * PI * 6120.0 * t).toFloat() * 0.25f * exp(-t * 80f)
            clink * env * 0.78f
        }
        preRenderedTriggers[AsmrTriggerSound.WATER_DROP] = synthesizeSample(0.075f) { t, progress ->
            val freq = 620f + 980f * progress * progress
            val env = exp(-t * 58f) * (1f - exp(-t * 500f))
            sin(2.0 * PI * freq * t).toFloat() * env * 0.95f
        }
        preRenderedTriggers[AsmrTriggerSound.BUBBLE_SNAP] = synthesizeSample(0.06f) { t, progress ->
            val freq = 380f + 720f * progress
            val env = exp(-t * 85f)
            val snap = (rng.nextFloat() * 2f - 1f) * exp(-t * 350f) * 0.4f
            (sin(2.0 * PI * freq * t).toFloat() * env * 0.8f + snap)
        }
        preRenderedTriggers[AsmrTriggerSound.SAND_SHAKER] = synthesizeSample(0.055f) { t, progress ->
            val env = sin(PI * progress).toFloat() * exp(-t * 45f)
            (rng.nextFloat() * 2f - 1f) * env * 0.65f
        }
        preRenderedTriggers[AsmrTriggerSound.GUITAR_PICK] = synthesizeSample(0.12f) { t, _ ->
            val env = exp(-t * 28f)
            val pluck = sin(2.0 * PI * 330.0 * t).toFloat() * 0.55f +
                sin(2.0 * PI * 660.0 * t).toFloat() * 0.35f * exp(-t * 45f) +
                sin(2.0 * PI * 990.0 * t).toFloat() * 0.2f * exp(-t * 80f)
            val pickTransient = (rng.nextFloat() * 2f - 1f) * exp(-t * 500f) * 0.28f
            (pluck * env + pickTransient) * 0.9f
        }
        preRenderedTriggers[AsmrTriggerSound.METAL_RATCHET] = synthesizeSample(0.045f) { t, _ ->
            val env = exp(-t * 165f)
            val metal = sin(2.0 * PI * 4150.0 * t).toFloat() * 0.5f +
                sin(2.0 * PI * 6450.0 * t).toFloat() * 0.35f +
                cos(2.0 * PI * 1950.0 * t).toFloat() * 0.3f
            val impulse = if (t < 0.002f) (rng.nextFloat() * 2f - 1f) * 0.7f else 0f
            (metal * env + impulse) * 0.82f
        }
        preRenderedTriggers[AsmrTriggerSound.TYPEWRITER_KEY] = synthesizeSample(0.07f) { t, _ ->
            val thump = sin(2.0 * PI * 240.0 * t).toFloat() * exp(-t * 110f) * 0.7f
            val clack = (sin(2.0 * PI * 1850.0 * t).toFloat() + (rng.nextFloat() * 2f - 1f) * 0.7f) *
                exp(-t * 190f) * 0.6f
            (thump + clack) * 0.85f
        }
        preRenderedTriggers[AsmrTriggerSound.CAMERA_SHUTTER] = synthesizeSample(0.065f) { t, _ ->
            val blade1 = (rng.nextFloat() * 2f - 1f) * exp(-t * 360f) * 0.75f
            val t2 = (t - 0.014f).coerceAtLeast(0f)
            val blade2 = if (t >= 0.014f) {
                (sin(2.0 * PI * 2100.0 * t2).toFloat() * 0.45f + (rng.nextFloat() * 2f - 1f) * 0.55f) *
                    exp(-t2 * 280f)
            } else 0f
            (blade1 + blade2) * 0.85f
        }
        preRenderedTriggers[AsmrTriggerSound.XYLOPHONE_WOOD] = synthesizeSample(0.14f) { t, _ ->
            val env = exp(-t * 28f)
            val note = sin(2.0 * PI * 784.0 * t).toFloat() * 0.7f +
                sin(2.0 * PI * 2352.0 * t).toFloat() * 0.25f * exp(-t * 75f)
            note * env * 0.88f
        }
        preRenderedTriggers[AsmrTriggerSound.STEEL_RULER] = synthesizeSample(0.16f) { t, _ ->
            val env = exp(-t * 20f)
            val twang = sin(2.0 * PI * (190.0 + 35.0 * exp(-t * 25f)) * t).toFloat() * 0.65f +
                sin(2.0 * PI * 570.0 * t).toFloat() * 0.25f
            twang * env * 0.82f
        }
        preRenderedTriggers[AsmrTriggerSound.CERAMIC_TAP] = synthesizeSample(0.08f) { t, _ ->
            val env = exp(-t * 85f)
            val tone = sin(2.0 * PI * 2420.0 * t).toFloat() * 0.6f +
                sin(2.0 * PI * 3920.0 * t).toFloat() * 0.3f
            val tap = (rng.nextFloat() * 2f - 1f) * exp(-t * 500f) * 0.35f
            (tone * env + tap) * 0.85f
        }
        preRenderedTriggers[AsmrTriggerSound.ICE_CLINK] = synthesizeSample(0.095f) { t, _ ->
            val env = exp(-t * 55f)
            val ice = sin(2.0 * PI * 3650.0 * t).toFloat() * 0.48f +
                sin(2.0 * PI * 5890.0 * t).toFloat() * 0.38f +
                sin(2.0 * PI * 1420.0 * t).toFloat() * 0.22f
            ice * env * 0.82f
        }
        preRenderedTriggers[AsmrTriggerSound.COMB_FLICK] = synthesizeSample(0.042f) { t, _ ->
            val env = exp(-t * 175f)
            val flick = sin(2.0 * PI * 1720.0 * t).toFloat() * 0.55f +
                (rng.nextFloat() * 2f - 1f) * 0.45f
            flick * env * 0.85f
        }
        preRenderedTriggers[AsmrTriggerSound.BRASS_BELL] = synthesizeSample(0.18f) { t, _ ->
            val env = exp(-t * 18f)
            val bell = sin(2.0 * PI * 1568.0 * t).toFloat() * 0.52f +
                sin(2.0 * PI * 3136.0 * t).toFloat() * 0.30f +
                sin(2.0 * PI * 4720.0 * t).toFloat() * 0.16f * exp(-t * 45f)
            bell * env * 0.8f
        }
    }

    private inline fun synthesizeSample(
        durationSec: Float,
        generator: (timeSec: Float, progress: Float) -> Float
    ): FloatArray {
        val len = (SAMPLE_RATE * durationSec).toInt().coerceAtLeast(1)
        val arr = FloatArray(len)
        for (i in 0 until len) {
            val t = i.toFloat() / SAMPLE_RATE
            val progress = i.toFloat() / len
            arr[i] = generator(t, progress).coerceIn(-1f, 1f)
        }
        return arr
    }
}
