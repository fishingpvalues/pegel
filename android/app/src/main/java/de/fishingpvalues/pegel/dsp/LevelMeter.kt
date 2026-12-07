package de.fishingpvalues.pegel.dsp

import kotlin.math.exp
import kotlin.math.log10

/** Exponential time weightings of IEC 61672-1: Fast 125 ms, Slow 1 s. */
enum class TimeWeighting(val tauSeconds: Double) { FAST(0.125), SLOW(1.0) }

/** Levels in dB re full scale (dBFS, sine peak 1.0 = -3.01 dB). Calibration is added later. */
data class LevelSnapshot(
    val fast: Double,
    val slow: Double,
    val leq: Double,
    val minFast: Double,
    val maxFast: Double,
    val minSlow: Double,
    val maxSlow: Double,
    val seconds: Double,
)

const val FLOOR_DB = -140.0

fun powerToDb(ms: Double): Double = if (ms <= 1e-14) FLOOR_DB else 10 * log10(ms)

/**
 * One weighting filter feeding two exponential averagers (Fast and Slow) and an Leq integrator.
 * Min and max ignore the first [settleSeconds] so the averagers' start from zero is not counted.
 */
class LevelMeter(weighting: FrequencyWeighting, private val sampleRate: Int, private val settleSeconds: Double = 1.5,) {
    private val filter = WeightingFilter(weighting, sampleRate)
    private val aFast = 1 - exp(-1.0 / (TimeWeighting.FAST.tauSeconds * sampleRate))
    private val aSlow = 1 - exp(-1.0 / (TimeWeighting.SLOW.tauSeconds * sampleRate))
    private var msFast = 0.0
    private var msSlow = 0.0
    private var sum = 0.0
    private var count = 0L
    private var minFast = Double.POSITIVE_INFINITY
    private var maxFast = Double.NEGATIVE_INFINITY
    private var minSlow = Double.POSITIVE_INFINITY
    private var maxSlow = Double.NEGATIVE_INFINITY
    private var settleLeft = (settleSeconds * sampleRate).toLong()

    /** Mean square of the weighted signal over the last processed block. */
    var lastBlockMeanSquare: Double = 0.0
        private set

    fun process(block: FloatArray, length: Int = block.size): LevelSnapshot {
        var blockSum = 0.0
        for (i in 0 until length) {
            val y = filter.process(block[i].toDouble())
            val p = y * y
            blockSum += p
            msFast += (p - msFast) * aFast
            msSlow += (p - msSlow) * aSlow
            if (settleLeft > 0) {
                settleLeft--
            } else {
                sum += p
                count++
                if (msFast < minFast) minFast = msFast
                if (msFast > maxFast) maxFast = msFast
                if (msSlow < minSlow) minSlow = msSlow
                if (msSlow > maxSlow) maxSlow = msSlow
            }
        }
        lastBlockMeanSquare = if (length > 0) blockSum / length else 0.0
        return snapshot()
    }

    fun snapshot(): LevelSnapshot {
        val have = count > 0
        return LevelSnapshot(
            fast = powerToDb(msFast),
            slow = powerToDb(msSlow),
            leq = if (have) powerToDb(sum / count) else powerToDb(msSlow),
            minFast = if (have) powerToDb(minFast) else powerToDb(msFast),
            maxFast = if (have) powerToDb(maxFast) else powerToDb(msFast),
            minSlow = if (have) powerToDb(minSlow) else powerToDb(msSlow),
            maxSlow = if (have) powerToDb(maxSlow) else powerToDb(msSlow),
            seconds = count.toDouble() / sampleRate,
        )
    }

    /** Clears Leq, min and max; the running averagers keep their state (no new settle time). */
    fun resetStatistics() {
        sum = 0.0
        count = 0
        minFast = Double.POSITIVE_INFINITY
        maxFast = Double.NEGATIVE_INFINITY
        minSlow = Double.POSITIVE_INFINITY
        maxSlow = Double.NEGATIVE_INFINITY
    }
}

/**
 * Energy average over a fixed window: what a capture stores. Feed it weighted mean squares per
 * block with their sample counts.
 */
class WindowAverager {
    private var sum = 0.0
    private var n = 0L

    fun add(meanSquare: Double, samples: Int) {
        sum += meanSquare * samples
        n += samples
    }

    val samples: Long get() = n
    fun db(): Double = if (n == 0L) FLOOR_DB else powerToDb(sum / n)
}
