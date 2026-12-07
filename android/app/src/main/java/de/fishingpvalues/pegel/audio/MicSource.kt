package de.fishingpvalues.pegel.audio

/** Which Android capture path is in use. RAW is the only one guaranteed free of processing. */
enum class MicPath { RAW, VOICE_RECOGNITION, DEFAULT }

data class MicInfo(
    val path: MicPath,
    val sampleRate: Int,
    /** Platform effects (AGC, noise suppression, echo canceller) the app found and switched off. */
    val effectsDisabled: List<String> = emptyList(),
)

/** A blocking source of mono float samples in the range -1..1. */
interface MicSource {
    val info: MicInfo

    fun start()

    /** Blocks until samples are available; returns how many were written, or -1 on error. */
    fun read(buffer: FloatArray): Int

    fun stop()
}

class MicUnavailableException(message: String) : Exception(message)
