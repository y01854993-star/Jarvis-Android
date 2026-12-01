package com.jarvis.tablet.domain.voice

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Audio effects on raw 16-bit mono PCM. Pure maths, no Android, so the voice timbre is testable. */
object VoiceFx {
    /**
     * Ring modulator + short comb filter = the metallic JARVIS timbre, kept intelligible, then normalised.
     * @param amount 0.0 (clean, only normalised) .. 1.0 (strongly robotic)
     */
    fun robotize(x: ShortArray, sampleRate: Int, amount: Double): ShortArray {
        val d = max(1, (sampleRate * 0.011).toInt())
        val ringMix = (0.30 * amount).toFloat()
        val combGain = (0.40 * amount).toFloat()
        val y = FloatArray(x.size)
        val w = 2.0 * PI * 95.0 / sampleRate
        for (i in x.indices) {
            val s = x[i] / 32768f
            val ring = s * sin(w * i).toFloat()
            var v = (1f - ringMix) * s + ringMix * ring
            if (i >= d) v += combGain * y[i - d]
            y[i] = v
        }
        var peak = 0.01f
        for (v in y) peak = max(peak, abs(v))
        val g = min(1.8f, 0.92f / peak)
        return ShortArray(y.size) { (y[it] * g * 32767f).toInt().coerceIn(-32768, 32767).toShort() }
    }
}
