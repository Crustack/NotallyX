package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.core.platform.AppLogger
import com.philkes.notallyx.core.preference.SecurePreferencesStore
import com.philkes.notallyx.feature.sync.data.SyncMetadata
import com.philkes.notallyx.feature.sync.engine.SyncEngine
import com.philkes.notallyx.feature.sync.webdav.WebDavClient
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface SyncCoordinator {
    val status: StateFlow<SyncStatus>
    val config: StateFlow<SyncConfig>

    fun startObservingDatabase()

    fun stopObservingDatabase()

    suspend fun testConnection(credentials: WebDavCredentials): Result<Unit>

    suspend fun listRemoteFolders(
        credentials: WebDavCredentials,
        path: String,
    ): Result<List<String>> = Result.success(emptyList())

    suspend fun createRemoteFolder(
        credentials: WebDavCredentials,
        parentPath: String,
        folderName: String,
    ): Result<String> = Result.failure(SyncException(SyncError.Unexpected("Not supported")))

    suspend fun saveConfiguration(
        credentials: WebDavCredentials,
        encryptionEnabled: Boolean,
        encryptionPassphrase: String,
        autoSyncEnabled: Boolean,
        syncIntervalMinutes: Int,
        enableSync: Boolean = true,
        localFolderDisplayName: String = "",
    ): Result<Unit>

    suspend fun syncNow(): Result<SyncSummary>

    fun onAppForegrounded()

    suspend fun setEnabled(enabled: Boolean)

    suspend fun setAutoSync(autoSyncEnabled: Boolean, intervalMinutes: Int)

    suspend fun disconnect()

    suspend fun dismissConflictNotice()

    suspend fun deleteCorruptedRemoteFiles(relativePaths: List<String>): Result<Int> =
        Result.success(0)
}

