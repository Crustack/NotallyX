package com.philkes.notallyx.core.ui.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocsLinksTest {

    @Test
    fun url_normalizesLeadingAndTrailingSlashes() {
        assertEquals(
            "https://crustack.github.io/NotallyX/sync-backups/sync",
            DocsLinks.url("/sync-backups/sync", "https://crustack.github.io/NotallyX/"),
        )
        assertEquals(
            "http://localhost:5173/features/labels",
            DocsLinks.url("features/labels", "http://localhost:5173/"),
        )
        assertEquals(
            "https://crustack.github.io/NotallyX",
            DocsLinks.url("", "https://crustack.github.io/NotallyX/"),
        )
    }

    @Test
    fun allNamedLinks_matchContractedVitePressPaths() {
        val base = DocsLinks.PRODUCTION_BASE_URL
        assertEquals(base, DocsLinks.url("", base))
        assertEquals("$base/quickstart/installation", DocsLinks.installation)
        assertEquals("$base/quickstart/quick-start", DocsLinks.quickStart)
        assertEquals("$base/quickstart/import-other-apps", DocsLinks.importOtherApps)
        assertEquals("$base/features/rich-text", DocsLinks.richText)
        assertEquals("$base/features/task-lists", DocsLinks.taskLists)
        assertEquals("$base/features/labels", DocsLinks.labels)
        assertEquals("$base/features/reminders", DocsLinks.reminders)
        assertEquals("$base/features/edit-actions", DocsLinks.editActions)
        assertEquals("$base/sync-backups/sync", DocsLinks.sync)
        assertEquals("$base/sync-backups/backups", DocsLinks.backups)
        assertEquals(
            "$base/sync-backups/backups#using-cloud-storage-webdav",
            DocsLinks.backupsWebdav,
        )
        assertEquals("$base/settings/settings", DocsLinks.settings)
        assertEquals("$base/settings/security-privacy", DocsLinks.securityPrivacy)
        assertEquals("$base/settings/about/faq", DocsLinks.faq)
        assertEquals("$base/settings/about/contributing", DocsLinks.contributing)
        assertEquals("$base/settings/about/kmp-desktop", DocsLinks.kmpDesktop)
    }

    @Test
    fun allPagePaths_containsEveryCoreDocumentationPage() {
        assertEquals(15, DocsLinks.allPagePaths.size)
        assertTrue(DocsLinks.allPagePaths.all { it.startsWith("/") && !it.contains("#") })
    }
}
