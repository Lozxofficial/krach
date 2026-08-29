package dev.krach.blocks

import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockTypes
import dev.krach.blocks.model.Bodies
import dev.krach.blocks.model.Fields
import dev.krach.blocks.model.Script
import dev.krach.blocks.model.Slots
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.model.newBlockId
import dev.krach.blocks.project.Samples
import dev.krach.blocks.runtime.Interpreter
import dev.krach.blocks.runtime.RecordingIo
import dev.krach.blocks.runtime.RunOptions
import dev.krach.blocks.runtime.RunResult
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InterpreterTest {

    @Test
    fun helloSamplePrintsCountdown() = runTest {
        val io = run(Samples.helloBlocks())
        assertEquals(
            listOf(
                "Hello from Krach Blocks!",
                "count is 1",
                "count is 2",
                "count is 3",
                "count is 4",
                "count is 5",
                "That is all.",
            ),
            io.lines,
        )
    }

    @Test
    fun fizzBuzzSampleIsCorrect() = runTest {
        val io = run(Samples.fizzBuzz())
        assertEquals(20, io.lines.size)
        assertEquals("1", io.lines[0])
        assertEquals("Fizz", io.lines[2])
        assertEquals("Buzz", io.lines[4])
        assertEquals("FizzBuzz", io.lines[14])
        assertEquals("Buzz", io.lines[19])
    }

    @Test
    fun listsSampleWalksTheList() = runTest {
        val io = run(Samples.shoppingList())
        assertEquals(
            listOf(
                "You need 3 things:",
                " - apples",
                " - bread",
                " - coffee",
                "Do not forget the coffee.",
            ),
            io.lines,
        )
    }

    @Test
    fun functionsSampleCallsAndReturns() = runTest {
        val io = run(Samples.functions())
        assertEquals("Hello, world!", io.lines.first())
        assertEquals("3 squared is 9", io.lines[3])
        assertEquals(6, io.lines.size)
    }

    @Test
    fun askAndAnswerRoundTrip() = runTest {
        val program = workspace(
            listOf("name"),
            b(BlockTypes.ON_START),
            b(BlockTypes.ASK).lit(Slots.PROMPT, "Who?"),
            b(BlockTypes.PRINTLN).slot(Slots.MESSAGE, b(BlockTypes.ANSWER)),
        )
        val io = RecordingIo(answers = listOf("Ada"))
        Interpreter(program, io).run()
        assertEquals(listOf("Ada"), io.lines)
    }

    @Test
    fun guessTheNumberTerminates() = runTest {
        val io = RecordingIo(answers = (1..100).map { it.toString() })
        val result = Interpreter(Samples.guessTheNumber(), io, random = Random(7)).run()
        assertEquals(RunResult.Completed, result)
        assertTrue(io.lines.last().startsWith("Got it in "), "unexpected ending: ${io.lines.last()}")
    }

    @Test
    fun breakLeavesTheLoopEarly() = runTest {
        val program = workspace(
            listOf("count"),
            b(BlockTypes.ON_START),
            b(BlockTypes.FOR_RANGE, Fields.VAR to "count")
                .lit(Slots.FROM, "1").lit(Slots.TO, "10")
                .body(
                    Bodies.DO,
                    b(BlockTypes.IF)
                        .slot(
                            Slots.COND,
                            b(BlockTypes.COMPARE, Fields.OP to ">")
                                .slot(Slots.A, b(BlockTypes.VAR_GET, Fields.VAR to "count"))
                                .lit(Slots.B, "3"),
                        )
                        .body(Bodies.THEN, b(BlockTypes.BREAK)),
                    b(BlockTypes.PRINTLN).slot(Slots.MESSAGE, b(BlockTypes.VAR_GET, Fields.VAR to "count")),
                ),
        )
        assertEquals(listOf("1", "2", "3"), run(program).lines)
    }

    @Test
    fun continueSkipsTheRestOfTheTurn() = runTest {
        val program = workspace(
            listOf("count"),
            b(BlockTypes.ON_START),
            b(BlockTypes.FOR_RANGE, Fields.VAR to "count")
                .lit(Slots.FROM, "1").lit(Slots.TO, "5")
                .body(
                    Bodies.DO,
                    b(BlockTypes.IF)
                        .slot(
                            Slots.COND,
                            b(BlockTypes.COMPARE, Fields.OP to "=")
                                .slot(
                                    Slots.A,
                                    b(BlockTypes.MOD)
                                        .slot(Slots.A, b(BlockTypes.VAR_GET, Fields.VAR to "count"))
                                        .lit(Slots.B, "2"),
                                )
                                .lit(Slots.B, "0"),
                        )
                        .body(Bodies.THEN, b(BlockTypes.CONTINUE)),
                    b(BlockTypes.PRINTLN).slot(Slots.MESSAGE, b(BlockTypes.VAR_GET, Fields.VAR to "count")),
                ),
        )
        assertEquals(listOf("1", "3", "5"), run(program).lines)
    }

    @Test
    fun numbersPrintWithoutTrailingZeros() = runTest {
        val program = workspace(
            emptyList(),
            b(BlockTypes.ON_START),
            b(BlockTypes.PRINTLN).slot(
                Slots.MESSAGE,
                b(BlockTypes.DIV).lit(Slots.A, "7").lit(Slots.B, "2"),
            ),
            b(BlockTypes.PRINTLN).slot(
                Slots.MESSAGE,
                b(BlockTypes.DIV).lit(Slots.A, "8").lit(Slots.B, "2"),
            ),
        )
        assertEquals(listOf("3.5", "4"), run(program).lines)
    }

    @Test
    fun comparisonsUseNumbersWhenBothSidesLookNumeric() = runTest {
        val program = workspace(
            emptyList(),
            b(BlockTypes.ON_START),
            // "10" vs "9" compares as 10 > 9, not as text where "1" < "9".
            b(BlockTypes.PRINTLN).slot(
                Slots.MESSAGE,
                b(BlockTypes.COMPARE, Fields.OP to ">").lit(Slots.A, "10").lit(Slots.B, "9"),
            ),
            b(BlockTypes.PRINTLN).slot(
                Slots.MESSAGE,
                b(BlockTypes.COMPARE, Fields.OP to "<").lit(Slots.A, "apple").lit(Slots.B, "banana"),
            ),
        )
        assertEquals(listOf("true", "true"), run(program).lines)
    }

    @Test
    fun runawayProgramsAreStopped() = runTest {
        val program = workspace(
            emptyList(),
            b(BlockTypes.ON_START),
            b(BlockTypes.WHILE)
                .slot(Slots.COND, b(BlockTypes.BOOL, Fields.VALUE to "true"))
                .body(Bodies.DO, b(BlockTypes.VAR_CHANGE, Fields.VAR to "count").lit(Slots.VALUE, "1")),
        )
        val result = Interpreter(program, RecordingIo(), RunOptions(maxSteps = 500)).run()
        assertTrue(result is RunResult.Failed, "expected a failure, got $result")
        assertTrue(result.message.contains("too long"), result.message)
    }

    @Test
    fun callingAMissingFunctionPointsAtTheBlock() = runTest {
        val call = b(BlockTypes.CALL, Fields.NAME to "nope")
        val program = workspace(emptyList(), b(BlockTypes.ON_START), call)
        val result = Interpreter(program, RecordingIo()).run()
        assertTrue(result is RunResult.Failed)
        assertEquals(call.id, result.blockId)
    }

    @Test
    fun looseStacksRunWhenThereIsNoHatBlock() = runTest {
        val program = Workspace(
            name = "loose",
            scripts = listOf(Script(newBlockId("s"), 0.0, 0.0, listOf(b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "hi")))),
        )
        assertEquals(listOf("hi"), run(program).lines)
    }

    @Test
    fun stopProgramEndsEverything() = runTest {
        val program = workspace(
            emptyList(),
            b(BlockTypes.ON_START),
            b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "one"),
            b(BlockTypes.STOP),
            b(BlockTypes.PRINTLN).lit(Slots.MESSAGE, "two"),
        )
        val io = RecordingIo()
        assertEquals(RunResult.Stopped, Interpreter(program, io).run())
        assertEquals(listOf("one"), io.lines)
    }

    // ------------------------------------------------------------------- helpers

    private suspend fun run(workspace: Workspace): RecordingIo {
        val io = RecordingIo()
        val result = Interpreter(workspace, io, random = Random(1)).run()
        assertTrue(
            result is RunResult.Completed || result is RunResult.Stopped,
            "program did not finish cleanly: $result",
        )
        return io
    }

    private fun workspace(variables: List<String>, vararg blocks: Block) = Workspace(
        name = "test",
        variables = variables,
        lists = listOf("items"),
        scripts = listOf(Script(newBlockId("s"), 0.0, 0.0, blocks.toList())),
    )

    private fun b(type: String, vararg fields: Pair<String, String>) =
        Block(newBlockId(), type, fields.toMap())

    private fun Block.slot(name: String, child: Block) = withInput(name, child)

    private fun Block.lit(name: String, value: String) = withField(name, value)

    private fun Block.body(name: String, vararg blocks: Block) = withBody(name, blocks.toList())
}
