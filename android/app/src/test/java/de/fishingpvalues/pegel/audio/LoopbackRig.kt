package de.fishingpvalues.pegel.audio

import kotlin.math.pow
import kotlin.random.Random

/**
 * A room in a test: the microphone hears quiet white background noise plus, while the player
 * runs, the played signal attenuated by [pathGainDb] (receiver, speaker, air and microphone).
 */
class LoopbackRig(
    var pathGainDb: Double = -12.0,
    var backgroundDbfs: Double = -75.0,
    var route: OutputRoute = OutputRoute(OutputKind.DIGITAL, "AVR-X3800H"),
    var volumeMax: Boolean = true,
) {
    @Volatile private var playing: FloatArray? = null
    private var pos = 0
    private val rnd = Random(3)
    var starts = 0
        private set
    var stops = 0
        private set

    val player = object : SignalPlayer {
        override fun mediaVolumeIsMax() = volumeMax

        override fun start(samples: FloatArray, sampleRate: Int): OutputRoute {
            starts++
            pos = 0
            playing = samples
            return route
        }

        override fun stop() {
            stops++
            playing = null
        }
    }

    val mic = object : MicSource {
        override val info = MicInfo(MicPath.RAW, 48_000)

        override fun start() = Unit

        override fun read(buffer: FloatArray): Int {
            val bg = 10.0.pow(backgroundDbfs / 20) * 1.7320508
            val g = 10.0.pow(pathGainDb / 20).toFloat()
            val p = playing
            for (i in buffer.indices) {
                var x = ((rnd.nextDouble() * 2 - 1) * bg).toFloat()
                if (p != null) {
                    x += p[pos] * g
                    pos = (pos + 1) % p.size
                }
                buffer[i] = x
            }
            return buffer.size
        }

        override fun stop() = Unit
    }
}
