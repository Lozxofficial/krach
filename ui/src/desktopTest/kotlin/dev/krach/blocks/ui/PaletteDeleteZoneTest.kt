package dev.krach.blocks.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import dev.krach.blocks.layout.LayoutMetrics
import dev.krach.blocks.layout.TextMeasure
import dev.krach.blocks.layout.TextRole
import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockTypes
import dev.krach.blocks.model.Script
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.model.newBlockId
import dev.krach.blocks.project.InMemoryProjectStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private object FixedText : TextMeasure {
    override fun width(text: String, role: TextRole): Float = text.length * 7f
    override fun height(role: TextRole): Float = 14f
}

/**
 * Dragging a block back onto the palette throws it away. The palette folds away on a phone, and
 * when it does the strip it used to occupy has to become ordinary canvas again - so the rule is
 * that there is a delete zone only while there is a palette under it.
 */
class PaletteDeleteZoneTest {

    /** Where the palette sits while it is shown: the left 200 points of the window. */
    private val paletteRect = Rect(left = 0f, top = 0f, right = 200f, bottom = 800f)

    private fun editor(): EditorState {
        val workspace = Workspace(
            name = "test",
            scripts = listOf(
                Script("s1", x = 300.0, y = 100.0, blocks = listOf(Block(newBlockId(), BlockTypes.ON_START))),
            ),
        )
        val state = EditorState(
            initial = workspace,
            store = InMemoryProjectStore(),
            scope = CoroutineScope(Dispatchers.Unconfined),
        )
        state.configureLayout(LayoutMetrics(), FixedText)
        // The canvas begins where the palette ends, so canvas-local x 0 is root x 200.
        state.canvasOrigin = Offset(paletteRect.right, 0f)
        state.canvasSize = Size(700f, 800f)
        return state
    }

    /** Grabs the block and hauls it over the left edge, where the palette is or was. */
    private fun EditorState.dragBlockOntoTheLeftEdge() {
        assertTrue(startCanvasDrag(Offset(350f, 125f)), "expected to grab the block")
        dragBy(Offset(-400f, 0f))
    }

    @Test
    fun `dropping on the palette deletes the block`() {
        val state = editor()
        state.deleteZone = paletteRect

        state.dragBlockOntoTheLeftEdge()
        assertTrue(state.drag?.overDeleteZone == true, "the palette should be showing the delete hint")
        state.endDrag()

        assertTrue(state.workspace.scripts.isEmpty(), "the block should be gone")
    }

    @Test
    fun `with the palette folded away the same drag keeps the block`() {
        val state = editor()
        val blockId = state.workspace.scripts.single().blocks.single().id
        // What hiding the palette does: the zone goes with the thing that owned it.
        state.deleteZone = null

        state.dragBlockOntoTheLeftEdge()
        assertFalse(state.drag?.overDeleteZone == true, "nothing is there to drop onto")
        state.endDrag()

        assertNotNull(state.workspace.findBlock(blockId), "the block should have survived the drag")
    }

    @Test
    fun `undo brings back a block dropped on the palette`() {
        val state = editor()
        val blockId = state.workspace.scripts.single().blocks.single().id
        state.deleteZone = paletteRect

        state.dragBlockOntoTheLeftEdge()
        state.endDrag()
        state.undo()

        assertNotNull(state.workspace.findBlock(blockId), "deleting by drag should be undoable")
    }
}
