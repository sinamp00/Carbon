package com.carbonvpn.app.platform

internal expect fun httpGetText(
    url: String,
    userAgent: String,
    connectTimeoutMs: Int = 15_000,
    readTimeoutMs: Int = 20_000,
): String

internal class HttpTextResponse(
    val code: Int,
    val body: String,
    val headers: Map<String, String>,
)

internal expect fun httpGetResponse(
    url: String,
    userAgent: String,
    socksPort: Int? = null,
    connectTimeoutMs: Int = 15_000,
    readTimeoutMs: Int = 20_000,
): HttpTextResponse

internal expect suspend fun httpJson(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String?,
    connectTimeoutMs: Int = 20_000,
    readTimeoutMs: Int = 180_000,

    socksPort: Int? = null,
): HttpTextResponse

internal expect suspend fun httpPatchJson(
    url: String,
    headers: Map<String, String>,
    body: String,
    connectTimeoutMs: Int = 20_000,
    readTimeoutMs: Int = 30_000,
    socksPort: Int? = null,
): HttpTextResponse

/**
 * One request whose answer may arrive piece by piece. A `text/event-stream` answer goes to [onLine]
 * line by line as it comes and the returned body is empty; any other answer is returned whole.
 * Cancelling the caller closes the connection at once.
 */
internal expect suspend fun httpStream(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String?,
    socksPort: Int?,
    connectTimeoutMs: Int = 20_000,
    readTimeoutMs: Int = 180_000,
    onLine: (String) -> Unit,
): HttpTextResponse
