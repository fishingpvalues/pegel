package de.fishingpvalues.pegel.audio

import android.Manifest
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.MicrophoneInfo
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import androidx.annotation.RequiresPermission

/**
 * Microphone via AudioRecord, 48 kHz mono float.
 *
 * Source order: UNPROCESSED when the device declares it (no gain control, no filtering, flat
 * response required by the Android CDD), else VOICE_RECOGNITION (AGC and noise reduction off by
 * default per the CDD), else MIC. Any AGC / noise suppressor / echo canceller attached to the
 * session is disabled explicitly as well.
 */
class AndroidMicSource(context: Context) : MicSource {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var record: AudioRecord? = null
    private val effects = mutableListOf<AudioEffect>()
    private var shortBuffer: ShortArray? = null
    private var isFloat = true

    private val rawSupported: Boolean =
        audioManager?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"

    override var info: MicInfo = MicInfo(
        path = if (rawSupported) MicPath.RAW else MicPath.VOICE_RECOGNITION,
        sampleRate = SAMPLE_RATE,
    )
        private set

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    override fun start() {
        val candidates = buildList {
            if (rawSupported) add(MediaRecorder.AudioSource.UNPROCESSED to MicPath.RAW)
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION to MicPath.VOICE_RECOGNITION)
            add(MediaRecorder.AudioSource.MIC to MicPath.DEFAULT)
        }
        for ((source, path) in candidates) {
            for (encoding in listOf(AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_16BIT)) {
                val r = tryOpen(source, encoding) ?: continue
                record = r
                isFloat = encoding == AudioFormat.ENCODING_PCM_FLOAT
                val effects = disableEffects(r.audioSessionId)
                r.startRecording()
                if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    info = MicInfo(path, r.sampleRate, effects, sensitivity(r, path))
                    return
                }
                release()
            }
        }
        throw MicUnavailableException("No microphone could be opened")
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun tryOpen(source: Int, encoding: Int): AudioRecord? {
        val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, encoding)
        if (min <= 0) return null
        return try {
            val r = AudioRecord.Builder()
                .setAudioSource(source)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(encoding)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(min * 4, 16384))
                .build()
            if (r.state == AudioRecord.STATE_INITIALIZED) r else r.release().let { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun disableEffects(session: Int): List<String> {
        val off = mutableListOf<String>()
        fun tryOff(name: String, available: Boolean, create: () -> AudioEffect?) {
            if (!available) return
            runCatching { create() }.getOrNull()?.let { e ->
                if (e.enabled) {
                    e.enabled = false
                    off += name
                }
                effects += e
            }
        }
        tryOff("Automatic gain control", AutomaticGainControl.isAvailable()) { AutomaticGainControl.create(session) }
        tryOff("Noise suppressor", NoiseSuppressor.isAvailable()) { NoiseSuppressor.create(session) }
        tryOff("Echo canceller", AcousticEchoCanceler.isAvailable()) { AcousticEchoCanceler.create(session) }
        return off
    }

    /**
     * The active microphone's factory sensitivity. Only the unprocessed and voice-recognition
     * paths are specified flat and without gain, so only those may use it.
     */
    private fun sensitivity(r: AudioRecord, path: MicPath): Double? {
        if (path == MicPath.DEFAULT) return null
        val mic = runCatching { r.activeMicrophones }.getOrNull()?.firstOrNull() ?: return null
        val s = mic.sensitivity
        return if (s == MicrophoneInfo.SENSITIVITY_UNKNOWN || !s.isFinite()) null else s.toDouble()
    }

    override fun read(buffer: FloatArray): Int {
        val r = record ?: return -1
        if (isFloat) return r.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
        val sb = shortBuffer?.takeIf { it.size >= buffer.size } ?: ShortArray(buffer.size).also { shortBuffer = it }
        val n = r.read(sb, 0, buffer.size, AudioRecord.READ_BLOCKING)
        for (i in 0 until n.coerceAtLeast(0)) buffer[i] = sb[i] / 32768f
        return n
    }

    override fun stop() = release()

    private fun release() {
        effects.forEach { runCatching { it.release() } }
        effects.clear()
        record?.let { r ->
            runCatching { r.stop() }
            r.release()
        }
        record = null
    }

    companion object {
        const val SAMPLE_RATE = 48_000
    }
}
