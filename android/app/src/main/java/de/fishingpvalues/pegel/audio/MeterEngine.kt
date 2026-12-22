package de.fishingpvalues.pegel.audio

import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import de.fishingpvalues.pegel.dsp.LevelMeter
import de.fishingpvalues.pegel.dsp.LevelSnapshot
import de.fishingpvalues.pegel.dsp.ThirdOctaveAnalyzer
import de.fishingpvalues.pegel.dsp.WindowAverager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Uncalibrated (dBFS) output of the engine, published about ten times a second. */
data class EngineFrame(
    val levels: Map<FrequencyWeighting, LevelSnapshot>,
    /** Unweighted 1/3-octave band levels, dBFS; empty until the first FFT frame. */
    val bands: DoubleArray,
    val mic: MicInfo?,
    /** 0..1 while a timed measurement runs, null otherwise. */
    val windowProgress: Float?,
) {
    override fun equals(other: Any?): Boolean = other is EngineFrame &&
        levels == other.levels &&
        bands.contentEquals(other.bands) &&
        mic == other.mic &&
        windowProgress == other.windowProgress

    override fun hashCode(): Int = levels.hashCode() * 31 + bands.contentHashCode()
}

/** Why the engine stopped; the UI owns the wording. */
enum class MicFailure {
    PERMISSION,
    UNAVAILABLE,
    STOPPED,
}

sealed interface EngineStatus {
    data object Stopped : EngineStatus
    data object Running : EngineStatus
    data class Failed(val reason: MicFailure) : EngineStatus
}

/**
 * Energy averages of one timed window, dBFS per weighting, plus the unweighted 1/3-octave band
 * levels (1 s smoothed) at its end.
 */
data class WindowResult(val dbfs: Map<FrequencyWeighting, Double>, val bands: DoubleArray = DoubleArray(0)) {
    override fun equals(other: Any?): Boolean =
        other is WindowResult && dbfs == other.dbfs && bands.contentEquals(other.bands)

    override fun hashCode(): Int = dbfs.hashCode() * 31 + bands.contentHashCode()
}

/**
 * Reads the microphone on a background dispatcher, runs all three weightings at once (switching
 * is instant and keeps statistics) plus the 1/3-octave analyser, and offers timed energy windows
 * for captures and calibration.
 */
class MeterEngine(
    private val micFactory: () -> MicSource,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val blockSize: Int = 2048,
    private val publishEverySamples: Int = 4800,
) {
    private val _frames = MutableStateFlow(EngineFrame(emptyMap(), DoubleArray(0), null, null))
    val frames: StateFlow<EngineFrame> = _frames.asStateFlow()

    private val _status = MutableStateFlow<EngineStatus>(EngineStatus.Stopped)
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    private var job: Job? = null

    @Volatile private var resetRequested = false

    private class Window(val totalSamples: Long, val onDone: (WindowResult) -> Unit) {
        val averagers = FrequencyWeighting.entries.associateWith { WindowAverager() }
    }

    @Volatile private var window: Window? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch(dispatcher) { runLoop() }
    }

    fun stop() {
        job?.cancel()
        job = null
        window = null
        _status.value = EngineStatus.Stopped
    }

    /** Clears Leq, min and max of every weighting. */
    fun resetStatistics() {
        resetRequested = true
    }

    /** Energy average over the next [seconds]; [onDone] runs on the engine thread. */
    fun measureWindow(seconds: Double, onDone: (WindowResult) -> Unit) {
        val rate = _frames.value.mic?.sampleRate ?: 48_000
        window = Window((seconds * rate).toLong(), onDone)
    }

    /** [measureWindow] as a suspending call; cancelling the caller cancels the window. */
    suspend fun measure(seconds: Double): WindowResult = suspendCancellableCoroutine { cont ->
        measureWindow(seconds) { r -> if (cont.isActive) cont.resume(r) }
        cont.invokeOnCancellation { cancelWindow() }
    }

    fun cancelWindow() {
        window = null
    }

    private suspend fun runLoop() {
        val mic = micFactory()
        try {
            mic.start()
        } catch (_: SecurityException) {
            _status.value = EngineStatus.Failed(MicFailure.PERMISSION)
            return
        } catch (_: Exception) {
            _status.value = EngineStatus.Failed(MicFailure.UNAVAILABLE)
            return
        }
        _status.value = EngineStatus.Running
        val rate = mic.info.sampleRate
        val meters = FrequencyWeighting.entries.associateWith { LevelMeter(it, rate) }
        val analyzer = ThirdOctaveAnalyzer(rate)
        val buffer = FloatArray(blockSize)
        var sincePublish = 0
        try {
            while (kotlin.coroutines.coroutineContext.isActive) {
                val n = mic.read(buffer)
                if (n < 0) {
                    _status.value = EngineStatus.Failed(MicFailure.STOPPED)
                    return
                }
                if (n == 0) continue
                if (resetRequested) {
                    resetRequested = false
                    meters.values.forEach { it.resetStatistics() }
                }
                val snaps = meters.mapValues { (_, m) -> m.process(buffer, n) }
                analyzer.process(buffer, n)
                window?.let { w ->
                    for ((wt, m) in meters) w.averagers.getValue(wt).add(m.lastBlockMeanSquare, n)
                    val done = w.averagers.getValue(FrequencyWeighting.Z).samples >= w.totalSamples
                    if (done) {
                        window = null
                        w.onDone(
                            WindowResult(
                                w.averagers.mapValues { it.value.db() },
                                if (analyzer.hasData) analyzer.levelsDb() else DoubleArray(0),
                            ),
                        )
                    }
                }
                sincePublish += n
                if (sincePublish >= publishEverySamples) {
                    sincePublish = 0
                    val w = window
                    _frames.value = EngineFrame(
                        levels = snaps,
                        bands = if (analyzer.hasData) analyzer.levelsDb() else DoubleArray(0),
                        mic = mic.info,
                        windowProgress = w?.let {
                            (it.averagers.getValue(FrequencyWeighting.Z).samples.toFloat() / it.totalSamples)
                                .coerceIn(0f, 1f)
                        },
                    )
                }
            }
        } finally {
            mic.stop()
        }
    }
}