class DefaultSyncCoordinator(
    private val databaseProvider: () -> NotallyDatabase?,
    private val webDavClient: WebDavClient,
    private val syncEngineFactory: (NotallyDatabase) -> SyncEngine,
    private val configStore: SyncConfigStore,
    private val securePreferencesStore: SecurePreferencesStore,
    private val backgroundScheduler: SyncBackgroundScheduler = NoOpSyncBackgroundScheduler(),
    private val onAfterSyncApplied: (suspend (NotallyDatabase, SyncSummary) -> Unit)? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS,
    private val reconnectDelayMillis: Long = DEFAULT_RECONNECT_DELAY_MILLIS,
    private val encryptionFeatureEnabled: Boolean = SyncConfig.FEATURE_FLAG_SYNC_ENCRYPTION,
) : SyncCoordinator {

    private val syncMutex = Mutex()
    private val isApplyingRemote = AtomicBoolean(false)
    private val pendingNetworkRetry = AtomicBoolean(false)
    private var debounceJob: Job? = null
    private var reconnectJob: Job? = null
    private var observerJob: Job? = null
    private var activeEngine: SyncEngine? = null
    private var activeEngineDb: NotallyDatabase? = null

    override val config: StateFlow<SyncConfig> = configStore.config

    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Disabled)
    override val status: StateFlow<SyncStatus> = _status.asStateFlow()

    init {
        scope.launch {
            configStore.config.collect { cfg ->
                if (!cfg.enabled) {
                    _status.value = SyncStatus.Disabled
                } else if (_status.value is SyncStatus.Disabled) {
                    _status.value =
                        SyncStatus.Idle(
                            lastSyncTimestamp = cfg.lastSyncTimestamp,
                            lastConflictCount = cfg.lastConflictCount,
                        )
                }
            }
        }
    }

    override fun startObservingDatabase() {
        stopObservingDatabase()
        val db = databaseProvider() ?: return
        val cfg = configStore.config.value
        if (cfg.enabled && cfg.autoSyncEnabled && cfg.syncIntervalMinutes > 0) {
            backgroundScheduler.schedulePeriodicSync(cfg.syncIntervalMinutes)
        }
        backgroundScheduler.startObservingNetwork { onNetworkAvailable() }
        observerJob = scope.launch {
            runCatching {
                db.invalidationTracker
                    .createFlow("BaseNote", "Label", emitInitialState = false)
                    .collect {
                        if (isApplyingRemote.get()) return@collect
                        val currentConfig = configStore.config.value
                        if (currentConfig.enabled && currentConfig.autoSyncEnabled) {
                            scheduleDebouncedSync()
                        }
                    }
            }
                .onFailure { e ->
                    AppLogger.w(TAG, "Unable to observe Room tables for auto-sync: ${e.message}")
                }
        }
    }

    override fun stopObservingDatabase() {
        observerJob?.cancel()
        observerJob = null
        debounceJob?.cancel()
        debounceJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        backgroundScheduler.stopObservingNetwork()
    }

    private fun scheduleDebouncedSync() {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(debounceMillis)
            syncNow()
        }
    }

    private fun onNetworkAvailable() {
        val cfg = configStore.config.value
        if (!cfg.enabled || !cfg.autoSyncEnabled) return
        if (cfg.backendType == SyncBackendType.LOCAL_FOLDER) return
        if (!pendingNetworkRetry.get() && _status.value !is SyncStatus.Offline) return
        AppLogger.i(
            TAG,
            "Network became available while sync is offline/pending (${cfg.backendType}); scheduling retry",
        )
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            if (reconnectDelayMillis > 0L) {
                delay(reconnectDelayMillis)
            }
            syncNow()
        }
    }

    override suspend fun testConnection(credentials: WebDavCredentials): Result<Unit> {
        AppLogger.i(
            TAG,
            "Testing sync connection (${credentials.backendType}, path=${credentials.remoteBasePath})",
        )
        return webDavClient.testConnection(credentials).also { res ->
            res.fold(
                onSuccess = { AppLogger.i(TAG, "Sync connection test succeeded") },
                onFailure = { e ->
                    val redacted =
                        SyncDiagnostics.redactSecrets(
                            e.message ?: e.toString(),
                            listOf(credentials.password),
                        )
                    AppLogger.e(TAG, "Sync connection test failed: $redacted", e)
                },
            )
        }
    }

    override suspend fun listRemoteFolders(
        credentials: WebDavCredentials,
        path: String,
    ): Result<List<String>> =
        withContext(Dispatchers.IO) {
            val normalizedPath = SyncConfig.normalizeRemotePath(path)
            AppLogger.d(
                TAG,
                "Listing remote folders (${credentials.backendType}, path=$normalizedPath)",
            )
            webDavClient
                .listResources(credentials.copy(remoteBasePath = normalizedPath), "")
                .map { resources ->
                    resources.filter { it.isCollection }.map { it.name }.sortedBy { it.lowercase() }
                }
                .onFailure { e ->
                    AppLogger.w(
                        TAG,
                        "Failed to list remote folders at '$normalizedPath': ${e.message}",
                        e,
                    )
                }
        }

    override suspend fun createRemoteFolder(
        credentials: WebDavCredentials,
        parentPath: String,
        folderName: String,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            val cleanName = folderName.trim()
            if (
                cleanName.isEmpty() ||
                    cleanName == "." ||
                    cleanName == ".." ||
                    cleanName.contains('/') ||
                    cleanName.contains('\\')
            ) {
                return@withContext Result.failure(
                    SyncException(SyncError.InvalidUrl, "Invalid folder name")
                )
            }
            val normalizedParent = SyncConfig.normalizeRemotePath(parentPath)
            val newPath =
                if (normalizedParent.isEmpty()) "/$cleanName" else "$normalizedParent/$cleanName"
            AppLogger.i(TAG, "Creating remote folder '$newPath' (${credentials.backendType})")
            webDavClient
                .ensureCollection(credentials.copy(remoteBasePath = normalizedParent), cleanName)
                .map { newPath }
                .onFailure { e ->
                    AppLogger.w(TAG, "Failed to create remote folder '$newPath': ${e.message}", e)
                }
        }

    override suspend fun saveConfiguration(
        credentials: WebDavCredentials,
        encryptionEnabled: Boolean,
        encryptionPassphrase: String,
        autoSyncEnabled: Boolean,
        syncIntervalMinutes: Int,
        enableSync: Boolean,
        localFolderDisplayName: String,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val currentSecrets = runCatching {
                    securePreferencesStore.dataStore.data.first()
                }
                    .getOrNull()
                val effectivePassword =
                    when (credentials.backendType) {
                        SyncBackendType.WEBDAV ->
                            credentials.password.ifEmpty { currentSecrets?.syncPassword.orEmpty() }
                        SyncBackendType.SMB ->
                            if (credentials.username.isBlank() && credentials.password.isEmpty()) ""
                            else
                                credentials.password.ifEmpty {
                                    currentSecrets?.syncPassword.orEmpty()
                                }
                        SyncBackendType.LOCAL_FOLDER -> ""
                    }
                val effectiveEncryptionEnabled = encryptionEnabled && encryptionFeatureEnabled
                val effectivePassphrase =
                    if (effectiveEncryptionEnabled) {
                        encryptionPassphrase.ifEmpty { currentSecrets?.syncPassphrase.orEmpty() }
                    } else {
                        ""
                    }

                if (effectiveEncryptionEnabled && effectivePassphrase.isBlank()) {
                    throw SyncException(SyncError.PassphraseRequired)
                }

                val effectiveCreds = credentials.copy(password = effectivePassword)
                AppLogger.i(
                    TAG,
                    "Saving sync configuration (${effectiveCreds.backendType}, path=${effectiveCreds.remoteBasePath}, enabled=$enableSync, autoSync=$autoSyncEnabled, intervalMinutes=$syncIntervalMinutes)",
                )
                webDavClient.testConnection(effectiveCreds).getOrThrow()

                securePreferencesStore.dataStore.updateData { prefs ->
                    prefs.copy(
                        syncPassword = effectivePassword,
                        syncPassphrase = effectivePassphrase,
                    )
                }
                activeEngine?.clearCachedKey()

                configStore.update { current ->
                    current.copy(
                        backendType = effectiveCreds.backendType,
                        enabled = enableSync,
                        serverUrl = effectiveCreds.serverUrl,
                        smbShareName = effectiveCreds.smbShareName,
                        smbDomain = effectiveCreds.smbDomain,
                        remoteBasePath = effectiveCreds.remoteBasePath,
                        localFolderUri = effectiveCreds.localFolderUri,
                        localFolderDisplayName =
                            localFolderDisplayName.ifBlank { effectiveCreds.localFolderUri },
                        username = effectiveCreds.username,
                        allowInsecureHttp = effectiveCreds.allowInsecureHttp,
                        encryptionEnabled = effectiveEncryptionEnabled,
                        autoSyncEnabled = autoSyncEnabled,
                        syncIntervalMinutes = syncIntervalMinutes,
                        lastSyncError = null,
                    )
                }

                if (enableSync && autoSyncEnabled && syncIntervalMinutes > 0) {
                    backgroundScheduler.schedulePeriodicSync(syncIntervalMinutes)
                } else {
                    backgroundScheduler.cancelPeriodicSync()
                }

                if (enableSync) {
                    if (observerJob?.isActive != true) {
                        startObservingDatabase()
                    }
                    val savedCfg = configStore.readLatest()
                    _status.value =
                        SyncStatus.Idle(
                            lastSyncTimestamp = savedCfg.lastSyncTimestamp,
                            lastConflictCount = savedCfg.lastConflictCount,
                        )
                } else {
                    _status.value = SyncStatus.Disabled
                }
                AppLogger.i(TAG, "Sync configuration saved successfully")
            }
                .onFailure { e ->
                    val redacted =
                        SyncDiagnostics.redactSecrets(
                            e.message ?: e.toString(),
                            listOf(credentials.password, encryptionPassphrase),
                        )
                    AppLogger.e(TAG, "Failed to save sync configuration: $redacted", e)
                }
        }

    override suspend fun syncNow(): Result<SyncSummary> {
        val cfg = configStore.readLatest()
        if (!cfg.enabled) {
            _status.value = SyncStatus.Disabled
            return Result.success(SyncSummary())
        }

        if (
            (cfg.backendType == SyncBackendType.WEBDAV || cfg.backendType == SyncBackendType.SMB) &&
                !backgroundScheduler.isNetworkAvailable(cfg.backendType)
        ) {
            AppLogger.i(TAG, "Skipping sync (${cfg.backendType}): network unavailable")
            pendingNetworkRetry.set(true)
            if (cfg.autoSyncEnabled) {
                backgroundScheduler.scheduleRetryOnNetworkAvailable(cfg.backendType)
            }
            _status.value = SyncStatus.Offline(lastSyncTimestamp = cfg.lastSyncTimestamp)
            return Result.failure(SyncException(SyncError.NetworkUnavailable))
        }

        return syncMutex.withLock {
            val latestCfg = configStore.readLatest()
            if (!latestCfg.enabled) {
                _status.value = SyncStatus.Disabled
                return@withLock Result.success(SyncSummary())
            }
            val db =
                databaseProvider()
                    ?: return@withLock Result.failure(
                        SyncException(SyncError.Unexpected("Database is not initialized"))
                    )
            val secrets = securePreferencesStore.dataStore.data.first()
            val engine = getOrCreateEngine(db)

            _status.value = SyncStatus.Syncing(SyncPhase.CONNECTING)
            isApplyingRemote.set(true)
            val result =
                try {
                    val effectiveCfg =
                        if (encryptionFeatureEnabled) latestCfg
                        else latestCfg.copy(encryptionEnabled = false)
                    engine.sync(
                        config = effectiveCfg,
                        password = secrets.syncPassword,
                        passphrase = if (encryptionFeatureEnabled) secrets.syncPassphrase else "",
                        onProgress = { phase, completed, total ->
                            _status.value = SyncStatus.Syncing(phase, completed, total)
                        },
                    )
                } finally {
                    isApplyingRemote.set(false)
                }

            result.fold(
                onSuccess = { summary ->
                    pendingNetworkRetry.set(false)
                    backgroundScheduler.cancelPendingRetry()
                    val newConflicts = latestCfg.lastConflictCount + summary.conflictsCreated
                    if (summary.downloadedNotes > 0 || summary.deletedNotes > 0) {
                        runCatching { onAfterSyncApplied?.invoke(db, summary) }
                            .onFailure { e ->
                                AppLogger.w(
                                    TAG,
                                    "onAfterSyncApplied callback failed: ${e.message}",
                                    e,
                                )
                            }
                    }
                    if (summary.corruptFiles.isNotEmpty()) {
                        val corruptError = SyncError.CorruptRemoteFiles(summary.corruptFiles)
                        val combinedDetails =
                            SyncDiagnostics.redactSecrets(
                                summary.corruptFiles.joinToString("\n\n") { file ->
                                    buildString {
                                        append(file.relativePath)
                                        append(": ")
                                        append(file.reason)
                                        if (!file.details.isNullOrBlank()) {
                                            append('\n')
                                            append(file.details)
                                        }
                                    }
                                },
                                listOf(secrets.syncPassword, secrets.syncPassphrase),
                            )
                        AppLogger.e(
                            TAG,
                            "Sync completed with ${summary.corruptFiles.size} corrupt remote file(s) (${SyncDiagnostics.describeTarget(latestCfg)}): ${summary.corruptFiles.joinToString { it.relativePath }} (uploaded=${summary.uploadedNotes}, downloaded=${summary.downloadedNotes}, deleted=${summary.deletedNotes})",
                        )
                        configStore.update {
                            it.copy(
                                lastSyncTimestamp = summary.syncedAt,
                                lastSyncError = corruptError.toString(),
                                lastConflictCount = newConflicts,
                            )
                        }
                        _status.value =
                            SyncStatus.Error(
                                error = corruptError,
                                lastSyncTimestamp = summary.syncedAt,
                                details = combinedDetails,
                            )
                        Result.failure(
                            SyncException(
                                error = corruptError,
                                message =
                                    "${summary.corruptFiles.size} corrupt remote file(s): ${summary.corruptFiles.joinToString { it.relativePath }}",
                            )
                        )
                    } else {
                        AppLogger.i(
                            TAG,
                            "Sync completed successfully (${SyncDiagnostics.describeTarget(latestCfg)}): uploaded=${summary.uploadedNotes}, downloaded=${summary.downloadedNotes}, deleted=${summary.deletedNotes}, conflicts=${summary.conflictsCreated}, attachmentsUp=${summary.uploadedAttachments}, attachmentsDown=${summary.downloadedAttachments}, labelsUpdated=${summary.labelsUpdated}",
                        )
                        configStore.update {
                            it.copy(
                                lastSyncTimestamp = summary.syncedAt,
                                lastSyncError = null,
                                lastConflictCount = newConflicts,
                            )
                        }
                        _status.value =
                            SyncStatus.Idle(
                                lastSyncTimestamp = summary.syncedAt,
                                lastConflictCount = newConflicts,
                            )
                        Result.success(summary)
                    }
                },
                onFailure = { throwable ->
                    val syncError =
                        (throwable as? SyncException)?.error
                            ?: SyncError.Unexpected(throwable.message ?: "Sync failed")
                    val redactedDetails =
                        SyncDiagnostics.formatThrowableDetails(
                            throwable,
                            listOf(secrets.syncPassword, secrets.syncPassphrase),
                        )
                    AppLogger.e(
                        TAG,
                        "Sync failed (${SyncDiagnostics.describeTarget(latestCfg)}) with error: $syncError",
                        throwable,
                    )
                    if (syncError is SyncError.NetworkUnavailable) {
                        pendingNetworkRetry.set(true)
                        if (latestCfg.autoSyncEnabled) {
                            backgroundScheduler.scheduleRetryOnNetworkAvailable(
                                latestCfg.backendType
                            )
                        }
                        _status.value =
                            SyncStatus.Offline(lastSyncTimestamp = latestCfg.lastSyncTimestamp)
                    } else {
                        pendingNetworkRetry.set(false)
                        backgroundScheduler.cancelPendingRetry()
                        configStore.update { it.copy(lastSyncError = syncError.toString()) }
                        _status.value =
                            SyncStatus.Error(
                                error = syncError,
                                lastSyncTimestamp = latestCfg.lastSyncTimestamp,
                                details = redactedDetails,
                            )
                    }
                    Result.failure(throwable)
                },
            )
        }
    }

    override fun onAppForegrounded() {
        val cfg = configStore.config.value
        if (!cfg.enabled || !cfg.autoSyncEnabled) return
        scope.launch { syncNow() }
    }

    override suspend fun setEnabled(enabled: Boolean) {
        configStore.update { it.copy(enabled = enabled) }
        val cfg = configStore.config.value
        if (enabled && cfg.autoSyncEnabled && cfg.syncIntervalMinutes > 0) {
            backgroundScheduler.schedulePeriodicSync(cfg.syncIntervalMinutes)
            if (observerJob?.isActive != true) {
                startObservingDatabase()
            }
            _status.value = SyncStatus.Idle(cfg.lastSyncTimestamp, cfg.lastConflictCount)
        } else if (enabled) {
            if (observerJob?.isActive != true) {
                startObservingDatabase()
            }
            _status.value = SyncStatus.Idle(cfg.lastSyncTimestamp, cfg.lastConflictCount)
        } else {
            pendingNetworkRetry.set(false)
            debounceJob?.cancel()
            reconnectJob?.cancel()
            backgroundScheduler.cancelPeriodicSync()
            backgroundScheduler.cancelPendingRetry()
            _status.value = SyncStatus.Disabled
        }
    }

    override suspend fun setAutoSync(autoSyncEnabled: Boolean, intervalMinutes: Int) {
        configStore.update {
            it.copy(
                autoSyncEnabled = autoSyncEnabled,
                syncIntervalMinutes = intervalMinutes,
            )
        }
        val cfg = configStore.config.value
        if (cfg.enabled && cfg.autoSyncEnabled && cfg.syncIntervalMinutes > 0) {
            backgroundScheduler.schedulePeriodicSync(cfg.syncIntervalMinutes)
        } else {
            backgroundScheduler.cancelPeriodicSync()
        }
        if (!cfg.autoSyncEnabled) {
            reconnectJob?.cancel()
            backgroundScheduler.cancelPendingRetry()
        }
    }

    override suspend fun disconnect() {
        syncMutex.withLock {
            AppLogger.i(TAG, "Disconnecting sync")
            pendingNetworkRetry.set(false)
            debounceJob?.cancel()
            reconnectJob?.cancel()
            backgroundScheduler.cancelPeriodicSync()
            backgroundScheduler.cancelPendingRetry()
            activeEngine?.clearCachedKey()
            securePreferencesStore.dataStore.updateData { prefs ->
                prefs.copy(syncPassword = "", syncPassphrase = "")
            }
            configStore.update { current ->
                current.copy(
                    enabled = false,
                    lastSyncTimestamp = null,
                    lastSyncError = null,
                    lastConflictCount = 0,
                )
            }
            // Clear sync tracking metadata so reconnecting to a new or existing folder reconciles
            // cleanly
            // without touching any local BaseNote or Label rows!
            databaseProvider()?.getSyncDao()?.let { syncDao ->
                syncDao.clearAllNoteStates()
                syncDao.clearAllLabelStates()
                syncDao.clearAllMetadata()
            }
            _status.value = SyncStatus.Disabled
        }
    }

    override suspend fun dismissConflictNotice() {
        configStore.update { it.copy(lastConflictCount = 0) }
        val current = _status.value
        if (current is SyncStatus.Idle) {
            _status.value = current.copy(lastConflictCount = 0)
        }
    }

    override suspend fun deleteCorruptedRemoteFiles(relativePaths: List<String>): Result<Int> =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                runCatching {
                    val sanitizedPaths =
                        relativePaths
                            .map { it.trim().replace('\\', '/').trimStart('/') }
                            .filter { path ->
                                path.isNotEmpty() &&
                                    !path.contains("..") &&
                                    (path == SyncEngine.MANIFEST_PATH ||
                                        path == SyncEngine.LABELS_PATH ||
                                        (path.startsWith("${SyncEngine.NOTES_DIR}/") &&
                                            path.endsWith(".json")))
                            }
                            .distinct()
                    if (sanitizedPaths.isEmpty()) return@runCatching 0

                    val latestCfg = configStore.readLatest()
                    val secrets = securePreferencesStore.dataStore.data.first()
                    val credentials =
                        WebDavCredentials(
                            serverUrl = latestCfg.serverUrl,
                            remoteBasePath = latestCfg.remoteBasePath,
                            username = latestCfg.username,
                            password = secrets.syncPassword,
                            allowInsecureHttp = latestCfg.allowInsecureHttp,
                            backendType = latestCfg.backendType,
                            localFolderUri = latestCfg.localFolderUri,
                            smbShareName = latestCfg.smbShareName,
                            smbDomain = latestCfg.smbDomain,
                        )
                    val syncDao = databaseProvider()?.getSyncDao()
                    AppLogger.i(
                        TAG,
                        "Deleting ${sanitizedPaths.size} corrupted remote file(s) from ${SyncDiagnostics.describeTarget(latestCfg)}: ${sanitizedPaths.joinToString()}",
                    )

                    var deletedCount = 0
                    for (path in sanitizedPaths) {
                        webDavClient.delete(credentials, path).getOrThrow()
                        deletedCount++
                        AppLogger.i(TAG, "Deleted corrupted remote file '$path'")

                        if (syncDao != null) {
                            when {
                                path.startsWith("${SyncEngine.NOTES_DIR}/") &&
                                    path.endsWith(".json") -> {
                                    val syncId =
                                        path
                                            .removePrefix("${SyncEngine.NOTES_DIR}/")
                                            .removeSuffix(".json")
                                    val existingState = syncDao.getNoteStateBySyncId(syncId)
                                    if (existingState != null && !existingState.isDeleted) {
                                        syncDao.upsertNoteState(
                                            existingState.copy(
                                                lastSyncedHash = "",
                                                lastSyncedEtag = null,
                                            )
                                        )
                                    }
                                }
                                path == SyncEngine.LABELS_PATH -> {
                                    syncDao.deleteMetadata(SyncMetadata.KEY_LABELS_ETAG)
                                    syncDao.deleteMetadata(SyncMetadata.KEY_LABELS_HASH)
                                }
                            }
                        }
                    }

                    configStore.update { it.copy(lastSyncError = null) }
                    val updatedCfg = configStore.readLatest()
                    _status.value =
                        if (updatedCfg.enabled) {
                            SyncStatus.Idle(
                                lastSyncTimestamp = updatedCfg.lastSyncTimestamp,
                                lastConflictCount = updatedCfg.lastConflictCount,
                            )
                        } else {
                            SyncStatus.Disabled
                        }
                    deletedCount
                }
                    .onFailure { e ->
                        AppLogger.e(TAG, "Failed to delete corrupted remote files: ${e.message}", e)
                    }
            }
        }

    private fun getOrCreateEngine(db: NotallyDatabase): SyncEngine {
        val existing = activeEngine
        if (existing != null && activeEngineDb === db) {
            return existing
        }
        return syncEngineFactory(db).also {
            activeEngine = it
            activeEngineDb = db
        }
    }

    companion object {
        private const val TAG = "SyncCoordinator"
        const val DEFAULT_DEBOUNCE_MILLIS = 5_000L
        const val DEFAULT_RECONNECT_DELAY_MILLIS = 1_500L
    }
}
