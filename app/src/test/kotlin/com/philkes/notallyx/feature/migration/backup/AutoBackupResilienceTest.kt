package com.philkes.notallyx.feature.migration.backup

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import java.io.FileNotFoundException
import kotlinx.coroutines.CancellationException
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class AutoBackupResilienceTest {

    @Test
    fun `tryPostErrorNotification ignores CancellationException`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager =
            app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        ContextWrapper(app).tryPostErrorNotification(CancellationException("Job was cancelled"))

        assertThat(shadowOf(notificationManager).allNotifications).isEmpty()
    }

    @Test
    fun `isTransientCloudProviderError detects Google Drive download FileNotFoundException`() {
        val err = FileNotFoundException("Error downloading file: NotallyX_AutoBackup.zip")
        assertThat(isTransientCloudProviderError(err)).isTrue()
        assertThat(isTransientCloudProviderError(RuntimeException("wrapper", err))).isTrue()
        assertThat(isTransientCloudProviderError(IllegalStateException("unrelated"))).isFalse()
    }
}
