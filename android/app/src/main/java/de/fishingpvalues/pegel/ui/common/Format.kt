package de.fishingpvalues.pegel.ui.common

import de.fishingpvalues.pegel.dsp.FLOOR_DB
import java.util.Locale

/** Below this a phone microphone only shows its own noise. */
const val DISPLAY_FLOOR_DB = 20.0

fun dbText(v: Double): String = if (v <= FLOOR_DB || v.isNaN()) "--" else String.format(Locale.getDefault(), "%.1f", v)

fun signedDb(v: Double): String = when {
    v.isNaN() -> "--"
    kotlin.math.abs(v) < 0.05 -> String.format(Locale.getDefault(), "%.1f", 0.0)
    else -> String.format(Locale.getDefault(), "%+.1f", v)
}
