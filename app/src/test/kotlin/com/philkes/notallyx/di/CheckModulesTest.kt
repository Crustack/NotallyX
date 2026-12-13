package com.philkes.notallyx.di

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkerParameters
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.KoinTest
import org.koin.test.verify.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CheckModulesTest : KoinTest {

    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun verifyKoinModules() {
        val combinedModule = module { includes(appModules) }
        combinedModule.verify(
            extraTypes =
                listOf(
                    Context::class,
                    Application::class,
                    ContextWrapper::class,
                    SavedStateHandle::class,
                    WorkerParameters::class,
                )
        )
        // Also verify runtime koinApplication starts cleanly with Android application context
        val app = ApplicationProvider.getApplicationContext<Application>()
        val koinApp = koinApplication {
            androidContext(app)
            modules(appModules)
        }
        koinApp.close()
    }
}
