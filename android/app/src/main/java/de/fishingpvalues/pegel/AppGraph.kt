package de.fishingpvalues.pegel

import android.content.Context
import de.fishingpvalues.pegel.audio.AndroidMicSource
import de.fishingpvalues.pegel.audio.AndroidSignalPlayer
import de.fishingpvalues.pegel.audio.MicSource
import de.fishingpvalues.pegel.audio.SignalPlayer
import de.fishingpvalues.pegel.data.SettingsRepository

/** Manual wiring; tests swap [micFactory] for a synthetic signal before the activity starts. */
object AppGraph {
    @Volatile var micFactory: ((Context) -> MicSource) = { AndroidMicSource(it) }

    /** Plays the self-calibration noise; tests pair it with a loopback microphone. */
    @Volatile var playerFactory: ((Context) -> SignalPlayer) = { AndroidSignalPlayer(it) }

    @Volatile private var repo: SettingsRepository? = null

    fun settings(context: Context): SettingsRepository =
        repo ?: synchronized(this) { repo ?: SettingsRepository(context).also { repo = it } }

    /** Wall clock, replaceable in tests. */
    @Volatile var now: () -> Long = { System.currentTimeMillis() }
}
