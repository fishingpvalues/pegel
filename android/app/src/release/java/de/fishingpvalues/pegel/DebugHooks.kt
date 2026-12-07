package de.fishingpvalues.pegel

import android.content.Intent

/** Release builds: no hooks, always the real microphone. */
object DebugHooks {
    @Suppress("UNUSED_PARAMETER")
    fun apply(intent: Intent?) = Unit
}
