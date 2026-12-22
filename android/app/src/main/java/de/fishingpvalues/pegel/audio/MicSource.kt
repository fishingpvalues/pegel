package de.fishingpvalues.pegel.audio

/** Which Android capture path is in use. RAW is the only one guaranteed free of processing. */
enum class MicPath { RAW, VOICE_RECOGNITION, DEFAULT }

data class MicInfo(
    val path: MicPath,
    val sampleRate: Int,
    /** Platform effects (AGC, noise suppression, echo canceller) the app found and switched off. */
    val effectsDisabled: List<String> = emptyList(),
    /**
     * What the phone maker says the microphone reads for 94 dB SPL at 1 kHz, in dBFS
     * (MicrophoneInfo.getSensitivity); null when the phone does not report it.
     */
    val sensitivityDbfs: Double? = null,
) {
    /** The offset the factory sensitivity implies, if it is plausible for a phone microphone. */
    val factoryOffsetDb: Double?
        get() = sensitivityDbfs?.let { 94.0 - it }?.takeIf { it in 95.0..130.0 }
}

/** A blocking source of mono float samples in the range -1..1. */
interface MicSource {
    val info: MicInfo

    fun start()

    /** Blocks until samples are available; returns how many were written, or -1 on error. */
    fun read(buffer: FloatArray): Int

    fun stop()
}

class MicUnavailableException(message: String) : Exception(message)
