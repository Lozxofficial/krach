package dev.krach.blocks

import dev.krach.blocks.layout.BlockLayouter
import dev.krach.blocks.layout.DropTarget
import dev.krach.blocks.layout.Hit
import dev.krach.blocks.layout.LayoutMetrics
import dev.krach.blocks.layout.Pt
import dev.krach.blocks.layout.TextMeasure
import dev.krach.blocks.layout.TextRole
import dev.krach.blocks.layout.accepts
import dev.krach.blocks.layout.dropTargets
import dev.krach.blocks.layout.hitTest
import dev.krach.blocks.layout.nearestTo
import dev.krach.blocks.model.Block
import dev.krach.blocks.model.BlockTypes
import dev.krach.blocks.model.Bodies
import dev.krach.blocks.model.Catalog
import dev.krach.blocks.model.Script
import dev.krach.blocks.model.Slots
import dev.krach.blocks.model.Workspace
import dev.krach.blocks.model.newBlockId
import dev.krach.blocks.project.Samples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every character is 7 wide and every line 14 tall, so expected sizes stay easy to reason about. */
private object FakeText : TextMeasure {
    override fun width(text: String, role: TextRole): Float = text.length * 7f
    override fun height(role: TextRole): Float = 14f
}

class LayoutTest {

    private val metrics = LayoutMetrics()

    private fun b(type: String) = Block(newBlockId(), type)

    private fun workspaceOf(vararg blocks: Block, x: Double = 100.0, y: Double = 50.0) = Workspace(
        name = "test",
        scripts = listOf(Script("script1", x, y, blocks.toList())),
    )

    private fun layout(workspace: Workspace) =
        BlockLayouter(workspace, metrics, FakeText).layoutWorkspace()

    @Test
    fun aStackIsLaidOutTopToBottom() {
        val first = b(BlockTypes.PRINTLN)
        val second = b(BlockTypes.PRINT)
        val laid = layout(workspaceOf(first, second)).scripts.single()

        assertEquals(100f, laid.blocks[0].rect.x)
        assertEquals(50f, laid.blocks[0].rect.y)
        assertEquals(laid.blocks[0].rect.bottom, laid.blocks[1].rect.y)
        assertEquals(laid.rect.height, laid.blocks.sumOf { it.rect.height.toDouble() }.toFloat())
    }

    @Test
    fun aCBlockWrapsItsMouthContents() {
        val inner = b(BlockTypes.PRINTLN)
        val loop = b(BlockTypes.REPEAT).withBody(Bodies.DO, listOf(inner))
        val laid = layout(workspaceOf(loop)).scripts.single().blocks.single()

        assertEquals(1, laid.bodies.size)
        val body = laid.bodies.single()
        val innerLayout = body.blocks.single()

        assertEquals(laid.rect.x + metrics.cIndent, body.rect.x, "the mouth should be indented")
        assertEquals(innerLayout.rect.height, body.rect.height)
        assertTrue(laid.rect.height > body.rect.height, "the C block must be taller than its contents")
        // Top bar, mouth, closing bar.
        assertEquals(2, laid.bars.size)
        assertEquals(metrics.closingBarHeight, laid.bars.last().rect.height)
    }

    @Test
    fun anEmptyMouthStillHasHeight() {
        val loop = b(BlockTypes.REPEAT).withBody(Bodies.DO, emptyList())
        val laid = layout(workspaceOf(loop)).scripts.single().blocks.single()
        assertEquals(metrics.emptyBodyHeight, laid.bodies.single().rect.height)
    }

    @Test
    fun ifElseHasTwoMouthsAndThreeBars() {
        val block = b(BlockTypes.IF_ELSE)
        val laid = layout(workspaceOf(block)).scripts.single().blocks.single()
        assertEquals(2, laid.bodies.size)
        assertEquals(3, laid.bars.size)
        assertTrue(laid.bodies[0].rect.bottom <= laid.bodies[1].rect.y)
    }

    @Test
    fun aNestedExpressionSitsInsideItsSlot() {
        val inner = b(BlockTypes.VAR_GET)
        val print = b(BlockTypes.PRINTLN).withInput(Slots.MESSAGE, inner)
        val laid = layout(workspaceOf(print)).scripts.single().blocks.single()

        val innerLayout = laid.selfAndDescendants().first { it.id == inner.id }
        assertTrue(innerLayout.rect.x > laid.rect.x)
        assertTrue(innerLayout.rect.right <= laid.rect.right)
        assertTrue(laid.rect.height >= innerLayout.rect.height)
    }

    @Test
    fun aHatBlockIsTallerThanAPlainStatement() {
        val hat = layout(workspaceOf(b(BlockTypes.ON_START))).scripts.single().blocks.single()
        val plain = layout(workspaceOf(b(BlockTypes.CLEAR_OUTPUT))).scripts.single().blocks.single()
        assertEquals(plain.rect.height + metrics.hatExtra, hat.rect.height)
    }

    @Test
    fun dropTargetsCoverEveryGapInAStack() {
        val first = b(BlockTypes.PRINTLN)
        val second = b(BlockTypes.PRINTLN)
        val targets = layout(workspaceOf(first, second)).dropTargets()
            .filterIsInstance<DropTarget.Sequence>()
            .filter { it.ownerBlockId == null }

        // Above the first block, between the two, and below the second.
        assertEquals(listOf(0, 1, 2), targets.map { it.index }.sorted())
        assertTrue(targets.single { it.index == 2 }.isAtEnd)
    }

