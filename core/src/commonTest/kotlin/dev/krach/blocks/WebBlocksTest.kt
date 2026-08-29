package dev.krach.blocks

import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockTypes
import dev.krach.blocks.model.Bodies
import dev.krach.blocks.model.Fields
import dev.krach.blocks.model.Script
import dev.krach.blocks.model.Slots
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.model.newBlockId
import dev.krach.blocks.net.WebAccess
import dev.krach.blocks.net.WebReply
import dev.krach.blocks.net.WebRequest
import dev.krach.blocks.net.WebResponse
import dev.krach.blocks.runtime.Interpreter
import dev.krach.blocks.runtime.RecordingIo
import dev.krach.blocks.runtime.RunResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Answers requests from a map, and replays a scripted list of visitors at any server. */
private class FakeWeb(
    private val responses: Map<String, WebResponse> = emptyMap(),
    private val visitors: List<WebRequest> = emptyList(),
) : WebAccess {
    val sent = mutableListOf<Triple<String, String, String?>>()
    val replies = mutableListOf<WebReply>()
    var servedPort: Int? = null

    override suspend fun request(method: String, url: String, body: String?): WebResponse {
        sent += Triple(method, url, body)
        return responses[url] ?: WebResponse(404, "not found")
    }

    override suspend fun serve(port: Int, handler: suspend (WebRequest) -> WebReply) {
        servedPort = port
        visitors.forEach { replies += handler(it) }
    }
}

class WebBlocksTest {

    private fun b(type: String, vararg fields: Pair<String, String>) =
        Block(newBlockId(), type, fields.toMap())

    private fun Block.slot(name: String, child: Block) = withInput(name, child)

    private fun Block.lit(name: String, value: String) = withField(name, value)

    private fun Block.body(name: String, vararg blocks: Block) = withBody(name, blocks.toList())

    private fun program(vararg blocks: Block) = Workspace(
        name = "web test",
        variables = listOf("reply"),
        lists = listOf("items"),
        scripts = listOf(Script(newBlockId("s"), 0.0, 0.0, blocks.toList())),
    )

    private suspend fun run(workspace: Workspace, web: WebAccess): RecordingIo {
        val io = RecordingIo()
        val result = Interpreter(workspace, io, web = web).run()
        assertTrue(result is RunResult.Completed, "did not finish cleanly: $result")
        return io
    }

    // ------------------------------------------------------------------- client

