package de.fishingpvalues.pegel

import android.content.Intent
import de.fishingpvalues.pegel.audio.SyntheticMicSource

/**
 * Debug builds only: `adb shell am start -n de.fishingpvalues.pegel/.MainActivity --es demo noise`
 * (or `tone`) replaces the microphone with a generated signal, for the emulator and screenshots.
 */
object DebugHooks {
    fun apply(intent: Intent?) {
        when (intent?.getStringExtra("demo")) {
            "noise" -> AppGraph.micFactory = { SyntheticMicSource(rmsDbfs = -38.0, pink = true) }
            "tone" -> AppGraph.micFactory = { SyntheticMicSource(rmsDbfs = -37.5, frequencyHz = 1000.0) }
        }
    }
}
