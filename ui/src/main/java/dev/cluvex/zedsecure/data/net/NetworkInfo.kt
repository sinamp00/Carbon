// Carbon adapter for ZedSecure's Glass design (AGPL-3.0, see LICENSE and NOTICE).
package dev.cluvex.zedsecure.data.net

/** Exit network details shown on the Glass home card, filled from Carbon's network info. */
data class NetworkInfo(
    val ipv4: String? = null,
    val ipv6: String? = null,
    val isp: String? = null,
    val city: String? = null,
    val country: String? = null,
    val countryCode: String? = null,
    val pingMs: Int? = null,
    val loading: Boolean = false,
    val pingLoading: Boolean = false,
    val placeLoading: Boolean = false,
    val error: String? = null,
    val fault: String? = null,
)
