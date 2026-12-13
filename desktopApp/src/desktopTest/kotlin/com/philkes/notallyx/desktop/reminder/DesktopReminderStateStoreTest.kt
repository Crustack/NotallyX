package com.philkes.notallyx.desktop.reminder

import com.philkes.notallyx.core.platform.DesktopPathProvider
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test

class DesktopReminderStateStoreTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir =
            File(
                    System.getProperty("java.io.tmpdir"),
                    "notallyx-reminder-state-test-${System.nanoTime()}",
                )
                .apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun load_returnsDefaultWhenFileMissing() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store =
            FileDesktopReminderStateStore(
                DesktopPathProvider(baseDirOverride = tempDir),
                dispatcher,
            )

        val state = store.load()

        assertThat(state.schemaVersion)
            .isEqualTo(DesktopReminderDeliveryState.CURRENT_SCHEMA_VERSION)
        assertThat(state.lastSessionTimestampMillis).isNull()
        assertThat(state.deliveredOccurrences).isEmpty()
    }

    @Test
    fun saveAndLoad_roundTripsAtomicallyWithoutLeavingTempFile() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        val store = FileDesktopReminderStateStore(pathProvider, dispatcher)
        val expected =
            DesktopReminderDeliveryState(
                schemaVersion = 1,
                lastSessionTimestampMillis = 1_700_000_000_000L,
                deliveredOccurrences =
                    mapOf("42:1" to 1_699_999_000_000L, "17:2" to 1_699_998_000_000L),
            )

        store.save(expected)
        val loaded = store.load()

        assertThat(loaded).isEqualTo(expected)
        val prefsDir = pathProvider.getPreferencesDirectory()
        assertThat(File(prefsDir, FileDesktopReminderStateStore.STATE_FILE_NAME)).exists()
        assertThat(File(prefsDir, "${FileDesktopReminderStateStore.STATE_FILE_NAME}.tmp"))
            .doesNotExist()
    }

    @Test
    fun load_recoversGracefullyFromCorruptJson() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val pathProvider = DesktopPathProvider(baseDirOverride = tempDir)
        val stateFile =
            File(
                pathProvider.getPreferencesDirectory(),
                FileDesktopReminderStateStore.STATE_FILE_NAME,
            )
        stateFile.parentFile?.mkdirs()
        stateFile.writeText("{not valid json!!!", Charsets.UTF_8)

        val store = FileDesktopReminderStateStore(pathProvider, dispatcher)
        val loaded = store.load()

        assertThat(loaded).isEqualTo(DesktopReminderDeliveryState())
    }

    @Test
    fun save_overwritesPreviousStateCleanly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store =
            FileDesktopReminderStateStore(
                DesktopPathProvider(baseDirOverride = tempDir),
                dispatcher,
            )

        store.save(
            DesktopReminderDeliveryState(
                lastSessionTimestampMillis = 100L,
                deliveredOccurrences = mapOf("1:1" to 90L, "2:1" to 95L),
            )
        )
        store.save(
            DesktopReminderDeliveryState(
                lastSessionTimestampMillis = 500L,
                deliveredOccurrences = mapOf("1:1" to 90L),
            )
        )

        val loaded = store.load()
        assertThat(loaded.lastSessionTimestampMillis).isEqualTo(500L)
        assertThat(loaded.deliveredOccurrences).containsExactlyEntriesOf(mapOf("1:1" to 90L))
    }
}
