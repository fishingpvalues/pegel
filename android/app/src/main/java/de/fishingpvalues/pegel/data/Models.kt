package de.fishingpvalues.pegel.data

import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import de.fishingpvalues.pegel.dsp.TimeWeighting
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Android CDD 5.4.2: a 1 kHz tone at 90 dB SPL should read about 2500 RMS on 16-bit samples
 * (-22.35 dBFS) for VOICE_RECOGNITION. So 0 dBFS is nominally 112.4 dB SPL until calibrated.
 */
const val NOMINAL_OFFSET_DB = 112.4

/** Denon (and most AV receivers) calibrate every channel to 75 dB C at the seat. */
const val DEFAULT_TARGET_DB = 75.0

/** Readings within this of the reference count as matched. */
const val MATCH_TOLERANCE_DB = 1.0

data class Settings(
    val weighting: FrequencyWeighting = FrequencyWeighting.C,
    val timeWeighting: TimeWeighting = TimeWeighting.SLOW,
    val offsetDb: Double = NOMINAL_OFFSET_DB,
    /** Epoch millis of the last calibration; 0 = nominal offset, never calibrated. */
    val calibratedAt: Long = 0L,
    val targetDb: Double = DEFAULT_TARGET_DB,
    val keepScreenOn: Boolean = true,
    val captureSeconds: Int = 3,
) {
    val isCalibrated: Boolean get() = calibratedAt > 0
}

/** One timed reading in the level-match list. [levelDb] is calibrated at the time of capture. */
data class Capture(
    val id: Long,
    val label: String,
    val levelDb: Double,
    val weighting: FrequencyWeighting,
    val takenAt: Long,
)

data class MatchSession(
    val captures: List<Capture> = emptyList(),
    /** Capture every other one is compared with; null = the first one. */
    val referenceId: Long? = null,
) {
    val reference: Capture? get() = captures.firstOrNull { it.id == referenceId } ?: captures.firstOrNull()

    fun delta(c: Capture): Double? = reference?.let { c.levelDb - it.levelDb }

    /** Highest minus lowest reading; null with fewer than two. */
    val spreadDb: Double? get() = if (captures.size <
        2
    ) {
        null
    } else {
        captures.maxOf { it.levelDb } - captures.minOf { it.levelDb }
    }

    val allMatched: Boolean get() = captures.size >= 2 &&
        captures.all { (delta(it)?.let(::abs) ?: 0.0) <= MATCH_TOLERANCE_DB }

    fun toJson(): String = JSONObject().apply {
        put("referenceId", referenceId ?: JSONObject.NULL)
        put(
            "captures",
            JSONArray().apply {
                captures.forEach { c ->
                    put(
                        JSONObject()
                            .put("id", c.id)
                            .put("label", c.label)
                            .put("levelDb", c.levelDb)
                            .put("weighting", c.weighting.name)
                            .put("takenAt", c.takenAt),
                    )
                }
            },
        )
    }.toString()

    companion object {
        fun fromJson(json: String?): MatchSession {
            if (json.isNullOrBlank()) return MatchSession()
            return runCatching {
                val o = JSONObject(json)
                val arr = o.getJSONArray("captures")
                val list = (0 until arr.length()).map { i ->
                    val c = arr.getJSONObject(i)
                    Capture(
                        id = c.getLong("id"),
                        label = c.getString("label"),
                        levelDb = c.getDouble("levelDb"),
                        weighting = FrequencyWeighting.valueOf(c.getString("weighting")),
                        takenAt = c.getLong("takenAt"),
                    )
                }
                MatchSession(list, if (o.isNull("referenceId")) null else o.getLong("referenceId"))
            }.getOrDefault(MatchSession())
        }
    }
}

/** Labels for the hifi scenario, in the Denon's channel order, then the listening modes. */
object Labels {
    val channels = listOf("Front L", "Center", "Front R", "Surround R", "Surround L", "Sub 1", "Sub 2")
    val modes = listOf("Film", "TV", "Music", "Vinyl", "Pure Direct")

    /** The first preset of the group not captured yet, so the list fills in order. */
    fun next(captured: List<Capture>): String {
        val taken = captured.map { it.label }.toSet()
        return channels.firstOrNull { it !in taken } ?: modes.firstOrNull { it !in taken }
            ?: "Reading ${captured.size + 1}"
    }
}

/** A held spectrum (calibrated, already weighted) to compare the live one against. */
data class SpectrumReference(val label: String, val bandsDb: List<Double>) {
    fun toJson(): String = JSONObject().put("label", label).put("bands", JSONArray(bandsDb)).toString()

    companion object {
        fun fromJson(json: String?): SpectrumReference? = json?.takeIf { it.isNotBlank() }?.let {
            runCatching {
                val o = JSONObject(it)
                val a = o.getJSONArray("bands")
                SpectrumReference(o.getString("label"), (0 until a.length()).map { i -> a.getDouble(i) })
            }.getOrNull()
        }
    }
}
