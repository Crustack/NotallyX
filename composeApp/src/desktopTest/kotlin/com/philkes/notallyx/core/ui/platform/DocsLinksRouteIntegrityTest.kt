package com.philkes.notallyx.core.ui.platform

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ensures every documentation route referenced in [DocsLinks] maps to a real Markdown page under
 * `documentation/`, preventing broken links between the app and the VitePress docs site.
 */
class DocsLinksRouteIntegrityTest {

    @Test
    fun everyDocsLinkRoute_existsAsMarkdownPage() {
        val repoRoot =
            generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
                .firstOrNull { File(it, "documentation/.vitepress/config.mts").exists() }
                ?: error(
                    "Could not locate repository root containing documentation/.vitepress/config.mts"
                )

        val docsRoot = File(repoRoot, "documentation")
        DocsLinks.allPagePaths.forEach { routePath ->
            val relative = routePath.trimStart('/')
            val mdFile = File(docsRoot, "$relative.md")
            val indexMdFile = File(docsRoot, "$relative/index.md")
            assertTrue(
                "Missing VitePress page for DocsLinks route '$routePath' (expected ${mdFile.path} or ${indexMdFile.path})",
                mdFile.exists() || indexMdFile.exists(),
            )
        }
    }
}
