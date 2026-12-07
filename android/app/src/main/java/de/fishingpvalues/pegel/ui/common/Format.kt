package de.fishingpvalues.pegel.ui.common

import de.fishingpvalues.pegel.dsp.FLOOR_DB
import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import de.fishingpvalues.pegel.dsp.TimeWeighting
import java.util.Locale

/** Below this a phone microphone only shows its own noise. */
const val DISPLAY_FLOOR_DB = 20.0

fun dbText(v: Double): String = if (v <= FLOOR_DB || v.isNaN()) "--" else String.format(Locale.ROOT, "%.1f", v)

fun signedDb(v: Double): String = when {
    v.isNaN() -> "--"
    kotlin.math.abs(v) < 0.05 -> "0.0"
    else -> String.format(Locale.ROOT, "%+.1f", v)
}

fun weightingName(w: FrequencyWeighting) = "dB ${w.name}"

fun timeName(t: TimeWeighting) = when (t) {
    TimeWeighting.FAST -> "fast"
    TimeWeighting.SLOW -> "slow"
}
