package com.philkes.notallyx.feature.sync

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.FileStorage
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import com.philkes.notallyx.core.platform.PathProvider
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val SYNC_CONFIG_FILE_NAME = "notallyx_sync_config.json"

@Serializable
enum class SyncBackendType {
    WEBDAV,
    SMB,
    LOCAL_FOLDER,
}

@Serializable
data class SyncConfig(
    val backendType: SyncBackendType = SyncBackendType.WEBDAV,
    val enabled: Boolean = false,
    val serverUrl: String = "",
    val smbShareName: String = "",
    val smbDomain: String = "",
    val remoteBasePath: String = "/NotallyX",
    val localFolderUri: String = "",
    val localFolderDisplayName: String = "",
    val username: String = "",
    val allowInsecureHttp: Boolean = false,
    val encryptionEnabled: Boolean = false,
    val autoSyncEnabled: Boolean = true,
    val syncIntervalMinutes: Int = DEFAULT_INTERVAL_MINUTES,
    val lastSyncTimestamp: Long? = null,
    val lastSyncError: String? = null,
    val lastConflictCount: Int = 0,
) {
    fun sanitized(): SyncConfig {
        val normalizedUrl = serverUrl.trim().trimEnd('/')
        val normalizedShare = smbShareName.trim().trim('/', '\\')
        val normalizedDomain = smbDomain.trim()
        val normalizedPath = normalizeRemotePath(remoteBasePath)
        val validInterval =
            if (syncIntervalMinutes in ALLOWED_INTERVAL_MINUTES) syncIntervalMinutes
            else DEFAULT_INTERVAL_MINUTES
        return copy(
            serverUrl = normalizedUrl,
            smbShareName = normalizedShare,
            smbDomain = normalizedDomain,
            remoteBasePath = normalizedPath,
            localFolderUri = localFolderUri.trim(),
            localFolderDisplayName = localFolderDisplayName.trim(),
            username = username.trim(),
            syncIntervalMinutes = validInterval,
            lastConflictCount = lastConflictCount.coerceAtLeast(0),
        )
    }

    companion object {
        /**
         * Global feature flag for end-to-end encryption (E2EE) during sync. When `false`,
         * encryption controls and passphrase prompts are hidden from the UI and sync never invokes
         * custom client-side encryption (relying on HTTPS / local folder security). Flip to `true`
         * to re-enable E2EE across Android and Desktop.
         */
        const val FEATURE_FLAG_SYNC_ENCRYPTION = false

        const val DEFAULT_INTERVAL_MINUTES = 30
        val ALLOWED_INTERVAL_MINUTES = setOf(0, 15, 30, 60, 360)

        fun normalizeRemotePath(path: String): String {
            val cleaned =
                path.trim().replace('\\', '/').split('/').filter {
                    it.isNotEmpty() && it != "." && it != ".."
                }
            return if (cleaned.isEmpty()) "" else "/" + cleaned.joinToString("/")
        }
    }
}

interface SyncConfigStore {
    val config: StateFlow<SyncConfig>

    suspend fun readLatest(): SyncConfig = config.value

    suspend fun update(transform: (SyncConfig) -> SyncConfig)

    suspend fun clear()
}

object SyncConfigSerializer : Serializer<SyncConfig> {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    override val defaultValue: SyncConfig = SyncConfig()

    override suspend fun readFrom(input: InputStream): SyncConfig {
        return try {
            json
                .decodeFromString(SyncConfig.serializer(), input.readBytes().decodeToString())
                .sanitized()
        } catch (e: SerializationException) {
            throw CorruptionException("Unable to deserialize SyncConfig", e)
        }
    }

    override suspend fun writeTo(t: SyncConfig, output: OutputStream) {
        output.write(
            json.encodeToString(SyncConfig.serializer(), t.sanitized()).encodeToByteArray()
        )
    }
}

class DataStoreSyncConfigStore(
    private val pathProvider: PathProvider,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : SyncConfigStore {

    private val dataStore: DataStore<SyncConfig> by lazy {
        val file = pathProvider.getDataStoreFile(SYNC_CONFIG_FILE_NAME)
        activeStores.computeIfAbsent(file.canonicalPath) {
            DataStoreFactory.create(
                storage =
                    FileStorage(
                        serializer = SyncConfigSerializer,
                        produceFile = { file },
                    ),
                corruptionHandler = ReplaceFileCorruptionHandler { SyncConfig() },
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            )
        }
    }

    private val _config = MutableStateFlow(SyncConfig())

    override val config: StateFlow<SyncConfig> by lazy {
        scope.launch { dataStore.data.collect { _config.value = it } }
        _config.asStateFlow()
    }

    override suspend fun readLatest(): SyncConfig {
        return dataStore.data.first().also { _config.value = it }
    }

    override suspend fun update(transform: (SyncConfig) -> SyncConfig) {
        val updated = dataStore.updateData { current -> transform(current).sanitized() }
        _config.value = updated
    }

    override suspend fun clear() {
        val cleared = dataStore.updateData { SyncConfig() }
        _config.value = cleared
    }

    companion object {
        private val activeStores =
            java.util.concurrent.ConcurrentHashMap<String, DataStore<SyncConfig>>()
    }
}

class InMemorySyncConfigStore(initial: SyncConfig = SyncConfig()) : SyncConfigStore {
    private val _config = MutableStateFlow(initial.sanitized())
    override val config: StateFlow<SyncConfig> = _config.asStateFlow()

    override suspend fun update(transform: (SyncConfig) -> SyncConfig) {
        _config.update { transform(it).sanitized() }
    }

    override suspend fun clear() {
        _config.value = SyncConfig()
    }
}
