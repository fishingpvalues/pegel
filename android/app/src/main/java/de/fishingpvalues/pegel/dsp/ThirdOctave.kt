package de.fishingpvalues.pegel.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow

/** One-third-octave band, base-10 (IEC 61260-1): exact centre, edges and the printed nominal label. */
data class Band(val centre: Double, val lower: Double, val upper: Double, val label: String)

object ThirdOctaveBands {
    private val nominal = listOf(
        "25", "31.5", "40", "50", "63", "80", "100", "125", "160", "200", "250", "315", "400", "500",
        "630", "800", "1k", "1.25k", "1.6k", "2k", "2.5k", "3.15k", "4k", "5k", "6.3k", "8k", "10k",
        "12.5k", "16k", "20k",
    )

    /** 25 Hz to 20 kHz: 30 bands. */
    val bands: List<Band> = (-16..13).mapIndexed { i, n ->
        val fc = 1000.0 * 10.0.pow(n / 10.0)
        Band(fc, fc * 10.0.pow(-1.0 / 20), fc * 10.0.pow(1.0 / 20), nominal[i])
    }
}

/**
 * 1/3-octave analyser: Hann-windowed FFT frames (50 % overlap), bin powers summed per band and
 * scaled so that the band powers add up to the signal's mean square (Parseval). Each band is then
 * exponentially averaged with time constant [tauSeconds] (frame-rate equivalent of IEC Slow).
 */
class ThirdOctaveAnalyzer(val sampleRate: Int, val fftSize: Int = 8192, private val tauSeconds: Double = 1.0,) {
    private val fft = Fft(fftSize)
    private val window = DoubleArray(fftSize) { 0.5 - 0.5 * cos(2 * PI * it / fftSize) }
    private val windowPower = window.sumOf { it * it }
    private val hop = fftSize / 2
    private val ring = DoubleArray(fftSize)
    private var pos = 0 // next write index; also the oldest sample once the ring is full
    private var filled = 0 // samples written, capped at fftSize
    private var sinceFrame = 0
    private val re = DoubleArray(fftSize)
    private val im = DoubleArray(fftSize)
    private val bins: List<IntRange> = ThirdOctaveBands.bands.map { b ->
        val lo = kotlin.math.ceil(b.lower * fftSize / sampleRate).toInt().coerceAtLeast(1)
        val hi = kotlin.math.floor(b.upper * fftSize / sampleRate).toInt().coerceAtMost(fftSize / 2 - 1)
        lo..hi
    }
    private val alpha = 1 - exp(-(hop.toDouble() / sampleRate) / tauSeconds)
    private val averaged = DoubleArray(ThirdOctaveBands.bands.size)
    private var frames = 0

    /** Feeds samples; returns true when at least one new frame was analysed. */
    fun process(block: FloatArray, length: Int = block.size): Boolean {
        var produced = false
        for (i in 0 until length) {
            ring[pos] = block[i].toDouble()
            pos = (pos + 1) % fftSize
            if (filled < fftSize) filled++
            sinceFrame++
            if (filled >= fftSize && sinceFrame >= hop) {
                sinceFrame = 0
                frame()
                produced = true
            }
        }
        return produced
    }

    private fun frame() {
        val start = pos
        for (i in 0 until fftSize) {
            re[i] = ring[(start + i) % fftSize] * window[i]
            im[i] = 0.0
        }
        fft.transform(re, im)
        val scale = 2.0 / (fftSize * windowPower)
        for ((b, range) in bins.withIndex()) {
            var p = 0.0
            for (k in range) p += re[k] * re[k] + im[k] * im[k]
            p *= scale
            averaged[b] = if (frames == 0) p else averaged[b] + (p - averaged[b]) * alpha
        }
        frames++
    }

    val hasData: Boolean get() = frames > 0

    /** Unweighted band levels in dBFS (mean square). */
    fun levelsDb(): DoubleArray = DoubleArray(averaged.size) { powerToDb(averaged[it]) }

    fun reset() {
        filled = 0
        pos = 0
        sinceFrame = 0
        frames = 0
        averaged.fill(0.0)
    }
}
