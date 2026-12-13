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
import de.fishingpvalues.pegel.dsp.ThirdOctaveBands
import de.fishingpvalues.pegel.dsp.TimeWeighting
import de.fishingpvalues.pegel.dsp.analogWeightingDb
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

/** What a running timed window is for. */
sealed interface WindowPurpose {
    data class Capture(val label: String) : WindowPurpose
    data object Calibrate : WindowPurpose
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
)

class PegelViewModel(
    private val repo: SettingsRepository,
    micFactory: () -> MicSource,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val engine = MeterEngine(micFactory, viewModelScope, dispatcher)
    private val window = MutableStateFlow<WindowPurpose?>(null)
    private val message = MutableStateFlow<UiMessage?>(null)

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
        val o = s.offsetDb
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
        )
    }

    fun start() = engine.start()

    fun restart() {
        engine.stop()
        engine.start()
    }

    fun stop() {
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
                    val db = r.dbfs.getValue(settings.weighting) + settings.offsetDb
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

    fun cancelWindow() {
        engine.cancelWindow()
        window.value = null
    }

    fun nudgeOffset(deltaDb: Double) = launch {
        val s = repo.settings.first()
        repo.setOffset(round1(s.offsetDb + deltaDb), if (s.isCalibrated) s.calibratedAt else now())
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
        engine.stop()
    }

    companion object {
        fun round1(v: Double): Double = (v * 10).roundToLong() / 10.0
    }
}
