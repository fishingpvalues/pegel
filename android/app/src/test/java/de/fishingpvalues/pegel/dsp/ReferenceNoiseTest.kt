package de.fishingpvalues.pegel.dsp

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.sqrt

class ReferenceNoiseTest {
    private val rate = 48_000
    private val noise = ReferenceNoise.generate(rate)

    @Test
    fun rmsIsExactlyTheReferenceLevel() {
        val rms = sqrt(noise.sumOf { it.toDouble() * it } / noise.size)
        assertThat(powerToDb(rms * rms)).isWithin(0.01).of(-30.0)
    }

    @Test
    fun peaksLeaveHeadroom() {
        assertThat(noise.maxOf { kotlin.math.abs(it) }).isLessThan(0.5f)
    }

    @Test
    fun energySitsBetween500HzAnd2kHzAndIsRoughlyPink() {
        val a = ThirdOctaveAnalyzer(rate)
        repeat(3) { a.process(noise) }
        val bands = a.levelsDb()
        assertThat(ReferenceNoise.passBandShare(bands)).isGreaterThan(0.85)
        // pink: equal power per 1/3 octave inside the band
        val inside = ReferenceNoise.passBands.drop(2).dropLast(2).map { bands[it] }
        assertThat(inside.max() - inside.min()).isLessThan(2.0)
    }

    @Test
    fun cWeightedLevelEqualsTheRmsLevel() {
        val m = LevelMeter(FrequencyWeighting.C, rate, settleSeconds = 0.5)
        repeat(3) { m.process(noise) }
        // C weighting is within 0.1 dB of flat between 500 Hz and 2 kHz
        assertThat(m.snapshot().leq).isWithin(0.15).of(-30.0)
    }

    @Test
    fun whiteNoiseIsNotMistakenForTheReference() {
        val rnd = kotlin.random.Random(1)
        val white = FloatArray(rate * 3) { (rnd.nextDouble() * 2 - 1).toFloat() }
        val a = ThirdOctaveAnalyzer(rate)
        a.process(white)
        assertThat(ReferenceNoise.passBandShare(a.levelsDb())).isLessThan(0.2)
    }
}
