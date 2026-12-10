package com.philkes.notallyx.feature.sync

interface SyncBackgroundScheduler {
    fun schedulePeriodicSync(intervalMinutes: Int)

    fun cancelPeriodicSync()

    fun isNetworkAvailable(): Boolean
}

class NoOpSyncBackgroundScheduler(private val online: Boolean = true) : SyncBackgroundScheduler {
    override fun schedulePeriodicSync(intervalMinutes: Int) {}

    override fun cancelPeriodicSync() {}

    override fun isNetworkAvailable(): Boolean = online
}
