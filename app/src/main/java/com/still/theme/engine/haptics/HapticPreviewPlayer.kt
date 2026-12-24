package com.still.theme.engine.haptics

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.still.theme.core.model.HapticEvent
import com.still.theme.core.model.HapticSpec
import kotlin.math.roundToInt

class HapticPreviewPlayer(context: Context) {
    private val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
    private val vibrator: Vibrator? = vibratorManager?.defaultVibrator

    fun hasVibrator(): Boolean = vibrator?.hasVibrator() == true

    fun supportsPrimitives(): Boolean {
        val v = vibrator ?: return false
        return v.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_CLICK,
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
        )
    }

    fun play(spec: HapticSpec) {
        val events = HapticPatternSynthesizer.synthesize(spec)
        playEvents(events, preferPrimitives = spec.crispness >= 0.55f)
    }

    fun playTapFeedback(intensity: Float = 0.75f, crispness: Float = 0.7f) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (supportsPrimitives() && crispness >= 0.5f) {
            val effect = VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, intensity.coerceIn(0.2f, 1f))
                .compose()
            v.vibrate(effect)
        } else {
            val amp = (intensity * 255f).roundToInt().coerceIn(40, 255)
            v.vibrate(VibrationEffect.createOneShot(24L, amp))
        }
    }

    fun playEvents(events: List<HapticEvent>, preferPrimitives: Boolean = false) {
        val v = vibrator ?: return
        if (!v.hasVibrator() || events.isEmpty()) return

        val effect = if (preferPrimitives && supportsPrimitives()) {
            buildPrimitiveEffect(events)
        } else {
            buildWaveformEffect(events)
        }
        v.cancel()
        v.vibrate(effect)
    }

    fun cancel() {
        vibrator?.cancel()
    }

    private fun buildPrimitiveEffect(events: List<HapticEvent>): VibrationEffect {
        val comp = VibrationEffect.startComposition()
        for ((index, ev) in events.withIndex()) {
            val primitive = when {
                ev.crispness >= 0.72f -> VibrationEffect.Composition.PRIMITIVE_CLICK
                ev.durationMs >= 90 -> VibrationEffect.Composition.PRIMITIVE_THUD
                else -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK
            }
            val delay = if (index == 0) 0 else ev.delayMs.coerceIn(10, 1500)
            comp.addPrimitive(primitive, ev.amplitude.coerceIn(0.15f, 1f), delay)
        }
        return comp.compose()
    }

    private fun buildWaveformEffect(events: List<HapticEvent>): VibrationEffect {
        val timings = mutableListOf<Long>()
        val amplitudes = mutableListOf<Int>()
        for ((index, ev) in events.withIndex()) {
            val pause = if (index == 0) ev.delayMs.toLong().coerceAtLeast(0L) else ev.delayMs.toLong().coerceAtLeast(15L)
            if (pause > 0L) {
                timings += pause
                amplitudes += 0
            }
            timings += ev.durationMs.toLong().coerceIn(12L, 1200L)
            amplitudes += (ev.amplitude * 255f).roundToInt().coerceIn(30, 255)
        }
        return VibrationEffect.createWaveform(timings.toLongArray(), amplitudes.toIntArray(), -1)
    }
}
