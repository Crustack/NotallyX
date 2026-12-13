package com.philkes.notallyx.desktop

import com.philkes.notallyx.core.platform.AppInfo
import java.util.Properties

class DesktopAppInfo(
    override val versionCode: Int =
        loadVersionProperties().getProperty("versionCode")?.toIntOrNull() ?: 1,
    override val versionName: String =
        loadVersionProperties().getProperty("versionName") ?: "1.0.0",
    val appName: String = loadVersionProperties().getProperty("appName") ?: DEFAULT_APP_NAME,
    val appDataDirName: String =
        loadVersionProperties().getProperty("appDataDirName") ?: DEFAULT_APP_NAME,
    val isBeta: Boolean =
        loadVersionProperties().getProperty("isBeta")?.toBooleanStrictOrNull() ?: false,
    override val model: String = System.getProperty("os.arch") ?: "JVM",
    override val device: String = System.getProperty("os.name") ?: "Desktop",
    override val brand: String = System.getProperty("java.vendor") ?: "Unknown",
    override val manufacturer: String = System.getProperty("java.vm.vendor") ?: "Unknown",
    override val osVersion: String =
        "${System.getProperty("os.name")} ${System.getProperty("os.version")} (Java ${System.getProperty("java.version")})",
) : AppInfo {
    val hostSummary: String
        get() = "$osVersion [$model]"

    companion object {
        const val DEFAULT_APP_NAME = "NotallyX"

        fun defaultAppDataDirName(): String =
            loadVersionProperties().getProperty("appDataDirName") ?: DEFAULT_APP_NAME

        internal fun loadVersionProperties(): Properties {
            val props = Properties()
            runCatching {
                DesktopAppInfo::class
                    .java
                    .classLoader
                    ?.getResourceAsStream("notallyx_version.properties")
                    ?.use { props.load(it) }
            }
            return props
        }
    }
}
