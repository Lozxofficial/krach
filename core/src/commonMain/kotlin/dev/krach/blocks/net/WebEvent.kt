package dev.krach.blocks.net

import kotlinx.coroutines.CancellationException

/** One line in the editor's web log. */
data class WebEvent(
    val kind: Kind,
    val method: String = "",
    val target: String = "",
    val status: Int? = null,
    val detail: String = "",
) {
    enum class Kind {
        /** A request the program made. */
        OUTGOING,

        /** A request someone made to the program's own server. */
        INCOMING,

        /** The server starting, stopping, or failing. */
        SERVER,

        /** A request that never got an answer. */
        FAILED,
    }
}

/**
 * Passes every request through to [delegate] and reports what happened.
 *
 * This is how the editor's Web tab gets filled without the interpreter knowing anything about a
 * user interface: wrap whatever `WebAccess` the platform supplied, and watch.
 */
class ObservingWebAccess(
    private val delegate: WebAccess,
    private val onEvent: (WebEvent) -> Unit,
) : WebAccess {

    override suspend fun request(method: String, url: String, body: String?): WebResponse {
        val response = try {
            delegate.request(method, url, body)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            onEvent(
                WebEvent(
                    kind = WebEvent.Kind.FAILED,
                    method = method,
                    target = url,
                    detail = failure.message ?: "no reply",
                ),
            )
            throw failure
        }
        onEvent(
            WebEvent(
                kind = WebEvent.Kind.OUTGOING,
                method = method,
                target = url,
                status = response.status,
                detail = summarise(response.body),
            ),
        )
        return response
    }

    override suspend fun serve(port: Int, handler: suspend (WebRequest) -> WebReply) {
        onEvent(
            WebEvent(
                kind = WebEvent.Kind.SERVER,
                target = "http://localhost:$port",
                detail = "listening",
            ),
        )
        try {
            delegate.serve(port) { request ->
                val reply = handler(request)
                onEvent(
                    WebEvent(
                        kind = WebEvent.Kind.INCOMING,
                        method = request.method,
                        target = describe(request),
                        status = reply.status,
                        detail = summarise(reply.body),
                    ),
                )
                reply
            }
        } finally {
            onEvent(
                WebEvent(
                    kind = WebEvent.Kind.SERVER,
                    target = "http://localhost:$port",
                    detail = "stopped",
                ),
            )
        }
    }

    private fun describe(request: WebRequest): String {
        if (request.query.isEmpty()) return request.path
        return request.path + request.query.entries.joinToString("&", prefix = "?") { "${it.key}=${it.value}" }
    }

    private companion object {
        const val SUMMARY_LENGTH = 70

        fun summarise(body: String): String {
            val oneLine = body.replace('\n', ' ').replace('\r', ' ').trim()
            return if (oneLine.length <= SUMMARY_LENGTH) oneLine else oneLine.take(SUMMARY_LENGTH) + "..."
        }
    }
}
