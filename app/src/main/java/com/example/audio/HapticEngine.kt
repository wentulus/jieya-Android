package com.example.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.getSystemService
import kotlin.math.roundToInt

class HapticEngine(context: Context) {
    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService<VibratorManager>()
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Throwable) {
        null
    }

    private val supportsPredefinedTick: Boolean
    private val supportsPredefinedClick: Boolean

    init {
        var tickSupported = false
        var clickSupported = false
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vibrator != null && vibrator.hasVibrator()) {
                val res = vibrator.areEffectsSupported(
                    VibrationEffect.EFFECT_TICK,
                    VibrationEffect.EFFECT_CLICK
                )
                tickSupported = res.getOrNull(0) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
                clickSupported = res.getOrNull(1) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
            }
        } catch (_: Throwable) {
        }
        supportsPredefinedTick = tickSupported
        supportsPredefinedClick = clickSupported
    }

    @Volatile var isEnabled: Boolean = true
    @Volatile var isForeground: Boolean = true

    private var lastTickTimeMs: Long = 0L
    private var lastSandTimeMs: Long = 0L
    private var lastWaterTimeMs: Long = 0L
    private var lastPebbleTimeMs: Long = 0L

    fun cancelAll() {
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
    }

    fun triggerOrbFeedback(heavy: Boolean = false) {
        if (!isEnabled || !isForeground) return
        if (heavy && supportsPredefinedClick) {
            vibratePredefined(VibrationEffect.EFFECT_CLICK)
        } else {
            vibratePulse(if (heavy) 14L else 8L, if (heavy) 165 else 95)
        }
    }

    fun triggerGearTick(force: Float) {
        if (!isEnabled || !isForeground) return
        val now = System.currentTimeMillis()
        if (now - lastTickTimeMs < 10L) return
        lastTickTimeMs = now

        val clampedForce = force.coerceIn(0.15f, 1.0f)
        if (clampedForce >= 0.72f && supportsPredefinedClick) {
            vibratePredefined(VibrationEffect.EFFECT_CLICK)
            return
        }
        if (clampedForce < 0.72f && supportsPredefinedTick) {
            vibratePredefined(VibrationEffect.EFFECT_TICK)
            return
        }

        val durationMs = (6L + (clampedForce * 9L).toLong()).coerceIn(6L, 16L)
        val amplitude = (60 + (clampedForce * 190f).roundToInt()).coerceIn(40, 255)
        vibratePulse(durationMs, amplitude)
    }

    fun triggerBubblePop(intensity: Float = 0.85f) {
        if (!isEnabled || !isForeground) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val amp = (110 + (intensity.coerceIn(0f, 1f) * 145f).roundToInt()).coerceIn(60, 255)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0, 8, 12, 16)
                val amplitudes = intArrayOf(0, (amp * 0.45f).toInt().coerceAtLeast(30), 0, amp)
                if (v.hasAmplitudeControl()) {
                    v.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                } else {
                    v.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(18L)
            }
        } catch (_: SecurityException) {
        }
    }

    fun triggerParticleBrush() {
        if (!isEnabled || !isForeground) return
        val now = System.currentTimeMillis()
        if (now - lastTickTimeMs < 48L) return
        lastTickTimeMs = now
        if (supportsPredefinedTick) {
            vibratePredefined(VibrationEffect.EFFECT_TICK)
        } else {
            vibratePulse(6L, 38)
        }
    }

    fun triggerWaterImpact(intensity: Float) {
        if (!isEnabled || !isForeground) return
        val now = System.currentTimeMillis()
        if (now - lastWaterTimeMs < 75L) return
        lastWaterTimeMs = now
        val clamped = intensity.coerceIn(0.2f, 1f)
        vibratePulse((10L + (clamped * 20L).toLong()), (50 + (clamped * 145f).toInt()).coerceIn(35, 210))
    }

    fun triggerSandGrain(flowRate: Float) {
        if (!isEnabled || !isForeground || flowRate <= 0.05f) return
        val now = System.currentTimeMillis()
        val minInterval = (85L - (flowRate.coerceIn(0f, 1f) * 50L).toLong()).coerceAtLeast(30L)
        if (now - lastSandTimeMs < minInterval) return
        lastSandTimeMs = now
        vibratePulse(5L, (28 + (flowRate * 48f).toInt()).coerceIn(25, 95))
    }

    fun triggerPebbleClack(intensity: Float) {
        if (!isEnabled || !isForeground) return
        val now = System.currentTimeMillis()
        if (now - lastPebbleTimeMs < 35L) return
        lastPebbleTimeMs = now
        val clamped = intensity.coerceIn(0.2f, 1f)
        if (clamped > 0.65f && supportsPredefinedClick) {
            vibratePredefined(VibrationEffect.EFFECT_CLICK)
        } else {
            vibratePulse((8L + (clamped * 10L).toLong()), (75 + (clamped * 170f).toInt()).coerceIn(50, 245))
        }
    }

    private fun vibratePredefined(effectId: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                v.vibrate(VibrationEffect.createPredefined(effectId))
            }
        } catch (_: Exception) {
        }
    }

    private fun vibratePulse(durationMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val safeAmp = if (v.hasAmplitudeControl()) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                v.vibrate(VibrationEffect.createOneShot(durationMs, safeAmp))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        } catch (_: SecurityException) {
        }
    }
}
