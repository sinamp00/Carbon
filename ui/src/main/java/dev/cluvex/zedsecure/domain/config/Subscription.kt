// Carbon adapter for ZedSecure's Glass design (AGPL-3.0, see LICENSE and NOTICE).
package dev.cluvex.zedsecure.domain.config

/** The subscription fields the Glass provider card reads, filled from Carbon's subscriptions. */
data class Subscription(
    val id: String,
    val name: String,
    val title: String? = null,
    val used: Long? = null,
    val total: Long? = null,
    val expireAt: Long? = null,
    val supportUrl: String? = null,
    val webPageUrl: String? = null,
    /** Carbon: usage ratio and summary when the provider reports no raw byte counts. */
    val usageRatio: Float? = null,
    val usageText: String? = null,
)
