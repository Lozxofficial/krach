package dev.krach.blocks

import dev.krach.blocks.editor.DragResolver
import dev.krach.blocks.layout.BlockLayouter
import dev.krach.blocks.layout.DropTarget
import dev.krach.blocks.layout.LayoutMetrics
import dev.krach.blocks.layout.Pt
import dev.krach.blocks.layout.TextMeasure
import dev.krach.blocks.layout.TextRole
import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockTypes
import dev.krach.blocks.model.Bodies
import dev.krach.blocks.model.Catalog
import dev.krach.blocks.model.Script
import dev.krach.blocks.model.Slots
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.model.newBlockId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private object FixedText : TextMeasure {
    override fun width(text: String, role: TextRole): Float = text.length * 7f
    override fun height(role: TextRole): Float = 14f
}

/**
 * The drag-and-drop round trip, exercised exactly the way the editor drives it: lift a stack out,
 * find the target nearest to where it is being held, and drop it back.
 */
class DragResolverTest {

    private val metrics = LayoutMetrics()

    private fun b(type: String) = Block(newBlockId(), type)

    private fun workspaceOf(vararg blocks: Block, x: Double = 0.0, y: Double = 0.0) = Workspace(
        name = "test",
        scripts = listOf(Script("script1", x, y, blocks.toList())),
    )

    private fun layout(workspace: Workspace) =
        BlockLayouter(workspace, metrics, FixedText).layoutWorkspace()

    @Test
    fun aStackSnapsIntoTheGapItIsHeldOver() {
        val first = b(BlockTypes.PRINTLN)
        val second = b(BlockTypes.PRINTLN)
        val loose = b(BlockTypes.PRINT)
        val workspace = workspaceOf(first, second).let {
            it.copy(scripts = it.scripts + Script("script2", 400.0, 400.0, listOf(loose)))
        }

        val lift = DragResolver.lift(workspace, loose.id)
        assertEquals(listOf(loose.id), lift.blocks.map { it.id })

        val laid = layout(lift.workspace)
        val gap = laid.scripts.single().blocks[1].rect
        val anchor = Pt(gap.x + 5f, gap.y + 4f)
        val target = DragResolver.targetFor(laid, lift.blocks, anchor, metrics.snapRadius)
        assertNotNull(target)

        val drop = DragResolver.drop(lift.workspace, lift.blocks, target, anchor)
        assertEquals(
            listOf(first.id, loose.id, second.id),
            drop.workspace.scripts.single().blocks.map { it.id },
        )
        assertEquals(loose.id, drop.selectedId)
    }

    @Test
    fun aStackSnapsIntoAnEmptyMouth() {
        val loop = b(BlockTypes.REPEAT).withBody(Bodies.DO, emptyList())
        val loose = b(BlockTypes.PRINTLN)
        val workspace = workspaceOf(loop).let {
            it.copy(scripts = it.scripts + Script("script2", 500.0, 500.0, listOf(loose)))
        }

        val lift = DragResolver.lift(workspace, loose.id)
        val laid = layout(lift.workspace)
        val mouth = laid.scripts.single().blocks.single().bodies.single().rect
        val anchor = Pt(mouth.x + 3f, mouth.y + 3f)

        val target = DragResolver.targetFor(laid, lift.blocks, anchor, metrics.snapRadius)
        assertTrue(target is DropTarget.Sequence && target.bodyName == Bodies.DO, "got $target")

        val drop = DragResolver.drop(lift.workspace, lift.blocks, target, anchor)
        assertEquals(
            listOf(loose.id),
            drop.workspace.findBlock(loop.id)!!.body(Bodies.DO).map { it.id },
        )
        assertEquals(1, drop.workspace.scripts.size, "the loose script should be gone")
    }

    @Test
    fun anExpressionSnapsIntoASlot() {
        val print = b(BlockTypes.PRINTLN)
        val reporter = b(BlockTypes.VAR_GET)
        val workspace = workspaceOf(print).let {
            it.copy(scripts = it.scripts + Script("script2", 600.0, 600.0, listOf(reporter)))
        }

        val lift = DragResolver.lift(workspace, reporter.id)
        val laid = layout(lift.workspace)
        val slot = laid.scripts.single().blocks.single().bars.single().items.last().rect
        val anchor = Pt(slot.x + 2f, slot.y + 2f)

        val target = DragResolver.targetFor(laid, lift.blocks, anchor, metrics.snapRadius)
        assertTrue(target is DropTarget.Slot, "got $target")

        val drop = DragResolver.drop(lift.workspace, lift.blocks, target, anchor)
        assertEquals(
            reporter.id,
            drop.workspace.findBlock(print.id)!!.inputs[Slots.MESSAGE]?.id,
        )
    }

