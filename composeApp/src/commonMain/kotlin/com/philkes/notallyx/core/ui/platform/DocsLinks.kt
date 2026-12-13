package com.philkes.notallyx.core.ui.platform

/**
 * Platform-specific optional base URL override for local documentation preview (e.g. VitePress dev
 * server at `http://localhost:5173`). Returns `null` in standard production runs.
 */
expect fun platformDocsBaseUrlOverride(): String?

/**
 * Centralized registry for all NotallyX documentation URLs shared across Android and Desktop.
 *
 * - Production base URL: [PRODUCTION_BASE_URL] (`https://crustack.github.io/NotallyX`)
 * - Local development base URL: [LOCAL_DEV_BASE_URL] (`http://localhost:5173`)
 */
object DocsLinks {
    const val PRODUCTION_BASE_URL: String = "https://crustack.github.io/NotallyX"
    const val LOCAL_DEV_BASE_URL: String = "http://localhost:5173"

    val baseUrl: String
        get() {
            val override = platformDocsBaseUrlOverride()?.trim()?.trimEnd('/')
            return if (!override.isNullOrEmpty()) override else PRODUCTION_BASE_URL
        }

    fun url(path: String, base: String = baseUrl): String {
        val cleanBase = base.trim().trimEnd('/')
        val cleanPath = path.trim().trimStart('/')
        return if (cleanPath.isEmpty()) cleanBase else "$cleanBase/$cleanPath"
    }

    val home: String
        get() = url("")

    val installation: String
        get() = url("/quickstart/installation")

    val quickStart: String
        get() = url("/quickstart/quick-start")

    val importOtherApps: String
        get() = url("/quickstart/import-other-apps")

    val richText: String
        get() = url("/features/rich-text")

    val taskLists: String
        get() = url("/features/task-lists")

    val labels: String
        get() = url("/features/labels")

    val reminders: String
        get() = url("/features/reminders")

    val editActions: String
        get() = url("/features/edit-actions")

    val sync: String
        get() = url("/sync-backups/sync")

    val backups: String
        get() = url("/sync-backups/backups")

    val backupsWebdav: String
        get() = url("/sync-backups/backups#using-cloud-storage-webdav")

    val settings: String
        get() = url("/settings/settings")

    val securityPrivacy: String
        get() = url("/settings/security-privacy")

    val faq: String
        get() = url("/settings/about/faq")

    val contributing: String
        get() = url("/settings/about/contributing")

    val kmpDesktop: String
        get() = url("/settings/about/kmp-desktop")

    /**
     * All relative documentation page paths (without anchor fragments) for route-integrity testing.
     */
    val allPagePaths: List<String> =
        listOf(
            "/quickstart/installation",
            "/quickstart/quick-start",
            "/quickstart/import-other-apps",
            "/features/rich-text",
            "/features/task-lists",
            "/features/labels",
            "/features/reminders",
            "/features/edit-actions",
            "/sync-backups/sync",
            "/sync-backups/backups",
            "/settings/settings",
            "/settings/security-privacy",
            "/settings/about/faq",
            "/settings/about/contributing",
            "/settings/about/kmp-desktop",
        )
}
