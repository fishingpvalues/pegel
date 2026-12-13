package de.fishingpvalues.pegel.ui

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import de.fishingpvalues.pegel.audio.EngineStatus
import de.fishingpvalues.pegel.audio.MicInfo
import de.fishingpvalues.pegel.audio.MicPath
import de.fishingpvalues.pegel.audio.MicSource
import de.fishingpvalues.pegel.audio.SyntheticMicSource
import de.fishingpvalues.pegel.data.NOMINAL_OFFSET_DB
import de.fishingpvalues.pegel.data.SettingsRepository
import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import de.fishingpvalues.pegel.dsp.ThirdOctaveBands
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PegelViewModelTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var storeScope: CoroutineScope
    private lateinit var repo: SettingsRepository

    // not real time: seconds of signal are produced in milliseconds
    private val mic = SyntheticMicSource(rmsDbfs = -40.0, realtime = false)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        repo =
            SettingsRepository(
                PreferenceDataStoreFactory.create(scope = storeScope) {
                    tmp.newFile("t.preferences_pb").also { it.delete() }
                }
            )
    }

    @After
    fun tearDown() {
        made.forEach { it.stop() }
        Thread.sleep(50)
        storeScope.cancel()
        Dispatchers.resetMain()
    }

    private val made = mutableListOf<PegelViewModel>()

    private fun vm(source: MicSource = mic) =
        PegelViewModel(repo, { source }, now = { 1_700_000_000_000L }).also { made += it }

    private suspend fun PegelViewModel.awaitState(timeoutMs: Long = 15_000, p: (UiState) -> Boolean): UiState =
        withTimeout(timeoutMs) { state.first(p) }

    @Test
    fun liveLevelIsCalibratedReading() = runBlocking {
        val vm = vm()
        vm.start()
        val s = vm.awaitState { it.hasSignal && it.measuredSeconds > 8 }
        assertThat(s.status).isEqualTo(EngineStatus.Running)
        assertThat(s.mic!!.path).isEqualTo(MicPath.RAW)
        // -40 dBFS RMS at 1 kHz, C weighting (0 dB there), nominal offset
        assertThat(s.level).isWithin(0.5).of(-40 + NOMINAL_OFFSET_DB)
        vm.stop()
    }

    @Test
    fun calibrationMakesTheToneReadTheTarget() = runBlocking {
        val vm = vm()
        vm.start()
        vm.awaitState { it.hasSignal }
        vm.calibrate()
        val s = vm.awaitState { it.settings.isCalibrated && it.window == null }
        assertThat(s.settings.offsetDb).isWithin(0.15).of(75.0 + 40.0)
        val message = vm.awaitState { it.message != null }.message!!
        assertThat(message.textRes).isEqualTo(de.fishingpvalues.pegel.R.string.msg_calibrated)
        assertThat(message.args).containsExactly(75.0)
        vm.resetStatistics()
        // Leq of the steady tone after calibration
        val after = vm.awaitState { it.settings.isCalibrated && it.measuredSeconds in 1.0..1e9 }
        assertThat(after.leq).isWithin(0.3).of(75.0)
        vm.stop()
    }

    @Test
    fun captureStoresLabelledReadingsAndDeltas() = runBlocking {
        repo.setCaptureSeconds(1)
        val vm = vm()
        vm.start()
        vm.awaitState { it.hasSignal }
        vm.capture("Front L")
        vm.awaitState { it.session.captures.size == 1 && it.window == null }
        mic.levelDbfs = -38.0
        vm.capture("")
        val s = vm.awaitState { it.session.captures.size == 2 && it.window == null }
        assertThat(s.session.captures[1].label).isEqualTo("Center") // next suggested label
        assertThat(s.session.delta(s.session.captures[1])!!).isWithin(0.4).of(2.0)
        assertThat(s.nextLabel).isEqualTo("Front R")
        vm.deleteCapture(s.session.captures[0].id)
        val d = vm.awaitState { it.session.captures.size == 1 }
        assertThat(d.session.reference!!.label).isEqualTo("Center")
        vm.clearCaptures()
        vm.awaitState { it.session.captures.isEmpty() }
        vm.stop()
    }

    @Test
    fun heldSpectrumFollowsTheWeighting() = runBlocking {
        val vm = vm(SyntheticMicSource(rmsDbfs = -30.0, noise = true, realtime = false))
        vm.start()
        vm.awaitState { it.bands.isNotEmpty() }
        vm.holdSpectrum("Front L")
        val held = vm.awaitState { it.spectrumReference != null }
        val i = ThirdOctaveBands.bands.indexOfFirst { it.label == "63" }
        val c = held.spectrumReference!!.bandsDb[i]
        vm.setWeighting(FrequencyWeighting.A)
        val a = vm.awaitState { it.settings.weighting == FrequencyWeighting.A }
        // A is about 25.4 dB below C at 63 Hz
        assertThat(c - a.spectrumReference!!.bandsDb[i]).isWithin(0.3).of(25.4)
        vm.clearSpectrumReference()
        vm.awaitState { it.spectrumReference == null }
        vm.stop()
    }

    @Test
    fun microphoneFailureIsReported() = runBlocking {
        val broken = object : MicSource {
            override val info = MicInfo(MicPath.DEFAULT, 48_000)
            override fun start() = throw IllegalStateException("busy")
            override fun read(buffer: FloatArray) = -1
            override fun stop() = Unit
        }
        val vm = vm(broken)
        vm.start()
        val s = vm.awaitState { it.status is EngineStatus.Failed }
        assertThat(
            (s.status as EngineStatus.Failed).reason
        ).isEqualTo(de.fishingpvalues.pegel.audio.MicFailure.UNAVAILABLE)
    }

    @Test
    fun offsetNudgesAndResets() = runBlocking {
        val vm = vm()
        vm.nudgeOffset(0.1)
        val s = vm.awaitState { it.settings.isCalibrated }
        assertThat(s.settings.offsetDb).isWithin(1e-9).of(NOMINAL_OFFSET_DB + 0.1)
        vm.resetCalibration()
        val r = vm.awaitState { !it.settings.isCalibrated }
        assertThat(r.settings.offsetDb).isEqualTo(NOMINAL_OFFSET_DB)
        vm.setTarget(200.0)
        assertThat(vm.awaitState { it.settings.targetDb == 110.0 }.settings.targetDb).isEqualTo(110.0)
    }
}
