package com.philkes.notallyx.feature.sync.webdav

import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

/**
 * Namespace-agnostic WebDAV `207 Multi-Status` XML parser built on Jsoup's XML parser. Handles
 * `D:`, `d:`, `dav:`, and default `DAV:` namespace prefixes from Nextcloud, ownCloud, SabreDAV,
 * Apache `mod_dav`, Synology, Nginx, and `wsgidav`.
 */
object WebDavXmlParser {

    fun parsePropfind(xml: String, requestUrlPath: String): List<RemoteResource> {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        val normalizedRequestPath = normalizePath(requestUrlPath)
        val responses = doc.allElements.filter { it.localTagName() == "response" }
        val results = mutableListOf<RemoteResource>()

        for (response in responses) {
            val hrefText =
                response.children().firstOrNull { it.localTagName() == "href" }?.text()?.trim()
                    ?: continue
            val hrefPath = extractPathFromHref(hrefText)
            val normalizedHref = normalizePath(hrefPath)
            if (normalizedHref == normalizedRequestPath) {
                continue
            }
            val name = normalizedHref.substringAfterLast('/')
            if (name.isEmpty()) continue

            val okPropStat =
                response
                    .children()
                    .filter { it.localTagName() == "propstat" }
                    .firstOrNull { propstat ->
                        val status =
                            propstat
                                .children()
                                .firstOrNull { it.localTagName() == "status" }
                                ?.text()
                                .orEmpty()
                        status.contains(" 200") || status.isBlank()
                    } ?: response.children().firstOrNull { it.localTagName() == "propstat" }

            val prop = okPropStat?.children()?.firstOrNull { it.localTagName() == "prop" }
            val etag =
                prop
                    ?.allElements
                    ?.firstOrNull { it.localTagName() == "getetag" }
                    ?.text()
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            val lastModRaw =
                prop
                    ?.allElements
                    ?.firstOrNull { it.localTagName() == "getlastmodified" }
                    ?.text()
                    ?.trim()
            val lastModified = lastModRaw?.let(::parseHttpDate)
            val isCollection =
                prop?.allElements?.any { it.localTagName() == "collection" } == true ||
                    hrefPath.endsWith("/")

            results.add(
                RemoteResource(
                    name = name,
                    etag = etag,
                    lastModified = lastModified,
                    isCollection = isCollection,
                )
            )
        }
        return results
    }

    fun normalizeEtag(etag: String?): String? {
        if (etag.isNullOrBlank()) return null
        return etag.trim().removePrefix("W/").removePrefix("w/").trim().trim('"')
    }

    private fun Element.localTagName(): String {
        val raw = tagName().lowercase()
        val colonIdx = raw.indexOf(':')
        return if (colonIdx >= 0) raw.substring(colonIdx + 1) else raw
    }

    private fun extractPathFromHref(href: String): String {
        val withoutScheme =
            if (
                href.startsWith("http://", ignoreCase = true) ||
                    href.startsWith("https://", ignoreCase = true)
            ) {
                val schemeEnd = href.indexOf("://") + 3
                val pathStart = href.indexOf('/', schemeEnd)
                if (pathStart >= 0) href.substring(pathStart) else "/"
            } else {
                href
            }
        return runCatching { URLDecoder.decode(withoutScheme, "UTF-8") }.getOrDefault(withoutScheme)
    }

    private fun normalizePath(path: String): String {
        val collapsed = path.replace(Regex("/+"), "/").trimEnd('/')
        return if (collapsed.isEmpty()) "/" else collapsed
    }

    private fun parseHttpDate(value: String): Long? {
        return runCatching {
            val fmt =
                SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("GMT")
                }
            fmt.parse(value)?.time
        }
            .getOrNull()
    }
}
