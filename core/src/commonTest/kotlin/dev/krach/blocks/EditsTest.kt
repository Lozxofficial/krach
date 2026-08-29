package dev.krach.blocks

import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockTypes
import dev.krach.blocks.model.Bodies
import dev.krach.blocks.model.Catalog
import dev.krach.blocks.model.Edits
import dev.krach.blocks.model.Script
import dev.krach.blocks.model.Slots
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.model.newBlockId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditsTest {

    private fun b(type: String) = Block(newBlockId(), type)

    private fun workspaceOf(vararg blocks: Block) = Workspace(
        name = "test",
        scripts = listOf(Script("script1", 10.0, 20.0, blocks.toList())),
    )

    @Test
    fun draggingAStatementTakesTheBlocksBelowIt() {
        val first = b(BlockTypes.PRINTLN)
        val second = b(BlockTypes.PRINTLN)
        val third = b(BlockTypes.PRINTLN)
        val workspace = workspaceOf(first, second, third)

        val (remaining, extracted) = Edits.extract(workspace, second.id)

        assertEquals(listOf(second.id, third.id), extracted.map { it.id })
        assertEquals(listOf(first.id), remaining.scripts.single().blocks.map { it.id })
    }

    @Test
    fun draggingAnExpressionTakesOnlyItself() {
        val inner = b(BlockTypes.VAR_GET)
        val print = b(BlockTypes.PRINTLN).withInput(Slots.MESSAGE, inner)
        val workspace = workspaceOf(print)

        val (remaining, extracted) = Edits.extract(workspace, inner.id)

        assertEquals(listOf(inner.id), extracted.map { it.id })
        assertNull(remaining.findBlock(inner.id))
        assertTrue(remaining.findBlock(print.id)!!.inputs.isEmpty())
    }

    @Test
    fun blocksCanBeExtractedFromInsideAMouth() {
        val inner = b(BlockTypes.PRINTLN)
        val loop = b(BlockTypes.REPEAT).withBody(Bodies.DO, listOf(inner))
        val workspace = workspaceOf(loop)

        val (remaining, extracted) = Edits.extract(workspace, inner.id)

        assertEquals(listOf(inner.id), extracted.map { it.id })
        assertTrue(remaining.findBlock(loop.id)!!.body(Bodies.DO).isEmpty())
    }

    @Test
    fun insertingIntoAMouthPutsBlocksInOrder() {
        val existing = b(BlockTypes.PRINTLN)
        val loop = b(BlockTypes.REPEAT).withBody(Bodies.DO, listOf(existing))
        val workspace = workspaceOf(loop)
        val fresh = b(BlockTypes.PRINT)

        val updated = Edits.insertIntoBody(workspace, loop.id, Bodies.DO, 0, listOf(fresh))

        assertEquals(
            listOf(fresh.id, existing.id),
            updated.findBlock(loop.id)!!.body(Bodies.DO).map { it.id },
        )
    }

    @Test
    fun deletingOneBlockKeepsTheStackBelowIt() {
        val first = b(BlockTypes.PRINTLN)
        val second = b(BlockTypes.PRINTLN)
        val third = b(BlockTypes.PRINTLN)
        val workspace = workspaceOf(first, second, third)

        val updated = Edits.deleteBlock(workspace, second.id)

        assertEquals(listOf(first.id, third.id), updated.scripts.single().blocks.map { it.id })
    }

    @Test
    fun deletingAStackRemovesEverythingBelow() {
        val first = b(BlockTypes.PRINTLN)
        val second = b(BlockTypes.PRINTLN)
        val workspace = workspaceOf(first, second)

        val updated = Edits.deleteStack(workspace, first.id)

        assertTrue(updated.scripts.isEmpty(), "an empty script should not survive")
    }

    @Test
    fun emptyScriptsAreDroppedAfterRemoval() {
        val only = b(BlockTypes.PRINTLN)
        val (remaining, _) = Edits.extract(workspaceOf(only), only.id)
        assertTrue(remaining.scripts.isEmpty())
    }

    @Test
    fun fieldsAndSlotsUpdateInPlaceDeepInTheTree() {
        val target = b(BlockTypes.PRINTLN)
        val loop = b(BlockTypes.REPEAT).withBody(Bodies.DO, listOf(target))
        val workspace = workspaceOf(loop)

        val withField = Edits.setField(workspace, target.id, Slots.MESSAGE, "hi")
        assertEquals("hi", withField.findBlock(target.id)!!.field(Slots.MESSAGE))

        val child = b(BlockTypes.VAR_GET)
        val withSlot = Edits.setSlot(withField, target.id, Slots.MESSAGE, child)
        assertEquals(child.id, withSlot.findBlock(target.id)!!.inputs[Slots.MESSAGE]?.id)
    }

    @Test
    fun freshIdsRewritesTheWholeSubtree() {
        val inner = b(BlockTypes.VAR_GET)
        val nested = b(BlockTypes.PRINTLN).withInput(Slots.MESSAGE, inner)
        val loop = b(BlockTypes.REPEAT).withBody(Bodies.DO, listOf(nested))

        val copy = loop.freshIds()
        val originalIds = loop.selfAndDescendants().map { it.id }.toSet()
        val copyIds = copy.selfAndDescendants().map { it.id }.toSet()

        assertEquals(3, copyIds.size)
        assertTrue(originalIds.intersect(copyIds).isEmpty(), "ids should not be shared with the original")
    }

    @Test
    fun everyCatalogBlockCanBeInstantiated() {
        Catalog.specs.forEach { spec ->
            val block = spec.instantiate()
            assertEquals(spec.type, block.type)
            spec.parts.filterIsInstance<dev.krach.blocks.model.Part.Body>().forEach { body ->
                assertTrue(block.bodies.containsKey(body.name), "${spec.type} is missing mouth ${body.name}")
            }
        }
    }

    @Test
    fun variablesAndListsAreAddedWithoutDuplicates() {
        var workspace = Workspace(name = "test", variables = emptyList(), lists = emptyList())
        workspace = Edits.addVariable(workspace, "score")
        workspace = Edits.addVariable(workspace, "score")
        workspace = Edits.addVariable(workspace, "  ")
        assertEquals(listOf("score"), workspace.variables)

        workspace = Edits.addList(workspace, "names")
        workspace = Edits.addList(workspace, "names")
        assertEquals(listOf("names"), workspace.lists)
    }
}
