package de.fishingpvalues.pegel.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/** Frequency weightings of IEC 61672-1. Z is flat (with a 2 Hz DC blocker). */
enum class FrequencyWeighting { A, C, Z }

/**
 * Pole frequencies of IEC 61672-1:2013, Annex E (E.2 to E.4).
 */
internal object IecConstants {
    const val F1 = 20.598997
    const val F2 = 107.65265
    const val F3 = 737.86223
    const val F4 = 12194.217
    const val A1000 = -2.000
    const val C1000 = -0.062
}

/**
 * Exact analog weighting in dB at [f] Hz (IEC 61672-1 Annex E). Used for the spectrum bands and as
 * the reference the digital filters are tested against.
 */
fun analogWeightingDb(weighting: FrequencyWeighting, f: Double): Double {
    if (weighting == FrequencyWeighting.Z) return 0.0
    val f2 = f * f
    val f1s = IecConstants.F1 * IecConstants.F1
    val f4s = IecConstants.F4 * IecConstants.F4
    return when (weighting) {
        FrequencyWeighting.C -> 20 * log10(f4s * f2 / ((f2 + f1s) * (f2 + f4s))) - IecConstants.C1000
        FrequencyWeighting.A -> {
            val num = f4s * f2 * f2
            val den = (f2 + f1s) * sqrt(f2 + IecConstants.F2 * IecConstants.F2) *
                sqrt(f2 + IecConstants.F3 * IecConstants.F3) * (f2 + f4s)
            20 * log10(num / den) - IecConstants.A1000
        }
        FrequencyWeighting.Z -> 0.0
    }
}

/**
 * Digital weighting filter: the IEC analog prototype mapped with the bilinear transform into a
 * cascade of first-order sections (zero, pole), normalised to 0 dB at 1 kHz.
 *
 * The bilinear transform compresses frequencies near Nyquist: at 48 kHz the A curve is exact
 * within 0.05 dB up to 4 kHz and about 0.6 dB low at 8 kHz, inside the IEC class 1 tolerance and
 * far above anything a phone microphone measures reliably.
 */
class WeightingFilter(val weighting: FrequencyWeighting, val sampleRate: Int) {
    private val zeros: DoubleArray
    private val poles: DoubleArray
    private val gain: Double
    private val xPrev: DoubleArray
    private val yPrev: DoubleArray

    init {
        val fs2 = 2.0 * sampleRate
        fun pole(f: Double): Double {
            val w = 2 * PI * f
            return (fs2 - w) / (fs2 + w)
        }
        val p1 = pole(IecConstants.F1)
        val p4 = pole(IecConstants.F4)
        when (weighting) {
            FrequencyWeighting.A -> {
                zeros = doubleArrayOf(1.0, 1.0, 1.0, 1.0, -1.0, -1.0)
                poles = doubleArrayOf(p1, p1, pole(IecConstants.F2), pole(IecConstants.F3), p4, p4)
            }
            FrequencyWeighting.C -> {
                zeros = doubleArrayOf(1.0, 1.0, -1.0, -1.0)
                poles = doubleArrayOf(p1, p1, p4, p4)
            }
            FrequencyWeighting.Z -> {
                zeros = doubleArrayOf(1.0)
                poles = doubleArrayOf(1.0 - 2 * PI * 2.0 / sampleRate)
            }
        }
        xPrev = DoubleArray(zeros.size)
        yPrev = DoubleArray(zeros.size)
        gain = 1.0 / rawMagnitude(1000.0)
    }

    private fun rawMagnitude(f: Double): Double {
        val w = 2 * PI * f / sampleRate
        val c = cos(w)
        val s = sin(w)
        var mag = 1.0
        for (i in zeros.indices) {
            // |1 - q e^{-jw}| = sqrt((1 - q cos w)^2 + (q sin w)^2)
            val zr = 1 - zeros[i] * c
            val zi = zeros[i] * s
            val pr = 1 - poles[i] * c
            val pi = poles[i] * s
            mag *= sqrt(zr * zr + zi * zi) / sqrt(pr * pr + pi * pi)
        }
        return mag
    }

    /** Magnitude response of this digital filter in dB at [f] Hz. */
    fun magnitudeDb(f: Double): Double = 20 * log10(gain * rawMagnitude(f))

    fun process(x: Double): Double {
        var v = x * gain
        for (i in zeros.indices) {
            val y = v - zeros[i] * xPrev[i] + poles[i] * yPrev[i]
            xPrev[i] = v
            yPrev[i] = y
            v = y
        }
        return v
    }

    fun reset() {
        xPrev.fill(0.0)
        yPrev.fill(0.0)
    }
}
