package de.fishingpvalues.pegel.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * A generated signal instead of the microphone: a sine and/or white noise at a fixed RMS level.
 * Used by the tests and by the emulator demo mode (no real microphone there).
 */
class SyntheticMicSource(
    private val rmsDbfs: Double = -30.0,
    private val frequencyHz: Double = 1000.0,
    private val noise: Boolean = false,
    /** Pink (-3 dB per octave) instead of white noise: what receivers and test discs use. */
    private val pink: Boolean = false,
    private val realtime: Boolean = true,
    sampleRate: Int = 48_000,
    seed: Int = 7,
) : MicSource {
    override val info = MicInfo(MicPath.RAW, sampleRate)
    private val rnd = Random(seed)
    private var phase = 0.0
    private var started = 0L
    private var produced = 0L

    @Volatile var levelDbfs: Double = rmsDbfs

    override fun start() {
        started = System.nanoTime()
        produced = 0
    }

    override fun read(buffer: FloatArray): Int {
        val rms = Math.pow(10.0, levelDbfs / 20)
        val step = 2 * PI * frequencyHz / info.sampleRate
        for (i in buffer.indices) {
            buffer[i] = if (pink) {
                (pinkSample() * rms * PINK_RMS_SCALE).toFloat()
            } else if (noise) {
                // uniform noise has rms = a / sqrt(3)
                ((rnd.nextDouble() * 2 - 1) * rms * 1.7320508).toFloat()
            } else {
                phase += step
                if (phase > 2 * PI) phase -= 2 * PI
                (sin(phase) * rms * 1.4142135).toFloat()
            }
        }
        produced += buffer.size
        if (realtime) {
            val due = started + produced * 1_000_000_000L / info.sampleRate
            val wait = (due - System.nanoTime()) / 1_000_000
            if (wait > 0) Thread.sleep(wait)
        }
        return buffer.size
    }

    // Paul Kellet's refined pink filter on white noise (accurate within 0.05 dB above 9 Hz at 44.1 kHz)
    private var b0 = 0.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var b3 = 0.0
    private var b4 = 0.0
    private var b5 = 0.0
    private var b6 = 0.0

    private fun pinkSample(): Double {
        val w = rnd.nextDouble() * 2 - 1
        b0 = 0.99886 * b0 + w * 0.0555179
        b1 = 0.99332 * b1 + w * 0.0750759
        b2 = 0.96900 * b2 + w * 0.1538520
        b3 = 0.86650 * b3 + w * 0.3104856
        b4 = 0.55000 * b4 + w * 0.5329522
        b5 = -0.7616 * b5 - w * 0.0168980
        val out = b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362
        b6 = w * 0.115926
        return out
    }

    override fun stop() = Unit

    private companion object {
        // measured RMS of the Kellet filter output for uniform input is about 0.94 -> scale to 1
        const val PINK_RMS_SCALE = 1.0 / 0.94
    }
}
