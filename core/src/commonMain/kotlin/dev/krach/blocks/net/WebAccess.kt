package dev.krach.blocks.net

/** A reply from a web request made by a block program. */
data class WebResponse(val status: Int, val body: String)

/** A request arriving at a server a block program is running. */
data class WebRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val body: String,
)

/** What a block program sends back for a [WebRequest]. */
data class WebReply(
    val status: Int = 200,
    val body: String = "",
    val contentType: String = "text/plain",
)

/**
 * The internet, as far as a block program is concerned.
 *
 * Keeping this an interface is what lets `:core` stay pure Kotlin with no HTTP dependency: the
 * interpreter is tested against a fake that answers from a map, and the real implementation - Ktor,
 * in `KtorWebAccess` - is handed in by whichever app is running.
 */
interface WebAccess {

    /** Makes one request and waits for the reply. */
    suspend fun request(method: String, url: String, body: String?): WebResponse

    /**
     * Serves HTTP on [port] until the calling coroutine is cancelled, handing every request to
     * [handler]. Implementations must run [handler] on the caller's coroutine context, so a block
     * program's routes see the same single-threaded world the rest of the program runs in.
     */
    suspend fun serve(port: Int, handler: suspend (WebRequest) -> WebReply)
}

/** Used when no platform has offered any networking; every web block then fails politely. */
object NoWebAccess : WebAccess {

    const val MESSAGE: String = "This copy of Krach Blocks cannot reach the internet"

    override suspend fun request(method: String, url: String, body: String?): WebResponse =
        throw UnsupportedOperationException(MESSAGE)

    override suspend fun serve(port: Int, handler: suspend (WebRequest) -> WebReply): Unit =
        throw UnsupportedOperationException(MESSAGE)
}
