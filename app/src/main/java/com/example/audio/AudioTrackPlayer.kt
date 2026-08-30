package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.LinkedBlockingQueue
import kotlin.math.sqrt

class AudioTrackPlayer {

    private val sampleRate = 24000
    private val channelConfig = AudioFormat.CHANNEL_OUT_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    private var audioTrack: AudioTrack? = null
    private val audioQueue = LinkedBlockingQueue<ByteArray>()
    private var playbackJob: Job? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()

    private val _playbackAmplitude = MutableStateFlow(0f)
    val playbackAmplitude = _playbackAmplitude.asStateFlow()

    fun start(scope: CoroutineScope) {
        if (playbackJob != null && playbackJob?.isActive == true) return

        val minBufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        val bufferSize = (minBufferSize * 4).coerceAtLeast(8192)

        try {
            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(audioFormat)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelConfig)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack?.play()

            playbackJob = scope.launch(Dispatchers.IO) {
                while (isActive) {
                    try {
                        val chunk = audioQueue.take()
                        _isPlaying.value = true

                        // Calculate RMS amplitude for visualizer
                        var sum = 0.0
                        for (i in 0 until chunk.size step 2) {
                            if (i + 1 < chunk.size) {
                                val sample = (chunk[i].toInt() and 0xFF) or (chunk[i + 1].toInt() shl 8)
                                val shortVal = sample.toShort()
                                sum += (shortVal * shortVal).toDouble()
                            }
                        }
                        val sampleCount = (chunk.size / 2).coerceAtLeast(1)
                        val rms = sqrt(sum / sampleCount)
                        val normalized = (rms / 10000.0).toFloat().coerceIn(0f, 1f)
                        _playbackAmplitude.value = normalized

                        audioTrack?.write(chunk, 0, chunk.size)

                        if (audioQueue.isEmpty()) {
                            _isPlaying.value = false
                            _playbackAmplitude.value = 0f
                        }
                    } catch (e: InterruptedException) {
                        break
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Enqueue raw PCM bytes to play.
     */
    fun enqueuePcmData(pcmBytes: ByteArray) {
        if (pcmBytes.isNotEmpty()) {
            audioQueue.offer(pcmBytes)
        }
    }

    /**
     * Enqueue Base64-encoded PCM bytes to play.
     */
    fun enqueueBase64Audio(base64Data: String) {
        try {
            val bytes = Base64.decode(base64Data, Base64.DEFAULT)
            enqueuePcmData(bytes)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Immediately interrupts playing audio, clears buffer, and stops audio track.
     */
    fun stopPlayback() {
        audioQueue.clear()
        _isPlaying.value = false
        _playbackAmplitude.value = 0f

        try {
            audioTrack?.pause()
            audioTrack?.flush()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun release() {
        stopPlayback()
        playbackJob?.cancel()
        playbackJob = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            audioTrack = null
        }
    }
}
