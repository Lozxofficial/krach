package dev.krach.blocks.runtime

import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockTypes
import dev.krach.blocks.model.Bodies
import dev.krach.blocks.model.Catalog
import dev.krach.blocks.model.Fields
import dev.krach.blocks.model.Part
import dev.krach.blocks.model.Script
import dev.krach.blocks.model.Slots
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.net.NoWebAccess
import dev.krach.blocks.net.WebAccess
import dev.krach.blocks.net.WebReply
import dev.krach.blocks.net.WebRequest
import dev.krach.blocks.net.WebResponse
import dev.krach.blocks.screen.NoUiHost
import dev.krach.blocks.screen.UiEvent
import dev.krach.blocks.screen.UiHost
import dev.krach.blocks.screen.UiNode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/** Everything a running program needs from the outside world. */
interface RuntimeIo {
    fun write(text: String)

    fun writeLine(text: String) = write(text + "\n")

    fun clear()

    /** Called with the block about to run, then null when the program ends. */
    fun highlight(blockId: String?) = Unit

    /** Suspends until the person running the program answers. */
    suspend fun ask(prompt: String): String
}

/** A [RuntimeIo] that just remembers everything, for tests and headless runs. */
class RecordingIo(private val answers: List<String> = emptyList()) : RuntimeIo {
    private val builder = StringBuilder()
    private var askCount = 0
    val highlights = mutableListOf<String?>()

    val output: String get() = builder.toString()
    val lines: List<String> get() = output.split("\n").let { if (it.lastOrNull() == "") it.dropLast(1) else it }

    override fun write(text: String) {
        builder.append(text)
    }

    override fun clear() {
        builder.clear()
    }

    override fun highlight(blockId: String?) {
        highlights += blockId
    }

    override suspend fun ask(prompt: String): String =
        answers.getOrElse(askCount++) { "" }
}

data class RunOptions(
    /** Pause between statements, so a learner can watch the program move. */
    val stepDelayMs: Long = 0,
    val maxSteps: Long = 20_000_000,
    val maxCallDepth: Int = 200,
    val yieldEvery: Int = 256,
    val reportHighlights: Boolean = false,
)

sealed interface RunResult {
    data object Completed : RunResult

    /** `stop program` ran, or the coroutine was cancelled. */
    data object Stopped : RunResult

    data class Failed(val message: String, val blockId: String?) : RunResult
}

/** Thrown when a block cannot do what it was asked. Carries the block so the editor can point at it. */
class BlockError(val blockId: String?, override val message: String) : Throwable(message)

private class BreakSignal : Throwable()

private class ContinueSignal : Throwable()

private class ReturnSignal(val value: KValue) : Throwable()

private class StopSignal : Throwable()

/**
 * Runs a block program.
 *
 * Execution is a suspending tree-walk: it yields regularly so the editor stays responsive and so
 * pressing Stop actually stops things, and it reports the block it is on for the run highlight.
 */
