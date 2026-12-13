package com.philkes.notallyx.core.ui.platform

actual fun platformDocsBaseUrlOverride(): String? =
    System.getProperty("notallyx.docs.baseUrl")?.takeIf { it.isNotBlank() }
        ?: System.getenv("NOTALLYX_DOCS_BASE_URL")?.takeIf { it.isNotBlank() }
