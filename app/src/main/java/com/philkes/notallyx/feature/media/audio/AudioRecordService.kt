package com.philkes.notallyx.feature.media.audio

import android.app.Service
import android.content.Intent
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.philkes.notallyx.R
import com.philkes.notallyx.core.common.extensions.getTempAudioFile
import com.philkes.notallyx.core.common.extensions.showToast
import com.philkes.notallyx.feature.media.audio.Status.PAUSED
import com.philkes.notallyx.feature.media.audio.Status.RECORDING
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AudioRecordService : Service() {

    private val _status = MutableStateFlow(Status.READY)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var lastStart = 0L
    private var audioDuration = 0L

    private var recorder: MediaRecorder? = null

    override fun onCreate() {
        super.onCreate()
        prepareRecorder()
    }

    private fun prepareRecorder(): Boolean {
        return try {
            val r =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(this)
                } else {
                    @Suppress("DEPRECATION") MediaRecorder()
                }

            r.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)

                val output = this@AudioRecordService.getTempAudioFile()
                output.parentFile?.mkdirs()
                setOutputFile(output.path)
                prepare()
            }
            recorder = r
            _lastError.value = null
            true
        } catch (e: Exception) {
            Log.e("AudioRecordService", "Failed to prepare MediaRecorder", e)
            recorder = null
            _lastError.value = e.message ?: "Failed to initialize recorder"
            false
        }
    }

    override fun onDestroy() {
        try {
            recorder?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        recorder = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = LocalBinder(this)

    fun start() {
        try {
            if (recorder == null && !prepareRecorder()) {
                _status.value = Status.READY
                runCatching { showToast(R.string.audio_recording_failed) }
                return
            }
            val activeRecorder =
                recorder
                    ?: run {
                        _status.value = Status.READY
                        runCatching { showToast(R.string.audio_recording_failed) }
                        return
                    }
            audioDuration = 0L
            activeRecorder.start()
            _lastError.value = null
            _status.value = RECORDING
            lastStart = SystemClock.elapsedRealtime()
        } catch (e: Exception) {
            Log.e("AudioRecordService", "Failed to start MediaRecorder", e)
            runCatching { recorder?.release() }
            recorder = null
            _status.value = Status.READY
            _lastError.value = e.message ?: "Failed to start recording"
            runCatching { showToast(R.string.audio_recording_failed) }
        }
    }

    fun resume() {
        try {
            recorder?.resume()
            _status.value = RECORDING
            lastStart = SystemClock.elapsedRealtime()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun pause() {
        try {
            recorder?.pause()
            _status.value = PAUSED
            if (lastStart != 0L) {
                audioDuration += SystemClock.elapsedRealtime() - lastStart
            }
            lastStart = 0L
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun stop() {
        try {
            if (_status.value == RECORDING || _status.value == PAUSED) {
                recorder?.stop()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            try {
                recorder?.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            recorder = null
            _status.value = Status.READY
            audioDuration = 0L
            lastStart = 0L
            stopSelf()
        }
    }

    fun getElapsedDurationMs(): Long {
        return if (_status.value == RECORDING && lastStart != 0L) {
            audioDuration + (SystemClock.elapsedRealtime() - lastStart)
        } else {
            audioDuration
        }
    }

    fun getBase(): Long = getElapsedDurationMs()
}
