package com.philkes.notallyx.feature.media.audio

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jcodec.codecs.aac.AACDecoder
import org.jcodec.codecs.aac.AACUtils
import org.jcodec.common.io.NIOUtils
import org.jcodec.containers.mp4.demuxer.AbstractMP4DemuxerTrack
import org.jcodec.containers.mp4.demuxer.MP4Demuxer

/**
 * Pure-JVM Desktop implementation of [AudioPlayer] supporting uncompressed PCM/WAV/AIFF/AU via
 * `javax.sound.sampled`, MP3 via `mp3spi` SPI, and Android-recorded MPEG-4/AAC (`.m4a` / `.mp4`)
 * via pure-Java JCodec/JAAD decoding.
 *
 * Decoding is performed eagerly in [loadAudio] without opening an OS audio line until [play] is
 * called, keeping metadata loading, seeking, and error reporting deterministic even in headless
 * environments.
 */
class JvmAudioPlayer : AudioPlayer {

    private data class DecodedPcm(
        val format: AudioFormat,
        val pcmBytes: ByteArray,
        val durationMs: Long,
        val bytesPerSecond: Double,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    override val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    override val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _errorCode = MutableStateFlow<Int?>(null)
    override val errorCode: StateFlow<Int?> = _errorCode.asStateFlow()

    @Volatile private var decoded: DecodedPcm? = null
    private val byteCursor = AtomicInteger(0)
    private val playingFlag = AtomicBoolean(false)
    @Volatile private var playbackJob: Job? = null
    @Volatile private var activeLine: SourceDataLine? = null

    override suspend fun loadAudio(file: File) {
        stopPlaybackInternal()
        decoded = null
        byteCursor.set(0)
        _currentPositionMs.value = 0L
        _durationMs.value = 0L
        _errorCode.value = null

        if (!file.exists() || !file.isFile || file.length() == 0L) {
            _errorCode.value = ERROR_FILE_NOT_FOUND
            return
        }

        val result = withContext(Dispatchers.IO) { decodeAudioFile(file) }
        if (result == null) {
            _errorCode.value = ERROR_UNSUPPORTED_FORMAT
        } else {
            decoded = result
            _durationMs.value = result.durationMs
            _currentPositionMs.value = 0L
            _errorCode.value = null
        }
    }

    override fun play() {
        val pcm = decoded ?: return
        if (playingFlag.get()) return
        if (byteCursor.get() >= pcm.pcmBytes.size) {
            byteCursor.set(0)
            _currentPositionMs.value = 0L
        }
        playingFlag.set(true)
        _isPlaying.value = true

        playbackJob = scope.launch {
            var line: SourceDataLine? = null
            try {
                val info = DataLine.Info(SourceDataLine::class.java, pcm.format)
                val opened = AudioSystem.getLine(info) as SourceDataLine
                opened.open(pcm.format)
                opened.start()
                line = opened
                activeLine = opened

                val frameSize = pcm.format.frameSize.coerceAtLeast(1)
                val chunkSize = (4096 / frameSize).coerceAtLeast(1) * frameSize

                while (isActive && playingFlag.get()) {
                    val pos = alignToFrame(byteCursor.get(), frameSize)
                    if (pos >= pcm.pcmBytes.size) {
                        opened.drain()
                        byteCursor.set(0)
                        _currentPositionMs.value = 0L
                        break
                    }
                    val remaining = pcm.pcmBytes.size - pos
                    val toWrite = minOf(chunkSize, remaining)
                    val written = opened.write(pcm.pcmBytes, pos, toWrite)
                    val nextPos = (pos + written).coerceAtMost(pcm.pcmBytes.size)
                    byteCursor.set(nextPos)
                    _currentPositionMs.value = bytesToMs(nextPos, pcm)
                }
            } catch (_: Exception) {
                _errorCode.value = ERROR_AUDIO_OUTPUT_UNAVAILABLE
            } finally {
                playingFlag.set(false)
                _isPlaying.value = false
                activeLine = null
                runCatching {
                    line?.stop()
                    line?.flush()
                    line?.close()
                }
            }
        }
    }

    override fun pause() {
        stopPlaybackInternal()
    }

    override fun seekTo(positionMs: Long) {
        val pcm = decoded ?: return
        val clampedMs = positionMs.coerceIn(0L, pcm.durationMs)
        val frameSize = pcm.format.frameSize.coerceAtLeast(1)
        val targetBytes =
            alignToFrame((clampedMs / 1000.0 * pcm.bytesPerSecond).toInt(), frameSize)
                .coerceIn(0, pcm.pcmBytes.size)
        byteCursor.set(targetBytes)
        _currentPositionMs.value = clampedMs
        runCatching { activeLine?.flush() }
    }

    override fun seekBy(deltaMs: Long) {
        seekTo(_currentPositionMs.value + deltaMs)
    }

    override fun release() {
        stopPlaybackInternal()
        decoded = null
        byteCursor.set(0)
        _currentPositionMs.value = 0L
        _durationMs.value = 0L
        _errorCode.value = null
    }

    fun close() {
        release()
        scope.cancel()
    }

    private fun stopPlaybackInternal() {
        playingFlag.set(false)
        _isPlaying.value = false
        runCatching {
            activeLine?.stop()
            activeLine?.flush()
            activeLine?.close()
        }
        activeLine = null
        playbackJob?.cancel()
        playbackJob = null
    }

    private fun bytesToMs(bytes: Int, pcm: DecodedPcm): Long {
        if (pcm.bytesPerSecond <= 0.0) return 0L
        return ((bytes / pcm.bytesPerSecond) * 1000.0).toLong().coerceIn(0L, pcm.durationMs)
    }

    private fun alignToFrame(byteOffset: Int, frameSize: Int): Int {
        if (frameSize <= 1) return byteOffset.coerceAtLeast(0)
        return (byteOffset.coerceAtLeast(0) / frameSize) * frameSize
    }

    companion object {
        const val ERROR_FILE_NOT_FOUND = -1
        const val ERROR_UNSUPPORTED_FORMAT = -2
        const val ERROR_AUDIO_OUTPUT_UNAVAILABLE = -3

        fun probeDurationMs(file: File): Long? {
            if (!file.exists() || !file.isFile || file.length() == 0L) return null
            return decodeAudioFile(file)?.durationMs
        }

        private fun decodeAudioFile(file: File): DecodedPcm? {
            val ext = file.extension.lowercase()
            if (ext == "m4a" || ext == "mp4" || ext == "aac") {
                decodeMp4Aac(file)?.let {
                    return it
                }
            }
            decodeViaJavaSound(file)?.let {
                return it
            }
            if (ext != "m4a" && ext != "mp4" && ext != "aac") {
                decodeMp4Aac(file)?.let {
                    return it
                }
            }
            return null
        }

        private fun decodeViaJavaSound(file: File): DecodedPcm? = runCatching {
            AudioSystem.getAudioInputStream(file).use { rawStream ->
                val baseFormat = rawStream.format
                val targetFormat =
                    AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        baseFormat.sampleRate.takeIf { it > 0f } ?: 44100f,
                        16,
                        baseFormat.channels.takeIf { it > 0 } ?: 1,
                        (baseFormat.channels.takeIf { it > 0 } ?: 1) * 2,
                        baseFormat.sampleRate.takeIf { it > 0f } ?: 44100f,
                        false,
                    )
                val pcmStream =
                    if (baseFormat.matches(targetFormat)) rawStream
                    else AudioSystem.getAudioInputStream(targetFormat, rawStream)
                pcmStream.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.isEmpty()) return null
                    val bytesPerSecond =
                        targetFormat.frameRate.toDouble() * targetFormat.frameSize.toDouble()
                    val durationMs =
                        if (bytesPerSecond > 0.0) {
                            ((bytes.size / bytesPerSecond) * 1000.0).toLong().coerceAtLeast(1L)
                        } else {
                            0L
                        }
                    DecodedPcm(
                        format = targetFormat,
                        pcmBytes = bytes,
                        durationMs = durationMs,
                        bytesPerSecond = bytesPerSecond,
                    )
                }
            }
        }
            .getOrNull()

        private fun decodeMp4Aac(file: File): DecodedPcm? = runCatching {
            NIOUtils.readableChannel(file).use { channel ->
                val demuxer = MP4Demuxer.createMP4Demuxer(channel)
                try {
                    val audioTrack =
                        demuxer.audioTracks.firstOrNull() as? AbstractMP4DemuxerTrack ?: return null
                    val codecPrivate =
                        audioTrack.meta?.codecPrivate
                            ?: audioTrack.sampleEntries?.firstOrNull()?.let {
                                AACUtils.getCodecPrivate(it)
                            }
                            ?: return null

                    val decoder = AACDecoder(codecPrivate.duplicate())
                    val outStream = ByteArrayOutputStream()
                    var detectedFormat: AudioFormat? = null
                    val frameBuffer = ByteBuffer.allocate(65536)

                    while (true) {
                        val packet = audioTrack.nextFrame() ?: break
                        frameBuffer.clear()
                        val decodedFrame = decoder.decodeFrame(packet.data, frameBuffer) ?: continue
                        val data = decodedFrame.data
                        if (detectedFormat == null) {
                            val jf = decodedFrame.format
                            detectedFormat =
                                AudioFormat(
                                    AudioFormat.Encoding.PCM_SIGNED,
                                    jf.sampleRate.toFloat(),
                                    jf.sampleSizeInBits,
                                    jf.channels,
                                    jf.frameSize.toInt(),
                                    jf.frameRate.toFloat(),
                                    jf.isBigEndian,
                                )
                        }
                        val chunk = ByteArray(data.remaining())
                        data.get(chunk)
                        outStream.write(chunk)
                    }

                    val pcmBytes = outStream.toByteArray()
                    val audioFormat = detectedFormat ?: return null
                    if (pcmBytes.isEmpty()) return null
                    val bytesPerSecond =
                        audioFormat.frameRate.toDouble() * audioFormat.frameSize.toDouble()
                    val durationMs =
                        if (bytesPerSecond > 0.0) {
                            ((pcmBytes.size / bytesPerSecond) * 1000.0).toLong().coerceAtLeast(1L)
                        } else {
                            ((audioTrack.meta?.totalDuration ?: 0.0) * 1000.0).toLong()
                        }
                    DecodedPcm(
                        format = audioFormat,
                        pcmBytes = pcmBytes,
                        durationMs = durationMs,
                        bytesPerSecond = bytesPerSecond,
                    )
                } finally {
                    runCatching { demuxer.close() }
                }
            }
        }
            .getOrNull()
    }
}
