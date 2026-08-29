package dev.krach.blocks.net

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO as ClientCIO
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.cio.CIO as ServerCIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * The web blocks, for real, on Ktor.
 *
 * Requests go out on the IO dispatcher so a slow server never freezes the editor. Incoming requests
 * go the other way: they are handed back to whichever coroutine called [serve], so a block program's
 * routes run in the same single-threaded world as the rest of it and can share its variables without
 * anyone having to think about threads.
 */
class KtorWebAccess : WebAccess, AutoCloseable {

    private val client by lazy {
        HttpClient(ClientCIO) {
            expectSuccess = false // a 404 is an answer, not an exception
        }
    }

    override suspend fun request(method: String, url: String, body: String?): WebResponse =
        withContext(Dispatchers.IO) {
            val response = when (method.uppercase()) {
                "POST" -> client.post(url) { if (body != null) setBody(body) }
                else -> client.get(url)
            }
            WebResponse(status = response.status.value, body = response.bodyAsText())
        }

    override suspend fun serve(port: Int, handler: suspend (WebRequest) -> WebReply) {
        val callerDispatcher: CoroutineContext =
            currentCoroutineContext()[ContinuationInterceptor] ?: EmptyCoroutineContext

        val server = embeddedServer(ServerCIO, port = port) {
            routing {
                // One catch-all: the block program does its own matching, so the two agree.
                route("{...}") {
                    handle {
                        val request = WebRequest(
                            method = call.request.httpMethod.value,
                            path = call.request.path(),
                            query = call.request.queryParameters.entries()
                                .associate { it.key to it.value.firstOrNull().orEmpty() },
                            body = runCatching { call.receiveText() }.getOrDefault(""),
                        )
                        val reply = withContext(callerDispatcher) { handler(request) }
                        call.respondText(
                            text = reply.body,
                            contentType = ContentType.parse(reply.contentType),
                            status = HttpStatusCode.fromValue(reply.status),
                        )
                    }
                }
            }
        }

        try {
            server.start(wait = false)
            awaitCancellation()
        } finally {
            withContext(NonCancellable) {
                server.stop(gracePeriodMillis = 0, timeoutMillis = 500)
            }
        }
    }

    override fun close() {
        client.close()
    }
}