    @Test
    fun droppingOntoAFilledSlotKeepsWhatWasThere() {
        val existing = b(BlockTypes.VAR_GET)
        val print = b(BlockTypes.PRINTLN).withInput(Slots.MESSAGE, existing)
        val replacement = b(BlockTypes.ANSWER)
        val workspace = workspaceOf(print).let {
            it.copy(scripts = it.scripts + Script("script2", 600.0, 600.0, listOf(replacement)))
        }

        val lift = DragResolver.lift(workspace, replacement.id)
        val laid = layout(lift.workspace)
        val slot = laid.scripts.single().blocks.single().bars.single().items.last().rect
        val anchor = Pt(slot.x, slot.y)
        val target = DragResolver.targetFor(laid, lift.blocks, anchor, metrics.snapRadius)

        val drop = DragResolver.drop(lift.workspace, lift.blocks, target, anchor)
        assertEquals(replacement.id, drop.workspace.findBlock(print.id)!!.inputs[Slots.MESSAGE]?.id)
        assertNotNull(drop.workspace.findBlock(existing.id), "the displaced block should still exist")
    }

    @Test
    fun droppingInEmptySpaceLeavesTheStackWhereItWasPut() {
        val loose = b(BlockTypes.PRINTLN)
        val workspace = workspaceOf(loose)

        val lift = DragResolver.lift(workspace, loose.id)
        val anchor = Pt(320f, 240f)
        val target = DragResolver.targetFor(layout(lift.workspace), lift.blocks, anchor, metrics.snapRadius)
        assertNull(target)

        val drop = DragResolver.drop(lift.workspace, lift.blocks, target, anchor)
        val script = drop.workspace.scripts.single()
        assertEquals(320.0, script.x)
        assertEquals(240.0, script.y)
        assertEquals(listOf(loose.id), script.blocks.map { it.id })
    }

    @Test
    fun draggingAMiddleBlockCarriesTheRestOfTheStack() {
        val first = b(BlockTypes.PRINTLN)
        val second = b(BlockTypes.PRINT)
        val third = b(BlockTypes.CLEAR_OUTPUT)
        val workspace = workspaceOf(first, second, third)

        val lift = DragResolver.lift(workspace, second.id)
        assertEquals(listOf(second.id, third.id), lift.blocks.map { it.id })

        val drop = DragResolver.drop(lift.workspace, lift.blocks, null, Pt(500f, 500f))
        assertEquals(2, drop.workspace.scripts.size)
        assertEquals(listOf(first.id), drop.workspace.scripts.first().blocks.map { it.id })
    }

    @Test
    fun aHatNeverSnapsOntoAnExistingStack() {
        val existing = b(BlockTypes.PRINTLN)
        val hat = b(BlockTypes.ON_START)
        val workspace = workspaceOf(existing).let {
            it.copy(scripts = it.scripts + Script("script2", 700.0, 700.0, listOf(hat)))
        }

        val lift = DragResolver.lift(workspace, hat.id)
        val laid = layout(lift.workspace)
        val top = laid.scripts.single().blocks.single().rect
        val anchor = Pt(top.x, top.y)

        assertNull(DragResolver.targetFor(laid, lift.blocks, anchor, metrics.snapRadius))
    }

    @Test
    fun everyBlockCanBeDroppedOntoAnEmptyCanvas() {
        var workspace = Workspace(name = "empty")
        Catalog.specs.forEach { spec ->
            val block = spec.instantiate()
            val drop = DragResolver.drop(workspace, listOf(block), null, Pt(10f, 10f))
            assertNotNull(drop.workspace.findBlock(block.id), "${spec.type} did not land")
            workspace = drop.workspace
        }
        assertEquals(Catalog.specs.size, workspace.scripts.size)
    }
}
