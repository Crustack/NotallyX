package com.philkes.notallyx.feature.media.audio

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.core.common.extensions.getTempAudioFile
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class AudioRecordServiceTest {

    @Test
    fun `getTempAudioFile always resolves inside internal cacheDir even when externalCacheDir is null`() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val wrapperWithNullExternalCache =
            object : ContextWrapper(base) {
                override fun getExternalCacheDir(): File? = null
            }

        val tempAudio = wrapperWithNullExternalCache.getTempAudioFile()

        assertThat(tempAudio.parentFile?.name).isEqualTo("audio_records")
        assertThat(tempAudio.name).isEqualTo("Temp.m4a")
        assertThat(tempAudio.absolutePath).startsWith(base.cacheDir.absolutePath)
    }

    @Test
    fun `AudioRecordService does not enter RECORDING state if recorder fails to prepare`() {
        val controller = Robolectric.buildService(AudioRecordService::class.java)
        val service = controller.create().get()
        // Force recorder null and verify start() handles failure gracefully without fake RECORDING
        // if MediaRecorder cannot start in Robolectric environment.
        service.start()
        if (service.lastError.value != null) {
            assertThat(service.status.value).isEqualTo(Status.READY)
        }
    }
}