    @Test
    fun anEmptyMouthOffersOneDropTarget() {
        val loop = b(BlockTypes.REPEAT).withBody(Bodies.DO, emptyList())
        val targets = layout(workspaceOf(loop)).dropTargets()
            .filterIsInstance<DropTarget.Sequence>()
            .filter { it.ownerBlockId == loop.id }

        assertEquals(1, targets.size)
        assertEquals(Bodies.DO, targets.single().bodyName)
    }

    @Test
    fun nothingMayBeStackedAboveAHatOrBelowACap() {
        val hat = b(BlockTypes.ON_START)
        val body = b(BlockTypes.PRINTLN)
        val cap = b(BlockTypes.BREAK)
        val targets = layout(workspaceOf(hat, body, cap)).dropTargets()
            .filterIsInstance<DropTarget.Sequence>()
            .filter { it.ownerBlockId == null }

        val statement = listOf(b(BlockTypes.PRINTLN))
        assertTrue(targets.single { it.index == 0 }.accepts(statement).not())
        assertTrue(targets.single { it.index == 1 }.accepts(statement))
        assertTrue(targets.single { it.index == 3 }.accepts(statement).not(), "below a cap block")
    }

    @Test
    fun expressionsOnlyFitSlotsAndStatementsOnlyFitSequences() {
        val print = b(BlockTypes.PRINTLN)
        val targets = layout(workspaceOf(print)).dropTargets()
        val slot = targets.filterIsInstance<DropTarget.Slot>().single()
        val sequence = targets.filterIsInstance<DropTarget.Sequence>().first()

        val expression = listOf(b(BlockTypes.VAR_GET))
        val statement = listOf(b(BlockTypes.PRINT))

        assertTrue(slot.accepts(expression))
        assertTrue(!slot.accepts(statement))
        assertTrue(sequence.accepts(statement))
        assertTrue(!sequence.accepts(expression))
    }

    @Test
    fun hatBlocksNeverSnapIntoAnExistingStack() {
        val print = b(BlockTypes.PRINTLN)
        val targets = layout(workspaceOf(print)).dropTargets()
        assertTrue(targets.none { it.accepts(listOf(b(BlockTypes.ON_START))) })
    }

    @Test
    fun theNearestTargetWinsInsideTheSnapRadius() {
        val first = b(BlockTypes.PRINTLN)
        val second = b(BlockTypes.PRINTLN)
        val laid = layout(workspaceOf(first, second))
        val targets = laid.dropTargets()
        val gap = targets.filterIsInstance<DropTarget.Sequence>().single { it.index == 1 && it.ownerBlockId == null }

        val dragged = listOf(b(BlockTypes.PRINT))
        val nearby = Pt(gap.point.x + 6f, gap.point.y + 8f)
        assertEquals(gap, targets.nearestTo(nearby, metrics.snapRadius, dragged))

        val faraway = Pt(gap.point.x + 500f, gap.point.y + 500f)
        assertNull(targets.nearestTo(faraway, metrics.snapRadius, dragged))
    }

    @Test
    fun hitTestingFindsBlocksFieldsAndSlotLiterals() {
        val print = b(BlockTypes.PRINTLN).withField(Slots.MESSAGE, "hello")
        val laid = layout(workspaceOf(print))
        val block = laid.scripts.single().blocks.single()

        val label = block.bars.single().items.first()
        val bodyHit = laid.hitTest(label.rect.x + 1f, label.rect.centerY)
        assertTrue(bodyHit is Hit.Body && bodyHit.block.id == print.id, "got $bodyHit")

        val slot = block.bars.single().items.last()
        val slotHit = laid.hitTest(slot.rect.x + 2f, slot.rect.centerY)
        assertTrue(slotHit is Hit.SlotLiteral, "got $slotHit")

        assertNull(laid.hitTest(-500f, -500f))
    }

    @Test
    fun hitTestingPrefersTheInnermostBlock() {
        val inner = b(BlockTypes.PRINTLN)
        val loop = b(BlockTypes.REPEAT).withBody(Bodies.DO, listOf(inner))
        val laid = layout(workspaceOf(loop))
        val innerLayout = laid.block(inner.id)!!

        val hit = laid.hitTest(innerLayout.rect.x + 2f, innerLayout.rect.y + 2f)
        assertNotNull(hit)
        assertEquals(inner.id, hit.block.id)
    }

    @Test
    fun everySampleLaysOutWithoutOverlappingItsOwnBlocks() {
        Samples.all().forEach { sample ->
            val laid = layout(sample)
            laid.scripts.forEach { script ->
                script.blocks.zipWithNext { above, below ->
                    assertEquals(
                        above.rect.bottom,
                        below.rect.y,
                        "blocks in \"${sample.name}\" should stack flush",
                    )
                }
            }
        }
    }

    @Test
    fun everyCatalogBlockLaysOutWithSensibleSize() {
        val workspace = Workspace(name = "palette", variables = listOf("count"), lists = listOf("items"))
        val layouter = BlockLayouter(workspace, metrics, FakeText)
        Catalog.specs.forEach { spec ->
            val laid = layouter.layoutBlock(spec.instantiate(), 0f, 0f)
            assertTrue(laid.rect.width > 0f, "${spec.type} has no width")
            assertTrue(laid.rect.height >= metrics.closingBarHeight, "${spec.type} is too short")
            laid.bars.forEach { bar ->
                bar.items.forEach { item ->
                    assertTrue(
                        item.rect.x >= laid.rect.x && item.rect.right <= laid.rect.right + 0.01f,
                        "${spec.type}: an item escapes the block",
                    )
                }
            }
        }
    }
}
