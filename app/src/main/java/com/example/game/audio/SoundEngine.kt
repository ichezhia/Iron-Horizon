package com.example.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-dependency procedural tactical sound & haptic synthesizer for rapid-fire cannon shots,
 * magazine reload breech clack, target lock ping, metallic ricochets, crumbles, and tank explosions.
 */
class SoundEngine(context: Context) {

    @Volatile
    var enabled: Boolean = true

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sampleRate = 22050

    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    private val cannonPcm: ShortArray = synthesizeCannon(0.19f, 124f, 0.88f)
    private val enemyShotPcm: ShortArray = synthesizeCannon(0.16f, 148f, 0.52f)
    private val ricochetPcm: ShortArray = synthesizeRicochet()
    private val crumblePcm: ShortArray = synthesizeExplosion(0.26f, 95f, 0.7f)
    private val tankBoomPcm: ShortArray = synthesizeExplosion(0.46f, 64f, 1.0f)
    private val pickupPcm: ShortArray = synthesizeChime()
    private val lockPingPcm: ShortArray = synthesizeLockBeep()
    private val reloadClackPcm: ShortArray = synthesizeReloadClack()

    fun playPlayerCannon() {
        if (enabled) playPcm(cannonPcm)
        vibrate(18L, 115)
    }

    fun playEnemyCannon() {
        if (enabled) playPcm(enemyShotPcm)
    }

    fun playRicochet() {
        if (enabled) playPcm(ricochetPcm)
    }

    fun playCrumble() {
        if (enabled) playPcm(crumblePcm)
    }

    fun playTankExplosion(isPlayerHit: Boolean = false) {
        if (enabled) playPcm(tankBoomPcm)
        vibrate(if (isPlayerHit) 65L else 42L, if (isPlayerHit) 210 else 160)
    }

    fun playPickup() {
        if (enabled) playPcm(pickupPcm)
        vibrate(16L, 90)
    }

    fun playTargetLock() {
        if (enabled) playPcm(lockPingPcm)
        vibrate(14L, 80)
    }

    fun playReloadComplete() {
        if (enabled) playPcm(reloadClackPcm)
        vibrate(20L, 95)
    }

    fun release() {
        scope.cancel()
    }

    private fun vibrate(ms: Long, amplitude: Int) {
        try {
            val vib = vibrator ?: return
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(ms, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(ms)
            }
        } catch (_: Exception) {
            // Ignore haptic unavailability on emulators
        }
    }

    private fun playPcm(samples: ShortArray) {
        scope.launch {
            var track: AudioTrack? = null
            try {
                val byteCount = samples.size * 2
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(byteCount)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(samples, 0, samples.size)
                track.play()
                val durationMs = (samples.size * 1000L) / sampleRate + 60L
                kotlinx.coroutines.delay(durationMs)
            } catch (_: Exception) {
                // Ignore audio track issues if hardware audio unavailable
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun synthesizeCannon(duration: Float, baseFreq: Float, gain: Float): ShortArray {
        val count = (sampleRate * duration).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 17f)
            val freq = baseFreq * exp(-t * 9.5f) + 34f
            phase += 2.0 * PI * freq / sampleRate
            val punch = sin(phase).toFloat() * 0.72f
            val blastNoise = (Random.nextFloat() * 2f - 1f) * exp(-t * 25f) * 0.56f
            val sample = ((punch + blastNoise) * env * gain).coerceIn(-1f, 1f)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeRicochet(): ShortArray {
        val duration = 0.22f
        val count = (sampleRate * duration).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 14f)
            val freq = 2100f * exp(-t * 5.2f) + 520f
            phase += 2.0 * PI * freq / sampleRate
            val metallic = sin(phase).toFloat() * 0.65f + sin(phase * 1.73).toFloat() * 0.25f
            val sample = (metallic * env * 0.65f).coerceIn(-1f, 1f)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeExplosion(duration: Float, rumbleFreq: Float, gain: Float): ShortArray {
        val count = (sampleRate * duration).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        var lowPassNoise = 0f
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * (5.2f / duration.coerceAtLeast(0.2f)))
            val freq = rumbleFreq * exp(-t * 3.5f) + 28f
            phase += 2.0 * PI * freq / sampleRate
            val white = Random.nextFloat() * 2f - 1f
            lowPassNoise += (white - lowPassNoise) * 0.18f
            val sample = ((sin(phase).toFloat() * 0.45f + lowPassNoise * 0.85f) * env * gain).coerceIn(-1f, 1f)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeChime(): ShortArray {
        val duration = 0.2f
        val count = (sampleRate * duration).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val freq = if (t < 0.09f) 660.0 else 990.0
            val env = exp(-t * 10f)
            val s = sin(2.0 * PI * freq * t).toFloat() * env * 0.48f
            out[i] = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeLockBeep(): ShortArray {
        val duration = 0.13f
        val count = (sampleRate * duration).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val freq = if (t < 0.055f) 1180.0 else 1680.0
            val env = exp(-t * 16f)
            val s = sin(2.0 * PI * freq * t).toFloat() * env * 0.42f
            out[i] = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthesizeReloadClack(): ShortArray {
        val duration = 0.16f
        val count = (sampleRate * duration).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val hit1 = if (t < 0.06f) exp(-t * 48f) * ((Random.nextFloat() * 2f - 1f) * 0.6f + sin(2.0 * PI * 420.0 * t).toFloat() * 0.4f) else 0f
            val hit2 = if (t >= 0.075f) exp(-(t - 0.075f) * 36f) * ((Random.nextFloat() * 2f - 1f) * 0.4f + sin(2.0 * PI * 760.0 * t).toFloat() * 0.6f) else 0f
            val s = ((hit1 + hit2) * 0.65f).coerceIn(-1f, 1f)
            out[i] = (s * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
