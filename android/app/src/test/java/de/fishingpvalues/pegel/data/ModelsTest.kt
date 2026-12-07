package de.fishingpvalues.pegel.data

import com.google.common.truth.Truth.assertThat
import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import org.junit.Test

// org.json comes from the real library on the test classpath
class ModelsTest {
    private fun c(id: Long, label: String, db: Double) = Capture(id, label, db, FrequencyWeighting.C, 1000L * id)

    @Test
    fun deltasSpreadAndMatch() {
        val s = MatchSession(listOf(c(1, "Front L", 75.0), c(2, "Front R", 75.8), c(3, "Center", 74.6)))
        assertThat(s.reference!!.label).isEqualTo("Front L")
        assertThat(s.delta(s.captures[1])).isWithin(1e-9).of(0.8)
        assertThat(s.spreadDb).isWithin(1e-9).of(1.2)
        assertThat(s.allMatched).isTrue()
        val off = s.copy(captures = s.captures + c(4, "Sub 1", 77.5))
        assertThat(off.allMatched).isFalse()
        assertThat(off.copy(referenceId = 4).delta(off.captures[0])).isWithin(1e-9).of(-2.5)
    }

    @Test
    fun singleReadingHasNoSpread() {
        val s = MatchSession(listOf(c(1, "Front L", 75.0)))
        assertThat(s.spreadDb).isNull()
        assertThat(s.allMatched).isFalse()
    }

    @Test
    fun sessionJsonRoundTrip() {
        val s = MatchSession(listOf(c(1, "Front L", 75.04), c(2, "Vinyl", 70.0)), referenceId = 2)
        assertThat(MatchSession.fromJson(s.toJson())).isEqualTo(s)
        assertThat(MatchSession.fromJson("not json")).isEqualTo(MatchSession())
        assertThat(MatchSession.fromJson(null)).isEqualTo(MatchSession())
    }

    @Test
    fun spectrumReferenceRoundTrip() {
        val r = SpectrumReference("Front L", listOf(1.5, -140.0, 70.25))
        assertThat(SpectrumReference.fromJson(r.toJson())).isEqualTo(r)
        assertThat(SpectrumReference.fromJson("")).isNull()
    }

    @Test
    fun labelsFillInChannelOrderThenModes() {
        assertThat(Labels.next(emptyList())).isEqualTo("Front L")
        assertThat(Labels.next(listOf(c(1, "Front L", 75.0)))).isEqualTo("Center")
        val all = Labels.channels.mapIndexed { i, l -> c(i.toLong(), l, 75.0) }
        assertThat(Labels.next(all)).isEqualTo("Film")
        val everything = (Labels.channels + Labels.modes).mapIndexed { i, l -> c(i.toLong(), l, 75.0) }
        assertThat(Labels.next(everything)).isEqualTo("Reading ${everything.size + 1}")
    }

    @Test
    fun nominalOffsetFollowsTheCdd() {
        // 90 dB SPL -> 2500 RMS of 32768 -> -22.35 dBFS
        val dbfs = 20 * kotlin.math.log10(2500.0 / 32768.0)
        assertThat(90 - dbfs).isWithin(0.1).of(NOMINAL_OFFSET_DB)
    }
}
