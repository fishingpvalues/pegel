package de.fishingpvalues.pegel.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.concurrent.thread

/**
 * AudioTrack in float, stereo with the right channel silent (so only Front L of a receiver plays),
 * looped on a writer thread. The first 0.5 s fade in, so a wrong route is caught before it is loud.
 */
class AndroidSignalPlayer(context: Context) : SignalPlayer {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var track: AudioTrack? = null
    private var writer: Thread? = null

    @Volatile private var running = false

    override fun mediaVolumeIsMax(): Boolean {
        val am = audioManager ?: return false
        return am.getStreamVolume(AudioManager.STREAM_MUSIC) >= am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    }

    override fun start(samples: FloatArray, sampleRate: Int): OutputRoute {
        stop()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        val min = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(min * 2, 32768))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        running = true
        t.play()
        val fade = sampleRate / 2
        writer = thread(name = "pegel-reference", isDaemon = true) {
            val block = FloatArray(2048)
            var i = 0
            var written = 0L
            while (running) {
                var k = 0
                while (k < block.size) {
                    val g = if (written < fade) written.toFloat() / fade else 1f
                    block[k] = samples[i] * g
                    block[k + 1] = 0f
                    k += 2
                    i = (i + 1) % samples.size
                    written++
                }
                if (t.write(block, 0, block.size, AudioTrack.WRITE_BLOCKING) < 0) break
            }
        }
        // the routed device is known once audio flows
        var device: AudioDeviceInfo? = t.routedDevice
        var tries = 0
        while (device == null && tries++ < 20) {
            Thread.sleep(25)
            device = t.routedDevice
        }
        return classify(device)
    }

    override fun stop() {
        running = false
        writer?.join(500)
        writer = null
        track?.let { t ->
            runCatching { t.pause() }
            runCatching { t.flush() }
            t.release()
        }
        track = null
    }

    private fun classify(d: AudioDeviceInfo?): OutputRoute {
        if (d == null) return OutputRoute(OutputKind.UNKNOWN, "unknown output")
        val name = d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "output ${d.type}"
        val kind = when (d.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            -> OutputKind.PHONE_SPEAKER
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_HDMI_EARC,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_DOCK,
            -> OutputKind.DIGITAL
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_AUX_LINE,
            -> OutputKind.ANALOG
            else -> OutputKind.UNKNOWN
        }
        val label = when (kind) {
            OutputKind.PHONE_SPEAKER -> "the phone's speaker"
            else -> name
        }
        return OutputRoute(kind, label)
    }
}
