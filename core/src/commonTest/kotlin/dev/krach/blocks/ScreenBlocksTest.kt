package dev.krach.blocks

import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockTypes
import dev.krach.blocks.model.Bodies
import dev.krach.blocks.model.Fields
import dev.krach.blocks.model.Script
import dev.krach.blocks.model.Slots
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.model.newBlockId
import dev.krach.blocks.runtime.Interpreter
import dev.krach.blocks.runtime.RecordingIo
import dev.krach.blocks.runtime.RunResult
import dev.krach.blocks.screen.UiEvent
import dev.krach.blocks.screen.UiHost
import dev.krach.blocks.screen.UiNode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Shows a screen, replays a scripted set of presses, and keeps every screen it was handed. */
private class FakeScreens(private val events: List<UiEvent> = emptyList()) : UiHost {
    val screens = mutableListOf<UiNode>()

    override suspend fun show(initial: UiNode, handle: suspend (UiEvent) -> UiNode) {
        screens += initial
        events.forEach { screens += handle(it) }
    }

    /** The most recent screen, which is the one a person would be looking at. */
    val current: UiNode get() = screens.last()
}

class ScreenBlocksTest {

    private fun b(type: String, vararg fields: Pair<String, String>) =
        Block(newBlockId(), type, fields.toMap())

    private fun Block.slot(name: String, child: Block) = withInput(name, child)

    private fun Block.lit(name: String, value: String) = withField(name, value)

    private fun Block.body(name: String, vararg blocks: Block) = withBody(name, blocks.toList())

    private fun program(variables: List<String>, vararg blocks: Block) = Workspace(
        name = "screen test",
        variables = variables,
        lists = listOf("items"),
        scripts = listOf(Script(newBlockId("s"), 0.0, 0.0, blocks.toList())),
    )

    private suspend fun run(workspace: Workspace, host: UiHost): RecordingIo {
        val io = RecordingIo()
        val result = Interpreter(workspace, io, screens = host).run()
        assertTrue(result is RunResult.Completed, "did not finish cleanly: $result")
        return io
    }

    private fun texts(node: UiNode): List<String> =
        node.selfAndDescendants().filterIsInstance<UiNode.Text>().map { it.text }

    @Test
    fun aScreenBecomesATreeOfWhatToDraw() = runTest {
        val host = FakeScreens()
        run(
            program(
                listOf("count"),
                b(BlockTypes.ON_START),
                b(BlockTypes.UI_SCREEN).body(
                    Bodies.DO,
                    b(BlockTypes.UI_HEADING).lit(Slots.MESSAGE, "My app"),
                    b(BlockTypes.UI_TEXT).lit(Slots.MESSAGE, "Hello there"),
                    b(BlockTypes.UI_SPACE),
                ),
            ),
            host,
        )

        val screen = host.current
        assertTrue(screen is UiNode.Column)
        assertEquals(listOf("My app", "Hello there"), texts(screen))
        assertEquals(true, screen.children.filterIsInstance<UiNode.Text>().first().heading)
        assertTrue(screen.children.any { it is UiNode.Space })
    }

    @Test
    fun aNestedRowKeepsItsChildrenInOrder() = runTest {
        val host = FakeScreens()
        run(
            program(
                emptyList(),
                b(BlockTypes.ON_START),
                b(BlockTypes.UI_SCREEN).body(
                    Bodies.DO,
                    b(BlockTypes.UI_ROW).body(
                        Bodies.DO,
                        b(BlockTypes.UI_TEXT).lit(Slots.MESSAGE, "left"),
                        b(BlockTypes.UI_COLUMN).body(
                            Bodies.DO,
                            b(BlockTypes.UI_TEXT).lit(Slots.MESSAGE, "top"),
                            b(BlockTypes.UI_TEXT).lit(Slots.MESSAGE, "bottom"),
                        ),
                    ),
                ),
            ),
            host,
        )

        val screen = host.current as UiNode.Column
        val row = screen.children.single() as UiNode.Row
        assertEquals("left", (row.children[0] as UiNode.Text).text)
        val column = row.children[1] as UiNode.Column
        assertEquals(listOf("top", "bottom"), column.children.map { (it as UiNode.Text).text })
    }

    @Test
    fun pressingAButtonRunsItsBlocksAndRedrawsTheScreen() = runTest {
        val button = b(BlockTypes.UI_BUTTON)
            .lit(Slots.LABEL, "Add one")
            .body(Bodies.DO, b(BlockTypes.VAR_CHANGE, Fields.VAR to "count").lit(Slots.VALUE, "1"))
        val host = FakeScreens(listOf(UiEvent(button.id), UiEvent(button.id), UiEvent(button.id)))

        run(
            program(
                listOf("count"),
                b(BlockTypes.ON_START),
                b(BlockTypes.VAR_SET, Fields.VAR to "count").lit(Slots.VALUE, "0"),
                b(BlockTypes.UI_SCREEN).body(
                    Bodies.DO,
                    button,
                    b(BlockTypes.UI_TEXT)
                        .slot(Slots.MESSAGE, b(BlockTypes.VAR_GET, Fields.VAR to "count")),
                ),
            ),
            host,
        )

        // First screen plus one per press, each showing the count after that press.
        assertEquals(4, host.screens.size)
        assertEquals(listOf("0", "1", "2", "3"), host.screens.map { texts(it).single() })
    }

    @Test
    fun typingIntoAnInputSetsTheVariableAndShowsItBack() = runTest {
        val input = b(BlockTypes.UI_INPUT, Fields.VAR to "name").lit(Slots.LABEL, "Your name")
        val host = FakeScreens(listOf(UiEvent(input.id, "Ada")))

        run(
            program(
                listOf("name"),
                b(BlockTypes.ON_START),
                b(BlockTypes.VAR_SET, Fields.VAR to "name").lit(Slots.VALUE, ""),
                b(BlockTypes.UI_SCREEN).body(
                    Bodies.DO,
                    input,
                    b(BlockTypes.UI_TEXT).slot(
                        Slots.MESSAGE,
                        b(BlockTypes.TEXT_JOIN)
                            .lit(Slots.A, "Hello, ")
                            .slot(Slots.B, b(BlockTypes.VAR_GET, Fields.VAR to "name")),
                    ),
                ),
            ),
            host,
        )

        val field = host.current.selfAndDescendants().filterIsInstance<UiNode.Field>().single()
        assertEquals("Ada", field.value)
        assertEquals("Your name", field.label)
        assertEquals(listOf("Hello, Ada"), texts(host.current))
    }

    @Test
    fun aDrawingBlockOutsideAScreenSaysSo() = runTest {
        val text = b(BlockTypes.UI_TEXT).lit(Slots.MESSAGE, "stray")
        val result = Interpreter(
            program(emptyList(), b(BlockTypes.ON_START), text),
            RecordingIo(),
            screens = FakeScreens(),
        ).run()

        assertTrue(result is RunResult.Failed)
        assertEquals(text.id, result.blockId)
        assertTrue(result.message.contains("show screen"), result.message)
    }

    @Test
    fun withNothingToDrawOnTheBlockExplainsItself() = runTest {
        val screen = b(BlockTypes.UI_SCREEN).body(
            Bodies.DO,
            b(BlockTypes.UI_TEXT).lit(Slots.MESSAGE, "hi"),
        )
        val result = Interpreter(
            program(emptyList(), b(BlockTypes.ON_START), screen),
            RecordingIo(),
        ).run()

        assertTrue(result is RunResult.Failed)
        assertTrue(result.message.contains("cannot show a screen"), result.message)
    }
}