class Interpreter(
    private val workspace: Workspace,
    private val io: RuntimeIo,
    private val options: RunOptions = RunOptions(),
    private val random: Random = Random.Default,
    private val web: WebAccess = NoWebAccess,
    private val screens: UiHost = NoUiHost,
) {
    private val globals = LinkedHashMap<String, KValue>()
    private val lists = LinkedHashMap<String, MutableList<KValue>>()
    private val frames = ArrayDeque<MutableMap<String, KValue>>()
    private val functions = LinkedHashMap<String, Script>()
    private var answer: KValue = KValue.EMPTY
    private var steps = 0L

    /** Set only while a server route is running, so the request blocks have something to read. */
    private var currentRequest: WebRequest? = null
    private var currentReply: WebReply? = null

    /** Routes run one at a time: block programs have no idea what a race condition is. */
    private val requestLock = Mutex()

    /** Non-null only while a screen is being built, and collecting what to draw. */
    private var uiChildren: MutableList<UiNode>? = null

    /** Variable values after the run, handy for tests and for a future watch pane. */
    val variables: Map<String, KValue> get() = globals

    fun listValue(name: String): List<KValue> = lists[name].orEmpty()

    suspend fun run(): RunResult {
        workspace.variables.forEach { globals[it] = KValue.ZERO }
        workspace.lists.forEach { lists[it] = mutableListOf() }
        workspace.scripts.forEach { script ->
            val head = script.blocks.firstOrNull() ?: return@forEach
            if (head.type == BlockTypes.FUN_DEF) {
                val name = head.field(Fields.NAME).trim()
                if (name.isNotEmpty()) functions[name] = script
            }
        }

        val hatted = workspace.scripts.filter { it.blocks.firstOrNull()?.type == BlockTypes.ON_START }
        val toRun = if (hatted.isNotEmpty()) {
            hatted
        } else {
            // No "when program starts" anywhere: run every loose stack, so a first program works.
            workspace.scripts.filter { it.blocks.firstOrNull()?.type != BlockTypes.FUN_DEF }
        }

        return try {
            for (script in toRun) {
                val body = script.blocks.let {
                    if (it.firstOrNull()?.type == BlockTypes.ON_START) it.drop(1) else it
                }
                execSequence(body)
            }
            RunResult.Completed
        } catch (_: StopSignal) {
            RunResult.Stopped
        } catch (_: ReturnSignal) {
            RunResult.Completed
        } catch (_: BreakSignal) {
            RunResult.Completed
        } catch (_: ContinueSignal) {
            RunResult.Completed
        } catch (error: BlockError) {
            RunResult.Failed(error.message, error.blockId)
        } finally {
            io.highlight(null)
        }
    }

    // ------------------------------------------------------------------ statements

    private suspend fun execSequence(blocks: List<Block>) {
        for (block in blocks) exec(block)
    }

    private suspend fun exec(block: Block) {
        tick()
        if (options.reportHighlights) io.highlight(block.id)

        when (block.type) {
            BlockTypes.ON_START, BlockTypes.FUN_DEF -> Unit

            BlockTypes.PRINTLN -> io.writeLine(input(block, Slots.MESSAGE).asText())
            BlockTypes.PRINT -> io.write(input(block, Slots.MESSAGE).asText())
            BlockTypes.CLEAR_OUTPUT -> io.clear()
            BlockTypes.ASK -> {
                answer = KValue.Text(io.ask(input(block, Slots.PROMPT).asText()))
            }

            BlockTypes.WAIT -> {
                val seconds = input(block, Slots.SECONDS).asNumber()
                if (seconds > 0) delay((seconds * 1000).toLong())
            }

            BlockTypes.REPEAT -> {
                val times = input(block, Slots.TIMES).asNumber()
                var i = 0.0
                while (i < times) {
                    tick()
                    if (!runLoopBody(block.body(Bodies.DO))) break
                    i += 1.0
                }
            }

            BlockTypes.WHILE -> {
                while (condition(block, Slots.COND)) {
                    tick()
                    if (!runLoopBody(block.body(Bodies.DO))) break
                }
            }

            BlockTypes.FOR_RANGE -> {
                val name = block.field(Fields.VAR, "count")
                val from = input(block, Slots.FROM).asNumber()
                val to = input(block, Slots.TO).asNumber()
                val step = if (to >= from) 1.0 else -1.0
                var value = from
                while (if (step > 0) value <= to else value >= to) {
                    tick()
                    setVariable(name, KValue.Num(value))
                    if (!runLoopBody(block.body(Bodies.DO))) break
                    value += step
                }
            }

            BlockTypes.FOR_EACH -> {
                val name = block.field(Fields.VAR, "count")
                val items = listNamed(block).toList() // snapshot: mutating inside the loop is fine
                for (item in items) {
                    tick()
                    setVariable(name, item)
                    if (!runLoopBody(block.body(Bodies.DO))) break
                }
            }

            BlockTypes.IF -> if (condition(block, Slots.COND)) execSequence(block.body(Bodies.THEN))

            BlockTypes.IF_ELSE -> if (condition(block, Slots.COND)) {
                execSequence(block.body(Bodies.THEN))
            } else {
                execSequence(block.body(Bodies.ELSE))
            }

            BlockTypes.BREAK -> throw BreakSignal()
            BlockTypes.CONTINUE -> throw ContinueSignal()
            BlockTypes.STOP -> throw StopSignal()
            BlockTypes.RETURN -> throw ReturnSignal(input(block, Slots.VALUE))

            BlockTypes.VAR_SET -> setVariable(block.field(Fields.VAR, "count"), input(block, Slots.VALUE))

            BlockTypes.VAR_CHANGE -> {
                val name = block.field(Fields.VAR, "count")
                val current = readVariable(name).asNumber()
                setVariable(name, KValue.Num(current + input(block, Slots.VALUE).asNumber()))
            }

            BlockTypes.LIST_ADD -> listNamed(block).add(input(block, Slots.ITEM))

            BlockTypes.LIST_SET -> {
                val items = listNamed(block)
                val index = input(block, Slots.INDEX).asNumber().toInt() - 1
                if (index in items.indices) items[index] = input(block, Slots.VALUE)
            }

            BlockTypes.LIST_REMOVE -> {
                val items = listNamed(block)
                val index = input(block, Slots.INDEX).asNumber().toInt() - 1
                if (index in items.indices) items.removeAt(index)
            }

            BlockTypes.LIST_CLEAR -> listNamed(block).clear()

            BlockTypes.CALL -> callFunction(block)

            BlockTypes.SERVER_START -> runServer(block)

            BlockTypes.UI_SCREEN -> showScreen(block)

            BlockTypes.UI_COLUMN -> addToScreen(block, UiNode.Column(childNodes(block)))
            BlockTypes.UI_ROW -> addToScreen(block, UiNode.Row(childNodes(block)))

            BlockTypes.UI_TEXT ->
                addToScreen(block, UiNode.Text(input(block, Slots.MESSAGE).asText()))

            BlockTypes.UI_HEADING ->
                addToScreen(block, UiNode.Text(input(block, Slots.MESSAGE).asText(), heading = true))

            BlockTypes.UI_BUTTON -> addToScreen(
                block,
                UiNode.Button(label = input(block, Slots.LABEL).asText(), actionId = block.id),
            )

            BlockTypes.UI_INPUT -> addToScreen(
                block,
                UiNode.Field(
                    label = input(block, Slots.LABEL).asText(),
                    value = readVariable(block.field(Fields.VAR, "count")).asText(),
                    fieldId = block.id,
                ),
            )

            BlockTypes.UI_SPACE -> addToScreen(block, UiNode.Space)

            BlockTypes.SERVER_ROUTE -> throw BlockError(
                block.id,
                "A route block only works inside a \"web server on port\" block",
            )

            BlockTypes.SERVER_RESPOND -> {
                requireRequest(block)
                currentReply = WebReply(status = 200, body = input(block, Slots.TEXT).asText())
            }

            BlockTypes.SERVER_RESPOND_STATUS -> {
                requireRequest(block)
                currentReply = WebReply(
                    status = input(block, Slots.STATUS).asNumber().toInt(),
                    body = input(block, Slots.TEXT).asText(),
                )
            }

            else -> throw BlockError(block.id, "\"${block.type}\" is not a block that can be run")
        }
    }

    /** Returns false when the loop should stop. */
    private suspend fun runLoopBody(body: List<Block>): Boolean {
        try {
            execSequence(body)
        } catch (_: BreakSignal) {
            return false
        } catch (_: ContinueSignal) {
            return true
        }
        return true
    }

    // ----------------------------------------------------------------- expressions

    private suspend fun eval(block: Block): KValue {
        tick()
        return when (block.type) {
            BlockTypes.NUMBER -> KValue.Num(block.field(Fields.VALUE, "0").trim().toDoubleOrNull() ?: 0.0)
            BlockTypes.TEXT -> KValue.Text(block.field(Fields.VALUE, ""))
            BlockTypes.BOOL -> KValue.Bool(block.field(Fields.VALUE, "true") == "true")
            BlockTypes.ANSWER -> answer
            BlockTypes.VAR_GET -> readVariable(block.field(Fields.VAR, "count"))

            BlockTypes.ADD -> numeric(block) { a, b -> a + b }
            BlockTypes.SUB -> numeric(block) { a, b -> a - b }
            BlockTypes.MUL -> numeric(block) { a, b -> a * b }
            BlockTypes.DIV -> numeric(block) { a, b -> a / b }
            BlockTypes.MOD -> numeric(block) { a, b -> if (b == 0.0) Double.NaN else a.mod(b) }
            BlockTypes.POW -> numeric(block) { a, b -> a.pow(b) }

            BlockTypes.MATH_FN -> {
                val x = input(block, Slots.A).asNumber()
                KValue.Num(applyMathFunction(block.field(Fields.FUNC, "sqrt"), x))
            }

            BlockTypes.MIN_MAX -> {
                val a = input(block, Slots.A).asNumber()
                val b = input(block, Slots.B).asNumber()
                KValue.Num(if (block.field(Fields.CHOICE, "min") == "max") max(a, b) else min(a, b))
            }

            BlockTypes.RANDOM -> {
                val from = input(block, Slots.FROM).asNumber()
                val to = input(block, Slots.TO).asNumber()
                val low = min(from, to)
                val high = max(from, to)
                KValue.Num(floor(low + random.nextDouble() * (high - low + 1.0)).coerceAtMost(high))
            }

            BlockTypes.COMPARE -> KValue.Bool(compare(block))
            BlockTypes.AND -> KValue.Bool(condition(block, Slots.A) && condition(block, Slots.B))
            BlockTypes.OR -> KValue.Bool(condition(block, Slots.A) || condition(block, Slots.B))
            BlockTypes.NOT -> KValue.Bool(!condition(block, Slots.A))

            BlockTypes.TEXT_JOIN -> KValue.Text(input(block, Slots.A).asText() + input(block, Slots.B).asText())
            BlockTypes.TEXT_LENGTH -> KValue.Num(input(block, Slots.TEXT).asText().length.toDouble())

            BlockTypes.TEXT_CHAR_AT -> {
                val text = input(block, Slots.TEXT).asText()
                val index = input(block, Slots.INDEX).asNumber().toInt() - 1
                KValue.Text(if (index in text.indices) text[index].toString() else "")
            }

            BlockTypes.TEXT_SUB -> {
                val text = input(block, Slots.TEXT).asText()
                val from = (input(block, Slots.FROM).asNumber().toInt() - 1).coerceIn(0, text.length)
                val to = input(block, Slots.TO).asNumber().toInt().coerceIn(from, text.length)
                KValue.Text(text.substring(from, to))
            }

            BlockTypes.TEXT_CASE -> {
                val text = input(block, Slots.TEXT).asText()
                KValue.Text(
                    when (block.field(Fields.CHOICE, "UPPERCASE")) {
                        "lowercase" -> text.lowercase()
                        "Capitalized" -> text.replaceFirstChar { it.uppercaseChar() }
                        "trimmed" -> text.trim()
                        else -> text.uppercase()
                    },
                )
            }

            BlockTypes.TEXT_CONTAINS ->
                KValue.Bool(input(block, Slots.TEXT).asText().contains(input(block, Slots.B).asText()))

            BlockTypes.TEXT_SPLIT -> {
                val text = input(block, Slots.TEXT).asText()
                val separator = input(block, Slots.SEP).asText()
                val parts = if (separator.isEmpty()) {
                    text.map { it.toString() }
                } else {
                    text.split(separator)
                }
                KValue.KList(parts.map { KValue.Text(it) as KValue }.toMutableList())
            }

            BlockTypes.TO_NUMBER -> KValue.Num(input(block, Slots.TEXT).asNumber())

            BlockTypes.LIST_GET -> {
                val items = listNamed(block)
                val index = input(block, Slots.INDEX).asNumber().toInt() - 1
                items.getOrElse(index) { KValue.EMPTY }
            }

            BlockTypes.LIST_LENGTH -> KValue.Num(listNamed(block).size.toDouble())

            BlockTypes.LIST_INDEX_OF -> {
                val needle = input(block, Slots.ITEM)
                val index = listNamed(block).indexOfFirst { valuesEqual(it, needle) }
                KValue.Num((index + 1).toDouble())
            }

            BlockTypes.LIST_CONTAINS -> {
                val needle = input(block, Slots.ITEM)
                KValue.Bool(listNamed(block).any { valuesEqual(it, needle) })
            }

            BlockTypes.CALL_VALUE -> callFunction(block)

            BlockTypes.WEB_GET ->
                KValue.Text(fetch(block, "GET", input(block, Slots.URL).asText(), null).body)

            BlockTypes.WEB_POST -> KValue.Text(
                fetch(
                    block = block,
                    method = "POST",
                    url = input(block, Slots.URL).asText(),
                    body = input(block, Slots.BODY).asText(),
                ).body,
            )

            BlockTypes.WEB_STATUS ->
                KValue.Num(fetch(block, "GET", input(block, Slots.URL).asText(), null).status.toDouble())

            BlockTypes.JSON_FIELD -> jsonField(
                text = input(block, Slots.TEXT).asText(),
                path = input(block, Slots.PATH).asText(),
            )

            BlockTypes.REQUEST_PATH -> KValue.Text(currentRequest?.path.orEmpty())

            BlockTypes.REQUEST_QUERY -> KValue.Text(
                currentRequest?.query?.get(input(block, Slots.NAME).asText()).orEmpty(),
            )

            BlockTypes.REQUEST_BODY -> KValue.Text(currentRequest?.body.orEmpty())

            else -> throw BlockError(block.id, "\"${block.type}\" is not a block that produces a value")
        }
    }

    private suspend fun callFunction(block: Block): KValue {
        val name = block.field(Fields.NAME).trim()
        val script = functions[name]
            ?: throw BlockError(block.id, "There is no function called \"$name\"")
        val params = Workspace.parseParams(script.blocks.first().field(Fields.PARAMS))
        val args = params.mapIndexed { index, _ -> input(block, Catalog.argSlot(index)) }

        if (frames.size >= options.maxCallDepth) {
            throw BlockError(block.id, "\"$name\" called itself too many times (more than ${options.maxCallDepth})")
        }
        frames.addLast(params.zip(args).toMap(LinkedHashMap()))
        return try {
            execSequence(script.blocks.drop(1))
            KValue.None
        } catch (signal: ReturnSignal) {
            signal.value
        } finally {
            frames.removeLast()
        }
    }

    // ---------------------------------------------------------------------- screen

    /**
     * Shows a screen and stays there until the program is stopped.
     *
     * The body is not run once and kept - it is run again after every press and every keystroke, so
     * what is drawn always follows from the current variables. That is the whole idea behind
     * Compose, arrived at from the other direction.
     */
    private suspend fun showScreen(block: Block) {
        val screen = buildScreen(block)
        io.writeLine("Showing a screen - press Stop to close it.")
        try {
            screens.show(screen) { event ->
                handleScreenEvent(block, event)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (unsupported: UnsupportedOperationException) {
            throw BlockError(block.id, unsupported.message ?: NoUiHost.MESSAGE)
        }
        io.writeLine("Screen closed.")
    }

    private suspend fun handleScreenEvent(screenBlock: Block, event: UiEvent): UiNode {
        when (val source = workspace.findBlock(event.id)) {
            null -> Unit
            else -> when (source.type) {
                BlockTypes.UI_BUTTON -> execSequence(source.body(Bodies.DO))
                BlockTypes.UI_INPUT ->
                    setVariable(source.field(Fields.VAR, "count"), KValue.Text(event.value))

                else -> Unit
            }
        }
        return buildScreen(screenBlock)
    }

    private suspend fun buildScreen(block: Block): UiNode = UiNode.Column(childNodes(block))

    /** Runs a body with the drawing collected rather than performed. */
    private suspend fun childNodes(block: Block): List<UiNode> {
        val collected = mutableListOf<UiNode>()
        val previous = uiChildren
        uiChildren = collected
        try {
            execSequence(block.body(Bodies.DO))
        } finally {
            uiChildren = previous
        }
        return collected
    }

    private fun addToScreen(block: Block, node: UiNode) {
        val children = uiChildren
            ?: throw BlockError(block.id, "This block only works inside a \"show screen\" block")
        children.add(node)
    }

    // ------------------------------------------------------------------------- web

    private class Route(val method: String, val path: String, val body: List<Block>)

    /**
     * Starts a server and stays there until the program is stopped.
     *
     * Routes are gathered once, up front, so a request never has to re-evaluate the path slot, and
     * every request runs under [requestLock] - one at a time, sharing the program's variables the
     * way the rest of the language does.
     */
    private suspend fun runServer(block: Block) {
        val port = input(block, Slots.PORT).asNumber().toInt()
        val routes = block.body(Bodies.ROUTES)
            .filter { it.type == BlockTypes.SERVER_ROUTE }
            .map { route ->
                Route(
                    method = route.field(Fields.METHOD, "GET").uppercase(),
                    path = normalisePath(input(route, Slots.PATH).asText()),
                    body = route.body(Bodies.DO),
                )
            }
        if (routes.isEmpty()) {
            throw BlockError(block.id, "This web server has no routes. Put an \"on GET\" block inside it.")
        }

        val stopped = CompletableDeferred<Unit>()
        io.writeLine("Web server listening on http://localhost:$port - press Stop to end it.")
        routes.forEach { io.writeLine("  ${it.method} ${it.path}") }

        try {
            coroutineScope {
                val serving = launch {
                    web.serve(port) { request -> handleRequest(routes, request, stopped) }
                    // Serving returned by itself; do not leave the program waiting on a dead server.
                    stopped.complete(Unit)
                }
                stopped.await()
                serving.cancel()
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (unsupported: UnsupportedOperationException) {
            throw BlockError(block.id, unsupported.message ?: NoWebAccess.MESSAGE)
        } catch (failure: Exception) {
            throw BlockError(
                block.id,
                "Could not start a web server on port $port: ${failure.message ?: "it may already be in use"}",
            )
        }
        io.writeLine("Web server stopped.")
    }

    private suspend fun handleRequest(
        routes: List<Route>,
        request: WebRequest,
        stopped: CompletableDeferred<Unit>,
    ): WebReply = requestLock.withLock {
        val path = normalisePath(request.path)
        val route = routes.firstOrNull { it.method == request.method.uppercase() && it.path == path }
            ?: return@withLock WebReply(404, "No route for ${request.method} $path")

        val previousRequest = currentRequest
        val previousReply = currentReply
        currentRequest = request
        currentReply = null
        try {
            execSequence(route.body)
            currentReply ?: WebReply(200, "")
        } catch (_: StopSignal) {
            stopped.complete(Unit)
            currentReply ?: WebReply(200, "Stopping.")
        } catch (_: ReturnSignal) {
            currentReply ?: WebReply(200, "")
        } catch (_: BreakSignal) {
            currentReply ?: WebReply(200, "")
        } catch (_: ContinueSignal) {
            currentReply ?: WebReply(200, "")
        } catch (error: BlockError) {
            io.writeLine("Something went wrong handling $path: ${error.message}")
            WebReply(500, error.message)
        } finally {
            currentRequest = previousRequest
            currentReply = previousReply
        }
    }

    private fun requireRequest(block: Block) {
        if (currentRequest == null) {
            throw BlockError(block.id, "A respond block only works inside a route")
        }
    }

    private suspend fun fetch(block: Block, method: String, url: String, body: String?): WebResponse =
        try {
            web.request(method, url, body)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (unsupported: UnsupportedOperationException) {
            throw BlockError(block.id, unsupported.message ?: NoWebAccess.MESSAGE)
        } catch (failure: Exception) {
            throw BlockError(block.id, "Could not reach \"$url\": ${failure.message ?: "no reply"}")
        }

    /** Digs a value out of JSON with a dotted path, giving empty text when it is not there. */
    private fun jsonField(text: String, path: String): KValue {
        val root = try {
            Json.parseToJsonElement(text)
        } catch (_: Exception) {
            return KValue.EMPTY
        }
        var node: JsonElement = root
        for (segment in path.split('.').filter { it.isNotEmpty() }) {
            val next = when (node) {
                is JsonObject -> (node as JsonObject)[segment]
                is JsonArray -> segment.toIntOrNull()?.let { (node as JsonArray).getOrNull(it) }
                else -> null
            } ?: return KValue.EMPTY
            node = next
        }
        return jsonValue(node)
    }

    private fun jsonValue(element: JsonElement): KValue = when (element) {
        is JsonPrimitive -> when {
            element.isString -> KValue.Text(element.content)
            element.content == "true" -> KValue.Bool(true)
            element.content == "false" -> KValue.Bool(false)
            element.content == "null" -> KValue.EMPTY
            else -> element.content.toDoubleOrNull()?.let { KValue.Num(it) } ?: KValue.Text(element.content)
        }

        is JsonArray -> KValue.KList(element.map { jsonValue(it) }.toMutableList())
        else -> KValue.Text(element.toString())
    }

    private fun normalisePath(raw: String): String {
        val trimmed = raw.trim().substringBefore('?')
        val withSlash = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
        return if (withSlash.length > 1) withSlash.trimEnd('/') else withSlash
    }

    // --------------------------------------------------------------------- helpers

    private suspend fun input(block: Block, slot: String): KValue {
        block.inputs[slot]?.let { return eval(it) }
        val literal = block.fields[slot] ?: slotDefault(block, slot)
        return KValue.Text(literal)
    }

    private fun slotDefault(block: Block, slot: String): String =
        Catalog.specOrNull(block.type)
            ?.partsFor(block, workspace)
            ?.filterIsInstance<Part.Slot>()
            ?.firstOrNull { it.name == slot }
            ?.default
            .orEmpty()

    private suspend fun condition(block: Block, slot: String): Boolean = input(block, slot).asBool()

    private suspend fun numeric(block: Block, operation: (Double, Double) -> Double): KValue =
        KValue.Num(operation(input(block, Slots.A).asNumber(), input(block, Slots.B).asNumber()))

    private suspend fun compare(block: Block): Boolean {
        val a = input(block, Slots.A)
        val b = input(block, Slots.B)
        val numeric = a.looksNumeric() && b.looksNumeric()
        val order = if (numeric) {
            a.asNumber().compareTo(b.asNumber())
        } else {
            a.asText().compareTo(b.asText())
        }
        return when (block.field(Fields.OP, "=")) {
            "=" -> order == 0
            "≠" -> order != 0
            "<" -> order < 0
            ">" -> order > 0
            "≤" -> order <= 0
            "≥" -> order >= 0
            else -> false
        }
    }

    private fun valuesEqual(a: KValue, b: KValue): Boolean =
        if (a.looksNumeric() && b.looksNumeric()) a.asNumber() == b.asNumber() else a.asText() == b.asText()

    private fun listNamed(block: Block): MutableList<KValue> {
        val name = block.field(Fields.LIST, "items")
        return lists.getOrPut(name) { mutableListOf() }
    }

    private fun readVariable(name: String): KValue =
        frames.lastOrNull()?.get(name) ?: globals[name] ?: KValue.ZERO

    private fun setVariable(name: String, value: KValue) {
        val frame = frames.lastOrNull()
        if (frame != null && frame.containsKey(name)) {
            frame[name] = value
        } else {
            globals[name] = value
        }
    }

    private fun applyMathFunction(name: String, x: Double): Double = when (name) {
        "abs" -> abs(x)
        "sqrt" -> sqrt(x)
        "round" -> round(x)
        "floor" -> floor(x)
        "ceil" -> ceil(x)
        "sign" -> sign(x)
        "sin" -> sin(x)
        "cos" -> cos(x)
        "tan" -> tan(x)
        "ln" -> ln(x)
        "log10" -> log10(x)
        "exp" -> exp(x)
        else -> x
    }

    private suspend fun tick() {
        steps += 1
        if (steps > options.maxSteps) {
            throw BlockError(null, "The program ran for too long and was stopped after ${options.maxSteps} steps")
        }
        if (options.stepDelayMs > 0) {
            delay(options.stepDelayMs)
        } else if (steps % options.yieldEvery == 0L) {
            yield()
        }
    }
}
