package de.fishingpvalues.pegel.dsp

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.random.Random

class FftAndBandsTest {
    @Test
    fun fftMatchesNaiveDft() {
        val n = 64
        val rnd = Random(1)
        val x = DoubleArray(n) { rnd.nextDouble() - 0.5 }
        val re = x.copyOf()
        val im = DoubleArray(n)
        Fft(n).transform(re, im)
        for (k in 0 until n) {
            var r = 0.0
            var i = 0.0
            for (t in 0 until n) {
                r += x[t] * cos(2 * PI * k * t / n)
                i -= x[t] * sin(2 * PI * k * t / n)
            }
            assertThat(re[k]).isWithin(1e-9).of(r)
            assertThat(im[k]).isWithin(1e-9).of(i)
        }
    }

    @Test
    fun bandsAreBase10ThirdOctaves() {
        val b = ThirdOctaveBands.bands
        assertThat(b).hasSize(30)
        assertThat(b.first().label).isEqualTo("25")
        assertThat(b.last().label).isEqualTo("20k")
        val k = b.first { it.label == "1k" }
        assertThat(k.centre).isWithin(1e-9).of(1000.0)
        for (i in 1 until b.size) assertThat(b[i].lower).isWithin(1e-6).of(b[i - 1].upper)
    }

    @Test
    fun sineLandsInItsBandWithItsLevel() {
        val fs = 48_000
        val a = ThirdOctaveAnalyzer(fs)
        val block = FloatArray(fs * 2) { (0.1 * sin(2 * PI * 1000.0 * it / fs)).toFloat() }
        assertThat(a.process(block)).isTrue()
        val levels = a.levelsDb()
        val i = ThirdOctaveBands.bands.indexOfFirst { it.label == "1k" }
        assertThat(levels[i]).isWithin(0.3).of(-23.01)
        assertThat(levels[i - 2]).isLessThan(levels[i] - 30)
        assertThat(levels[i + 2]).isLessThan(levels[i] - 30)
    }

    @Test
    fun whiteNoiseBandPowersAddUpToTheSignal() {
        val fs = 48_000
        val a = ThirdOctaveAnalyzer(fs, tauSeconds = 30.0)
        val rnd = Random(3)
        val x = FloatArray(fs * 4) { ((rnd.nextDouble() * 2 - 1) * 0.3).toFloat() }
        a.process(x)
        val total = a.levelsDb().sumOf { Math.pow(10.0, it / 10) }
        // bands cover 22.4 Hz-22.4 kHz of 0-24 kHz: about 93 % of white noise power
        val expected = 10 * log10(0.3 * 0.3 / 3 * (22387.0 - 22.4) / 24000.0)
        assertThat(10 * log10(total)).isWithin(0.3).of(expected)
    }

    @Test
    fun resetForgetsHistory() {
        val a = ThirdOctaveAnalyzer(48_000)
        a.process(FloatArray(10_000) { 0.5f })
        a.reset()
        assertThat(a.hasData).isFalse()
    }
}
