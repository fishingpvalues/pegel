package de.fishingpvalues.pegel.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The reference signal the app plays for self-calibration: pink noise band-limited to 500 Hz to
 * 2 kHz (SMPTE RP 200 style; the phone microphone and the room are both well behaved there) at an
 * exact RMS level. -30 dBFS is the level of the receivers' own test noise, which Audyssey and THX
 * calibrate to 75 dB C at the seat with master volume at 0 dB.
 */
object ReferenceNoise {
    const val LOW_HZ = 500.0
    const val HIGH_HZ = 2000.0
    const val RMS_DBFS = -30.0

    /** Bands whose centre lies in the pass band: where a correct recording has its energy. */
    val passBands: List<Int> = ThirdOctaveBands.bands.indices.filter {
        ThirdOctaveBands.bands[it].centre in LOW_HZ * 0.99..HIGH_HZ * 1.01
    }

    /**
     * [seconds] of mono noise, meant to be looped. Scaled so its RMS is exactly [rmsDbfs]; the
     * first 0.5 s of filter start-up are generated and dropped.
     */
    fun generate(sampleRate: Int, seconds: Double = 5.0, rmsDbfs: Double = RMS_DBFS, seed: Int = 11): FloatArray {
        val n = (seconds * sampleRate).toInt()
        val skip = sampleRate / 2
        val rnd = Random(seed)
        val pink = PinkFilter()
        val filters = listOf(
            Biquad.highPass(LOW_HZ, sampleRate),
            Biquad.highPass(LOW_HZ, sampleRate),
            Biquad.lowPass(HIGH_HZ, sampleRate),
            Biquad.lowPass(HIGH_HZ, sampleRate),
        )
        val out = DoubleArray(n)
        for (i in 0 until n + skip) {
            var x = pink.next(rnd.nextDouble() * 2 - 1)
            for (f in filters) x = f.process(x)
            if (i >= skip) out[i - skip] = x
        }
        val rms = sqrt(out.sumOf { it * it } / n)
        val scale = 10.0.pow(rmsDbfs / 20) / rms
        return FloatArray(n) { (out[it] * scale).toFloat() }
    }

    /**
     * Fraction of the band power (linear, unweighted) that lies in [passBands]. Room noise or a
     * different signal gives a small share; the played noise gives most of it.
     */
    fun passBandShare(bandsDb: DoubleArray): Double {
        if (bandsDb.isEmpty()) return 0.0
        val p = DoubleArray(bandsDb.size) { if (bandsDb[it] <= FLOOR_DB) 0.0 else 10.0.pow(bandsDb[it] / 10) }
        val total = p.sum()
        if (total <= 0) return 0.0
        return passBands.sumOf { p[it] } / total
    }
}

/** Paul Kellet's refined pink filter (-3 dB per octave, within 0.05 dB above 9 Hz). */
internal class PinkFilter {
    private var b0 = 0.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var b3 = 0.0
    private var b4 = 0.0
    private var b5 = 0.0
    private var b6 = 0.0

    fun next(w: Double): Double {
        b0 = 0.99886 * b0 + w * 0.0555179
        b1 = 0.99332 * b1 + w * 0.0750759
        b2 = 0.96900 * b2 + w * 0.1538520
        b3 = 0.86650 * b3 + w * 0.3104856
        b4 = 0.55000 * b4 + w * 0.5329522
        b5 = -0.7616 * b5 - w * 0.0168980
        val out = b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362
        b6 = w * 0.115926
        return out
    }
}

/** Second-order Butterworth section (RBJ cookbook, Q = 1/sqrt 2), direct form I. */
internal class Biquad private constructor(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double,
) {
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun process(x: Double): Double {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        return y
    }

    companion object {
        private const val Q = 0.7071067811865476

        fun lowPass(f: Double, rate: Int): Biquad {
            val w = 2 * PI * f / rate
            val alpha = sin(w) / (2 * Q)
            val c = cos(w)
            val a0 = 1 + alpha
            return Biquad((1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
        }

        fun highPass(f: Double, rate: Int): Biquad {
            val w = 2 * PI * f / rate
            val alpha = sin(w) / (2 * Q)
            val c = cos(w)
            val a0 = 1 + alpha
            return Biquad((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
        }
    }
}
