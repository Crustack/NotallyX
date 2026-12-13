package com.philkes.notallyx.feature.sync.webdav

import com.philkes.notallyx.feature.sync.SyncError
import com.philkes.notallyx.feature.sync.SyncException

data class SmbTarget(
    val host: String,
    val port: Int,
    val shareName: String,
    val baseSegments: List<String>,
    val username: String,
    val password: String,
    val domain: String,
)

data class ParsedSmbShorthand(
    val hostAndPort: String,
    val shareName: String,
    val remoteBasePath: String,
)

object SmbTargetParser {
    const val DEFAULT_SMB_PORT = 445

    /**
     * If [rawInput] is a UNC path (e.g. `\\fritz.box\FRITZ.NAS\NotallyX` or
     * `//192.168.178.1/FRITZ.NAS/NotallyX`) or an `smb://` URI (e.g.
     * `smb://fritz.box:4445/FRITZ.NAS/NotallyX`), splits it into host[:port], share name, and
     * normalized folder path. Returns `null` for plain hostnames or incomplete inputs.
     */
    fun trySplitUncOrSmbUrl(rawInput: String): ParsedSmbShorthand? {
        val trimmed = rawInput.trim()
        val withoutScheme =
            when {
                trimmed.startsWith("smb://", ignoreCase = true) -> trimmed.substring(6)
                trimmed.startsWith("\\\\") -> trimmed.substring(2)
                trimmed.startsWith("//") -> trimmed.substring(2)
                else -> return null
            }

        val normalized = withoutScheme.replace('\\', '/')
        val firstSlash = normalized.indexOf('/')
        if (firstSlash <= 0) return null

        val authority = normalized.substring(0, firstSlash).trim()
        val pathPart = normalized.substring(firstSlash + 1)
        val rawSegments = pathPart.split('/').filter { it.isNotEmpty() && it != "." }
        if (rawSegments.isEmpty() || rawSegments.any { it == ".." }) return null

        val shareName = rawSegments.first().trim()
        if (authority.isBlank() || shareName.isBlank()) return null

        val subSegments = rawSegments.drop(1)
        val remoteBasePath = if (subSegments.isEmpty()) "" else "/" + subSegments.joinToString("/")

        return ParsedSmbShorthand(
            hostAndPort = authority,
            shareName = shareName,
            remoteBasePath = remoteBasePath,
        )
    }

    fun parse(credentials: WebDavCredentials): SmbTarget {
        val rawServer = credentials.serverUrl.trim()
        if (rawServer.isBlank()) {
            throw SyncException(SyncError.InvalidUrl, "SMB server host is required")
        }

        val schemeIndex = rawServer.indexOf("://")
        if (schemeIndex >= 0) {
            val scheme = rawServer.substring(0, schemeIndex)
            if (!scheme.equals("smb", ignoreCase = true)) {
                throw SyncException(SyncError.InvalidUrl, "Unsupported SMB URL scheme: $scheme")
            }
        }

        val explicitShare = credentials.smbShareName.trim().trim('/', '\\')
        var authority: String
        var inferredShare = ""
        var inferredSubSegments: List<String> = emptyList()

        val hasUncOrSmbPrefix =
            rawServer.startsWith("smb://", ignoreCase = true) ||
                rawServer.startsWith("\\\\") ||
                rawServer.startsWith("//")

        if (hasUncOrSmbPrefix) {
            val withoutPrefix =
                when {
                    rawServer.startsWith("smb://", ignoreCase = true) -> rawServer.substring(6)
                    else -> rawServer.substring(2)
                }
            val normalized = withoutPrefix.replace('\\', '/')
            val firstSlash = normalized.indexOf('/')
            if (firstSlash < 0) {
                authority = normalized.trim()
            } else {
                authority = normalized.substring(0, firstSlash).trim()
                val rawRest = normalized.substring(firstSlash + 1)
                val pathSegments = parsePathSegmentsStrict(rawRest)
                if (pathSegments.isNotEmpty()) {
                    inferredShare = pathSegments.first()
                    inferredSubSegments = pathSegments.drop(1)
                }
            }
        } else {
            val trimmedHost = rawServer.trimEnd('/', '\\')
            if (trimmedHost.contains('/') || trimmedHost.contains('\\')) {
                throw SyncException(
                    SyncError.InvalidUrl,
                    "Enter only host[:port] or a full UNC/smb:// path",
                )
            }
            authority = trimmedHost
        }

        val (host, port) = parseAuthority(authority)

        val resolvedShare = explicitShare.ifBlank { inferredShare }
        if (
            resolvedShare.isBlank() ||
                resolvedShare == "." ||
                resolvedShare == ".." ||
                resolvedShare.contains('/') ||
                resolvedShare.contains('\\')
        ) {
            throw SyncException(SyncError.InvalidUrl, "SMB share name is required")
        }

        val explicitPathSegments = parsePathSegmentsStrict(credentials.remoteBasePath)
        val baseSegments =
            if (explicitShare.isBlank() && inferredSubSegments.isNotEmpty()) {
                inferredSubSegments
            } else {
                explicitPathSegments
            }

        return SmbTarget(
            host = host,
            port = port,
            shareName = resolvedShare,
            baseSegments = baseSegments,
            username = credentials.username.trim(),
            password = credentials.password,
            domain = credentials.smbDomain.trim(),
        )
    }

