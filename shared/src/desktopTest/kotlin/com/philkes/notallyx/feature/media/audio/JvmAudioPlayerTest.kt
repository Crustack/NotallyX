package com.philkes.notallyx.feature.media.audio

import java.io.ByteArrayInputStream
import java.io.File
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class JvmAudioPlayerTest {

    private lateinit var tempDir: File
    private lateinit var player: JvmAudioPlayer

    @Before
    fun setUp() {
        tempDir =
            File(System.getProperty("java.io.tmpdir"), "notallyx-audio-${System.nanoTime()}")
                .apply { mkdirs() }
        player = JvmAudioPlayer()
    }

    @After
    fun tearDown() {
        player.close()
        tempDir.deleteRecursively()
    }

    private fun createTestWav(name: String, durationSeconds: Int = 2): File {
        val sampleRate = 16000f
        val format = AudioFormat(sampleRate, 16, 1, true, false)
        val totalFrames = (sampleRate * durationSeconds).toInt()
        val pcmBytes = ByteArray(totalFrames * 2) // 16-bit mono silence
        val file = File(tempDir, name)
        AudioInputStream(ByteArrayInputStream(pcmBytes), format, totalFrames.toLong()).use { ais ->
            AudioSystem.write(ais, AudioFileFormat.Type.WAVE, file)
        }
        return file
    }

    @Test
    fun loadWav_reportsDurationAndSupportsClampedSeeking() = runTest {
        val wav = createTestWav("sample.wav", durationSeconds = 2)
        player.loadAudio(wav)

        assertNull(player.errorCode.value)
        assertEquals(2000L, player.durationMs.value)
        assertEquals(0L, player.currentPositionMs.value)

        player.seekTo(1250L)
        assertEquals(1250L, player.currentPositionMs.value)

        player.seekBy(5000L)
        assertEquals(2000L, player.currentPositionMs.value)

        player.seekTo(-100L)
        assertEquals(0L, player.currentPositionMs.value)

        player.release()
        assertEquals(0L, player.durationMs.value)
    }

    @Test
    fun loadMissingFile_setsFileNotFoundError() = runTest {
        player.loadAudio(File(tempDir, "does-not-exist.m4a"))
        assertEquals(JvmAudioPlayer.ERROR_FILE_NOT_FOUND, player.errorCode.value)
    }

    @Test
    fun loadUnsupportedFormat_setsUnsupportedFormatError() = runTest {
        val bogus = File(tempDir, "corrupt.opus").apply { writeText("not a valid audio stream") }
        player.loadAudio(bogus)
        assertEquals(JvmAudioPlayer.ERROR_UNSUPPORTED_FORMAT, player.errorCode.value)
        assertTrue(player.durationMs.value == 0L)
    }
}
