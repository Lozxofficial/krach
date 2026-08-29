package dev.krach.blocks

import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockTypes
import dev.krach.blocks.model.Bodies
import dev.krach.blocks.model.Fields
import dev.krach.blocks.model.Script
import dev.krach.blocks.model.Slots
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.model.newBlockId
import dev.krach.blocks.net.KtorWebAccess
import dev.krach.blocks.runtime.Interpreter
import dev.krach.blocks.runtime.RecordingIo
import dev.krach.blocks.runtime.RunResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The web blocks over real HTTP on the loopback interface: one block program starts a server, and
 * another block program fetches from it. Nothing here is faked, so this is what proves the Ktor
 * implementation and the interpreter's idea of a route actually agree.
 */
class KtorWebAccessTest {

    private fun b(type: String, vararg fields: Pair<String, String>) =
        Block(newBlockId(), type, fields.toMap())

    private fun Block.slot(name: String, child: Block) = withInput(name, child)

    private fun Block.lit(name: String, value: String) = withField(name, value)

    private fun Block.body(name: String, vararg blocks: Block) = withBody(name, blocks.toList())

    private fun program(vararg blocks: Block) = Workspace(
        name = "ktor test",
        variables = listOf("count"),
        lists = listOf("items"),
        scripts = listOf(Script(newBlockId("s"), 0.0, 0.0, blocks.toList())),
    )

    private fun freePort(): Int = ServerSocket(0).use { it.localPort }

    @Test
    fun oneBlockProgramServesAnotherBlockProgramFetches() = runBlocking {
        val port = freePort()
        val web = KtorWebAccess()

        val server = program(
            b(BlockTypes.ON_START),
            b(BlockTypes.SERVER_START).lit(Slots.PORT, port.toString()).body(
                Bodies.ROUTES,
                b(BlockTypes.SERVER_ROUTE, Fields.METHOD to "GET").lit(Slots.PATH, "/hello").body(
                    Bodies.DO,
                    b(BlockTypes.SERVER_RESPOND).slot(
                        Slots.TEXT,
                        b(BlockTypes.TEXT_JOIN)
                            .lit(Slots.A, "hello ")
                            .slot(Slots.B, b(BlockTypes.REQUEST_QUERY).lit(Slots.NAME, "who")),
                    ),
                ),
                b(BlockTypes.SERVER_ROUTE, Fields.METHOD to "POST").lit(Slots.PATH, "/echo").body(
                    Bodies.DO,
                    b(BlockTypes.SERVER_RESPOND).slot(Slots.TEXT, b(BlockTypes.REQUEST_BODY)),
                ),
            ),
        )

        val serverIo = RecordingIo()
        val serving = launch(Dispatchers.Default) { Interpreter(server, serverIo, web = web).run() }

        try {
            awaitServer(web, port)

            // A block program doing the fetching, so the client blocks are exercised too.
            val clientIo = RecordingIo()
            val client = program(
                b(BlockTypes.ON_START),
                b(BlockTypes.PRINTLN).slot(
                    Slots.MESSAGE,
                    b(BlockTypes.WEB_GET).lit(Slots.URL, "http://127.0.0.1:$port/hello?who=Ada"),
                ),
                b(BlockTypes.PRINTLN).slot(
                    Slots.MESSAGE,
                    b(BlockTypes.WEB_POST)
                        .lit(Slots.URL, "http://127.0.0.1:$port/echo")
                        .lit(Slots.BODY, "ping"),
                ),
                b(BlockTypes.PRINTLN).slot(
                    Slots.MESSAGE,
                    b(BlockTypes.WEB_STATUS).lit(Slots.URL, "http://127.0.0.1:$port/not-a-route"),
                ),
            )
            val result = withTimeout(30_000) { Interpreter(client, clientIo, web = web).run() }

            assertEquals(RunResult.Completed, result)
            assertEquals(listOf("hello Ada", "ping", "404"), clientIo.lines)
            assertTrue(
                serverIo.lines.any { it.contains("listening on http://localhost:$port") },
                serverIo.lines.toString(),
            )
        } finally {
            serving.cancelAndJoin()
            web.close()
        }
    }

    @Test
    fun theServerStopsWhenTheProgramIsStopped() = runBlocking {
        val port = freePort()
        val web = KtorWebAccess()
        val workspace = program(
            b(BlockTypes.ON_START),
            b(BlockTypes.SERVER_START).lit(Slots.PORT, port.toString()).body(
                Bodies.ROUTES,
                b(BlockTypes.SERVER_ROUTE).lit(Slots.PATH, "/hi")
                    .body(Bodies.DO, b(BlockTypes.SERVER_RESPOND).lit(Slots.TEXT, "up")),
            ),
        )

        val serving = launch(Dispatchers.Default) { Interpreter(workspace, RecordingIo(), web = web).run() }
        try {
            awaitServer(web, port, path = "/hi")
        } finally {
            serving.cancelAndJoin()
        }

        // Once the program is stopped the port is free again, so a fresh server can take it.
        val second = KtorWebAccess()
        val secondServing = launch(Dispatchers.Default) {
            Interpreter(workspace, RecordingIo(), web = second).run()
        }
        try {
            val response = awaitServer(second, port, path = "/hi")
            assertEquals("up", response)
        } finally {
            secondServing.cancelAndJoin()
            second.close()
            web.close()
        }
    }

    /** Polls until the server is answering, so the test never races the port opening. */
    private suspend fun awaitServer(web: KtorWebAccess, port: Int, path: String = "/hello"): String =
        withTimeout(30_000) {
            while (true) {
                val body = runCatching { web.request("GET", "http://127.0.0.1:$port$path", null) }
                    .getOrNull()
                    ?.takeIf { it.status == 200 }
                    ?.body
                if (body != null) return@withTimeout body
                delay(50)
            }
            @Suppress("UNREACHABLE_CODE")
            ""
        }
}