    internal fun parsePathSegmentsStrict(rawPath: String): List<String> {
        val parts = rawPath.trim().replace('\\', '/').split('/')
        val result = mutableListOf<String>()
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.isEmpty() || trimmed == ".") continue
            if (trimmed == "..") {
                throw SyncException(SyncError.InvalidUrl, "Path traversal is not allowed")
            }
            result.add(trimmed)
        }
        return result
    }

    private fun parseAuthority(rawAuthority: String): Pair<String, Int> {
        val cleaned = rawAuthority.trim()
        if (cleaned.isBlank() || cleaned.any { it.isWhitespace() }) {
            throw SyncException(SyncError.InvalidUrl, "SMB server host is invalid")
        }
        // Reject embedded userinfo@ for security and clarity
        if (cleaned.contains('@')) {
            throw SyncException(
                SyncError.InvalidUrl,
                "Enter credentials in Username/Password fields instead of the host",
            )
        }

        if (cleaned.startsWith('[')) {
            val closeBracket = cleaned.indexOf(']')
            if (closeBracket <= 1) {
                throw SyncException(SyncError.InvalidUrl, "Invalid IPv6 host format")
            }
            val ipv6Host = cleaned.substring(1, closeBracket).trim()
            if (ipv6Host.isBlank()) {
                throw SyncException(SyncError.InvalidUrl, "Invalid IPv6 host format")
            }
            val remainder = cleaned.substring(closeBracket + 1)
            if (remainder.isEmpty()) {
                return ipv6Host to DEFAULT_SMB_PORT
            }
            if (!remainder.startsWith(':')) {
                throw SyncException(SyncError.InvalidUrl, "Invalid IPv6 port format")
            }
            val port = parsePort(remainder.substring(1))
            return ipv6Host to port
        }

        val firstColon = cleaned.indexOf(':')
        val lastColon = cleaned.lastIndexOf(':')
        if (firstColon < 0) {
            return cleaned to DEFAULT_SMB_PORT
        }
        if (firstColon != lastColon) {
            // Unbracketed IPv6 literal without port
            return cleaned to DEFAULT_SMB_PORT
        }

        val host = cleaned.substring(0, firstColon).trim()
        if (host.isBlank()) {
            throw SyncException(SyncError.InvalidUrl, "SMB server host is required")
        }
        val port = parsePort(cleaned.substring(firstColon + 1))
        return host to port
    }

    private fun parsePort(rawPort: String): Int {
        val port =
            rawPort.toIntOrNull()
                ?: throw SyncException(SyncError.InvalidUrl, "Invalid SMB port: $rawPort")
        if (port !in 1..65535) {
            throw SyncException(SyncError.InvalidUrl, "SMB port out of range: $port")
        }
        return port
    }
}
