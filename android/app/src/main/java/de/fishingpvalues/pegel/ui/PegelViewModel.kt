package de.fishingpvalues.pegel.ui

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.fishingpvalues.pegel.R
import de.fishingpvalues.pegel.audio.EngineFrame
import de.fishingpvalues.pegel.audio.EngineStatus
import de.fishingpvalues.pegel.audio.MeterEngine
import de.fishingpvalues.pegel.audio.MicInfo
import de.fishingpvalues.pegel.audio.MicSource
import de.fishingpvalues.pegel.audio.OutputKind
import de.fishingpvalues.pegel.audio.SignalPlayer
import de.fishingpvalues.pegel.audio.WindowResult
import de.fishingpvalues.pegel.data.Capture
import de.fishingpvalues.pegel.data.LabelPreset
import de.fishingpvalues.pegel.data.Labels
import de.fishingpvalues.pegel.data.MatchSession
import de.fishingpvalues.pegel.data.NOMINAL_OFFSET_DB
import de.fishingpvalues.pegel.data.Settings
import de.fishingpvalues.pegel.data.SettingsRepository
import de.fishingpvalues.pegel.data.SpectrumReference
import de.fishingpvalues.pegel.dsp.FLOOR_DB
import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import de.fishingpvalues.pegel.dsp.ReferenceNoise
import de.fishingpvalues.pegel.dsp.ThirdOctaveBands
import de.fishingpvalues.pegel.dsp.TimeWeighting
import de.fishingpvalues.pegel.dsp.analogWeightingDb
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** What a running timed window is for. */
sealed interface WindowPurpose {
    data class Capture(val label: String) : WindowPurpose
    data object Calibrate : WindowPurpose

    /** Self-calibration with the app's own reference noise, one step after the other. */
    data class SelfCalibrate(val step: SelfCalStep) : WindowPurpose
}

enum class SelfCalStep(@StringRes val textRes: Int) {
    BACKGROUND(R.string.selfcal_step_background),
    SETTLE(R.string.selfcal_step_settle),
    MEASURE(R.string.selfcal_step_measure),
}

/** The offset readings use: the calibrated one, else the phone's factory value, else Android's nominal. */
fun effectiveOffset(s: Settings, mic: MicInfo?): Double =
    if (s.isCalibrated) s.offsetDb else mic?.factoryOffsetDb ?: s.offsetDb

sealed interface SelfCalOutcome {
    data class Ok(val signalDbfs: Double, val snrDb: Double) : SelfCalOutcome
    data class Failed(@StringRes val reasonRes: Int, val args: List<Any> = emptyList()) : SelfCalOutcome
}

/** One-shot messages for a snackbar. */
data class UiMessage(val id: Long, @StringRes val textRes: Int, val args: List<Any> = emptyList())

data class UiState(
    val settings: Settings = Settings(),
    val status: EngineStatus = EngineStatus.Stopped,
    val mic: MicInfo? = null,
    val hasSignal: Boolean = false,
    /** Calibrated, selected weighting. */
    val level: Double = FLOOR_DB,
    val leq: Double = FLOOR_DB,
    val min: Double = FLOOR_DB,
    val max: Double = FLOOR_DB,
    val measuredSeconds: Double = 0.0,
    /** Calibrated band levels in the selected weighting; empty until the first frame. */
    val bands: List<Double> = emptyList(),
    val spectrumReference: SpectrumReference? = null,
    val session: MatchSession = MatchSession(),
    val nextLabel: String = Labels.channels.first().english,
    val nextPreset: LabelPreset? = Labels.channels.first(),
    val window: WindowPurpose? = null,
    val windowProgress: Float = 0f,
    val message: UiMessage? = null,
    val canSelfCalibrate: Boolean = false,
) {
    /** The offset in use: calibrated, factory or nominal. */
    val offsetDb: Double get() = effectiveOffset(settings, mic)
}

