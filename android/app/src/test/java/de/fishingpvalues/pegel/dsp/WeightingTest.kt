package de.fishingpvalues.pegel.dsp

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class WeightingTest {
    // IEC 61672-1:2013 Table 3, nominal frequencies (dB)
    private val freqs = doubleArrayOf(31.5, 63.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0)
    private val aTable = doubleArrayOf(-39.4, -26.2, -16.1, -8.6, -3.2, 0.0, 1.2, 1.0, -1.1)
    private val cTable = doubleArrayOf(-3.0, -0.8, -0.2, 0.0, 0.0, 0.0, -0.2, -0.8, -3.0)

    @Test
    fun analogCurvesMatchIecTable() {
        // the table is rounded to 0.1 dB and uses nominal (not exact) frequencies
        for (i in freqs.indices) {
            assertThat(analogWeightingDb(FrequencyWeighting.A, freqs[i])).isWithin(0.15).of(aTable[i])
            assertThat(analogWeightingDb(FrequencyWeighting.C, freqs[i])).isWithin(0.15).of(cTable[i])
            assertThat(analogWeightingDb(FrequencyWeighting.Z, freqs[i])).isEqualTo(0.0)
        }
    }

    @Test
    fun digitalFiltersFollowAnalogUpTo4kHz() {
        for (w in listOf(FrequencyWeighting.A, FrequencyWeighting.C)) {
            val f = WeightingFilter(w, 48_000)
            for (hz in listOf(20.0, 31.5, 63.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0)) {
                assertThat(f.magnitudeDb(hz)).isWithin(0.1).of(analogWeightingDb(w, hz))
            }
            // bilinear compression near Nyquist: still inside IEC class 1 (+1.5/-2.5 dB at 8 kHz)
            assertThat(
                f.magnitudeDb(8000.0) - analogWeightingDb(w, 8000.0)
            ).isIn(com.google.common.collect.Range.closed(-1.0, 0.1))
        }
    }

    @Test
    fun zWeightingIsFlatAboveTenHertz() {
        val f = WeightingFilter(FrequencyWeighting.Z, 48_000)
        for (hz in listOf(10.0, 31.5, 1000.0, 16000.0)) assertThat(f.magnitudeDb(hz)).isWithin(0.2).of(0.0)
    }

    @Test
    fun sineThroughFilterHasTheTableGain() {
        for ((w, table) in listOf(FrequencyWeighting.A to aTable, FrequencyWeighting.C to cTable)) {
            for (i in listOf(1, 3, 5, 7)) { // 63, 250, 1k, 4k
                val hz = freqs[i]
                val f = WeightingFilter(w, 48_000)
                val n = 48_000
                var sum = 0.0
                var cnt = 0
                for (k in 0 until n) {
                    val y = f.process(sin(2 * PI * hz * k / 48_000))
                    if (k > n / 2) {
                        sum += y * y
                        cnt++
                    }
                }
                val gainDb = 20 * kotlin.math.log10(sqrt(sum / cnt) / sqrt(0.5))
                assertThat(gainDb).isWithin(0.2).of(table[i])
            }
        }
    }
}
