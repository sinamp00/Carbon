package com.lumen.core.config

/** Diagnostic lookups must follow the selected proxy, including split-route presets. */
object NetworkInfoEndpoints {
    const val IPIN_WEB_URL = "https://ipin.io/"
    const val IPIN_INFO_URL = "https://my.ipin.io/info"
    const val IPQUERY_BASE_URL = "https://api.ipquery.io/"
    const val PROXYCHECK_BASE_URL = "https://proxycheck.io/v2/"
    const val BLACKBOX_BASE_URL = "https://blackbox.ipinfo.app/lookup/"
    const val IP_API_BASE_URL = "http://ip-api.com/json/"

    val urls = listOf(
        "https://ipwho.is/",
        "https://api.ipquery.io/?format=json",
        IPIN_INFO_URL
    )
    val hosts = listOf(
        "ipwho.is",
        "api.ipquery.io",
        "proxycheck.io",
        "blackbox.ipinfo.app",
        "ip-api.com",
        "my.ipin.io",
        "ipin.io"
    )
}
