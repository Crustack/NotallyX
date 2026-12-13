package com.philkes.notallyx.desktop

import com.philkes.notallyx.core.platform.DesktopPathProvider
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class DesktopAppInfoTest {

    @Test
    fun `default DesktopAppInfo loads generated release metadata`() {
        val info = DesktopAppInfo()

        assertThat(info.versionName).isNotBlank()
        assertThat(info.versionCode).isGreaterThan(0)
        assertThat(info.appName).isEqualTo("NotallyX")
        assertThat(info.appDataDirName).isEqualTo("NotallyX")
        assertThat(info.isBeta).isFalse()
    }

    @Test
    fun `beta DesktopPathProvider resolves separate data directory from release`() {
        val releaseDir = DesktopPathProvider.resolveStandardOsAppDataDirectory("NotallyX")
        val betaDir = DesktopPathProvider.resolveStandardOsAppDataDirectory("NotallyX-BETA")

        assertThat(betaDir).isNotEqualTo(releaseDir)
        assertThat(betaDir.name).isEqualTo("NotallyX-BETA")
        assertThat(releaseDir.name).isEqualTo("NotallyX")
    }
}
