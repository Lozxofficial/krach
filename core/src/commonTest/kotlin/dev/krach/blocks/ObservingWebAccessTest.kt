package dev.krach.blocks

import dev.krach.blocks.net.ObservingWebAccess
import dev.krach.blocks.net.WebAccess
import dev.krach.blocks.net.WebEvent
import dev.krach.blocks.net.WebReply
import dev.krach.blocks.net.WebRequest
import dev.krach.blocks.net.WebResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ObservingWebAccessTest {

    private class Stub(
        val response: WebResponse = WebResponse(200, "ok"),
        val visitors: List<WebRequest> = emptyList(),
        val failWith: Exception? = null,
    ) : WebAccess {
        override suspend fun request(method: String, url: String, body: String?): WebResponse {
            failWith?.let { throw it }
            return response
        }

        override suspend fun serve(port: Int, handler: suspend (WebRequest) -> WebReply) {
            visitors.forEach { handler(it) }
        }
    }

    @Test
    fun anOutgoingRequestIsRecordedWithItsStatus() = runTest {
        val seen = mutableListOf<WebEvent>()
        val web = ObservingWebAccess(Stub(WebResponse(201, "created")), seen::add)

        web.request("POST", "https://example.com/things", "body")

        val event = seen.single()
        assertEquals(WebEvent.Kind.OUTGOING, event.kind)
        assertEquals("POST", event.method)
        assertEquals("https://example.com/things", event.target)
        assertEquals(201, event.status)
        assertEquals("created", event.detail)
    }

    @Test
    fun aFailedRequestIsRecordedAndStillThrows() = runTest {
        val seen = mutableListOf<WebEvent>()
        val web = ObservingWebAccess(Stub(failWith = IllegalStateException("no route to host")), seen::add)

        assertFailsWith<IllegalStateException> { web.request("GET", "https://nowhere.invalid", null) }

        val event = seen.single()
        assertEquals(WebEvent.Kind.FAILED, event.kind)
        assertEquals("no route to host", event.detail)
    }

    @Test
    fun servingRecordsStartVisitorsAndStop() = runTest {
        val seen = mutableListOf<WebEvent>()
        val visitors = listOf(
            WebRequest("GET", "/greet", mapOf("name" to "Ada"), ""),
            WebRequest("GET", "/missing", emptyMap(), ""),
        )
        val web = ObservingWebAccess(Stub(visitors = visitors), seen::add)

        web.serve(8080) { request ->
            if (request.path == "/greet") WebReply(200, "Hello, Ada!") else WebReply(404, "nope")
        }

        assertEquals(WebEvent.Kind.SERVER, seen.first().kind)
        assertEquals("listening", seen.first().detail)
        assertEquals("http://localhost:8080", seen.first().target)

        assertEquals(WebEvent.Kind.INCOMING, seen[1].kind)
        assertEquals("/greet?name=Ada", seen[1].target)
        assertEquals(200, seen[1].status)
        assertEquals("Hello, Ada!", seen[1].detail)

        assertEquals(404, seen[2].status)
        assertEquals("stopped", seen.last().detail)
    }

    @Test
    fun longRepliesAreShortenedToOneLine() = runTest {
        val body = "line one\nline two " + "x".repeat(200)
        val seen = mutableListOf<WebEvent>()
        ObservingWebAccess(Stub(WebResponse(200, body)), seen::add)
            .request("GET", "https://example.com", null)

        val detail = seen.single().detail
        assertTrue(detail.length <= 73, "not shortened: ${detail.length}")
        assertTrue(!detail.contains('\n'))
        assertTrue(detail.endsWith("..."))
    }
}
