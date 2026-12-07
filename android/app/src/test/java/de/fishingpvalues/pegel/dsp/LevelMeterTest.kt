package de.fishingpvalues.pegel.dsp

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class LevelMeterTest {
    private val fs = 48_000

    private fun sine(amp: Double, hz: Double, seconds: Double, phase0: Int = 0) =
        FloatArray((seconds * fs).toInt()) { (amp * sin(2 * PI * hz * (it + phase0) / fs)).toFloat() }

    @Test
    fun fullScaleSineAt1kIsMinus3dBfs() {
        val m = LevelMeter(FrequencyWeighting.C, fs)
        val s = m.process(sine(1.0, 1000.0, 10.0))
        assertThat(s.slow).isWithin(0.05).of(-3.01)
        assertThat(s.fast).isWithin(0.05).of(-3.01)
        assertThat(s.leq).isWithin(0.05).of(-3.01)
    }

    @Test
    fun levelScalesWithAmplitude() {
        val m = LevelMeter(FrequencyWeighting.Z, fs)
        val s = m.process(sine(0.01, 1000.0, 10.0))
        assertThat(s.slow).isWithin(0.05).of(-43.01)
    }

    @Test
    fun decayRatesMatchIec() {
        // IEC 61672-1: Fast decays at least 25 dB/s, Slow 3.4 to 5.3 dB/s (nominal 34.7 and 4.3)
        for ((tw, rate) in listOf(TimeWeighting.FAST to 34.7, TimeWeighting.SLOW to 4.34)) {
            val m = LevelMeter(FrequencyWeighting.Z, fs)
            m.process(sine(0.5, 1000.0, 10.0))
            val before = m.snapshot().let { if (tw == TimeWeighting.FAST) it.fast else it.slow }
            m.process(FloatArray(fs / 4)) // 0.25 s of silence
            val after = m.snapshot().let { if (tw == TimeWeighting.FAST) it.fast else it.slow }
            assertThat((before - after) / 0.25).isWithin(rate * 0.06).of(rate)
        }
    }

    @Test
    fun leqAveragesEnergyAndResetClears() {
        val m = LevelMeter(FrequencyWeighting.Z, fs, settleSeconds = 0.0)
        m.process(sine(1.0, 1000.0, 1.0))
        m.process(FloatArray(fs))
        // half the time at -3.01 dB, half silent -> -6.02 dB
        assertThat(m.snapshot().leq).isWithin(0.05).of(-6.02)
        m.resetStatistics()
        m.process(sine(0.1, 1000.0, 2.0))
        assertThat(m.snapshot().leq).isWithin(0.3).of(-23.01)
        assertThat(m.snapshot().maxSlow).isAtLeast(m.snapshot().minSlow)
    }

    @Test
    fun silenceReadsFloor() {
        val m = LevelMeter(FrequencyWeighting.A, fs)
        val s = m.process(FloatArray(fs))
        assertThat(s.slow).isEqualTo(FLOOR_DB)
    }

    @Test
    fun windowAveragerIsEnergyMean() {
        val w = WindowAverager()
        w.add(1.0, 100)
        w.add(0.0, 100)
        assertThat(w.db()).isWithin(0.001).of(-3.0103)
        assertThat(WindowAverager().db()).isEqualTo(FLOOR_DB)
    }
}