class PegelViewModel(
    private val repo: SettingsRepository,
    micFactory: () -> MicSource,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val playerFactory: (() -> SignalPlayer)? = null,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val engine = MeterEngine(micFactory, viewModelScope, dispatcher)
    private val window = MutableStateFlow<WindowPurpose?>(null)
    private val message = MutableStateFlow<UiMessage?>(null)
    private val io = dispatcher
    private var selfCalJob: Job? = null

    val state: StateFlow<UiState> = combine(
        combine(repo.settings, repo.session, repo.spectrumReference, ::Triple),
        engine.frames,
        engine.status,
        window,
        message,
    ) { (settings, session, ref), frame, status, win, msg ->
        build(settings, session, ref, frame, status, win, msg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    private fun build(
        s: Settings,
        session: MatchSession,
        ref: SpectrumReference?,
        f: EngineFrame,
        status: EngineStatus,
        win: WindowPurpose?,
        msg: UiMessage?,
    ): UiState {
        val snap = f.levels[s.weighting]
        val o = effectiveOffset(s, f.mic)
        fun cal(v: Double) = if (v <= FLOOR_DB) FLOOR_DB else v + o
        val bands = if (f.bands.isEmpty()) {
            emptyList()
        } else {
            ThirdOctaveBands.bands.mapIndexed { i, b ->
                val v = f.bands[i]
                if (v <= FLOOR_DB) FLOOR_DB else v + o + analogWeightingDb(s.weighting, b.centre)
            }
        }
        return UiState(
            settings = s,
            status = status,
            mic = f.mic,
            hasSignal = snap != null,
            level = snap?.let { cal(if (s.timeWeighting == TimeWeighting.FAST) it.fast else it.slow) } ?: FLOOR_DB,
            leq = snap?.let { cal(it.leq) } ?: FLOOR_DB,
            min = snap?.let { cal(if (s.timeWeighting == TimeWeighting.FAST) it.minFast else it.minSlow) } ?: FLOOR_DB,
            max = snap?.let { cal(if (s.timeWeighting == TimeWeighting.FAST) it.maxFast else it.maxSlow) } ?: FLOOR_DB,
            measuredSeconds = snap?.seconds ?: 0.0,
            bands = bands,
            // the held spectrum is stored unweighted, so switching A/C/Z keeps the comparison fair
            spectrumReference = ref?.let { r ->
                r.copy(
                    bandsDb = r.bandsDb.mapIndexed { i, v ->
                        if (v <=
                            FLOOR_DB
                        ) {
                            FLOOR_DB
                        } else {
                            v + analogWeightingDb(s.weighting, ThirdOctaveBands.bands[i].centre)
                        }
                    },
                )
            },
            session = session,
            nextLabel = Labels.next(session.captures),
            nextPreset = Labels.nextPreset(session.captures),
            window = win,
            windowProgress = if (win != null) f.windowProgress ?: 0f else 0f,
            message = msg,
            canSelfCalibrate = playerFactory != null,
        )
    }

    fun start() = engine.start()

    fun restart() {
        engine.stop()
        engine.start()
    }

    fun stop() {
        selfCalJob?.cancel()
        selfCalJob = null
        engine.stop()
        window.value = null
    }

    fun setWeighting(w: FrequencyWeighting) = launch { repo.setWeighting(w) }

    fun setTimeWeighting(t: TimeWeighting) = launch { repo.setTimeWeighting(t) }

    fun resetStatistics() = engine.resetStatistics()

    /** Measures [Settings.captureSeconds] and stores the energy average under [label]. */
    fun capture(label: String, presetKey: String? = null) {
        if (window.value != null) return
        val fallback = Labels.nextPreset(state.value.session.captures)
        val clean = label.trim().ifEmpty { fallback?.english ?: Labels.next(state.value.session.captures) }
        val key = if (label.isBlank()) fallback?.key else presetKey
        window.value = WindowPurpose.Capture(clean)
        launch {
            val s = repo.settings.first()
            engine.measureWindow(s.captureSeconds.toDouble()) { r ->
                launch {
                    val settings = repo.settings.first()
                    val session = repo.session.first()
                    val db = r.dbfs.getValue(settings.weighting) + effectiveOffset(settings, state.value.mic)
                    val c = Capture(
                        id = (session.captures.maxOfOrNull { it.id } ?: 0L) + 1,
                        label = clean,
                        levelDb = db,
                        weighting = settings.weighting,
                        takenAt = now(),
                        presetKey = key,
                    )
                    repo.setSession(session.copy(captures = session.captures + c))
                    window.value = null
                }
            }
        }
    }

    /** Measures the reference tone for [Settings.captureSeconds] and sets the offset so it reads the target. */
    fun calibrate() {
        if (window.value != null) return
        window.value = WindowPurpose.Calibrate
        launch {
            val s = repo.settings.first()
            engine.measureWindow(s.captureSeconds.toDouble()) { r ->
                launch {
                    val settings = repo.settings.first()
                    val dbfs = r.dbfs.getValue(FrequencyWeighting.C)
                    window.value = null
                    if (dbfs < -90) {
                        say(R.string.msg_too_quiet)
                        return@launch
                    }
                    val offset = round1(settings.targetDb - dbfs)
                    repo.setOffset(offset, now())
                    say(R.string.msg_calibrated, settings.targetDb)
                }
            }
        }
    }

    /**
     * Calibrates without the receiver's test tone: listens to the room, plays the app's own
     * reference noise (-30 dBFS, the receivers' test-noise level) through the current media
     * output, records it and sets the offset so it reads [Settings.targetDb]. The noise must
     * reach the receiver digitally at full media volume; the phone's own speaker has no known
     * output level, so it is refused.
     */
    fun selfCalibrate() {
        val factory = playerFactory ?: return
        if (window.value != null) return
        val player = factory()
        if (!player.mediaVolumeIsMax()) {
            say(R.string.msg_selfcal_volume)
            return
        }
        selfCalJob = viewModelScope.launch {
            try {
                val rate = engine.frames.value.mic?.sampleRate ?: 48_000
                window.value = WindowPurpose.SelfCalibrate(SelfCalStep.BACKGROUND)
                val background = engine.measure(BACKGROUND_SECONDS)
                window.value = WindowPurpose.SelfCalibrate(SelfCalStep.SETTLE)
                val noise = withContext(io) { ReferenceNoise.generate(rate) }
                val route = withContext(io) { player.start(noise, rate) }
                when (route.kind) {
                    OutputKind.PHONE_SPEAKER -> {
                        say(R.string.msg_selfcal_phone_speaker)
                        return@launch
                    }
                    OutputKind.ANALOG -> {
                        say(R.string.msg_selfcal_analog, route.name)
                        return@launch
                    }
                    else -> Unit
                }
                engine.measure(SETTLE_SECONDS)
                window.value = WindowPurpose.SelfCalibrate(SelfCalStep.MEASURE)
                val signal = engine.measure(repo.settings.first().captureSeconds.toDouble())
                withContext(io) { player.stop() }
                val settings = repo.settings.first()
                when (val r = selfCalResult(background, signal)) {
                    is SelfCalOutcome.Failed -> say(r.reasonRes, *r.args.toTypedArray())
                    is SelfCalOutcome.Ok -> {
                        repo.setOffset(round1(settings.targetDb - r.signalDbfs), now())
                        say(R.string.msg_selfcal_done, route.name, settings.targetDb, r.snrDb)
                    }
                }
            } finally {
                withContext(NonCancellable + io) { player.stop() }
                window.value = null
            }
        }
    }

    fun cancelWindow() {
        selfCalJob?.cancel()
        selfCalJob = null
        engine.cancelWindow()
        window.value = null
    }

    fun nudgeOffset(deltaDb: Double) = launch {
        val s = repo.settings.first()
        val base = effectiveOffset(s, state.value.mic)
        repo.setOffset(round1(base + deltaDb), if (s.isCalibrated) s.calibratedAt else now())
    }

    fun resetCalibration() = launch {
        repo.setOffset(NOMINAL_OFFSET_DB, 0L)
        say(R.string.msg_calibration_reset)
    }

    fun setTarget(db: Double) = launch { repo.setTarget(round1(db.coerceIn(40.0, 110.0))) }

    fun setKeepScreenOn(on: Boolean) = launch { repo.setKeepScreenOn(on) }

    fun setCaptureSeconds(s: Int) = launch { repo.setCaptureSeconds(s.coerceIn(1, 10)) }

    fun deleteCapture(id: Long) = launch {
        val s = repo.session.first()
        repo.setSession(
            s.copy(
                captures = s.captures.filterNot { it.id == id },
                referenceId = s.referenceId.takeIf {
                    it !=
                        id
                }
            )
        )
    }

    fun restoreCapture(c: Capture) = launch {
        val s = repo.session.first()
        repo.setSession(s.copy(captures = (s.captures + c).sortedBy { it.id }))
    }

    fun setReference(id: Long) = launch {
        val s = repo.session.first()
        repo.setSession(s.copy(referenceId = id))
    }

    fun clearCaptures() = launch { repo.setSession(MatchSession()) }

    fun holdSpectrum(label: String) = launch {
        val st = state.value
        val bands = st.bands
        if (bands.isNotEmpty()) {
            val flat = bands.mapIndexed { i, v ->
                if (v <=
                    FLOOR_DB
                ) {
                    FLOOR_DB
                } else {
                    v -
                        analogWeightingDb(st.settings.weighting, ThirdOctaveBands.bands[i].centre)
                }
            }
            repo.setSpectrumReference(SpectrumReference(label, flat))
            say(R.string.msg_held, label)
        }
    }

    fun clearSpectrumReference() = launch { repo.setSpectrumReference(null) }

    fun consumeMessage(id: Long) {
        if (message.value?.id == id) message.value = null
    }

    private fun say(@StringRes textRes: Int, vararg args: Any) {
        message.value = UiMessage(now(), textRes, args.toList())
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    override fun onCleared() {
        selfCalJob?.cancel()
        engine.stop()
    }

    companion object {
        const val BACKGROUND_SECONDS = 1.5

        /** Bluetooth latency and the receiver un-muting its input. */
        const val SETTLE_SECONDS = 2.0

        /** The noise must be this far above the room to calibrate within 0.5 dB. */
        const val MIN_SNR_DB = 10.0

        /** At least this share of the recorded power must lie in the noise's 500 Hz to 2 kHz band. */
        const val MIN_PASSBAND_SHARE = 0.5

        /** Checks a background and a signal window; returns the room-corrected C level of the noise. */
        fun selfCalResult(background: WindowResult, signal: WindowResult): SelfCalOutcome {
            val s = signal.dbfs.getValue(FrequencyWeighting.C)
            val b = background.dbfs.getValue(FrequencyWeighting.C)
            if (s < -90) return SelfCalOutcome.Failed(R.string.msg_selfcal_silent)
            val snr = s - b
            if (snr < MIN_SNR_DB) return SelfCalOutcome.Failed(R.string.msg_selfcal_snr, listOf(snr))
            val share = ReferenceNoise.passBandShare(signal.bands)
            if (signal.bands.isNotEmpty() && share < MIN_PASSBAND_SHARE) {
                return SelfCalOutcome.Failed(R.string.msg_selfcal_wrong_signal)
            }
            // take the room's share out of the reading: energy subtraction
            val corrected = 10 * log10(10.0.pow(s / 10) - 10.0.pow(b / 10))
            return SelfCalOutcome.Ok(corrected, snr)
        }

        fun round1(v: Double): Double = (v * 10).roundToLong() / 10.0
    }
}
