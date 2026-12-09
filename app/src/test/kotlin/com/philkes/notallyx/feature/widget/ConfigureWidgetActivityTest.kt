package com.philkes.notallyx.feature.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.security.AuthenticatorProvider
import com.philkes.notallyx.core.security.BiometricAuthenticator
import com.philkes.notallyx.core.security.LockedActivity
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConfigureWidgetActivityTest {

    private lateinit var previousAuthFactory: () -> BiometricAuthenticator

    @Before
    fun setUp() {
        previousAuthFactory = AuthenticatorProvider.factory
    }

    @After
    fun tearDown() {
        AuthenticatorProvider.factory = previousAuthFactory
        AuthenticatorProvider.reset()
        NotallyXPreferences.clearInstance()
        stopKoin()
    }

    @Test
    fun `manifest exports ConfigureWidgetActivity and NoteWidgetReceiver for external launchers`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager

        val activityInfo =
            pm.getActivityInfo(ComponentName(context, ConfigureWidgetActivity::class.java), 0)
        val receiverInfo =
            pm.getReceiverInfo(ComponentName(context, NoteWidgetReceiver::class.java), 0)

        assertThat(activityInfo.exported).isTrue()
        assertThat(receiverInfo.exported).isTrue()
    }

    @Test
    fun `ConfigureWidgetActivity extends LockedActivity to enforce biometric app lock`() {
        assertThat(LockedActivity::class.java.isAssignableFrom(ConfigureWidgetActivity::class.java))
            .isTrue()
    }

    @Test
    fun `ConfigureWidgetActivity finishes immediately with RESULT_CANCELED when widget ID is invalid`() {
        val intent =
            Intent(
                    ApplicationProvider.getApplicationContext(),
                    ConfigureWidgetActivity::class.java,
                )
                .apply {
                    putExtra(
                        AppWidgetManager.EXTRA_APPWIDGET_ID,
                        AppWidgetManager.INVALID_APPWIDGET_ID,
                    )
                }

        val controller = Robolectric.buildActivity(ConfigureWidgetActivity::class.java, intent)
        val activity = controller.create().get()

        assertThat(activity.isFinishing).isTrue()
        assertThat(shadowOf(activity).resultCode).isEqualTo(Activity.RESULT_CANCELED)
    }
}
