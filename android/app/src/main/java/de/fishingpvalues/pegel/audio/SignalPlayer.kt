package de.fishingpvalues.pegel.audio

/** Where the phone's media audio goes right now, as far as self-calibration cares. */
enum class OutputKind {
    /** Bluetooth, USB, HDMI, digital line: samples arrive at the receiver at their digital level. */
    DIGITAL,

    /** Headphone jack or analog line out: the level depends on the phone's analog stage. */
    ANALOG,

    /** The phone's own speaker or earpiece: its acoustic output is unknown. */
    PHONE_SPEAKER,
    UNKNOWN,
}

data class OutputRoute(val kind: OutputKind, val name: String)

/** Plays a looped mono signal on the left channel only, through the current media output. */
interface SignalPlayer {
    /** True when the media volume is at its maximum, so the phone does not attenuate the signal. */
    fun mediaVolumeIsMax(): Boolean

    /** Starts looping [samples] (mono, [sampleRate]); returns where the audio is routed. */
    fun start(samples: FloatArray, sampleRate: Int): OutputRoute

    fun stop()
}