    @Test
    fun getFetchesAndPrintsThePage() = runTest {
        val web = FakeWeb(mapOf("https://example.com/hi" to WebResponse(200, "hello there")))
        val io = run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.PRINTLN).slot(
                    Slots.MESSAGE,
                    b(BlockTypes.WEB_GET).lit(Slots.URL, "https://example.com/hi"),
                ),
            ),
            web,
        )
        assertEquals(listOf("hello there"), io.lines)
        val expected: List<Triple<String, String, String?>> =
            listOf(Triple("GET", "https://example.com/hi", null))
        assertEquals(expected, web.sent)
    }

    @Test
    fun postSendsTheBody() = runTest {
        val web = FakeWeb(mapOf("https://example.com/echo" to WebResponse(200, "got it")))
        val io = run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.PRINTLN).slot(
                    Slots.MESSAGE,
                    b(BlockTypes.WEB_POST)
                        .lit(Slots.URL, "https://example.com/echo")
                        .lit(Slots.BODY, "ping"),
                ),
            ),
            web,
        )
        assertEquals(listOf("got it"), io.lines)
        val expected: List<Triple<String, String, String?>> =
            listOf(Triple("POST", "https://example.com/echo", "ping"))
        assertEquals(expected, web.sent)
    }

    @Test
    fun statusCodeComesBackAsANumber() = runTest {
        val web = FakeWeb(mapOf("https://example.com/missing" to WebResponse(404, "")))
        val io = run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.PRINTLN).slot(
                    Slots.MESSAGE,
                    b(BlockTypes.WEB_STATUS).lit(Slots.URL, "https://example.com/missing"),
                ),
            ),
            web,
        )
        assertEquals(listOf("404"), io.lines)
    }

    @Test
    fun jsonFieldsAreReadByDottedPath() = runTest {
        val json = """{"name":"Ada","scores":[10,20],"nested":{"deep":true},"count":3}"""
        fun read(path: String) = b(BlockTypes.PRINTLN).slot(
            Slots.MESSAGE,
            b(BlockTypes.JSON_FIELD).lit(Slots.TEXT, json).lit(Slots.PATH, path),
        )
        val io = run(
            program(
                b(BlockTypes.ON_START),
                read("name"),
                read("scores.1"),
                read("nested.deep"),
                read("count"),
                read("nope"),
            ),
            FakeWeb(),
        )
        assertEquals(listOf("Ada", "20", "true", "3", ""), io.lines)
    }

    @Test
    fun rubbishJsonGivesEmptyTextRatherThanAnError() = runTest {
        val io = run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.PRINTLN).slot(
                    Slots.MESSAGE,
                    b(BlockTypes.JSON_FIELD).lit(Slots.TEXT, "not json").lit(Slots.PATH, "a"),
                ),
            ),
            FakeWeb(),
        )
        assertEquals(listOf(""), io.lines)
    }

    @Test
    fun aFailedRequestPointsAtTheBlock() = runTest {
        val failing = object : WebAccess {
            override suspend fun request(method: String, url: String, body: String?): WebResponse =
                throw IllegalStateException("no route to host")

            override suspend fun serve(port: Int, handler: suspend (WebRequest) -> WebReply) = Unit
        }
        val get = b(BlockTypes.WEB_GET).lit(Slots.URL, "https://nowhere.invalid")
        val result = Interpreter(
            program(b(BlockTypes.ON_START), b(BlockTypes.PRINTLN).slot(Slots.MESSAGE, get)),
            RecordingIo(),
            web = failing,
        ).run()
        assertTrue(result is RunResult.Failed, "expected a failure, got $result")
        assertEquals(get.id, result.blockId)
        assertTrue(result.message.contains("nowhere.invalid"), result.message)
    }

    // ------------------------------------------------------------------- server

    private fun visit(path: String, method: String = "GET", query: Map<String, String> = emptyMap(), body: String = "") =
        WebRequest(method, path, query, body)

    @Test
    fun aRouteAnswersTheRequestItMatches() = runTest {
        val web = FakeWeb(visitors = listOf(visit("/hello")))
        run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.SERVER_START).lit(Slots.PORT, "8080").body(
                    Bodies.ROUTES,
                    b(BlockTypes.SERVER_ROUTE, Fields.METHOD to "GET")
                        .lit(Slots.PATH, "/hello")
                        .body(Bodies.DO, b(BlockTypes.SERVER_RESPOND).lit(Slots.TEXT, "hi there")),
                ),
            ),
            web,
        )
        assertEquals(8080, web.servedPort)
        assertEquals(1, web.replies.size)
        assertEquals(200, web.replies[0].status)
        assertEquals("hi there", web.replies[0].body)
    }

    @Test
    fun anUnknownPathGetsA404() = runTest {
        val web = FakeWeb(visitors = listOf(visit("/nowhere")))
        run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.SERVER_START).body(
                    Bodies.ROUTES,
                    b(BlockTypes.SERVER_ROUTE)
                        .lit(Slots.PATH, "/hello")
                        .body(Bodies.DO, b(BlockTypes.SERVER_RESPOND).lit(Slots.TEXT, "hi")),
                ),
            ),
            web,
        )
        assertEquals(404, web.replies.single().status)
    }

    @Test
    fun theMethodHasToMatchToo() = runTest {
        val web = FakeWeb(visitors = listOf(visit("/thing", method = "POST")))
        run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.SERVER_START).body(
                    Bodies.ROUTES,
                    b(BlockTypes.SERVER_ROUTE, Fields.METHOD to "GET")
                        .lit(Slots.PATH, "/thing")
                        .body(Bodies.DO, b(BlockTypes.SERVER_RESPOND).lit(Slots.TEXT, "get only")),
                ),
            ),
            web,
        )
        assertEquals(404, web.replies.single().status)
    }

    @Test
    fun routesCanReadThePathQueryAndBody() = runTest {
        val web = FakeWeb(
            visitors = listOf(visit("/greet", query = mapOf("name" to "Ada"), body = "payload")),
        )
        run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.SERVER_START).body(
                    Bodies.ROUTES,
                    b(BlockTypes.SERVER_ROUTE).lit(Slots.PATH, "/greet").body(
                        Bodies.DO,
                        b(BlockTypes.SERVER_RESPOND).slot(
                            Slots.TEXT,
                            b(BlockTypes.TEXT_JOIN)
                                .slot(
                                    Slots.A,
                                    b(BlockTypes.TEXT_JOIN)
                                        .slot(Slots.A, b(BlockTypes.REQUEST_PATH))
                                        .slot(
                                            Slots.B,
                                            b(BlockTypes.REQUEST_QUERY).lit(Slots.NAME, "name"),
                                        ),
                                )
                                .slot(Slots.B, b(BlockTypes.REQUEST_BODY)),
                        ),
                    ),
                ),
            ),
            web,
        )
        assertEquals("/greetAdapayload", web.replies.single().body)
    }

    @Test
    fun aRouteCanChooseItsStatusCode() = runTest {
        val web = FakeWeb(visitors = listOf(visit("/gone")))
        run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.SERVER_START).body(
                    Bodies.ROUTES,
                    b(BlockTypes.SERVER_ROUTE).lit(Slots.PATH, "/gone").body(
                        Bodies.DO,
                        b(BlockTypes.SERVER_RESPOND_STATUS)
                            .lit(Slots.STATUS, "410")
                            .lit(Slots.TEXT, "all gone"),
                    ),
                ),
            ),
            web,
        )
        assertEquals(410, web.replies.single().status)
        assertEquals("all gone", web.replies.single().body)
    }

    @Test
    fun routesShareTheProgramsVariables() = runTest {
        val web = FakeWeb(visitors = listOf(visit("/count"), visit("/count"), visit("/count")))
        run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.VAR_SET, Fields.VAR to "reply").lit(Slots.VALUE, "0"),
                b(BlockTypes.SERVER_START).body(
                    Bodies.ROUTES,
                    b(BlockTypes.SERVER_ROUTE).lit(Slots.PATH, "/count").body(
                        Bodies.DO,
                        b(BlockTypes.VAR_CHANGE, Fields.VAR to "reply").lit(Slots.VALUE, "1"),
                        b(BlockTypes.SERVER_RESPOND)
                            .slot(Slots.TEXT, b(BlockTypes.VAR_GET, Fields.VAR to "reply")),
                    ),
                ),
            ),
            web,
        )
        assertEquals(listOf("1", "2", "3"), web.replies.map { it.body })
    }

    @Test
    fun aBrokenRouteReturns500AndKeepsServing() = runTest {
        val web = FakeWeb(visitors = listOf(visit("/boom"), visit("/fine")))
        run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.SERVER_START).body(
                    Bodies.ROUTES,
                    b(BlockTypes.SERVER_ROUTE).lit(Slots.PATH, "/boom")
                        .body(Bodies.DO, b(BlockTypes.CALL, Fields.NAME to "missing")),
                    b(BlockTypes.SERVER_ROUTE).lit(Slots.PATH, "/fine")
                        .body(Bodies.DO, b(BlockTypes.SERVER_RESPOND).lit(Slots.TEXT, "still here")),
                ),
            ),
            web,
        )
        assertEquals(500, web.replies[0].status)
        assertEquals("still here", web.replies[1].body)
    }

    @Test
    fun stopInsideARouteEndsTheServer() = runTest {
        val web = FakeWeb(visitors = listOf(visit("/quit")))
        val io = run(
            program(
                b(BlockTypes.ON_START),
                b(BlockTypes.SERVER_START).body(
                    Bodies.ROUTES,
                    b(BlockTypes.SERVER_ROUTE).lit(Slots.PATH, "/quit").body(
                        Bodies.DO,
                        b(BlockTypes.SERVER_RESPOND).lit(Slots.TEXT, "bye"),
                        b(BlockTypes.STOP),
                    ),
                ),
            ),
            web,
        )
        assertEquals("bye", web.replies.single().body)
        assertTrue(io.lines.any { it.contains("stopped") }, io.lines.toString())
    }

    @Test
    fun aServerWithNoRoutesSaysSo() = runTest {
        val server = b(BlockTypes.SERVER_START)
        val result = Interpreter(
            program(b(BlockTypes.ON_START), server),
            RecordingIo(),
            web = FakeWeb(),
        ).run()
        assertTrue(result is RunResult.Failed)
        assertEquals(server.id, result.blockId)
        assertTrue(result.message.contains("no routes"), result.message)
    }

    @Test
    fun respondingOutsideARouteIsAFriendlyError() = runTest {
        val respond = b(BlockTypes.SERVER_RESPOND).lit(Slots.TEXT, "nope")
        val result = Interpreter(
            program(b(BlockTypes.ON_START), respond),
            RecordingIo(),
            web = FakeWeb(),
        ).run()
        assertTrue(result is RunResult.Failed)
        assertEquals(respond.id, result.blockId)
        assertTrue(result.message.contains("inside a route"), result.message)
    }

    @Test
    fun withNoNetworkTheBlocksExplainThemselves() = runTest {
        val get = b(BlockTypes.WEB_GET).lit(Slots.URL, "https://example.com")
        val result = Interpreter(
            program(b(BlockTypes.ON_START), b(BlockTypes.PRINTLN).slot(Slots.MESSAGE, get)),
            RecordingIo(),
        ).run()
        assertTrue(result is RunResult.Failed)
        assertTrue(result.message.contains("cannot reach the internet"), result.message)
    }
}
