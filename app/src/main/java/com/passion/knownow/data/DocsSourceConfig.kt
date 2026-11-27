package com.passion.knownow.data

/** The one place that names the documentation repository used by the app. */
object DocsSourceConfig {
    const val OWNER = "ServiceNow"
    const val REPO = "ServiceNowDocs"
    const val RAW_BASE = "https://raw.githubusercontent.com"

    fun rawUrl(path: String): String = "$RAW_BASE/$path"
}
