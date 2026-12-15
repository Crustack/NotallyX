package com.philkes.notallyx.feature.sync

interface SyncBackgroundScheduler {
    fun schedulePeriodicSync(intervalMinutes: Int)

    fun cancelPeriodicSync()

    /**
     * Schedules a one-shot background retry once network connectivity is available again (e.g.
     * after an offline edit or an unreachable LAN SMB host while on cellular).
     */
    fun scheduleRetryOnNetworkAvailable(backendType: SyncBackendType) {}

    /** Cancels any pending one-shot reconnect retry job once sync succeeds or is disabled. */
    fun cancelPendingRetry() {}

    /**
     * Starts observing live network connectivity changes (such as Wi-Fi reconnecting or switching
     * from cellular to Wi-Fi) and invokes [onNetworkAvailable] when a usable network connects.
     */
    fun startObservingNetwork(onNetworkAvailable: () -> Unit) {}

    fun stopObservingNetwork() {}

    fun isNetworkAvailable(): Boolean

    fun isNetworkAvailable(backendType: SyncBackendType): Boolean = isNetworkAvailable()
}

class NoOpSyncBackgroundScheduler(private val online: Boolean = true) : SyncBackgroundScheduler {
    override fun schedulePeriodicSync(intervalMinutes: Int) {}

    override fun cancelPeriodicSync() {}

    override fun isNetworkAvailable(): Boolean = online
}
