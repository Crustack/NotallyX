package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.feature.sync.webdav.SmbTargetParser
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.Test

class SmbTargetParserTest {

    private fun smbCreds(
        serverUrl: String,
        smbShareName: String = "",
        remoteBasePath: String = "/NotallyX",
        username: String = "alice",
        password: String = "secret",
        smbDomain: String = "",
    ) =
        WebDavCredentials(
            serverUrl = serverUrl,
            remoteBasePath = remoteBasePath,
            username = username,
            password = password,
            backendType = SyncBackendType.SMB,
            smbShareName = smbShareName,
            smbDomain = smbDomain,
        )

    @Test
    fun `parses plain hostname with default SMB port 445`() {
        val target =
            SmbTargetParser.parse(
                smbCreds(
                    serverUrl = "fritz.box",
                    smbShareName = "FRITZ.NAS",
                    remoteBasePath = "/NotallyX",
                )
            )

        assertThat(target.host).isEqualTo("fritz.box")
        assertThat(target.port).isEqualTo(445)
        assertThat(target.shareName).isEqualTo("FRITZ.NAS")
        assertThat(target.baseSegments).containsExactly("NotallyX")
        assertThat(target.username).isEqualTo("alice")
        assertThat(target.password).isEqualTo("secret")
        assertThat(target.domain).isEmpty()
    }

    @Test
    fun `parses custom port and normalizes backslashes in folder path`() {
        val target =
            SmbTargetParser.parse(
                smbCreds(
                    serverUrl = "192.168.178.1:4445",
                    smbShareName = "/FRITZ.NAS\\",
                    remoteBasePath = "\\USB-Stick\\NotallyX\\",
                    smbDomain = "WORKGROUP",
                )
            )

        assertThat(target.host).isEqualTo("192.168.178.1")
        assertThat(target.port).isEqualTo(4445)
        assertThat(target.shareName).isEqualTo("FRITZ.NAS")
        assertThat(target.baseSegments).containsExactly("USB-Stick", "NotallyX")
        assertThat(target.domain).isEqualTo("WORKGROUP")
    }

    @Test
    fun `parses bracketed IPv6 with default and custom port`() {
        val defaultPort =
            SmbTargetParser.parse(smbCreds(serverUrl = "[fd00::1]", smbShareName = "Notes"))
        assertThat(defaultPort.host).isEqualTo("fd00::1")
        assertThat(defaultPort.port).isEqualTo(445)

        val customPort =
            SmbTargetParser.parse(smbCreds(serverUrl = "[fd00::1]:1445", smbShareName = "Notes"))
        assertThat(customPort.host).isEqualTo("fd00::1")
        assertThat(customPort.port).isEqualTo(1445)

        val unbracketed =
            SmbTargetParser.parse(smbCreds(serverUrl = "fd00::1", smbShareName = "Notes"))
        assertThat(unbracketed.host).isEqualTo("fd00::1")
        assertThat(unbracketed.port).isEqualTo(445)
    }

    @Test
    fun `splits Windows UNC path and smb URI shorthand`() {
        val unc = SmbTargetParser.trySplitUncOrSmbUrl("\\\\fritz.box\\FRITZ.NAS\\USB\\NotallyX")
        assertThat(unc).isNotNull
        assertThat(unc!!.hostAndPort).isEqualTo("fritz.box")
        assertThat(unc.shareName).isEqualTo("FRITZ.NAS")
        assertThat(unc.remoteBasePath).isEqualTo("/USB/NotallyX")

        val smbUri =
            SmbTargetParser.trySplitUncOrSmbUrl("smb://192.168.178.1:4445/FRITZ.NAS/NotallyX")
        assertThat(smbUri).isNotNull
        assertThat(smbUri!!.hostAndPort).isEqualTo("192.168.178.1:4445")
        assertThat(smbUri.shareName).isEqualTo("FRITZ.NAS")
        assertThat(smbUri.remoteBasePath).isEqualTo("/NotallyX")

        val rootShare = SmbTargetParser.trySplitUncOrSmbUrl("smb://fritz.box/FRITZ.NAS")
        assertThat(rootShare).isNotNull
        assertThat(rootShare!!.shareName).isEqualTo("FRITZ.NAS")
        assertThat(rootShare.remoteBasePath).isEmpty()

        assertThat(SmbTargetParser.trySplitUncOrSmbUrl("fritz.box")).isNull()
    }

    @Test
    fun `parses UNC path directly when explicit share name is blank`() {
        val target =
            SmbTargetParser.parse(
                smbCreds(
                    serverUrl = "\\\\fritz.box\\FRITZ.NAS\\USB\\NotallyX",
                    smbShareName = "",
                    remoteBasePath = "/NotallyX",
                )
            )

        assertThat(target.host).isEqualTo("fritz.box")
        assertThat(target.port).isEqualTo(445)
        assertThat(target.shareName).isEqualTo("FRITZ.NAS")
        assertThat(target.baseSegments).containsExactly("USB", "NotallyX")
    }

    @Test
    fun `explicit share name takes precedence over UNC share`() {
        val target =
            SmbTargetParser.parse(
                smbCreds(
                    serverUrl = "smb://fritz.box/OLD.SHARE/Other",
                    smbShareName = "FRITZ.NAS",
                    remoteBasePath = "/NotallyX",
                )
            )

        assertThat(target.host).isEqualTo("fritz.box")
        assertThat(target.shareName).isEqualTo("FRITZ.NAS")
        assertThat(target.baseSegments).containsExactly("NotallyX")
    }

    @Test
    fun `rejects invalid ports missing host missing share http scheme and path traversal`() {
        assertThatThrownBy {
                SmbTargetParser.parse(smbCreds(serverUrl = "", smbShareName = "FRITZ.NAS"))
            }
            .isInstanceOf(SyncException::class.java)
            .extracting("error")
            .isEqualTo(SyncError.InvalidUrl)

        assertThatThrownBy {
                SmbTargetParser.parse(smbCreds(serverUrl = "fritz.box", smbShareName = ""))
            }
            .isInstanceOf(SyncException::class.java)
            .extracting("error")
            .isEqualTo(SyncError.InvalidUrl)

        assertThatThrownBy {
                SmbTargetParser.parse(smbCreds(serverUrl = "fritz.box:0", smbShareName = "Share"))
            }
            .isInstanceOf(SyncException::class.java)
            .extracting("error")
            .isEqualTo(SyncError.InvalidUrl)

        assertThatThrownBy {
                SmbTargetParser.parse(
                    smbCreds(serverUrl = "fritz.box:70000", smbShareName = "Share")
                )
            }
            .isInstanceOf(SyncException::class.java)
            .extracting("error")
            .isEqualTo(SyncError.InvalidUrl)

        assertThatThrownBy {
                SmbTargetParser.parse(
                    smbCreds(serverUrl = "https://fritz.box", smbShareName = "Share")
                )
            }
            .isInstanceOf(SyncException::class.java)
            .extracting("error")
            .isEqualTo(SyncError.InvalidUrl)

        assertThatThrownBy {
                SmbTargetParser.parse(
                    smbCreds(
                        serverUrl = "fritz.box",
                        smbShareName = "FRITZ.NAS",
                        remoteBasePath = "/NotallyX/../secret",
                    )
                )
            }
            .isInstanceOf(SyncException::class.java)
            .extracting("error")
            .isEqualTo(SyncError.InvalidUrl)
    }
}
